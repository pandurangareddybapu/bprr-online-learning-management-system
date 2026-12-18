package com.bprr.lms.catalog.internal;

import com.bprr.lms.catalog.internal.CatalogViews.*;
import com.bprr.lms.shared.security.AuthenticatedUser;
import com.bprr.lms.shared.security.Permissions;
import com.bprr.lms.shared.web.PageResponse;
import com.bprr.lms.shared.web.Paging;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin - Catalog")
class AdminCatalogController {
    private final CourseAuthoringService authoring;
    private final CourseRepository courses;
    private final CatalogService catalog;

    AdminCatalogController(CourseAuthoringService authoring, CourseRepository courses, CatalogService catalog) {
        this.authoring = authoring;
        this.courses = courses;
        this.catalog = catalog;
    }

    record ReasonRequest(@NotBlank @Size(max = 2000) String reason) {}

    record CategoryRequest(@NotBlank @Pattern(regexp = "^[a-z0-9-]{2,80}$") String slug, @NotBlank @Size(max = 120) String name,
                           UUID parentId, int sortOrder) {}

    @GetMapping("/courses")
    @PreAuthorize("hasAuthority('" + Permissions.COURSE_MODERATE + "')")
    PageResponse<StudioCourse> list(@RequestParam(defaultValue = "IN_REVIEW") Course.Status status,
                                    @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(courses.findByStatus(status, Paging.of(page, size, Sort.by("submittedAt", "updatedAt"))), authoring::studioView);
    }

    @GetMapping("/courses/{courseId}")
    @PreAuthorize("hasAuthority('" + Permissions.COURSE_MODERATE + "')")
    StudioCourse get(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser admin) {
        return authoring.studioView(authoring.editable(courseId, admin));
    }

    @PostMapping("/courses/{courseId}/approve")
    @PreAuthorize("hasAuthority('" + Permissions.COURSE_MODERATE + "')")
    StudioCourse approve(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser admin) {
        return authoring.studioView(authoring.approve(courseId, admin.id()));
    }

    @PostMapping("/courses/{courseId}/reject")
    @PreAuthorize("hasAuthority('" + Permissions.COURSE_MODERATE + "')")
    StudioCourse reject(@PathVariable UUID courseId, @Valid @RequestBody ReasonRequest req, @AuthenticationPrincipal AuthenticatedUser admin) {
        return authoring.studioView(authoring.reject(courseId, admin.id(), req.reason()));
    }

    @PostMapping("/courses/{courseId}/unpublish")
    @PreAuthorize("hasAuthority('" + Permissions.COURSE_MODERATE + "')")
    StudioCourse unpublish(@PathVariable UUID courseId, @Valid @RequestBody ReasonRequest req, @AuthenticationPrincipal AuthenticatedUser admin) {
        return authoring.studioView(authoring.unpublish(courseId, admin, req.reason()));
    }

    @PostMapping("/search/reindex")
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    Map<String, Integer> reindex() {
        return Map.of("indexed", catalog.reindexAll());
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    CategoryView createCategory(@Valid @RequestBody CategoryRequest req) {
        Category c = authoring.createCategory(req.slug(), req.name(), req.parentId(), req.sortOrder());
        return new CategoryView(c.getId(), c.getSlug(), c.getName(), c.getParentId());
    }

    @PutMapping("/categories/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    CategoryView updateCategory(@PathVariable UUID id, @Valid @RequestBody CategoryRequest req) {
        Category c = authoring.updateCategory(id, req.name(), req.sortOrder());
        return new CategoryView(c.getId(), c.getSlug(), c.getName(), c.getParentId());
    }
}
