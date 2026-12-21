package com.lab.reservation.controller;

import com.lab.reservation.dto.KnowledgeDtos.ChatAnswerDto;
import com.lab.reservation.dto.KnowledgeDtos.ChatAskRequest;
import com.lab.reservation.dto.KnowledgeDtos.ChatSessionDetailDto;
import com.lab.reservation.dto.KnowledgeDtos.ChatSessionDto;
import com.lab.reservation.security.CurrentUser;
import com.lab.reservation.service.ChatService;
import com.lab.reservation.service.RateLimitService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;
    private final CurrentUser currentUser;
    private final RateLimitService rateLimitService;

    @GetMapping("/suggestions")
    public Map<String, Object> suggestions() {
        currentUser.require();
        return chatService.suggestions();
    }

    @GetMapping("/sessions")
    public List<ChatSessionDto> sessions() {
        return chatService.sessions(currentUser.require());
    }

    @GetMapping("/sessions/{id}")
    public ChatSessionDetailDto session(@PathVariable Long id) {
        return chatService.session(id, currentUser.require());
    }

    @DeleteMapping("/sessions/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        chatService.deleteSession(id, currentUser.require());
        return Map.of("message", "会话已删除");
    }

    @PostMapping("/ask")
    public ChatAnswerDto ask(@Valid @RequestBody ChatAskRequest request) {
        var user = currentUser.require();
        rateLimitService.check("chat:" + user.getId(), 30, 60);
        return chatService.ask(user, request);
    }

    @PostMapping(value = "/ask/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody ChatAskRequest request) {
        var user = currentUser.require();
        rateLimitService.check("chat:" + user.getId(), 30, 60);
        return chatService.stream(user, request);
    }
}
