package com.lab.reservation;

import com.lab.reservation.service.EmbeddingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class KnowledgeUpdateIntegrationTest extends IntegrationTestBase {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private EmbeddingService embeddingService;

    private long documentId;
    private long otherDocumentId;

    @BeforeEach
    void seedDocuments() throws Exception {
        when(embeddingService.modelTag()).thenReturn("test-model");
        when(embeddingService.embedAll(anyList())).thenAnswer(invocation -> {
            List<String> texts = invocation.getArgument(0);
            return texts.stream().map(text -> new float[1024]).toList();
        });

        jdbcTemplate.update("""
                INSERT INTO kb_documents (title, category, file_type, content, content_hash,
                    status, chunk_count, char_count, uploader_id)
                VALUES ('原始标题', '设备手册', 'txt', '这是原始正文内容，长度超过二十个字符。', 'hash-update-1',
                    'ready', 1, 22, 1)
                """);
        documentId = jdbcTemplate.queryForObject(
                "SELECT id FROM kb_documents WHERE content_hash = 'hash-update-1'", Long.class);
        jdbcTemplate.update("""
                INSERT INTO kb_chunks (document_id, chunk_index, section, content, embedding, embedding_model, tokens)
                VALUES (?, 0, '第一章', '这是原始正文内容，长度超过二十个字符。', '[]', 'test-model', 22)
                """, documentId);

        String otherContent = "这是另一篇文档的正文内容，长度也超过二十个字符。";
        jdbcTemplate.update("""
                INSERT INTO kb_documents (title, category, file_type, content, content_hash,
                    status, chunk_count, char_count, uploader_id)
                VALUES ('另一篇文档', '管理制度', 'txt', ?, ?,
                    'ready', 1, 24, 1)
                """, otherContent, sha256(otherContent));
        otherDocumentId = jdbcTemplate.queryForObject(
                "SELECT id FROM kb_documents WHERE title = '另一篇文档'", Long.class);
    }

    @Test
    void studentCannotUpdateKnowledgeDocument() throws Exception {
        mockMvc.perform(put("/api/knowledge/documents/" + documentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "学生不能改",
                                "category", "设备手册",
                                "content", "学生尝试修改的正文内容，长度超过二十个字符。")))
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isForbidden());

        String title = jdbcTemplate.queryForObject(
                "SELECT title FROM kb_documents WHERE id = ?", String.class, documentId);
        assertThat(title).isEqualTo("原始标题");
    }

    @Test
    void adminCanUpdateTitleAndContent() throws Exception {
        mockMvc.perform(put("/api/knowledge/documents/" + documentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "更新后的标题",
                                "category", "管理制度",
                                "content", "这是更新后的正文内容，长度超过二十个字符。")))
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("更新后的标题"))
                .andExpect(jsonPath("$.category").value("管理制度"))
                .andExpect(jsonPath("$.status").value("ready"))
                .andExpect(jsonPath("$.chunk_count").isNumber());

        String content = jdbcTemplate.queryForObject(
                "SELECT content FROM kb_documents WHERE id = ?", String.class, documentId);
        assertThat(content).isEqualTo("这是更新后的正文内容，长度超过二十个字符。");
        Integer chunks = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM kb_chunks WHERE document_id = ?", Integer.class, documentId);
        assertThat(chunks).isPositive();
    }

    @Test
    void duplicateContentIsRejected() throws Exception {
        String otherContent = jdbcTemplate.queryForObject(
                "SELECT content FROM kb_documents WHERE id = ?", String.class, otherDocumentId);
        mockMvc.perform(put("/api/knowledge/documents/" + documentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "重复内容",
                                "category", "设备手册",
                                "content", otherContent)))
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("相同内容的文档已存在：另一篇文档"));
    }

    private String sha256(String text) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
    }
}
