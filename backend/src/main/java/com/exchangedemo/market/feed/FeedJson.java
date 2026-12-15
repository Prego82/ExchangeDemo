package com.exchangedemo.market.feed;

import org.springframework.core.ParameterizedTypeReference;

import java.util.List;
import java.util.Map;

/**
 * Minimal helpers for reading provider JSON as plain maps and lists. The feeds deliberately avoid a direct
 * dependency on Jackson types, so they are unaffected by the Jackson 2 → 3 package move in Spring Boot 4.
 */
final class FeedJson {

    static final ParameterizedTypeReference<Map<String, Object>> OBJECT = new ParameterizedTypeReference<>() {
    };
    static final ParameterizedTypeReference<List<Map<String, Object>>> ARRAY = new ParameterizedTypeReference<>() {
    };

    private FeedJson() {
    }

    /** A numeric field that providers may send as a JSON number or a string (Binance uses strings). */
    static double num(Map<String, ?> obj, String field) {
        Object v = obj == null ? null : obj.get(field);
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        if (v instanceof String s && !s.isBlank()) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }

    static String str(Map<String, ?> obj, String field) {
        Object v = obj == null ? null : obj.get(field);
        return v == null ? "" : v.toString();
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> obj(Map<String, ?> obj, String field) {
        Object v = obj == null ? null : obj.get(field);
        return v instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }
}
