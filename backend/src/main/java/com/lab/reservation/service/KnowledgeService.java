package com.lab.reservation.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lab.reservation.common.ApiException;
import com.lab.reservation.config.AppProperties;
import com.lab.reservation.dto.KnowledgeDtos.KbChunkDto;
import com.lab.reservation.dto.KnowledgeDtos.KbDocumentDetailDto;
import com.lab.reservation.dto.KnowledgeDtos.KbDocumentDto;
import com.lab.reservation.dto.KnowledgeDtos.KbDocumentUpdateRequest;
import com.lab.reservation.dto.KnowledgeDtos.KbTextRequest;
import com.lab.reservation.dto.KnowledgeDtos.SearchHitDto;
import com.lab.reservation.entity.KbChunk;
import com.lab.reservation.entity.KbDocument;
import com.lab.reservation.entity.User;
import com.lab.reservation.mapper.KbChunkMapper;
import com.lab.reservation.mapper.KbDocumentMapper;
import com.lab.reservation.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class KnowledgeService {

    private static final Set<String> ALLOWED_SUFFIXES = Set.of(
            ".txt", ".md", ".markdown", ".csv", ".pdf", ".docx");
    private static final int CHUNK_SIZE = 600;
    private static final int CHUNK_OVERLAP = 80;

    private final KbDocumentMapper documentMapper;
    private final KbChunkMapper chunkMapper;
    private final UserMapper userMapper;
    private final EmbeddingService embeddingService;
    private final RetrievalIndex retrievalIndex;
    private final DocumentParser documentParser;
    private final AppProperties properties;
    private final ObjectMapper objectMapper;

    public List<KbDocumentDto> list() {
        List<KbDocument> documents = documentMapper.selectList(
                Wrappers.<KbDocument>lambdaQuery().orderByDesc(KbDocument::getId));
        Map<Long, User> users = new HashMap<>();
        userMapper.selectList(null).forEach(user -> users.put(user.getId(), user));
        return documents.stream().map(document -> toDto(document, users.get(document.getUploaderId()))).toList();
    }

    public KbDocumentDetailDto get(Long id) {
        KbDocument document = requireDocument(id);
        User uploader = document.getUploaderId() == null ? null : userMapper.selectById(document.getUploaderId());
        List<KbChunkDto> chunks = chunkMapper.selectList(Wrappers.<KbChunk>lambdaQuery()
                        .eq(KbChunk::getDocumentId, id).orderByAsc(KbChunk::getChunkIndex))
                .stream()
                .map(chunk -> new KbChunkDto(chunk.getId(), chunk.getChunkIndex(),
                        chunk.getSection(), chunk.getContent(), chunk.getTokens()))
                .toList();
        KbDocumentDto base = toDto(document, uploader);
        return new KbDocumentDetailDto(base.id(), base.title(), base.category(), base.fileName(),
                base.fileType(), base.status(), base.chunkCount(), base.charCount(),
                document.getContent(), base.uploaderName(), base.createdAt(), base.updatedAt(), chunks);
    }

    public KbChunkDto chunk(Long id) {
        KbChunk chunk = chunkMapper.selectById(id);
        if (chunk == null) {
            throw ApiException.notFound("知识片段不存在");
        }
        return new KbChunkDto(chunk.getId(), chunk.getChunkIndex(), chunk.getSection(),
                chunk.getContent(), chunk.getTokens());
    }

    @Transactional
    public KbDocumentDto upload(MultipartFile file, String title, String category, User admin) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("请选择要上传的文件");
        }
        String original = file.getOriginalFilename() == null ? "document" : file.getOriginalFilename();
        String suffix = suffix(original);
        if (!ALLOWED_SUFFIXES.contains(suffix)) {
            throw ApiException.badRequest("仅支持 txt、md、csv、pdf、docx 格式");
        }
        long maxBytes = (long) properties.getMaxUploadMb() * 1024 * 1024;
        if (file.getSize() > maxBytes) {
            throw ApiException.badRequest("文件不能超过 " + properties.getMaxUploadMb() + "MB");
        }
        byte[] raw;
        try {
            raw = file.getBytes();
        } catch (Exception exception) {
            throw ApiException.badRequest("文件读取失败");
        }
        String content = documentParser.parse(original, raw).strip();
        if (content.length() < 20) {
            throw ApiException.badRequest("文档解析后内容过少，请检查文件");
        }
        if (content.length() > properties.getMaxTextDocumentChars()) {
            throw ApiException.badRequest("文档内容不能超过 " + properties.getMaxTextDocumentChars() + " 字符");
        }
        Path target = Path.of(properties.getUploadDir(), "kb",
                UUID.randomUUID().toString().substring(0, 8) + "_" + safeName(original));
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, raw);
        } catch (Exception exception) {
            throw ApiException.badRequest("文件保存失败");
        }
        try {
            KbDocument document = indexText(title, category, content,
                    original, suffix.substring(1), target.toString(), admin.getId());
            return toDto(document, admin);
        } catch (RuntimeException exception) {
            try {
                Files.deleteIfExists(target);
            } catch (Exception ignored) {
            }
            throw exception;
        }
    }

    @Transactional
    public KbDocumentDto createText(KbTextRequest request, User admin) {
        if (request.content().length() > properties.getMaxTextDocumentChars()) {
            throw ApiException.badRequest("文档内容不能超过 " + properties.getMaxTextDocumentChars() + " 字符");
        }
        KbDocument document = indexText(request.title(), request.category(), request.content(),
                null, "txt", null, admin.getId());
        return toDto(document, admin);
    }

    @Transactional
    public KbDocumentDto update(Long id, KbDocumentUpdateRequest request, User admin) {
        KbDocument document = requireDocument(id);
        String content = request.content().strip();
        if (content.length() > properties.getMaxTextDocumentChars()) {
            throw ApiException.badRequest("文档内容不能超过 " + properties.getMaxTextDocumentChars() + " 字符");
        }
        String hash = sha256(content);
        KbDocument duplicate = documentMapper.selectOne(Wrappers.<KbDocument>lambdaQuery()
                .eq(KbDocument::getContentHash, hash)
                .ne(KbDocument::getId, id)
                .ne(KbDocument::getStatus, "failed")
                .last("LIMIT 1"));
        if (duplicate != null) {
            throw ApiException.badRequest("相同内容的文档已存在：" + duplicate.getTitle());
        }
        chunkMapper.delete(Wrappers.<KbChunk>lambdaQuery().eq(KbChunk::getDocumentId, id));
        document.setTitle(StringUtils.hasText(request.title()) ? request.title().strip() : document.getTitle());
        document.setCategory(StringUtils.hasText(request.category())
                ? request.category().strip() : document.getCategory());
        document.setContent(content);
        document.setContentHash(hash);
        document.setFilePath(null);
        document.setStatus("processing");
        document.setChunkCount(0);
        document.setCharCount(0);
        documentMapper.updateById(document);
        indexChunks(document, content);
        documentMapper.updateById(document);
        invalidateAfterCommit();
        User uploader = document.getUploaderId() == null ? admin : userMapper.selectById(document.getUploaderId());
        return toDto(document, uploader == null ? admin : uploader);
    }

    @Transactional
    public KbDocumentDto reindex(Long id, User admin) {
        KbDocument document = requireDocument(id);
        String content = document.getContent();
        if (!StringUtils.hasText(content) && StringUtils.hasText(document.getFilePath())) {
            try {
                content = documentParser.parse(document.getFileName(),
                        Files.readAllBytes(Path.of(document.getFilePath())));
            } catch (Exception exception) {
                throw ApiException.badRequest("文档内容读取失败，请重新上传");
            }
        }
        if (!StringUtils.hasText(content)) {
            throw ApiException.badRequest("文档内容为空，无法重建索引");
        }
        chunkMapper.delete(Wrappers.<KbChunk>lambdaQuery().eq(KbChunk::getDocumentId, id));
        document.setStatus("processing");
        document.setChunkCount(0);
        documentMapper.updateById(document);
        indexChunks(document, content);
        documentMapper.updateById(document);
        invalidateAfterCommit();
        return toDto(document, admin);
    }

    @Transactional
    public void delete(Long id) {
        KbDocument document = requireDocument(id);
        chunkMapper.delete(Wrappers.<KbChunk>lambdaQuery().eq(KbChunk::getDocumentId, id));
        if (StringUtils.hasText(document.getFilePath())) {
            try {
                Files.deleteIfExists(Path.of(document.getFilePath()));
            } catch (Exception ignored) {
            }
        }
        documentMapper.deleteById(id);
        invalidateAfterCommit();
    }

    public List<SearchHitDto> search(String query, int topK, String mode) {
        return search(query, topK, mode, 0.9, 0.1);
    }

    public List<SearchHitDto> search(String query, int topK, String mode,
                                     double vectorWeight, double bm25Weight) {
        if (!Set.of("hybrid", "vector", "bm25").contains(mode)) {
            throw ApiException.badRequest("mode 仅支持 hybrid、vector、bm25");
        }
        if (!StringUtils.hasText(query)) {
            throw ApiException.badRequest("请输入检索关键词");
        }
        return retrievalIndex.search(query, topK, mode, vectorWeight, bm25Weight);
    }

    public Map<String, Object> stats() {
        retrievalIndex.warmUp();
        List<KbDocument> documents = documentMapper.selectList(null);
        long ready = documents.stream().filter(item -> "ready".equals(item.getStatus())).count();
        long chunks = documents.stream().mapToLong(item -> item.getChunkCount() == null ? 0 : item.getChunkCount()).sum();
        long characters = documents.stream().mapToLong(item -> item.getCharCount() == null ? 0 : item.getCharCount()).sum();
        Map<String, Object> result = new HashMap<>();
        result.put("documents", documents.size());
        result.put("ready_documents", ready);
        result.put("chunks", chunks);
        result.put("characters", characters);
        result.putAll(retrievalIndex.stats());
        return result;
    }

    private KbDocument indexText(String title, String category, String content,
                                 String fileName, String fileType, String filePath, Long uploaderId) {
        String text = content.strip();
        if (text.length() < 20) {
            throw ApiException.badRequest("文档内容过短，至少需要 20 个字符");
        }
        String hash = sha256(text);
        KbDocument duplicate = documentMapper.selectOne(Wrappers.<KbDocument>lambdaQuery()
                .eq(KbDocument::getContentHash, hash)
                .ne(KbDocument::getStatus, "failed")
                .last("LIMIT 1"));
        if (duplicate != null) {
            throw ApiException.badRequest("相同内容的文档已存在：" + duplicate.getTitle());
        }
        KbDocument document = new KbDocument();
        document.setTitle(StringUtils.hasText(title) ? title.strip() : "未命名文档");
        document.setCategory(StringUtils.hasText(category) ? category.strip() : "设备手册");
        document.setFileName(fileName);
        document.setFileType(fileType == null ? "txt" : fileType);
        document.setFilePath(filePath);
        document.setContent(text);
        document.setContentHash(hash);
        document.setStatus("processing");
        document.setChunkCount(0);
        document.setCharCount(0);
        document.setUploaderId(uploaderId);
        documentMapper.insert(document);
        indexChunks(document, text);
        documentMapper.updateById(document);
        invalidateAfterCommit();
        return document;
    }

    private void invalidateAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    retrievalIndex.invalidate();
                }
            });
        } else {
            retrievalIndex.invalidate();
        }
    }

    private void indexChunks(KbDocument document, String text) {
        List<Chunker.Chunk> chunks = Chunker.chunk(text, CHUNK_SIZE, CHUNK_OVERLAP);
        if (chunks.isEmpty()) {
            throw ApiException.badRequest("文档解析后没有有效内容");
        }
        List<float[]> vectors = embeddingService.embedAll(
                chunks.stream().map(Chunker.Chunk::content).toList());
        for (int index = 0; index < chunks.size(); index++) {
            Chunker.Chunk chunk = chunks.get(index);
            KbChunk entity = new KbChunk();
            entity.setDocumentId(document.getId());
            entity.setChunkIndex(chunk.index());
            entity.setContent(chunk.content());
            entity.setSection(chunk.section());
            try {
                entity.setEmbedding(objectMapper.writeValueAsString(vectors.get(index)));
            } catch (Exception exception) {
                throw ApiException.serviceUnavailable("向量序列化失败");
            }
            entity.setEmbeddingModel(embeddingService.modelTag());
            entity.setTokens(chunk.content().length());
            chunkMapper.insert(entity);
        }
        document.setChunkCount(chunks.size());
        document.setCharCount(text.length());
        document.setStatus("ready");
    }

    private KbDocument requireDocument(Long id) {
        KbDocument document = documentMapper.selectById(id);
        if (document == null) {
            throw ApiException.notFound("文档不存在");
        }
        return document;
    }

    private KbDocumentDto toDto(KbDocument document, User uploader) {
        return new KbDocumentDto(document.getId(), document.getTitle(), document.getCategory(),
                document.getFileName(), document.getFileType(), document.getStatus(),
                document.getChunkCount(), document.getCharCount(),
                uploader == null ? "" : uploader.getRealName(),
                document.getCreatedAt(), document.getUpdatedAt());
    }

    private String suffix(String filename) {
        int index = filename == null ? -1 : filename.lastIndexOf('.');
        return index < 0 ? "" : filename.substring(index).toLowerCase(Locale.ROOT);
    }

    private String safeName(String filename) {
        return filename.replaceAll("[^\\w\\u4e00-\\u9fa5.-]", "_");
    }

    private String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception exception) {
            throw new IllegalStateException("内容哈希失败", exception);
        }
    }
}
