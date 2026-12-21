package com.lab.reservation.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lab.reservation.common.ApiException;
import com.lab.reservation.dto.KnowledgeDtos.ChatAnswerDto;
import com.lab.reservation.dto.KnowledgeDtos.ChatAskRequest;
import com.lab.reservation.dto.KnowledgeDtos.ChatMessageDto;
import com.lab.reservation.dto.KnowledgeDtos.ChatSessionDetailDto;
import com.lab.reservation.dto.KnowledgeDtos.ChatSessionDto;
import com.lab.reservation.dto.KnowledgeDtos.CitationDto;
import com.lab.reservation.dto.KnowledgeDtos.SearchHitDto;
import com.lab.reservation.entity.ChatMessage;
import com.lab.reservation.entity.ChatSession;
import com.lab.reservation.entity.User;
import com.lab.reservation.mapper.ChatMessageMapper;
import com.lab.reservation.mapper.ChatSessionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ChatService {

    private static final double MIN_RELEVANCE_SCORE = 0.46;
    private static final String NO_CONTEXT_ANSWER =
            "知识库中暂未找到与该问题相关的资料。你可以询问实验室设备预约、设备操作、实验室安全或故障处理等问题。";
    private static final String EMBEDDING_UNAVAILABLE_ANSWER =
            "向量化服务暂不可用，当前无法检索知识库。请稍后重试，或联系实验室管理员检查向量化服务配置。";
    private static final List<String> SUGGESTIONS = List.of(
            "预约设备需要提前几天？审批流程是什么？",
            "高速离心机使用前要做哪些检查？",
            "紫外可见分光光度计如何校准？",
            "实验室发生设备故障应该怎么处理？",
            "使用荧光显微镜有哪些安全注意事项？",
            "超净工作台使用后如何清洁与维护？");
    private static final Pattern NORMALIZE = Pattern.compile("[\\s，。！？、,.!?;；:：]+");
    private static final Set<String> USER_IDENTITY = Set.of(
            "我是谁", "我是哪位", "我的身份", "我的角色", "我的账号", "我的信息", "我叫什么", "我的姓名");
    private static final Set<String> ASSISTANT_IDENTITY = Set.of(
            "你是谁", "你谁", "你哪位", "你是哪位", "你是什么人", "你是什么助手", "你叫什么", "你的名字",
            "介绍你自己", "介绍下你自己", "介绍一下你自己", "你能做什么", "你可以做什么", "你能帮我做什么",
            "你可以帮我做什么", "你能干什么", "你可以干什么", "你能干啥", "你可以干啥", "你会干啥",
            "你干啥", "你干嘛", "你会什么", "你会干什么", "你擅长什么", "你有哪些功能", "你有什么功能",
            "你的功能", "你能做哪些", "你是做什么的", "你是干什么的", "你是干嘛的", "你是干啥的",
            "你干什么的", "你干嘛的", "你干啥的", "你做什么的", "你是啥");
    private static final Set<String> GREETINGS = Set.of("你好", "您好", "hi", "hello", "在吗", "早上好", "下午好", "晚上好");
    private static final Map<String, String> ROLE_LABELS = Map.of("student", "学生", "teacher", "教师", "admin", "管理员");

    private final ChatSessionMapper sessionMapper;
    private final ChatMessageMapper messageMapper;
    private final RetrievalIndex retrievalIndex;
    private final RagGenerator generator;
    private final ObjectMapper objectMapper;
    @Qualifier("chatExecutor")
    private final TaskExecutor executor;

    public Map<String, Object> suggestions() {
        return Map.of("items", SUGGESTIONS);
    }

    public List<ChatSessionDto> sessions(User user) {
        return sessionMapper.selectList(Wrappers.<ChatSession>lambdaQuery()
                        .eq(ChatSession::getUserId, user.getId())
                        .orderByDesc(ChatSession::getUpdatedAt))
                .stream()
                .map(session -> new ChatSessionDto(session.getId(), session.getTitle(),
                        session.getCreatedAt(), session.getUpdatedAt(),
                        messageMapper.selectCount(Wrappers.<ChatMessage>lambdaQuery()
                                .eq(ChatMessage::getSessionId, session.getId()))))
                .toList();
    }

    public ChatSessionDetailDto session(Long id, User user) {
        ChatSession session = requireSession(id, user);
        List<ChatMessageDto> messages = messageMapper.selectList(Wrappers.<ChatMessage>lambdaQuery()
                        .eq(ChatMessage::getSessionId, id).orderByAsc(ChatMessage::getId))
                .stream()
                .map(item -> new ChatMessageDto(item.getId(), item.getRole(), item.getContent(),
                        item.getCitations(), item.getLatencyMs(), item.getModel(), item.getCreatedAt()))
                .toList();
        return new ChatSessionDetailDto(session.getId(), session.getTitle(), session.getCreatedAt(),
                session.getUpdatedAt(), messages.size(), messages);
    }

    @Transactional
    public void deleteSession(Long id, User user) {
        ChatSession session = requireSession(id, user);
        messageMapper.delete(Wrappers.<ChatMessage>lambdaQuery().eq(ChatMessage::getSessionId, id));
        sessionMapper.deleteById(session.getId());
    }

    @Transactional
    public ChatAnswerDto ask(User user, ChatAskRequest request) {
        long started = System.nanoTime();
        ChatSession session = prepareSession(user, request);
        List<RagGenerator.ChatTurn> history = history(session.getId());
        messageMapper.insert(userMessage(session.getId(), request.question()));

        String local = localAnswer(request.question(), user);
        String answer;
        String mode;
        String model = "";
        List<CitationDto> citations = List.of();
        if (local != null) {
            answer = local;
            mode = "local";
        } else {
            try {
                List<SearchHitDto> hits = retrievalIndex.search(
                        request.question(), topK(request), "hybrid");
                if (hits.isEmpty() || hits.get(0).vectorScore() < MIN_RELEVANCE_SCORE) {
                    answer = NO_CONTEXT_ANSWER;
                    mode = "no_context";
                } else {
                    citations = citations(hits);
                    RagGenerator.GeneratedAnswer generated = generator.generate(request.question(), hits, history);
                    answer = generated.answer();
                    mode = generated.mode();
                    model = generated.model();
                    if (generator.isUnanswerable(answer)) {
                        citations = List.of();
                        mode = "no_context";
                    }
                }
            } catch (ApiException exception) {
                if (exception.getStatus() != HttpStatus.SERVICE_UNAVAILABLE) {
                    throw exception;
                }
                answer = EMBEDDING_UNAVAILABLE_ANSWER;
                mode = "embedding_unavailable";
            }
        }
        int latency = elapsedMillis(started);
        saveAssistant(session, answer, citations, latency, model);
        return new ChatAnswerDto(session.getId(), answer, citations, latency, mode, model);
    }

    public SseEmitter stream(User user, ChatAskRequest request) {
        SseEmitter emitter = new SseEmitter(180_000L);
        long started = System.nanoTime();
        ChatSession session = prepareSession(user, request);
        List<RagGenerator.ChatTurn> history = history(session.getId());
        messageMapper.insert(userMessage(session.getId(), request.question()));
        emitter.onTimeout(emitter::complete);
        emitter.onError(error -> emitter.complete());
        executor.execute(() -> runStream(emitter, user, request, session, history, started));
        return emitter;
    }

    private void runStream(SseEmitter emitter, User user, ChatAskRequest request,
                           ChatSession session, List<RagGenerator.ChatTurn> history, long started) {
        try {
            send(emitter, Map.of("type", "meta", "session_id", session.getId(), "citations", List.of()));
            String local = localAnswer(request.question(), user);
            String answer;
            String mode;
            String model = "";
            List<CitationDto> citations = List.of();
            AtomicReference<String> modeRef = new AtomicReference<>("");
            AtomicReference<String> modelRef = new AtomicReference<>("");
            if (local != null) {
                answer = local;
                mode = "local";
                send(emitter, Map.of("type", "delta", "content", answer));
            } else {
                List<SearchHitDto> hits;
                try {
                    hits = retrievalIndex.search(request.question(), topK(request), "hybrid");
                } catch (ApiException exception) {
                    if (exception.getStatus() != HttpStatus.SERVICE_UNAVAILABLE) {
                        throw exception;
                    }
                    answer = EMBEDDING_UNAVAILABLE_ANSWER;
                    mode = "embedding_unavailable";
                    send(emitter, Map.of("type", "delta", "content", answer));
                    finish(emitter, session, answer, citations, elapsedMillis(started), mode, model);
                    return;
                }
                if (hits.isEmpty() || hits.get(0).vectorScore() < MIN_RELEVANCE_SCORE) {
                    answer = NO_CONTEXT_ANSWER;
                    mode = "no_context";
                    send(emitter, Map.of("type", "delta", "content", answer));
                } else {
                    citations = citations(hits);
                    answer = generator.stream(request.question(), hits, history,
                            delta -> {
                                try {
                                    send(emitter, Map.of("type", "delta", "content", delta));
                                } catch (RuntimeException exception) {
                                    throw exception;
                                }
                            }, modeRef, modelRef);
                    mode = modeRef.get();
                    model = modelRef.get();
                    if (generator.isUnanswerable(answer)) {
                        citations = List.of();
                        mode = "no_context";
                    }
                }
            }
            finish(emitter, session, answer, citations, elapsedMillis(started), mode, model);
        } catch (Exception exception) {
            try {
                send(emitter, Map.of("type", "error", "message", "回答生成失败，请稍后重试"));
            } catch (Exception ignored) {
            }
            emitter.complete();
        }
    }

    private void finish(SseEmitter emitter, ChatSession session, String answer,
                        List<CitationDto> citations, int latency, String mode, String model) {
        saveAssistant(session, answer, citations, latency, model);
        Map<String, Object> done = new LinkedHashMap<>();
        done.put("type", "done");
        done.put("session_id", session.getId());
        done.put("answer", answer);
        done.put("citations", citations);
        done.put("latency_ms", latency);
        done.put("mode", mode);
        done.put("model", model);
        try {
            send(emitter, done);
            emitter.complete();
        } catch (Exception exception) {
            emitter.completeWithError(exception);
        }
    }

    private void send(SseEmitter emitter, Map<String, Object> payload) {
        try {
            emitter.send(SseEmitter.event().data(objectMapper.writeValueAsString(payload)));
        } catch (IOException exception) {
            throw new IllegalStateException("客户端连接已断开", exception);
        }
    }

    private ChatSession prepareSession(User user, ChatAskRequest request) {
        ChatSession session = null;
        if (request.sessionId() != null) {
            session = requireSession(request.sessionId(), user);
        }
        if (session == null) {
            session = new ChatSession();
            session.setUserId(user.getId());
            session.setTitle(request.question().substring(0, Math.min(30, request.question().length())));
            session.setCreatedAt(LocalDateTime.now());
            session.setUpdatedAt(LocalDateTime.now());
            sessionMapper.insert(session);
        }
        return session;
    }

    private ChatSession requireSession(Long id, User user) {
        ChatSession session = sessionMapper.selectById(id);
        if (session == null || !session.getUserId().equals(user.getId())) {
            throw ApiException.notFound("会话不存在");
        }
        return session;
    }

    private List<RagGenerator.ChatTurn> history(Long sessionId) {
        List<ChatMessage> rows = messageMapper.selectList(Wrappers.<ChatMessage>lambdaQuery()
                .eq(ChatMessage::getSessionId, sessionId)
                .in(ChatMessage::getRole, "user", "assistant")
                .orderByDesc(ChatMessage::getId)
                .last("LIMIT 4"));
        Collections.reverse(rows);
        return rows.stream().map(row -> new RagGenerator.ChatTurn(row.getRole(), row.getContent())).toList();
    }

    private ChatMessage userMessage(Long sessionId, String question) {
        ChatMessage message = new ChatMessage();
        message.setSessionId(sessionId);
        message.setRole("user");
        message.setContent(question);
        return message;
    }

    private void saveAssistant(ChatSession session, String answer, List<CitationDto> citations,
                               int latency, String model) {
        ChatMessage message = new ChatMessage();
        message.setSessionId(session.getId());
        message.setRole("assistant");
        message.setContent(answer);
        try {
            message.setCitations(objectMapper.writeValueAsString(citations));
        } catch (Exception exception) {
            message.setCitations("[]");
        }
        message.setLatencyMs(latency);
        message.setModel(model);
        messageMapper.insert(message);
        session.setUpdatedAt(LocalDateTime.now());
        sessionMapper.updateById(session);
    }

    private List<CitationDto> citations(List<SearchHitDto> hits) {
        List<CitationDto> result = new ArrayList<>();
        for (int index = 0; index < hits.size(); index++) {
            SearchHitDto hit = hits.get(index);
            String content = hit.content() == null ? "" : hit.content();
            if (content.length() > 400) {
                content = content.substring(0, 400);
            }
            result.add(new CitationDto(index + 1, hit.chunkId(), hit.documentId(), hit.documentTitle(),
                    hit.section(), content, hit.score()));
        }
        return result;
    }

    private String localAnswer(String question, User user) {
        String text = NORMALIZE.matcher(question.strip().toLowerCase()).replaceAll("");
        if (USER_IDENTITY.stream().anyMatch(text::contains)) {
            String name = user.getRealName() == null ? user.getUsername() : user.getRealName();
            String role = ROLE_LABELS.getOrDefault(user.getRole(), "用户");
            return "你是" + name + "，当前以" + role + "身份登录。我是实验室知识助手，"
                    + "可以帮你查询设备预约规则、设备操作规范、实验室安全制度和故障处理流程。";
        }
        if (ASSISTANT_IDENTITY.stream().anyMatch(text::contains)) {
            return "我是实验室知识助手，可以查询设备预约规则、设备操作规范、实验室安全制度和故障处理流程。"
                    + "你可以直接问我具体设备或场景，例如“离心机怎么配平”“机房停电怎么办”。";
        }
        if (GREETINGS.contains(text)) {
            return "你好，我是实验室知识助手，可以查询设备预约、设备操作、实验室安全和故障处理相关问题。";
        }
        return null;
    }

    private int topK(ChatAskRequest request) {
        return request.topK() == null ? 6 : Math.max(1, Math.min(request.topK(), 10));
    }

    private int elapsedMillis(long started) {
        return (int) ((System.nanoTime() - started) / 1_000_000);
    }
}
