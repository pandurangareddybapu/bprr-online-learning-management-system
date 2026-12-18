package com.bprr.lms.catalog.internal;

import com.bprr.lms.catalog.internal.CatalogViews.*;
import com.bprr.lms.media.UploadSessionView;
import com.bprr.lms.shared.security.AuthenticatedUser;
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
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/studio")
@PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
@Tag(name = "Studio - Courses")
class StudioCourseController {
    private final CourseAuthoringService authoring;

    StudioCourseController(CourseAuthoringService authoring) {
        this.authoring = authoring;
    }

    enum UploadPurpose { LESSON_VIDEO, PROMO_VIDEO, THUMBNAIL, RESOURCE, SUBTITLE }

    record CreateCourseRequest(@NotBlank @Size(min = 5, max = 160) String title, @Size(max = 250) String subtitle,
                               @Size(max = 20000) String description, @Pattern(regexp = "^[a-z]{2}(-[A-Z]{2})?$") String language,
                               Course.Level level, UUID categoryId, @PositiveOrZero Long priceMinor, Boolean subscriptionEligible) {}

    record UpdateCourseRequest(@Size(min = 5, max = 160) String title, @Size(max = 250) String subtitle, @Size(max = 20000) String description,
                               @Pattern(regexp = "^[a-z]{2}(-[A-Z]{2})?$") String language, Course.Level level, UUID categoryId,
                               @PositiveOrZero Long priceMinor, Boolean subscriptionEligible,
                               @Size(max = 20) List<@NotBlank @Size(max = 200) String> requirements,
                               @Size(max = 20) List<@NotBlank @Size(max = 200) String> outcomes) {}

    record TitleRequest(@NotBlank @Size(max = 200) String title) {}

    record CreateLessonRequest(@NotBlank @Size(max = 200) String title, @NotNull Lesson.Type type) {}

    record UpdateLessonRequest(@Size(min = 1, max = 200) String title, Boolean preview, @Size(max = 200000) String articleBody,
                               @Min(0) @Max(86400) Integer durationSeconds) {}

    record OrderRequest(@NotEmpty @Size(max = 500) List<@NotNull UUID> orderedIds) {}

    record UploadRequest(@NotNull UploadPurpose purpose, UUID lessonId, @NotBlank @Size(max = 200) String filename,
                         @NotBlank @Size(max = 120) String contentType, @Positive long sizeBytes) {}

    record ReasonRequest(@NotBlank @Size(max = 2000) String reason) {}

    @PostMapping("/courses")
    @ResponseStatus(HttpStatus.CREATED)
    StudioCourse create(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody CreateCourseRequest req) {
        return authoring.studioView(authoring.create(user, req));
    }

    @GetMapping("/courses")
    PageResponse<StudioCourse> mine(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam(required = false) Course.Status status,
                                    @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(authoring.mine(user.id(), status, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt"))), authoring::studioView);
    }

    @GetMapping("/courses/{courseId}")
    StudioCourse get(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user) {
        return authoring.studioView(authoring.editable(courseId, user));
    }

    @PatchMapping("/courses/{courseId}")
    StudioCourse update(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody UpdateCourseRequest req) {
        return authoring.studioView(authoring.update(courseId, user, req));
    }

    @DeleteMapping("/courses/{courseId}")
    ResponseEntity<Void> delete(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user) {
        authoring.delete(courseId, user);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/courses/{courseId}/readiness")
    Readiness readiness(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user) {
        return authoring.readiness(courseId, user);
    }

    @PostMapping("/courses/{courseId}/submit")
    StudioCourse submit(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user) {
        return authoring.studioView(authoring.submit(courseId, user));
    }

    @PostMapping("/courses/{courseId}/unpublish")
    StudioCourse unpublish(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody ReasonRequest req) {
        return authoring.studioView(authoring.unpublish(courseId, user, req.reason()));
    }

    @PostMapping("/courses/{courseId}/reopen")
    StudioCourse reopen(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user) {
        return authoring.studioView(authoring.reopen(courseId, user));
    }

    @GetMapping("/courses/{courseId}/versions")
    List<VersionView> versions(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user) {
        return authoring.versions(courseId, user);
    }

    @PostMapping("/courses/{courseId}/sections")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> addSection(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody TitleRequest req) {
        return Map.of("id", authoring.addSection(courseId, user, req.title()).getId());
    }

    @PutMapping("/courses/{courseId}/sections/order")
    ResponseEntity<Void> reorderSections(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody OrderRequest req) {
        authoring.reorderSections(courseId, user, req.orderedIds());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/sections/{sectionId}")
    ResponseEntity<Void> renameSection(@PathVariable UUID sectionId, @AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody TitleRequest req) {
        authoring.renameSection(sectionId, user, req.title());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/sections/{sectionId}")
    ResponseEntity<Void> deleteSection(@PathVariable UUID sectionId, @AuthenticationPrincipal AuthenticatedUser user) {
        authoring.deleteSection(sectionId, user);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sections/{sectionId}/lessons")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> addLesson(@PathVariable UUID sectionId, @AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody CreateLessonRequest req) {
        return Map.of("id", authoring.addLesson(sectionId, user, req.title(), req.type()).getId());
    }

    @PutMapping("/sections/{sectionId}/lessons/order")
    ResponseEntity<Void> reorderLessons(@PathVariable UUID sectionId, @AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody OrderRequest req) {
        authoring.reorderLessons(sectionId, user, req.orderedIds());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/lessons/{lessonId}")
    ResponseEntity<Void> updateLesson(@PathVariable UUID lessonId, @AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody UpdateLessonRequest req) {
        authoring.updateLesson(lessonId, user, req);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/lessons/{lessonId}")
    ResponseEntity<Void> deleteLesson(@PathVariable UUID lessonId, @AuthenticationPrincipal AuthenticatedUser user) {
        authoring.deleteLesson(lessonId, user);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/courses/{courseId}/uploads")
    @ResponseStatus(HttpStatus.CREATED)
    UploadSessionView upload(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody UploadRequest req) {
        return authoring.createUpload(courseId, user, req);
    }

    @DeleteMapping("/resources/{resourceId}")
    ResponseEntity<Void> removeResource(@PathVariable UUID resourceId, @AuthenticationPrincipal AuthenticatedUser user) {
        authoring.removeResource(resourceId, user);
        return ResponseEntity.noContent().build();
    }
}
