package com.bprr.lms.analytics.internal;

import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.security.AuthenticatedUser;
import com.bprr.lms.shared.security.Permissions;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@RestController
@Tag(name = "Analytics")
@Transactional(readOnly = true)
class AnalyticsController {
    private final NamedParameterJdbcTemplate jdbc;

    AnalyticsController(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record Overview(long users, long activeUsers30d, long approvedInstructors, long pendingInstructors, long publishedCourses, long coursesInReview,
                    long enrollments, long enrollments30d, long completions, double completionRatePercent, long grossSalesMinor30d,
                    long netRevenueMinor30d, long platformFeesMinor30d, long refundsMinor30d, long activeSubscriptions, long mrrMinor,
                    long watchMinutes30d, long pendingRefunds, long failedMediaJobs) {}

    record DailyPoint(LocalDate day, long orders, long grossMinor, long enrollments) {}

    record CourseStats(UUID courseId, String title, String status, int enrollments, double rating, int ratingCount, long revenueMinor,
                       long watchMinutes30d, long completions) {}

    record InstructorSummary(long courses, long publishedCourses, long learners, long revenueMinor30d, long watchMinutes30d, double avgRating,
                             List<CourseStats> topCourses) {}

    private long n(String sql, MapSqlParameterSource p) {
        Number v = jdbc.queryForObject(sql, p, Number.class);
        return v == null ? 0 : v.longValue();
    }

    @GetMapping("/api/v1/admin/analytics/overview")
    @PreAuthorize("hasAuthority('" + Permissions.REPORT_VIEW + "')")
    Overview overview() {
        var p = new MapSqlParameterSource("since", Timestamp.from(Instant.now().minus(30, ChronoUnit.DAYS)));
        long enrollments = n("select count(*) from enrollments where status <> 'REVOKED'", p);
        long completions = n("select count(*) from enrollments where completed_at is not null", p);
        // MRR: monthly-normalised list price of subscriptions in good standing.
        long mrr = n("""
                select coalesce(sum(case when sp.billing_period = 'ANNUAL' then sp.price_minor / 12 else sp.price_minor end), 0)
                from subscriptions s join subscription_plans sp on sp.id = s.plan_id
                where s.status = 'ACTIVE' or (s.status = 'PAST_DUE' and s.grace_until > now())""", p);
        return new Overview(
                n("select count(*) from users where status <> 'DELETED'", p),
                n("select count(*) from users where last_seen_at >= :since", p),
                n("select count(*) from instructor_profiles where status = 'APPROVED'", p),
                n("select count(*) from instructor_profiles where status = 'PENDING'", p),
                n("select count(*) from courses where status = 'PUBLISHED'", p),
                n("select count(*) from courses where status = 'IN_REVIEW'", p),
                enrollments,
                n("select count(*) from enrollments where created_at >= :since", p),
                completions,
                enrollments == 0 ? 0 : Math.round(completions * 1000.0 / enrollments) / 10.0,
                n("select coalesce(sum(total_minor), 0) from orders where paid_at >= :since", p),
                n("select coalesce(sum(total_minor - tax_minor), 0) from orders where paid_at >= :since", p),
                n("select coalesce(sum(platform_fee_minor), 0) from instructor_ledger_entries where entry_type in ('SALE_CREDIT','REFUND_DEBIT') and created_at >= :since", p),
                n("select coalesce(sum(amount_minor), 0) from refunds where status = 'PROCESSED' and processed_at >= :since", p),
                n("select count(*) from subscriptions where status = 'ACTIVE'", p),
                mrr,
                n("select coalesce(sum(watched_seconds), 0) / 60 from watch_events where occurred_at >= :since", p),
                n("select count(*) from refunds where status = 'REQUESTED'", p),
                n("select count(*) from video_processing_jobs where status = 'FAILED'", p));
    }

    @GetMapping("/api/v1/admin/analytics/daily")
    @PreAuthorize("hasAuthority('" + Permissions.REPORT_VIEW + "')")
    List<DailyPoint> daily(@RequestParam(defaultValue = "30") int days) {
        if (days < 1 || days > 366) throw ApiException.badRequest("invalid_range", "days must be 1-366");
        var p = new MapSqlParameterSource("days", days);
        return jdbc.query("""
                with d as (select generate_series(current_date - (:days - 1), current_date, interval '1 day')::date as day)
                select d.day,
                       (select count(*) from orders o where o.paid_at::date = d.day) as orders,
                       (select coalesce(sum(o.total_minor), 0) from orders o where o.paid_at::date = d.day) as gross,
                       (select count(*) from enrollments e where e.created_at::date = d.day) as enrollments
                from d order by d.day""", p,
                (rs, i) -> new DailyPoint(rs.getObject("day", LocalDate.class), rs.getLong("orders"), rs.getLong("gross"), rs.getLong("enrollments")));
    }

    @GetMapping("/api/v1/studio/analytics")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    InstructorSummary instructor(@AuthenticationPrincipal AuthenticatedUser user) {
        var p = new MapSqlParameterSource("id", user.id()).addValue("since", Timestamp.from(Instant.now().minus(30, ChronoUnit.DAYS)));
        List<CourseStats> courses = jdbc.query("""
                select c.id, c.title, c.status, c.enrollment_count, c.rating_avg, c.rating_count,
                       (select coalesce(sum(l.amount_minor), 0) from instructor_ledger_entries l where l.course_id = c.id
                          and l.entry_type in ('SALE_CREDIT','REFUND_DEBIT')) as revenue,
                       (select coalesce(sum(w.watched_seconds), 0) / 60 from watch_events w where w.course_id = c.id and w.occurred_at >= :since) as minutes,
                       (select count(*) from enrollments e where e.course_id = c.id and e.completed_at is not null) as completions
                from courses c where c.instructor_id = :id order by c.enrollment_count desc""", p,
                (rs, i) -> new CourseStats(rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("status"), rs.getInt("enrollment_count"),
                        rs.getDouble("rating_avg"), rs.getInt("rating_count"), rs.getLong("revenue"), rs.getLong("minutes"), rs.getLong("completions")));
        long rated = courses.stream().mapToLong(CourseStats::ratingCount).sum();
        double avg = rated == 0 ? 0 : courses.stream().mapToDouble(c -> c.rating() * c.ratingCount()).sum() / rated;
        return new InstructorSummary(courses.size(), courses.stream().filter(c -> "PUBLISHED".equals(c.status())).count(),
                n("select count(distinct e.user_id) from enrollments e join courses c on c.id = e.course_id where c.instructor_id = :id and e.status <> 'REVOKED'", p),
                n("select coalesce(sum(amount_minor), 0) from instructor_ledger_entries where instructor_id = :id and entry_type in ('SALE_CREDIT','REFUND_DEBIT','SUBSCRIPTION_CREDIT') and created_at >= :since", p),
                n("select coalesce(sum(watched_seconds), 0) / 60 from watch_events where instructor_id = :id and occurred_at >= :since", p),
                Math.round(avg * 100) / 100.0, courses.stream().limit(20).toList());
    }
}
