package com.lab.reservation;

import com.lab.reservation.service.KnowledgeService;
import com.lab.reservation.service.RetrievalIndex;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class KnowledgeIndexInvalidationTest extends IntegrationTestBase {

    @MockitoSpyBean
    private RetrievalIndex retrievalIndex;

    @Autowired
    private KnowledgeService knowledgeService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long documentId;

    @BeforeEach
    void seedDocument() {
        jdbcTemplate.update("""
                INSERT INTO kb_documents (title, category, file_type, content, content_hash,
                    status, chunk_count, char_count, uploader_id)
                VALUES ('索引测试文档', '设备手册', 'txt', '索引失效时序测试内容', 'hash-index-invalidation',
                    'ready', 0, 10, 1)
                """);
        documentId = jdbcTemplate.queryForObject(
                "SELECT id FROM kb_documents WHERE content_hash = 'hash-index-invalidation'", Long.class);
    }

    @Test
    void invalidatesIndexOnlyAfterTransactionCommit() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            knowledgeService.delete(documentId);
            verify(retrievalIndex, never()).invalidate();
        });

        verify(retrievalIndex, times(1)).invalidate();
    }

    @Test
    void keepsIndexUnchangedWhenTransactionRollsBack() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            knowledgeService.delete(documentId);
            status.setRollbackOnly();
        });

        verify(retrievalIndex, never()).invalidate();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM kb_documents WHERE id = ?", Integer.class, documentId)).isEqualTo(1);
    }
}
