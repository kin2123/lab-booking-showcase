package com.lab.reservation.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lab.reservation.dto.ChunkRow;
import com.lab.reservation.dto.KnowledgeDtos.SearchHitDto;
import com.lab.reservation.mapper.KbChunkMapper;
import lombok.RequiredArgsConstructor;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.cn.smart.SmartChineseAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.queryparser.classic.MultiFieldQueryParser;
import org.apache.lucene.queryparser.classic.QueryParser;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.similarities.BM25Similarity;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantReadWriteLock;

@Service
@RequiredArgsConstructor
public class RetrievalIndex {

    private final KbChunkMapper chunkMapper;
    private final EmbeddingService embeddingService;
    private final ObjectMapper objectMapper;

    private final AtomicLong version = new AtomicLong();
    private final Object loadLock = new Object();
    private final ReentrantReadWriteLock snapshotLock = new ReentrantReadWriteLock();

    private volatile long loadedVersion = -1;
    private volatile Snapshot snapshot = Snapshot.empty();

    public void invalidate() {
        version.incrementAndGet();
    }

    public void warmUp() {
        ensureLoaded();
    }

    public Map<String, Object> stats() {
        Snapshot current = snapshot;
        return Map.of(
                "indexed_chunks", current.items.size(),
                "dimensions", embeddingService.dimensions(),
                "model", embeddingService.modelTag());
    }

    public List<SearchHitDto> search(String queryText, int topK, String mode) {
        return search(queryText, topK, mode, 0.9, 0.1);
    }

    public List<SearchHitDto> search(String queryText, int topK, String mode,
                                     double vectorWeight, double bm25Weight) {
        ensureLoaded();
        if (queryText == null || queryText.isBlank() || snapshot.items.isEmpty()) {
            return List.of();
        }
        topK = Math.max(1, Math.min(topK, 20));
        boolean vectorChannel = !"bm25".equals(mode);
        float[] queryVector = vectorChannel ? embeddingService.embed(queryText) : null;

        snapshotLock.readLock().lock();
        try {
            Snapshot current = snapshot;
            List<Item> items = current.items;
            if (items.isEmpty()) {
                return List.of();
            }
            float[][] matrix = current.matrix;
            float[] vectorScores = new float[items.size()];
            if (vectorChannel) {
                for (int index = 0; index < items.size(); index++) {
                    vectorScores[index] = matrix == null ? 0 : (float) cosine(matrix[index], queryVector);
                }
            }
            Integer[] vectorOrder = vectorChannel
                    ? sortDesc(vectorScores, Math.max(topK * 4, 20))
                    : new Integer[0];

            float[] bm25Scores = new float[items.size()];
            List<Integer> bm25Order = new ArrayList<>();
            searchBm25(current, queryText, Math.max(topK * 4, 20), bm25Scores, bm25Order);

            List<Integer> order;
            double[] finalScores = new double[items.size()];
            if ("vector".equals(mode)) {
                order = new ArrayList<>(Arrays.asList(vectorOrder)
                        .subList(0, Math.min(topK, vectorOrder.length)));
                for (int index : order) {
                    finalScores[index] = vectorScores[index];
                }
            } else if ("bm25".equals(mode)) {
                order = bm25Order.subList(0, Math.min(topK, bm25Order.size()));
                for (int index : order) {
                    finalScores[index] = bm25Scores[index];
                }
            } else {
                Map<Integer, Double> fused = new HashMap<>();
                double vw = Math.max(0, Math.min(1, vectorWeight));
                double bw = Math.max(0, Math.min(1, bm25Weight));
                if (vw + bw == 0) {
                    vw = 0.9;
                    bw = 0.1;
                }
                for (int rank = 0; rank < vectorOrder.length; rank++) {
                    fused.merge(vectorOrder[rank], vw / (60 + rank + 1), Double::sum);
                }
                for (int rank = 0; rank < bm25Order.size(); rank++) {
                    fused.merge(bm25Order.get(rank), bw / (60 + rank + 1), Double::sum);
                }
                order = fused.entrySet().stream()
                        .sorted(Map.Entry.<Integer, Double>comparingByValue().reversed())
                        .limit(topK)
                        .map(Map.Entry::getKey)
                        .toList();
                for (int index : order) {
                    finalScores[index] = fused.get(index);
                }
            }

            List<SearchHitDto> results = new ArrayList<>();
            for (int index : order) {
                Item item = items.get(index);
                double score = switch (mode) {
                    case "vector" -> vectorScores[index];
                    case "bm25" -> bm25Scores[index];
                    default -> finalScores[index];
                };
                results.add(new SearchHitDto(
                        item.chunkId, item.documentId, item.documentTitle, item.section,
                        item.content, round(score), round(vectorScores[index]), round(bm25Scores[index])));
            }
            return results;
        } finally {
            snapshotLock.readLock().unlock();
        }
    }

    private void ensureLoaded() {
        if (loadedVersion == version.get()) {
            return;
        }
        synchronized (loadLock) {
            long targetVersion = version.get();
            if (loadedVersion == targetVersion) {
                return;
            }
            Snapshot fresh = buildSnapshot();
            snapshotLock.writeLock().lock();
            try {
                Snapshot previous = snapshot;
                snapshot = fresh;
                loadedVersion = targetVersion;
                close(previous);
            } finally {
                snapshotLock.writeLock().unlock();
            }
        }
    }

    private Snapshot buildSnapshot() {
        List<ChunkRow> rows = chunkMapper.selectReadyChunks(embeddingService.modelTag());
        List<Item> loaded = new ArrayList<>();
        List<float[]> vectors = new ArrayList<>();
        for (ChunkRow row : rows) {
            try {
                float[] vector = objectMapper.readValue(row.getEmbedding(), float[].class);
                if (vector == null || vector.length != embeddingService.dimensions()) {
                    continue;
                }
                loaded.add(new Item(row.getChunkId(), row.getDocumentId(), row.getDocumentTitle(),
                        row.getSection(), row.getContent(), vector));
                vectors.add(vector);
            } catch (Exception ignored) {
                // Skip malformed embeddings instead of breaking the whole index.
            }
        }
        float[][] matrix = vectors.isEmpty() ? null : vectors.toArray(new float[0][]);

        Analyzer analyzer = null;
        Directory directory = null;
        DirectoryReader reader = null;
        IndexSearcher searcher = null;
        try {
            analyzer = new SmartChineseAnalyzer();
            directory = new ByteBuffersDirectory();
            IndexWriterConfig config = new IndexWriterConfig(analyzer);
            config.setSimilarity(new BM25Similarity(1.2f, 0.75f));
            try (IndexWriter writer = new IndexWriter(directory, config)) {
                for (Item item : loaded) {
                    Document document = new Document();
                    document.add(new StringField("chunk_id", String.valueOf(item.chunkId), Field.Store.YES));
                    document.add(new TextField("title", item.documentTitle, Field.Store.NO));
                    document.add(new TextField("section", item.section == null ? "" : item.section, Field.Store.NO));
                    document.add(new TextField("content", item.content, Field.Store.NO));
                    writer.addDocument(document);
                }
            }
            reader = DirectoryReader.open(directory);
            searcher = new IndexSearcher(reader);
            searcher.setSimilarity(new BM25Similarity(1.2f, 0.75f));
        } catch (Exception exception) {
            closeQuietly(reader);
            closeQuietly(directory);
            closeQuietly(analyzer);
            analyzer = null;
            directory = null;
            reader = null;
            searcher = null;
        }
        return new Snapshot(List.copyOf(loaded), matrix, analyzer, searcher, directory, reader);
    }

    private void searchBm25(Snapshot current, String queryText, int limit,
                            float[] scores, List<Integer> order) {
        if (current.searcher == null || current.analyzer == null) {
            return;
        }
        try {
            MultiFieldQueryParser parser = new MultiFieldQueryParser(
                    new String[]{"title", "section", "content"}, current.analyzer);
            parser.setDefaultOperator(QueryParser.Operator.OR);
            Query query = parser.parse(QueryParser.escape(queryText));
            for (ScoreDoc scoreDoc : current.searcher.search(query, limit).scoreDocs) {
                String chunkId = current.searcher.storedFields().document(scoreDoc.doc).get("chunk_id");
                int index = indexOfChunk(current.items, Long.valueOf(chunkId));
                if (index >= 0) {
                    scores[index] = scoreDoc.score;
                    order.add(index);
                }
            }
        } catch (Exception ignored) {
            // A malformed query simply produces no BM25 hits.
        }
    }

    private int indexOfChunk(List<Item> items, Long chunkId) {
        for (int index = 0; index < items.size(); index++) {
            if (items.get(index).chunkId.equals(chunkId)) {
                return index;
            }
        }
        return -1;
    }

    private Integer[] sortDesc(float[] scores, int limit) {
        Integer[] order = new Integer[scores.length];
        for (int index = 0; index < scores.length; index++) {
            order[index] = index;
        }
        Arrays.sort(order, Comparator.comparingDouble((Integer index) -> scores[index]).reversed());
        return Arrays.copyOf(order, Math.min(limit, order.length));
    }

    private double cosine(float[] left, float[] right) {
        if (left == null || right == null || left.length != right.length) {
            return 0;
        }
        double value = 0;
        for (int index = 0; index < left.length; index++) {
            value += left[index] * right[index];
        }
        return value;
    }

    private double round(double value) {
        return Math.round(value * 1_000_000d) / 1_000_000d;
    }

    private void close(Snapshot current) {
        closeQuietly(current.reader);
        closeQuietly(current.directory);
        closeQuietly(current.analyzer);
    }

    private void closeQuietly(AutoCloseable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (Exception ignored) {
        }
    }

    private static final class Snapshot {
        private final List<Item> items;
        private final float[][] matrix;
        private final Analyzer analyzer;
        private final IndexSearcher searcher;
        private final Directory directory;
        private final DirectoryReader reader;

        private Snapshot(List<Item> items, float[][] matrix, Analyzer analyzer,
                         IndexSearcher searcher, Directory directory, DirectoryReader reader) {
            this.items = items;
            this.matrix = matrix;
            this.analyzer = analyzer;
            this.searcher = searcher;
            this.directory = directory;
            this.reader = reader;
        }

        private static Snapshot empty() {
            return new Snapshot(List.of(), null, null, null, null, null);
        }
    }

    private static final class Item {
        private final Long chunkId;
        private final Long documentId;
        private final String documentTitle;
        private final String section;
        private final String content;
        private final float[] vector;

        private Item(Long chunkId, Long documentId, String documentTitle,
                     String section, String content, float[] vector) {
            this.chunkId = chunkId;
            this.documentId = documentId;
            this.documentTitle = documentTitle;
            this.section = section;
            this.content = content;
            this.vector = vector;
        }
    }
}
