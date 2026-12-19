package com.bprr.lms.instructor.internal;

import com.bprr.lms.shared.security.AuthenticatedUser;
import com.bprr.lms.shared.security.Permissions;
import com.bprr.lms.shared.web.PageResponse;
import com.bprr.lms.shared.web.Paging;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/instructors")
@PreAuthorize("hasAuthority('" + Permissions.INSTRUCTOR_APPROVE + "')")
@Tag(name = "Admin - Instructors")
class AdminInstructorController {
    private final InstructorService service;

    AdminInstructorController(InstructorService service) {
        this.service = service;
    }

    record ReasonRequest(@NotBlank @Size(max = 1000) String reason) {}

    @GetMapping
    PageResponse<InstructorController.MyProfileView> list(@RequestParam(required = false) InstructorProfile.Status status,
                                                          @RequestParam(defaultValue = "0") int page,
                                                          @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(service.byStatus(status, Paging.of(page, size, Sort.by("createdAt"))), InstructorController.MyProfileView::of);
    }

    @PostMapping("/{userId}/approve")
    ResponseEntity<Void> approve(@PathVariable UUID userId, @AuthenticationPrincipal AuthenticatedUser admin) {
        service.approve(userId, admin.id());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{userId}/reject")
    ResponseEntity<Void> reject(@PathVariable UUID userId, @Valid @RequestBody ReasonRequest req) {
        service.reject(userId, req.reason());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{userId}/suspend")
    ResponseEntity<Void> suspend(@PathVariable UUID userId, @Valid @RequestBody ReasonRequest req) {
        service.suspend(userId, req.reason());
        return ResponseEntity.noContent().build();
    }
}
