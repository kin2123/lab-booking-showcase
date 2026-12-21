package com.lab.reservation.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class KnowledgeDtos {

    private KnowledgeDtos() {
    }

    public record KbDocumentDto(
            Long id, String title, String category, String fileName, String fileType,
            String status, Integer chunkCount, Integer charCount, String uploaderName,
            LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record KbChunkDto(Long id, Integer chunkIndex, String section, String content, Integer tokens) {
    }

    public record KbDocumentDetailDto(
            Long id, String title, String category, String fileName, String fileType,
            String status, Integer chunkCount, Integer charCount, String content, String uploaderName,
            LocalDateTime createdAt, LocalDateTime updatedAt, List<KbChunkDto> chunks) {
    }

    public record KbTextRequest(
            @NotBlank(message = "请输入文档标题")
            @Size(min = 2, max = 200, message = "标题长度应为 2-200 个字符")
            String title,
            String category,
            @NotBlank(message = "请输入文档内容")
            @Size(min = 20, message = "文档内容至少需要 20 个字符")
            String content) {
    }

    public record KbDocumentUpdateRequest(
            @NotBlank(message = "请输入文档标题")
            @Size(min = 2, max = 200, message = "标题长度应为 2-200 个字符")
            String title,
            String category,
            @NotBlank(message = "请输入文档内容")
            @Size(min = 20, message = "文档内容至少需要 20 个字符")
            String content) {
    }

    public record SearchHitDto(
            Long chunkId, Long documentId, String documentTitle, String section,
            String content, double score, double vectorScore, double bm25Score) {
    }

    public record ChatAskRequest(
            @NotBlank(message = "请输入问题")
            @Size(min = 2, max = 1000, message = "问题长度应为 2-1000 个字符")
            String question,
            Long sessionId,
            @Min(1) @Max(10) Integer topK) {
    }

    public record CitationDto(
            int index, Long chunkId, Long documentId, String documentTitle,
            String section, String content, double score) {
    }

    public record ChatAnswerDto(
            Long sessionId, String answer, List<CitationDto> citations,
            int latencyMs, String mode, String model) {
    }

    public record ChatSessionDto(
            Long id, String title, LocalDateTime createdAt, LocalDateTime updatedAt, long messageCount) {
    }

    public record ChatMessageDto(
            Long id, String role, String content, String citations,
            Integer latencyMs, String model, LocalDateTime createdAt) {
    }

    public record ChatSessionDetailDto(
            Long id, String title, LocalDateTime createdAt, LocalDateTime updatedAt,
            long messageCount, List<ChatMessageDto> messages) {
    }
}
