package com.lab.reservation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class KnowledgeChunkIntegrationTest extends IntegrationTestBase {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long chunkId;

    @BeforeEach
    void seedChunk() {
        jdbcTemplate.update("""
                INSERT INTO kb_documents (title, category, file_type, content, content_hash,
                    status, chunk_count, char_count, uploader_id)
                VALUES ('片段测试手册', '设备手册', 'txt', '片段测试正文内容', 'hash-chunk-read',
                    'ready', 1, 8, 1)
                """);
        Long documentId = jdbcTemplate.queryForObject(
                "SELECT id FROM kb_documents WHERE content_hash = 'hash-chunk-read'", Long.class);
        jdbcTemplate.update("""
                INSERT INTO kb_chunks (document_id, chunk_index, section, content, embedding, embedding_model, tokens)
                VALUES (?, 0, '第一章', '片段测试正文内容', '[]', 'test-model', 8)
                """, documentId);
        chunkId = jdbcTemplate.queryForObject(
                "SELECT id FROM kb_chunks WHERE document_id = ?", Long.class, documentId);
    }

    @Test
    void authenticatedUserCanReadChunk() throws Exception {
        mockMvc.perform(get("/api/knowledge/chunks/" + chunkId)
                        .header("Authorization", "Bearer " + studentToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(chunkId))
                .andExpect(jsonPath("$.chunk_index").value(0))
                .andExpect(jsonPath("$.section").value("第一章"))
                .andExpect(jsonPath("$.content").value("片段测试正文内容"));
    }

    @Test
    void missingChunkReturns404() throws Exception {
        mockMvc.perform(get("/api/knowledge/chunks/999999")
                        .header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("知识片段不存在"));
    }
}
