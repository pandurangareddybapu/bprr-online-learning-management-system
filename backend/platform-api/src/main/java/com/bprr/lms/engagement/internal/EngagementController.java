package com.bprr.lms.engagement.internal;

import com.bprr.lms.catalog.CatalogApi;
import com.bprr.lms.catalog.CourseInfo;
import com.bprr.lms.engagement.AnnouncementPosted;
import com.bprr.lms.engagement.ReviewPosted;
import com.bprr.lms.identity.IdentityApi;
import com.bprr.lms.identity.UserSummary;
import com.bprr.lms.learning.LearningApi;
import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.security.AuthenticatedUser;
import com.bprr.lms.shared.security.Permissions;
import com.bprr.lms.shared.web.PageResponse;
import com.bprr.lms.shared.web.Paging;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@RestController
@Tag(name = "Reviews & announcements")
class EngagementController {
    private final ReviewRepository reviews;
    private final AnnouncementRepository announcements;
    private final CatalogApi catalog;
    private final LearningApi learning;
    private final IdentityApi identity;
    private final ApplicationEventPublisher events;
    private final Auditor auditor;

    EngagementController(ReviewRepository reviews, AnnouncementRepository announcements, CatalogApi catalog, LearningApi learning,
                         IdentityApi identity, ApplicationEventPublisher events, Auditor auditor) {
        this.reviews = reviews;
        this.announcements = announcements;
        this.catalog = catalog;
        this.learning = learning;
        this.identity = identity;
        this.events = events;
        this.auditor = auditor;
    }

    record ReviewRequest(@Min(1) @Max(5) int rating, @Size(max = 4000) String comment) {}

    record ReplyRequest(@NotBlank @Size(max = 4000) String reply) {}

    record ReviewView(UUID id, UUID courseId, String authorName, int rating, String comment, String instructorReply, Instant createdAt,
                      Instant updatedAt, String status) {}

    record AnnouncementRequest(@NotBlank @Size(max = 200) String title, @NotBlank @Size(max = 20000) String body) {}

    record AnnouncementView(UUID id, UUID courseId, String title, String body, Instant createdAt) {}

    private ReviewView view(Review r, Map<UUID, UserSummary> users) {
        String name = Optional.ofNullable(users.get(r.userId)).map(UserSummary::displayName).orElse("Learner");
        return new ReviewView(r.getId(), r.courseId, name, r.rating, r.comment, r.instructorReply, r.getCreatedAt(), r.getUpdatedAt(), r.status.name());
    }

    private void refreshStats(UUID courseId) {
        reviews.flush();
        Object[] row = reviews.stats(courseId);
        Object[] s = row.length == 1 && row[0] instanceof Object[] nested ? nested : row;
        catalog.applyRatingStats(courseId, ((Number) s[0]).doubleValue(), ((Number) s[1]).intValue());
    }

    @GetMapping("/api/v1/courses/{courseId}/reviews")
    @Transactional(readOnly = true)
    PageResponse<ReviewView> list(@PathVariable UUID courseId, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size,
                                  @RequestParam(required = false) String sort) {
        var pageable = Paging.of(page, size, sort, Map.of("newest", Sort.by(Sort.Direction.DESC, "createdAt"),
                "highest", Sort.by(Sort.Direction.DESC, "rating"), "lowest", Sort.by("rating")), Sort.by(Sort.Direction.DESC, "createdAt"));
        var p = reviews.findByCourseIdAndStatus(courseId, Review.Status.VISIBLE, pageable);
        var users = identity.getUsers(p.getContent().stream().map(r -> r.userId).toList());
        return PageResponse.of(p, r -> view(r, users));
    }

    /** One review per learner per course; posting again updates it. Only learners with access may review. */
    @PutMapping("/api/v1/courses/{courseId}/reviews/mine")
    @Transactional
    ReviewView upsert(@PathVariable UUID courseId, @Valid @RequestBody ReviewRequest req, @AuthenticationPrincipal AuthenticatedUser user) {
        CourseInfo course = catalog.getCourse(courseId);
        if (!learning.hasAccess(user.id(), courseId)) throw ApiException.forbidden("Only enrolled learners can review this course");
        if (course.instructorId().equals(user.id())) throw ApiException.rule("own_course", "You cannot review your own course");
        Review r = reviews.findByCourseIdAndUserId(courseId, user.id()).orElseGet(() -> new Review(courseId, user.id()));
        boolean isNew = r.getVersion() == null;
        r.rating = (short) req.rating();
        r.comment = req.comment();
        reviews.save(r);
        refreshStats(courseId);
        if (isNew) events.publishEvent(new ReviewPosted(r.getId(), courseId, course.instructorId(), course.title(), req.rating()));
        return view(r, identity.getUsers(java.util.List.of(user.id())));
    }

    @GetMapping("/api/v1/courses/{courseId}/reviews/mine")
    @Transactional(readOnly = true)
    ReviewView mine(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user) {
        // Under the public GET /api/v1/courses/** rule, so the caller may be anonymous.
        if (user == null) throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "unauthenticated", "Sign in to view your review");
        Review r = reviews.findByCourseIdAndUserId(courseId, user.id()).orElseThrow(() -> ApiException.notFound("Review", courseId));
        return view(r, identity.getUsers(java.util.List.of(user.id())));
    }

    @PostMapping("/api/v1/studio/reviews/{reviewId}/reply")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @Transactional
    ReviewView reply(@PathVariable UUID reviewId, @Valid @RequestBody ReplyRequest req, @AuthenticationPrincipal AuthenticatedUser user) {
        Review r = reviews.findById(reviewId).orElseThrow(() -> ApiException.notFound("Review", reviewId));
        catalog.assertCanEdit(r.courseId, user.id(), user.isAdmin());
        r.instructorReply = req.reply();
        r.repliedAt = Instant.now();
        return view(r, identity.getUsers(java.util.List.of(r.userId)));
    }

    @PostMapping("/api/v1/admin/reviews/{reviewId}/visibility")
    @PreAuthorize("hasAuthority('" + Permissions.COURSE_MODERATE + "')")
    @Transactional
    ReviewView moderate(@PathVariable UUID reviewId, @RequestParam boolean visible) {
        Review r = reviews.findById(reviewId).orElseThrow(() -> ApiException.notFound("Review", reviewId));
        r.status = visible ? Review.Status.VISIBLE : Review.Status.HIDDEN;
        auditor.record(visible ? "review.shown" : "review.hidden", "review", reviewId, null);
        refreshStats(r.courseId);
        return view(r, identity.getUsers(java.util.List.of(r.userId)));
    }

    @GetMapping("/api/v1/learn/courses/{courseId}/announcements")
    @Transactional(readOnly = true)
    PageResponse<AnnouncementView> announcements(@PathVariable UUID courseId, @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size, @AuthenticationPrincipal AuthenticatedUser user) {
        if (!user.isAdmin() && !catalog.isOwner(courseId, user.id()) && !learning.hasAccess(user.id(), courseId))
            throw ApiException.forbidden("Enrollment required");
        return PageResponse.of(announcements.findByCourseId(courseId, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))),
                a -> new AnnouncementView(a.getId(), a.courseId, a.title, a.body, a.getCreatedAt()));
    }

    @PostMapping("/api/v1/studio/courses/{courseId}/announcements")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @Transactional
    AnnouncementView announce(@PathVariable UUID courseId, @Valid @RequestBody AnnouncementRequest req, @AuthenticationPrincipal AuthenticatedUser user) {
        catalog.assertCanEdit(courseId, user.id(), user.isAdmin());
        Announcement a = announcements.save(new Announcement(courseId, user.id(), req.title(), req.body()));
        events.publishEvent(new AnnouncementPosted(a.getId(), courseId, catalog.getCourse(courseId).title(), req.title()));
        return new AnnouncementView(a.getId(), courseId, a.title, a.body, a.getCreatedAt());
    }
}
