package com.bprr.lms.learning.internal;

import com.bprr.lms.catalog.CatalogApi;
import com.bprr.lms.catalog.CourseInfo;
import com.bprr.lms.learning.EnrollmentInfo;
import com.bprr.lms.learning.EnrollmentSource;
import com.bprr.lms.media.PlaybackGrant;
import com.bprr.lms.shared.domain.Slugs;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.security.AuthenticatedUser;
import com.bprr.lms.shared.security.Permissions;
import com.bprr.lms.shared.web.PageResponse;
import com.bprr.lms.shared.web.Paging;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@Tag(name = "Learning")
class LearnController {
    private final LearningService learning;
    private final CatalogApi catalog;
    private final BookmarkRepository bookmarks;
    private final LearningPathRepository paths;

    LearnController(LearningService learning, CatalogApi catalog, BookmarkRepository bookmarks, LearningPathRepository paths) {
        this.learning = learning;
        this.catalog = catalog;
        this.bookmarks = bookmarks;
        this.paths = paths;
    }

    record EnrollRequest(@NotNull UUID courseId) {}

    record MyCourse(EnrollmentInfo enrollment, String slug, String title, String thumbnailUrl, int durationSeconds, boolean accessible) {}

    record PlayerLesson(UUID id, UUID sectionId, String title, String type, int durationSeconds, boolean preview, boolean locked,
                        boolean completed, int positionSeconds) {}

    record CoursePlayer(UUID courseId, String slug, String title, String thumbnailUrl, boolean hasAccess, int progressPercent,
                        String enrollmentStatus, UUID resumeLessonId, List<PlayerLesson> lessons) {}

    record ResourceLink(UUID assetId, String filename, long sizeBytes) {}

    record LessonContent(UUID id, UUID courseId, String title, String type, int durationSeconds, PlaybackGrant playback, String articleBody,
                         List<ResourceLink> resources) {}

    record ProgressRequest(@Min(0) @Max(86400) int positionSeconds, @Min(0) @Max(3600) int watchedSecondsDelta, boolean completed) {}

    record ProgressView(UUID lessonId, int positionSeconds, boolean completed, int courseProgressPercent, boolean courseCompleted) {}

    record WatchEventInput(@NotNull UUID lessonId, @NotBlank @Size(max = 64) String sessionId,
                           @NotBlank @Pattern(regexp = "PLAY|PAUSE|HEARTBEAT|SEEK|COMPLETE|RATE_CHANGE") String type,
                           @Min(0) int positionSeconds, @Min(0) int watchedSeconds, Instant occurredAt) {}

    record WatchBatch(@NotEmpty @Size(max = 100) List<@Valid WatchEventInput> events) {}

    record BookmarkRequest(@NotNull UUID lessonId, @Min(0) int positionSeconds, @Size(max = 1000) String note) {}

    record BookmarkView(UUID id, UUID lessonId, int positionSeconds, String note, Instant createdAt) {}

    record PathView(UUID id, String slug, String title, String description, boolean published, List<CourseInfo> courses) {}

    record PathRequest(@NotBlank @Size(max = 200) String title, @Size(max = 5000) String description, Boolean published,
                       @Size(max = 50) List<@NotNull UUID> courseIds) {}

    record GrantRequest(@NotNull UUID userId, @NotNull UUID courseId, @Size(max = 200) String note) {}

    // ---------------------------------------------------------------- enrollments

    @PostMapping("/api/v1/enrollments")
    @ResponseStatus(HttpStatus.CREATED)
    EnrollmentInfo enroll(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody EnrollRequest req) {
        return learning.enroll(user.id(), req.courseId());
    }

    @GetMapping("/api/v1/me/enrollments")
    PageResponse<MyCourse> mine(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam(defaultValue = "0") int page,
                                @RequestParam(defaultValue = "20") int size) {
        var p = learning.myEnrollments(user.id(), Paging.of(page, size, Sort.by(Sort.Direction.DESC, "lastAccessedAt", "createdAt")));
        Map<UUID, CourseInfo> courses = catalog.findCourses(p.getContent().stream().map(Enrollment::getCourseId).toList());
        return PageResponse.of(p, e -> {
            CourseInfo c = courses.get(e.getCourseId());
            return new MyCourse(LearningService.info(e), c == null ? null : c.slug(), c == null ? "Unavailable course" : c.title(),
                    c == null ? null : c.thumbnailUrl(), c == null ? 0 : c.durationSeconds(), learning.hasAccess(user.id(), e.getCourseId()));
        });
    }

    @GetMapping("/api/v1/me/enrollments/{courseId}")
    ResponseEntity<EnrollmentInfo> mineFor(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID courseId) {
        return learning.enrollment(user.id(), courseId).filter(e -> !"REVOKED".equals(e.status()))
                .map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    // ---------------------------------------------------------------- player

    @GetMapping("/api/v1/learn/courses/{courseId}")
    CoursePlayer player(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID courseId) {
        return learning.player(user, courseId);
    }

    @GetMapping("/api/v1/learn/lessons/{lessonId}")
    LessonContent lesson(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID lessonId) {
        return learning.lessonContent(user, lessonId);
    }

    @GetMapping("/api/v1/learn/lessons/{lessonId}/resources/{assetId}")
    Map<String, String> download(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID lessonId, @PathVariable UUID assetId) {
        // Short-lived (10 min) signed URL; returned as JSON so browser and mobile clients can open it directly.
        return Map.of("url", learning.resourceDownload(user, lessonId, assetId));
    }

    /** Public free-preview playback for course landing pages. */
    @GetMapping("/api/v1/courses/{courseId}/preview/{lessonId}")
    PlaybackGrant preview(@PathVariable UUID courseId, @PathVariable UUID lessonId) {
        return learning.previewPlayback(courseId, lessonId);
    }

    @PutMapping("/api/v1/learn/lessons/{lessonId}/progress")
    ProgressView progress(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID lessonId, @Valid @RequestBody ProgressRequest req) {
        return learning.updateProgress(user, lessonId, req.positionSeconds(), req.watchedSecondsDelta(), req.completed());
    }

    @PostMapping("/api/v1/learn/watch-events")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Map<String, Integer> watch(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody WatchBatch batch) {
        return Map.of("accepted", learning.recordWatchEvents(user, batch.events()));
    }

    // ---------------------------------------------------------------- bookmarks

    @GetMapping("/api/v1/learn/courses/{courseId}/bookmarks")
    @Transactional(readOnly = true)
    List<BookmarkView> bookmarks(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID courseId) {
        return bookmarks.findByUserIdAndCourseIdOrderByCreatedAtDesc(user.id(), courseId).stream()
                .map(b -> new BookmarkView(b.getId(), b.getLessonId(), b.getPositionSeconds(), b.getNote(), b.getCreatedAt())).toList();
    }

    @PostMapping("/api/v1/learn/bookmarks")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    BookmarkView addBookmark(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody BookmarkRequest req) {
        var lesson = learning.accessibleLesson(user, req.lessonId());
        Bookmark b = bookmarks.save(new Bookmark(user.id(), lesson.courseId(), lesson.id(), req.positionSeconds(), req.note()));
        return new BookmarkView(b.getId(), b.getLessonId(), b.getPositionSeconds(), b.getNote(), b.getCreatedAt());
    }

    @DeleteMapping("/api/v1/learn/bookmarks/{id}")
    @Transactional
    ResponseEntity<Void> deleteBookmark(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        Bookmark b = bookmarks.findById(id).filter(x -> x.getUserId().equals(user.id())).orElseThrow(() -> ApiException.notFound("Bookmark", id));
        bookmarks.delete(b);
        return ResponseEntity.noContent().build();
    }

    // ---------------------------------------------------------------- learning paths

    private PathView view(LearningPath p) {
        Map<UUID, CourseInfo> courses = catalog.findCourses(p.getCourseIds());
        return new PathView(p.getId(), p.getSlug(), p.getTitle(), p.getDescription(), p.isPublished(),
                p.getCourseIds().stream().map(courses::get).filter(Objects::nonNull).filter(CourseInfo::published).toList());
    }

    @GetMapping("/api/v1/learning-paths")
    @Transactional(readOnly = true)
    List<PathView> paths() {
        return paths.findByPublishedTrueOrderByTitleAsc().stream().map(this::view).toList();
    }

    @GetMapping("/api/v1/learning-paths/{slug}")
    @Transactional(readOnly = true)
    PathView path(@PathVariable String slug) {
        return paths.findBySlug(slug).filter(LearningPath::isPublished).map(this::view).orElseThrow(() -> ApiException.notFound("Learning path", slug));
    }

    @PostMapping("/api/v1/admin/learning-paths")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    @Transactional
    PathView createPath(@Valid @RequestBody PathRequest req) {
        String slug = Slugs.slugify(req.title());
        if (paths.findBySlug(slug).isPresent()) throw ApiException.conflict("slug_taken", "A learning path with this title exists");
        LearningPath p = new LearningPath(slug, req.title());
        p.update(null, req.description(), req.published(), req.courseIds());
        return view(paths.save(p));
    }

    @PutMapping("/api/v1/admin/learning-paths/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    @Transactional
    PathView updatePath(@PathVariable UUID id, @Valid @RequestBody PathRequest req) {
        LearningPath p = paths.findById(id).orElseThrow(() -> ApiException.notFound("Learning path", id));
        p.update(req.title(), req.description(), req.published(), req.courseIds());
        return view(p);
    }

    // ---------------------------------------------------------------- admin grants

    @PostMapping("/api/v1/admin/enrollments")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    @Transactional
    ResponseEntity<Void> grant(@Valid @RequestBody GrantRequest req, @AuthenticationPrincipal AuthenticatedUser admin) {
        learning.grantAccess(req.userId(), req.courseId(), EnrollmentSource.ADMIN_GRANT, "admin:" + admin.id());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/api/v1/admin/enrollments")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    @Transactional
    ResponseEntity<Void> revoke(@RequestParam UUID userId, @RequestParam UUID courseId, @RequestParam String sourceRef) {
        learning.revokeAccess(userId, courseId, sourceRef, "admin revoke");
        return ResponseEntity.noContent().build();
    }
}
