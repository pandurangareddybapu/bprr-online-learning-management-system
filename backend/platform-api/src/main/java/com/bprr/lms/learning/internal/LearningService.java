package com.bprr.lms.learning.internal;

import com.bprr.lms.catalog.CatalogApi;
import com.bprr.lms.catalog.CourseInfo;
import com.bprr.lms.catalog.LessonInfo;
import com.bprr.lms.learning.*;
import com.bprr.lms.media.MediaApi;
import com.bprr.lms.media.PlaybackGrant;
import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.domain.Ids;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.security.AuthenticatedUser;
import com.bprr.lms.subscription.SubscriptionApi;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
class LearningService implements LearningApi {
    static final UUID ANONYMOUS = new UUID(0, 0);
    private static final double VIDEO_COMPLETION_RATIO = 0.9;

    private final EnrollmentRepository enrollments;
    private final EntitlementRepository entitlements;
    private final LessonProgressRepository progress;
    private final WatchEventRepository watchEvents;
    private final CatalogApi catalog;
    private final MediaApi media;
    private final SubscriptionApi subscriptions;
    private final ApplicationEventPublisher events;
    private final Auditor auditor;

    LearningService(EnrollmentRepository enrollments, EntitlementRepository entitlements, LessonProgressRepository progress,
                    WatchEventRepository watchEvents, CatalogApi catalog, MediaApi media, SubscriptionApi subscriptions,
                    ApplicationEventPublisher events, Auditor auditor) {
        this.enrollments = enrollments;
        this.entitlements = entitlements;
        this.progress = progress;
        this.watchEvents = watchEvents;
        this.catalog = catalog;
        this.media = media;
        this.subscriptions = subscriptions;
        this.events = events;
        this.auditor = auditor;
    }

    static EnrollmentInfo info(Enrollment e) {
        return new EnrollmentInfo(e.getId(), e.getUserId(), e.getCourseId(), e.getSource(), e.getStatus().name(), e.getProgressPercent(),
                e.getLastLessonId(), e.getLastAccessedAt(), e.getCompletedAt(), e.getCreatedAt());
    }

    // ------------------------------------------------------------------ access

    @Override
    public void grantAccess(UUID userId, UUID courseId, EnrollmentSource source, String sourceRef) {
        if (source != EnrollmentSource.SUBSCRIPTION) {
            boolean exists = entitlements.findByUserIdAndCourseId(userId, courseId).stream().anyMatch(en -> {
                if (en.getSourceRef().equals(sourceRef)) {
                    en.reinstate();
                    return true;
                }
                return false;
            });
            if (!exists) entitlements.save(new Entitlement(userId, courseId, source, sourceRef));
        }
        Optional<Enrollment> existing = enrollments.findByUserIdAndCourseId(userId, courseId);
        if (existing.isPresent()) {
            boolean wasRevoked = existing.get().getStatus() == Enrollment.Status.REVOKED;
            existing.get().regrant(source, sourceRef);
            if (wasRevoked) catalog.adjustEnrollmentCount(courseId, 1);
            return;
        }
        Enrollment e = enrollments.save(new Enrollment(userId, courseId, source, sourceRef));
        catalog.adjustEnrollmentCount(courseId, 1);
        auditor.record("enrollment.created", "course", courseId, source + " " + sourceRef);
        events.publishEvent(new EnrollmentCreated(e.getId(), userId, courseId, source.name()));
    }

    @Override
    public void revokeAccess(UUID userId, UUID courseId, String sourceRef, String reason) {
        entitlements.findByUserIdAndCourseId(userId, courseId).stream().filter(en -> en.getSourceRef().equals(sourceRef))
                .forEach(en -> en.revoke(reason));
        enrollments.findByUserIdAndCourseId(userId, courseId).ifPresent(e -> {
            boolean ownedAccessRemains = entitlements.findByUserIdAndCourseId(userId, courseId).stream().anyMatch(en -> en.activeAt(Instant.now()));
            if (!ownedAccessRemains && e.getStatus() != Enrollment.Status.REVOKED) {
                e.revoke();
                catalog.adjustEnrollmentCount(courseId, -1);
                auditor.record("enrollment.revoked", "course", courseId, reason);
                events.publishEvent(new EnrollmentRevoked(userId, courseId, reason));
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasAccess(UUID userId, UUID courseId) {
        Instant now = Instant.now();
        if (entitlements.findByUserIdAndCourseId(userId, courseId).stream().anyMatch(en -> en.activeAt(now))) return true;
        return enrollments.findByUserIdAndCourseId(userId, courseId)
                .filter(e -> e.getSource() == EnrollmentSource.SUBSCRIPTION && e.getStatus() != Enrollment.Status.REVOKED)
                .flatMap(e -> catalog.findCourse(courseId))
                .filter(c -> c.subscriptionEligible() && c.published())
                .map(c -> subscriptions.hasAccess(userId, c.categoryId()))
                .orElse(false);
    }

    boolean canView(AuthenticatedUser user, CourseInfo course) {
        return user.isAdmin() || course.instructorId().equals(user.id()) || hasAccess(user.id(), course.id());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<EnrollmentInfo> enrollment(UUID userId, UUID courseId) {
        return enrollments.findByUserIdAndCourseId(userId, courseId).map(LearningService::info);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean allLessonsCompleted(UUID userId, UUID courseId) {
        Set<UUID> done = progress.findByUserIdAndCourseId(userId, courseId).stream().filter(LessonProgress::isCompleted)
                .map(LessonProgress::getLessonId).collect(Collectors.toSet());
        List<LessonInfo> lessons = catalog.lessons(courseId, true);
        return !lessons.isEmpty() && lessons.stream().allMatch(l -> done.contains(l.id()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> activeLearners(UUID courseId, int limit) {
        return enrollments.learners(courseId, PageRequest.of(0, Math.min(limit, 10_000)));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Long> subscriptionWatchSecondsByInstructor(Instant from, Instant to) {
        Map<UUID, Long> out = new HashMap<>();
        for (Object[] row : watchEvents.subscriptionSecondsByInstructor(from, to)) out.put((UUID) row[0], ((Number) row[1]).longValue());
        return out;
    }

    // ------------------------------------------------------------------ learner flows

    /** Self-service enrollment for free courses and subscription-eligible courses covered by the learner's plan. */
    EnrollmentInfo enroll(UUID userId, UUID courseId) {
        CourseInfo course = catalog.findCourse(courseId).filter(CourseInfo::published).orElseThrow(() -> ApiException.notFound("Course", courseId));
        Optional<Enrollment> existing = enrollments.findByUserIdAndCourseId(userId, courseId);
        if (existing.isPresent() && existing.get().getStatus() != Enrollment.Status.REVOKED && hasAccess(userId, courseId))
            return info(existing.get());
        if (course.free()) {
            grantAccess(userId, courseId, EnrollmentSource.FREE, "free:" + courseId);
        } else if (course.subscriptionEligible() && subscriptions.hasAccess(userId, course.categoryId())) {
            grantAccess(userId, courseId, EnrollmentSource.SUBSCRIPTION, "subscription");
        } else {
            throw ApiException.rule("purchase_required", "This course must be purchased or requires an active subscription");
        }
        return info(enrollments.findByUserIdAndCourseId(userId, courseId).orElseThrow());
    }

    @Transactional(readOnly = true)
    Page<Enrollment> myEnrollments(UUID userId, Pageable pageable) {
        return enrollments.findByUserIdAndStatusIn(userId, List.of(Enrollment.Status.ACTIVE, Enrollment.Status.COMPLETED), pageable);
    }

    @Transactional(readOnly = true)
    LearnController.CoursePlayer player(AuthenticatedUser user, UUID courseId) {
        CourseInfo course = catalog.findCourse(courseId).orElseThrow(() -> ApiException.notFound("Course", courseId));
        boolean access = canView(user, course);
        if (!access && !course.published()) throw ApiException.notFound("Course", courseId);
        Map<UUID, LessonProgress> prog = progress.findByUserIdAndCourseId(user.id(), courseId).stream()
                .collect(Collectors.toMap(LessonProgress::getLessonId, p -> p));
        List<LessonInfo> lessons = catalog.lessons(courseId, !(user.isAdmin() || course.instructorId().equals(user.id())));
        var items = lessons.stream().map(l -> {
            LessonProgress p = prog.get(l.id());
            return new LearnController.PlayerLesson(l.id(), l.sectionId(), l.title(), l.type(), l.durationSeconds(), l.preview(),
                    !access && !l.preview(), p != null && p.isCompleted(), p == null ? 0 : p.getPositionSeconds());
        }).toList();
        Optional<Enrollment> e = enrollments.findByUserIdAndCourseId(user.id(), courseId);
        UUID resume = e.map(Enrollment::getLastLessonId).filter(id -> lessons.stream().anyMatch(l -> l.id().equals(id)))
                .or(() -> items.stream().filter(i -> !i.completed() && !i.locked()).findFirst().map(LearnController.PlayerLesson::id))
                .orElse(lessons.isEmpty() ? null : lessons.getFirst().id());
        return new LearnController.CoursePlayer(course.id(), course.slug(), course.title(), course.thumbnailUrl(), access,
                e.map(Enrollment::getProgressPercent).orElse(0), e.map(x -> x.getStatus().name()).orElse(null), resume, items);
    }

    LessonInfo accessibleLesson(AuthenticatedUser user, UUID lessonId) {
        LessonInfo lesson = catalog.findLesson(lessonId).orElseThrow(() -> ApiException.notFound("Lesson", lessonId));
        CourseInfo course = catalog.getCourse(lesson.courseId());
        boolean previewAllowed = lesson.preview() && course.published();
        if (!previewAllowed && !canView(user, course)) throw ApiException.forbidden("You do not have access to this lesson");
        return lesson;
    }

    LearnController.LessonContent lessonContent(AuthenticatedUser user, UUID lessonId) {
        LessonInfo lesson = accessibleLesson(user, lessonId);
        if (!lesson.ready()) throw ApiException.rule("lesson_not_ready", "Lesson content is not available yet");
        enrollments.findByUserIdAndCourseId(user.id(), lesson.courseId()).ifPresent(e -> e.touch(lessonId));
        PlaybackGrant playback = lesson.video() && lesson.mediaAssetId() != null ? media.issuePlayback(lesson.mediaAssetId(), user.id()) : null;
        String body = "ARTICLE".equals(lesson.type()) ? catalog.articleBody(lessonId).orElse("") : null;
        var resources = catalog.lessonResources(lessonId);
        var resourceViews = media.findAll(resources).values().stream().filter(a -> a.ready())
                .map(a -> new LearnController.ResourceLink(a.id(), a.originalFilename(), a.sizeBytes())).toList();
        return new LearnController.LessonContent(lesson.id(), lesson.courseId(), lesson.title(), lesson.type(), lesson.durationSeconds(), playback, body, resourceViews);
    }

    PlaybackGrant previewPlayback(UUID courseId, UUID lessonId) {
        LessonInfo lesson = catalog.findLesson(lessonId).filter(l -> l.courseId().equals(courseId) && l.preview() && l.video() && l.ready())
                .orElseThrow(() -> ApiException.notFound("Preview lesson", lessonId));
        if (!catalog.getCourse(courseId).published()) throw ApiException.notFound("Course", courseId);
        return media.issuePlayback(lesson.mediaAssetId(), ANONYMOUS);
    }

    String resourceDownload(AuthenticatedUser user, UUID lessonId, UUID assetId) {
        LessonInfo lesson = accessibleLesson(user, lessonId);
        if (!catalog.lessonResources(lesson.id()).contains(assetId)) throw ApiException.notFound("Resource", assetId);
        return media.presignDownload(assetId, Duration.ofMinutes(10));
    }

    LearnController.ProgressView updateProgress(AuthenticatedUser user, UUID lessonId, int position, int watchedDelta, boolean markComplete) {
        LessonInfo lesson = catalog.findLesson(lessonId).orElseThrow(() -> ApiException.notFound("Lesson", lessonId));
        if (!hasAccess(user.id(), lesson.courseId())) throw ApiException.forbidden("Enrollment required to track progress");
        Enrollment enrollment = enrollments.findByUserIdAndCourseId(user.id(), lesson.courseId())
                .orElseThrow(() -> ApiException.forbidden("Enrollment required to track progress"));
        LessonProgress p = progress.findByUserIdAndLessonId(user.id(), lessonId)
                .orElseGet(() -> progress.save(new LessonProgress(user.id(), lesson.courseId(), lessonId)));
        boolean autoComplete = lesson.video() && lesson.durationSeconds() > 0 && position >= lesson.durationSeconds() * VIDEO_COMPLETION_RATIO;
        boolean explicitAllowed = markComplete && (!lesson.video() || autoComplete || p.getWatchedSeconds() + watchedDelta >= lesson.durationSeconds() * VIDEO_COMPLETION_RATIO);
        p.update(Math.min(position, Math.max(lesson.durationSeconds(), position)), watchedDelta, autoComplete || explicitAllowed);
        enrollment.touch(lessonId);
        int percent = recompute(enrollment);
        return new LearnController.ProgressView(lessonId, p.getPositionSeconds(), p.isCompleted(), percent, enrollment.getCompletedAt() != null);
    }

    private int recompute(Enrollment e) {
        List<LessonInfo> lessons = catalog.lessons(e.getCourseId(), true);
        if (lessons.isEmpty()) return 0;
        Set<UUID> done = progress.findByUserIdAndCourseId(e.getUserId(), e.getCourseId()).stream().filter(LessonProgress::isCompleted)
                .map(LessonProgress::getLessonId).collect(Collectors.toSet());
        long completed = lessons.stream().filter(l -> done.contains(l.id())).count();
        int percent = (int) Math.floor(completed * 100.0 / lessons.size());
        if (e.progress(percent)) events.publishEvent(new CourseLessonsCompleted(e.getUserId(), e.getCourseId()));
        return percent;
    }

    int recordWatchEvents(AuthenticatedUser user, List<LearnController.WatchEventInput> batch) {
        Map<UUID, Boolean> accessCache = new HashMap<>();
        Map<UUID, LessonInfo> lessonCache = new HashMap<>();
        int stored = 0;
        Instant now = Instant.now();
        for (var in : batch) {
            LessonInfo lesson = lessonCache.computeIfAbsent(in.lessonId(), id -> catalog.findLesson(id).orElse(null));
            if (lesson == null) continue;
            if (!accessCache.computeIfAbsent(lesson.courseId(), c -> hasAccess(user.id(), c))) continue;
            Instant at = in.occurredAt() == null || in.occurredAt().isAfter(now) || in.occurredAt().isBefore(now.minus(Duration.ofDays(2))) ? now : in.occurredAt();
            UUID instructorId = catalog.getCourse(lesson.courseId()).instructorId();
            // Watched time per heartbeat is capped to limit inflation of consumption-based revenue share.
            watchEvents.save(new WatchEvent(Ids.newId(), user.id(), lesson.courseId(), lesson.id(), instructorId, in.sessionId(), in.type(),
                    Math.max(0, in.positionSeconds()), Math.clamp(in.watchedSeconds(), 0, 60), at));
            stored++;
        }
        return stored;
    }

    /** Daily: enforce the 24-month retention of raw viewing telemetry (batched to keep transactions short). */
    @Scheduled(cron = "0 45 3 * * *", zone = "UTC")
    void purgeOldWatchEvents() {
        Instant before = Instant.now().minus(Duration.ofDays(730));
        while (watchEvents.purgeBatch(before) == 10_000) {
            // continue until the backlog is cleared
        }
    }

    /** Daily: nudge learners who started a course but have not returned for ~7 days. */
    @Scheduled(cron = "0 30 4 * * *")
    void reminders() {
        Instant now = Instant.now();
        for (Enrollment e : enrollments.inactiveBetween(now.minus(Duration.ofDays(8)), now.minus(Duration.ofDays(7)), PageRequest.of(0, 5000))) {
            if (e.getProgressPercent() > 0 && e.getProgressPercent() < 100)
                events.publishEvent(new LearningReminderDue(e.getUserId(), e.getCourseId(), e.getProgressPercent()));
        }
    }
}
