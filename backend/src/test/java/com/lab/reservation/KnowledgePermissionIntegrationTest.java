package com.lab.reservation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class KnowledgePermissionIntegrationTest extends IntegrationTestBase {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long documentId;

    @BeforeEach
    void seedDocument() {
        jdbcTemplate.update("""
                INSERT INTO kb_documents (title, category, file_type, content, content_hash,
                    status, chunk_count, char_count, uploader_id)
                VALUES ('测试设备手册', '设备手册', 'txt', '测试知识文档内容', 'hash-knowledge-permission',
                    'ready', 1, 8, 1)
                """);
        documentId = jdbcTemplate.queryForObject(
                "SELECT id FROM kb_documents WHERE content_hash = 'hash-knowledge-permission'", Long.class);
        jdbcTemplate.update("""
                INSERT INTO kb_chunks (document_id, chunk_index, section, content, embedding, embedding_model, tokens)
                VALUES (?, 0, '第一章', '测试知识文档内容', '[]', 'BAAI_bge-m3-1024', 8)
                """, documentId);
    }

    @Test
    void studentCannotDeleteKnowledgeDocument() throws Exception {
        mockMvc.perform(delete("/api/knowledge/documents/" + documentId)
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("需要管理员权限"));

        mockMvc.perform(get("/api/knowledge/documents/" + documentId)
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk());
        assertThat(countChunks()).isEqualTo(1);
    }

    @Test
    void teacherCannotDeleteKnowledgeDocument() throws Exception {
        mockMvc.perform(delete("/api/knowledge/documents/" + documentId)
                        .header("Authorization", "Bearer " + teacherToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("需要管理员权限"));

        mockMvc.perform(get("/api/knowledge/documents/" + documentId)
                        .header("Authorization", "Bearer " + teacherToken()))
                .andExpect(status().isOk());
        assertThat(countChunks()).isEqualTo(1);
    }

    @Test
    void adminCanDeleteKnowledgeDocumentAndChunks() throws Exception {
        mockMvc.perform(delete("/api/knowledge/documents/" + documentId)
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("删除成功"));

        mockMvc.perform(get("/api/knowledge/documents/" + documentId)
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isNotFound());
        assertThat(countChunks()).isZero();
    }

    private int countChunks() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM kb_chunks WHERE document_id = ?", Integer.class, documentId);
        return count == null ? 0 : count;
    }
}
