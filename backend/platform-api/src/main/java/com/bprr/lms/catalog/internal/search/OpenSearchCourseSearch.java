package com.bprr.lms.catalog.internal.search;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.*;

/** OpenSearch adapter using the REST API directly (no client library lock-in). */
public class OpenSearchCourseSearch implements CourseSearch {
    private static final Logger log = LoggerFactory.getLogger(OpenSearchCourseSearch.class);
    private final RestClient http;
    private final String index;

    public OpenSearchCourseSearch(RestClient.Builder builder, String baseUrl, String index) {
        this.http = builder.baseUrl(baseUrl).build();
        this.index = index;
        ensureIndex();
    }

    private void ensureIndex() {
        try {
            http.head().uri("/{i}", index).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.NotFound e) {
            Map<String, Object> mapping = Map.of(
                    "settings", Map.of("number_of_shards", 1, "analysis", Map.of("analyzer", Map.of("course_text",
                            Map.of("type", "custom", "tokenizer", "standard", "filter", List.of("lowercase", "asciifolding"))))),
                    "mappings", Map.of("properties", Map.ofEntries(
                            Map.entry("title", Map.of("type", "text", "analyzer", "course_text",
                                    "fields", Map.of("suggest", Map.of("type", "search_as_you_type")))),
                            Map.entry("subtitle", Map.of("type", "text", "analyzer", "course_text")),
                            Map.entry("description", Map.of("type", "text", "analyzer", "course_text")),
                            Map.entry("instructorName", Map.of("type", "text")),
                            Map.entry("categoryId", Map.of("type", "keyword")),
                            Map.entry("instructorId", Map.of("type", "keyword")),
                            Map.entry("level", Map.of("type", "keyword")),
                            Map.entry("language", Map.of("type", "keyword")),
                            Map.entry("priceMinor", Map.of("type", "long")),
                            Map.entry("subscriptionEligible", Map.of("type", "boolean")),
                            Map.entry("rating", Map.of("type", "float")),
                            Map.entry("ratingCount", Map.of("type", "integer")),
                            Map.entry("enrollments", Map.of("type", "integer")),
                            Map.entry("publishedAt", Map.of("type", "date")))));
            http.put().uri("/{i}", index).contentType(MediaType.APPLICATION_JSON).body(mapping).retrieve().toBodilessEntity();
            log.info("Created OpenSearch index {}", index);
        } catch (Exception e) {
            log.warn("OpenSearch index check failed: {}", e.getMessage());
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public Result search(Query q) {
        List<Object> filters = new ArrayList<>();
        if (q.categoryId() != null) filters.add(Map.of("term", Map.of("categoryId", q.categoryId().toString())));
        if (q.level() != null) filters.add(Map.of("term", Map.of("level", q.level())));
        if (q.language() != null) filters.add(Map.of("term", Map.of("language", q.language())));
        if (q.instructorId() != null) filters.add(Map.of("term", Map.of("instructorId", q.instructorId().toString())));
        if (q.free() != null) filters.add(q.free() ? Map.of("term", Map.of("priceMinor", 0)) : Map.of("range", Map.of("priceMinor", Map.of("gt", 0))));
        if (q.minRating() != null) filters.add(Map.of("range", Map.of("rating", Map.of("gte", q.minRating()))));
        if (Boolean.TRUE.equals(q.subscriptionEligible())) filters.add(Map.of("term", Map.of("subscriptionEligible", true)));
        Map<String, Object> must = q.text() == null || q.text().isBlank() ? Map.of("match_all", Map.of())
                : Map.of("multi_match", Map.of("query", q.text(), "type", "best_fields", "fuzziness", "AUTO",
                "fields", List.of("title^4", "title.suggest^2", "subtitle^2", "instructorName^2", "description")));
        List<Object> sort = switch (q.sort() == null ? "relevance" : q.sort()) {
            case "newest" -> List.of(Map.of("publishedAt", "desc"));
            case "rating" -> List.of(Map.of("rating", "desc"), Map.of("ratingCount", "desc"));
            case "price_asc" -> List.of(Map.of("priceMinor", "asc"));
            case "price_desc" -> List.of(Map.of("priceMinor", "desc"));
            case "popular" -> List.of(Map.of("enrollments", "desc"));
            default -> List.of("_score", Map.of("enrollments", "desc"));
        };
        Map<String, Object> body = Map.of("from", q.page() * q.size(), "size", q.size(), "track_total_hits", true, "_source", false,
                "query", Map.of("bool", Map.of("must", must, "filter", filters)), "sort", sort);
        Map<String, Object> resp = http.post().uri("/{i}/_search", index).contentType(MediaType.APPLICATION_JSON).body(body)
                .retrieve().body(Map.class);
        Map<String, Object> hits = (Map<String, Object>) resp.get("hits");
        long total = ((Number) ((Map<String, Object>) hits.get("total")).get("value")).longValue();
        List<UUID> ids = ((List<Map<String, Object>>) hits.get("hits")).stream().map(h -> UUID.fromString((String) h.get("_id"))).toList();
        return new Result(ids, total);
    }

    @Override
    public void index(Document d) {
        Map<String, Object> doc = new HashMap<>();
        doc.put("title", d.title());
        doc.put("subtitle", d.subtitle());
        doc.put("description", d.description());
        doc.put("categoryId", d.categoryId() == null ? null : d.categoryId().toString());
        doc.put("instructorId", d.instructorId().toString());
        doc.put("instructorName", d.instructorName());
        doc.put("level", d.level());
        doc.put("language", d.language());
        doc.put("priceMinor", d.priceMinor());
        doc.put("subscriptionEligible", d.subscriptionEligible());
        doc.put("rating", d.rating());
        doc.put("ratingCount", d.ratingCount());
        doc.put("enrollments", d.enrollments());
        doc.put("publishedAt", d.publishedAtEpochMs());
        http.put().uri("/{i}/_doc/{id}", index, d.id()).contentType(MediaType.APPLICATION_JSON).body(doc).retrieve().toBodilessEntity();
    }

    @Override
    public void remove(UUID courseId) {
        try {
            http.delete().uri("/{i}/_doc/{id}", index, courseId).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.NotFound ignored) {
            // already absent
        }
    }
}
