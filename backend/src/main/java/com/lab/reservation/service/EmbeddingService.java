package com.lab.reservation.service;

import com.lab.reservation.common.ApiException;
import com.lab.reservation.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class EmbeddingService {

    private static final int CACHE_CAPACITY = 2048;
    private static final long CACHE_TTL_MILLIS = 6 * 60 * 60 * 1000L;

    private final OpenAiEmbeddingModel embeddingModel;
    private final AppProperties properties;
    private final Map<String, CacheEntry> cache = new LinkedHashMap<>(256, 0.75f, true);

    public String modelTag() {
        return properties.getEmbedding().getModel().replace('/', '_') + "-"
                + properties.getEmbedding().getDimensions();
    }

    public int dimensions() {
        return properties.getEmbedding().getDimensions();
    }

    public float[] embed(String text) {
        if (!StringUtils.hasText(text)) {
            return new float[0];
        }
        long now = System.currentTimeMillis();
        float[] cached = getCached(hash(text), now);
        if (cached != null) {
            return cached;
        }
        float[] vector = normalize(callApi(text));
        putCached(hash(text), vector, now);
        return vector;
    }

    public List<float[]> embedAll(List<String> texts) {
        if (texts.isEmpty()) {
            return List.of();
        }
        if (!StringUtils.hasText(properties.getEmbedding().getApiKey())) {
            throw ApiException.serviceUnavailable("未配置 EMBEDDING_API_KEY");
        }
        long now = System.currentTimeMillis();
        List<float[]> result = new ArrayList<>(texts.size());
        for (String text : texts) {
            result.add(getCached(hash(text), now));
        }
        List<Integer> pendingIndexes = new ArrayList<>();
        List<String> pendingTexts = new ArrayList<>();
        for (int index = 0; index < texts.size(); index++) {
            if (result.get(index) == null) {
                pendingIndexes.add(index);
                pendingTexts.add(texts.get(index));
            }
        }
        for (int start = 0; start < pendingTexts.size(); start += 16) {
            int end = Math.min(start + 16, pendingTexts.size());
            List<String> batch = pendingTexts.subList(start, end);
            List<float[]> vectors;
            try {
                vectors = embeddingModel.embed(batch);
            } catch (Exception exception) {
                throw ApiException.serviceUnavailable("向量化服务暂不可用（" + rootMessage(exception) + "）");
            }
            if (vectors == null || vectors.size() != batch.size()) {
                throw ApiException.serviceUnavailable("向量化服务返回的向量数量与输入不一致");
            }
            for (int offset = 0; offset < vectors.size(); offset++) {
                float[] normalized = normalize(vectors.get(offset));
                String text = batch.get(offset);
                putCached(hash(text), normalized, now);
                result.set(pendingIndexes.get(start + offset), normalized);
            }
        }
        if (result.stream().anyMatch(item -> item == null)) {
            throw ApiException.serviceUnavailable("向量化结果不完整");
        }
        return result;
    }

    private float[] getCached(String key, long now) {
        synchronized (cache) {
            CacheEntry entry = cache.get(key);
            if (entry == null) {
                return null;
            }
            if (entry.expiresAt < now) {
                cache.remove(key);
                return null;
            }
            return entry.vector;
        }
    }

    private void putCached(String key, float[] vector, long now) {
        synchronized (cache) {
            cache.put(key, new CacheEntry(vector, now + CACHE_TTL_MILLIS));
            while (cache.size() > CACHE_CAPACITY) {
                String eldest = cache.keySet().iterator().next();
                cache.remove(eldest);
            }
        }
    }

    private float[] callApi(String text) {
        if (!StringUtils.hasText(properties.getEmbedding().getApiKey())) {
            throw ApiException.serviceUnavailable("未配置 EMBEDDING_API_KEY");
        }
        try {
            float[] vector = embeddingModel.embed(text);
            if (vector == null || vector.length == 0) {
                throw ApiException.serviceUnavailable("向量化服务返回空结果");
            }
            return vector;
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            throw ApiException.serviceUnavailable("向量化服务暂不可用（" + rootMessage(exception) + "）");
        }
    }

    private float[] normalize(float[] vector) {
        double norm = 0;
        for (float value : vector) {
            norm += value * value;
        }
        norm = Math.sqrt(norm);
        float[] result = new float[vector.length];
        if (norm == 0) {
            System.arraycopy(vector, 0, result, 0, vector.length);
            return result;
        }
        for (int index = 0; index < vector.length; index++) {
            result[index] = (float) (vector[index] / norm);
        }
        return result;
    }

    private static final class CacheEntry {
        private final float[] vector;
        private final long expiresAt;

        private CacheEntry(float[] vector, long expiresAt) {
            this.vector = vector;
            this.expiresAt = expiresAt;
        }
    }

    private String hash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception exception) {
            return Integer.toHexString(text.hashCode());
        }
    }

    private String rootMessage(Exception exception) {
        Throwable current = exception;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null || message.isBlank() ? current.getClass().getSimpleName() : message;
    }
}
