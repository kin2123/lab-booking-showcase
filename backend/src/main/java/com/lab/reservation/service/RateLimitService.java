package com.lab.reservation.service;

import com.lab.reservation.common.ApiException;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class RateLimitService {

    private static final int MAX_KEYS = 4096;

    private final Map<String, Deque<Long>> hits = new LinkedHashMap<>(256, 0.75f, true);
    private final Object mapLock = new Object();

    public void check(String key, int limit, long windowSeconds) {
        long now = System.currentTimeMillis();
        long windowMillis = windowSeconds * 1000L;
        Deque<Long> queue;
        synchronized (mapLock) {
            queue = hits.get(key);
            if (queue == null) {
                queue = new ArrayDeque<>();
                hits.put(key, queue);
                while (hits.size() > MAX_KEYS) {
                    Iterator<String> iterator = hits.keySet().iterator();
                    iterator.next();
                    iterator.remove();
                }
            }
        }
        synchronized (queue) {
            while (!queue.isEmpty() && queue.peekFirst() <= now - windowMillis) {
                queue.pollFirst();
            }
            if (queue.size() >= limit) {
                throw ApiException.tooManyRequests("操作过于频繁，请稍后再试");
            }
            queue.addLast(now);
        }
    }
}
