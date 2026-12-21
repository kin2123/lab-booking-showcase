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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RetrievalIndexConcurrencyTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void searchKeepsItemAndScoreConsistentDuringRefresh() throws Exception {
        KbChunkMapper chunkMapper = mock(KbChunkMapper.class);
        EmbeddingService embeddingService = embeddingService();
        List<ChunkRow> first = rows(0, 60);
        List<ChunkRow> second = rows(1000, 60);
        AtomicReference<List<ChunkRow>> currentRows = new AtomicReference<>(first);
        when(chunkMapper.selectReadyChunks("test-model")).thenAnswer(invocation -> currentRows.get());

        RetrievalIndex index = new RetrievalIndex(chunkMapper, embeddingService, objectMapper);
        index.warmUp();

        assertThat(index.stats().get("indexed_chunks")).isEqualTo(60);
        assertThat(index.search("设备", 5, "bm25")).isNotEmpty();

        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int thread = 0; thread < 6; thread++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    for (int round = 0; round < 300; round++) {
                        for (String mode : List.of("vector", "bm25", "hybrid")) {
                            for (SearchHitDto hit : index.search("设备", 5, mode)) {
                                assertThat(hit.content()).isEqualTo("设备 alpha chunk-" + hit.chunkId());
                                assertThat(hit.documentId()).isEqualTo(hit.chunkId());
                                if ("bm25".equals(mode)) {
                                    assertThat(hit.vectorScore()).isZero();
                                } else {
                                    assertThat(hit.vectorScore())
                                            .isEqualTo(1 + hit.chunkId() % 50, within(1e-6));
                                }
                            }
                        }
                    }
                    return null;
                }));
            }
            for (int thread = 0; thread < 2; thread++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    for (int round = 0; round < 40; round++) {
                        currentRows.set(round % 2 == 0 ? second : first);
                        index.invalidate();
                        index.warmUp();
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get(60, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void writeDuringRefreshTriggersAnotherReload() {
        KbChunkMapper chunkMapper = mock(KbChunkMapper.class);
        EmbeddingService embeddingService = embeddingService();
        List<ChunkRow> first = rows(0, 3);
        List<ChunkRow> second = rows(1000, 4);
        AtomicReference<List<ChunkRow>> currentRows = new AtomicReference<>(first);
        AtomicInteger loads = new AtomicInteger();

        RetrievalIndex index = new RetrievalIndex(chunkMapper, embeddingService, objectMapper);
        when(chunkMapper.selectReadyChunks("test-model")).thenAnswer(invocation -> {
            List<ChunkRow> result = currentRows.get();
            if (loads.incrementAndGet() == 2) {
                currentRows.set(second);
                index.invalidate();
            }
            return result;
        });

        index.warmUp();
        assertThat(index.stats().get("indexed_chunks")).isEqualTo(3);

        index.invalidate();
        index.warmUp();
        assertThat(index.stats().get("indexed_chunks")).isEqualTo(3);

        index.warmUp();
        assertThat(index.stats().get("indexed_chunks")).isEqualTo(4);
        assertThat(loads.get()).isEqualTo(3);
    }

    private EmbeddingService embeddingService() {
        EmbeddingService embeddingService = mock(EmbeddingService.class);
        when(embeddingService.modelTag()).thenReturn("test-model");
        when(embeddingService.dimensions()).thenReturn(2);
        when(embeddingService.embed(anyString())).thenReturn(new float[]{1f, 1f});
        return embeddingService;
    }

    private List<ChunkRow> rows(long startId, int count) {
        List<ChunkRow> rows = new ArrayList<>();
        for (int offset = 0; offset < count; offset++) {
            long id = startId + offset;
            ChunkRow row = new ChunkRow();
            row.setChunkId(id);
            row.setDocumentId(id);
            row.setDocumentTitle("doc-" + id);
            row.setSection("第一章");
            row.setContent("设备 alpha chunk-" + id);
            try {
                row.setEmbedding(objectMapper.writeValueAsString(new float[]{1f, (float) (id % 50)}));
            } catch (Exception exception) {
                throw new IllegalStateException(exception);
            }
            rows.add(row);
        }
        return rows;
    }
}
