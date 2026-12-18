package com.bprr.lms.identity.internal;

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
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
@Tag(name = "Admin - Users")
class AdminUserController {
    private final IdentityService identity;

    AdminUserController(IdentityService identity) {
        this.identity = identity;
    }

    record AdminUserView(UUID id, String email, String displayName, String status, Set<String> roles, Instant createdAt, Instant lastSeenAt) {}

    record ReasonRequest(@NotBlank @Size(max = 500) String reason) {}

    record RoleRequest(@NotBlank String role) {}

    @GetMapping
    PageResponse<AdminUserView> list(@RequestParam(required = false) String q, @RequestParam(required = false) User.Status status,
                                     @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
                                     @RequestParam(required = false) String sort) {
        var pageable = Paging.of(page, size, sort, Map.of("newest", Sort.by(Sort.Direction.DESC, "createdAt"),
                "email", Sort.by("email")), Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.of(identity.search(q, status, pageable), u -> new AdminUserView(u.getId(), u.getEmail(),
                u.getDisplayName(), u.getStatus().name(), Set.copyOf(u.getRoles()), u.getCreatedAt(), u.getLastSeenAt()));
    }

    @PostMapping("/{id}/suspend")
    ResponseEntity<Void> suspend(@PathVariable UUID id, @Valid @RequestBody ReasonRequest req) {
        identity.suspend(id, req.reason());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/reinstate")
    ResponseEntity<Void> reinstate(@PathVariable UUID id) {
        identity.reinstate(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/roles")
    ResponseEntity<Void> grant(@PathVariable UUID id, @Valid @RequestBody RoleRequest req) {
        identity.grantRole(id, req.role());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/roles/{role}")
    ResponseEntity<Void> revoke(@PathVariable UUID id, @PathVariable String role) {
        identity.revokeRole(id, role);
        return ResponseEntity.noContent().build();
    }
}
