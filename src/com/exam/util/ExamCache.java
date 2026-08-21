package com.exam.util;

import com.exam.model.Question;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 考试数据内存缓存
 *
 * 解决 session 中 examPaper 可能被覆盖导致的批改数据不一致问题。
 * 每次生成试卷时，按 examKey 存储完整的试卷数据。
 * 批改时按 examKey 读取，不依赖 session。
 *
 * 缓存 2 小时后自动过期（防止内存泄漏）。
 */
public class ExamCache {

    private static final long EXPIRE_MS = 2 * 60 * 60 * 1000; // 2 小时

    private static final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    /** 缓存条目 */
    public static class CacheEntry {
        public final List<Question> questions;
        public final int totalScore;
        public final String topic;
        public final long createdAt;

        public CacheEntry(List<Question> questions, int totalScore, String topic) {
            this.questions = questions;
            this.totalScore = totalScore;
            this.topic = topic;
            this.createdAt = System.currentTimeMillis();
        }

        public boolean isExpired() {
            return System.currentTimeMillis() - createdAt > EXPIRE_MS;
        }
    }

    /**
     * 存入试卷
     */
    public static void put(String examKey, List<Question> questions, int totalScore, String topic) {
        if (examKey == null || questions == null) return;
        cache.put(examKey, new CacheEntry(questions, totalScore, topic));
        // 顺便清理过期条目
        cleanExpired();
    }

    /**
     * 读取试卷（自动过滤过期条目）
     */
    public static CacheEntry get(String examKey) {
        if (examKey == null) return null;
        CacheEntry entry = cache.get(examKey);
        if (entry != null && entry.isExpired()) {
            cache.remove(examKey);
            return null;
        }
        return entry;
    }

    /**
     * 删除试卷（考试提交后清理）
     */
    public static void remove(String examKey) {
        if (examKey != null) {
            cache.remove(examKey);
        }
    }

    /**
     * 清理所有过期条目
     */
    private static void cleanExpired() {
        cache.entrySet().removeIf(e -> e.getValue().isExpired());
    }
}
