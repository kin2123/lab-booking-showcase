package com.lab.reservation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lab.reservation.dto.ChunkRow;
import com.lab.reservation.dto.KnowledgeDtos.SearchHitDto;
import com.lab.reservation.mapper.KbChunkMapper;
import com.lab.reservation.service.EmbeddingService;
import com.lab.reservation.service.RetrievalIndex;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RetrievalIndexModeTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void bm25ModeDoesNotCallEmbeddingService() {
        EmbeddingService embeddingService = embeddingService();
        when(embeddingService.embed(anyString()))
                .thenThrow(new AssertionError("BM25 模式不应调用向量服务"));
        RetrievalIndex index = index(embeddingService);

        List<SearchHitDto> hits = index.search("设备", 5, "bm25");

        assertThat(hits).isNotEmpty();
        assertThat(hits).allMatch(hit -> hit.vectorScore() == 0);
        verify(embeddingService, never()).embed(anyString());
    }

    @Test
    void vectorAndHybridModesCallEmbeddingService() {
        EmbeddingService embeddingService = embeddingService();
        RetrievalIndex index = index(embeddingService);

        assertThat(index.search("设备", 5, "vector")).isNotEmpty();
        assertThat(index.search("设备", 5, "hybrid")).isNotEmpty();

        verify(embeddingService, times(2)).embed(anyString());
    }

    private RetrievalIndex index(EmbeddingService embeddingService) {
        KbChunkMapper chunkMapper = mock(KbChunkMapper.class);
        when(chunkMapper.selectReadyChunks("test-model")).thenReturn(rows());
        RetrievalIndex index = new RetrievalIndex(chunkMapper, embeddingService, objectMapper);
        index.warmUp();
        return index;
    }

    private EmbeddingService embeddingService() {
        EmbeddingService embeddingService = mock(EmbeddingService.class);
        when(embeddingService.modelTag()).thenReturn("test-model");
        when(embeddingService.dimensions()).thenReturn(2);
        when(embeddingService.embed(anyString())).thenReturn(new float[]{1f, 1f});
        return embeddingService;
    }

    private List<ChunkRow> rows() {
        List<ChunkRow> rows = new ArrayList<>();
        for (int id = 0; id < 10; id++) {
            ChunkRow row = new ChunkRow();
            row.setChunkId((long) id);
            row.setDocumentId((long) id);
            row.setDocumentTitle("doc-" + id);
            row.setSection("第一章");
            row.setContent("设备 alpha chunk-" + id);
            try {
                row.setEmbedding(objectMapper.writeValueAsString(new float[]{1f, (float) id}));
            } catch (Exception exception) {
                throw new IllegalStateException(exception);
            }
            rows.add(row);
        }
        return rows;
    }
}
