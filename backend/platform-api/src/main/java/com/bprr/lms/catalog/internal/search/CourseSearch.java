package com.bprr.lms.catalog.internal.search;

import java.util.List;
import java.util.UUID;

/** Port for catalog discovery. PostgreSQL full-text by default; OpenSearch when lms.search.engine=opensearch. */
public interface CourseSearch {
    record Query(String text, UUID categoryId, String level, String language, Boolean free, Integer minRating,
                 Boolean subscriptionEligible, UUID instructorId, String sort, int page, int size) {}

    record Result(List<UUID> ids, long total) {}

    record Document(UUID id, String title, String subtitle, String description, UUID categoryId, UUID instructorId, String instructorName,
                    String level, String language, long priceMinor, boolean subscriptionEligible, double rating, int ratingCount,
                    int enrollments, long publishedAtEpochMs) {}

    Result search(Query query);

    void index(Document doc);

    void remove(UUID courseId);
}
