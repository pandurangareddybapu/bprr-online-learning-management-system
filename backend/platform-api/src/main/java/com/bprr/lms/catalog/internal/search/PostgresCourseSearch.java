package com.bprr.lms.catalog.internal.search;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.util.List;
import java.util.UUID;

/** Full-text search over the generated tsvector column (GIN-indexed). Suitable until catalog size/features justify OpenSearch. */
public class PostgresCourseSearch implements CourseSearch {
    private final NamedParameterJdbcTemplate jdbc;

    public PostgresCourseSearch(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Result search(Query q) {
        MapSqlParameterSource p = new MapSqlParameterSource();
        StringBuilder where = new StringBuilder(" where c.status = 'PUBLISHED'");
        boolean hasText = q.text() != null && !q.text().isBlank();
        if (hasText) {
            where.append(" and (c.search_vector @@ websearch_to_tsquery('simple', :q) or c.title ilike :like escape '\\')");
            p.addValue("q", q.text().trim());
            p.addValue("like", "%" + q.text().trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
        }
        if (q.categoryId() != null) {
            where.append(" and (c.category_id = :cat or c.category_id in (select id from categories where parent_id = :cat))");
            p.addValue("cat", q.categoryId());
        }
        if (q.level() != null) { where.append(" and c.level = :level"); p.addValue("level", q.level()); }
        if (q.language() != null) { where.append(" and c.language = :lang"); p.addValue("lang", q.language()); }
        if (q.free() != null) where.append(q.free() ? " and c.price_minor = 0" : " and c.price_minor > 0");
        if (q.minRating() != null) { where.append(" and c.rating_avg >= :minRating"); p.addValue("minRating", q.minRating()); }
        if (Boolean.TRUE.equals(q.subscriptionEligible())) where.append(" and c.subscription_eligible");
        if (q.instructorId() != null) { where.append(" and c.instructor_id = :instr"); p.addValue("instr", q.instructorId()); }

        String order = switch (q.sort() == null ? (hasText ? "relevance" : "popular") : q.sort()) {
            case "relevance" -> hasText ? "ts_rank(c.search_vector, websearch_to_tsquery('simple', :q)) desc, c.enrollment_count desc" : "c.enrollment_count desc";
            case "newest" -> "c.published_at desc";
            case "rating" -> "c.rating_avg desc, c.rating_count desc";
            case "price_asc" -> "c.price_minor asc";
            case "price_desc" -> "c.price_minor desc";
            default -> "c.enrollment_count desc, c.rating_avg desc";
        };
        Long total = jdbc.queryForObject("select count(*) from courses c" + where, p, Long.class);
        p.addValue("limit", q.size()).addValue("offset", (long) q.page() * q.size());
        List<UUID> ids = jdbc.queryForList("select c.id from courses c" + where + " order by " + order + ", c.id limit :limit offset :offset",
                p, UUID.class);
        return new Result(ids, total == null ? 0 : total);
    }

    @Override
    public void index(Document doc) {
        // Postgres search reads the source table directly.
    }

    @Override
    public void remove(UUID courseId) {
        // no-op
    }
}
