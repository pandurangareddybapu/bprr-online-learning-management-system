package com.bprr.lms.governance.internal;

import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.security.AuthenticatedUser;
import com.bprr.lms.shared.security.Permissions;
import com.bprr.lms.shared.web.PageResponse;
import com.bprr.lms.shared.web.Paging;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@RestController
@Tag(name = "Governance")
class GovernanceController {
    private final GovernanceService service;
    private final ModerationCaseRepository cases;
    private final AuditLogRepository auditLogs;
    private final Auditor auditor;

    GovernanceController(GovernanceService service, ModerationCaseRepository cases, AuditLogRepository auditLogs, Auditor auditor) {
        this.service = service;
        this.cases = cases;
        this.auditLogs = auditLogs;
        this.auditor = auditor;
    }

    record ReportRequest(@NotNull @Pattern(regexp = "COURSE|REVIEW|LESSON|USER") String resourceType, @NotNull UUID resourceId,
                         @NotBlank @Pattern(regexp = "SPAM|INAPPROPRIATE|COPYRIGHT|MISLEADING|OTHER") String reason,
                         @Size(max = 2000) String details) {}

    record CaseView(UUID id, String resourceType, UUID resourceId, String reason, String details, String status, UUID reportedBy,
                    String resolution, UUID resolvedBy, Instant resolvedAt, Instant createdAt) {
        static CaseView of(ModerationCase c) {
            return new CaseView(c.getId(), c.getResourceType(), c.getResourceId(), c.getReason(), c.getDetails(), c.getStatus().name(),
                    c.getReportedBy(), c.getResolution(), c.getResolvedBy(), c.getResolvedAt(), c.getCreatedAt());
        }
    }

    record ResolveRequest(@NotNull @Pattern(regexp = "RESOLVED|DISMISSED") String status, @NotBlank @Size(max = 2000) String resolution) {}

    record AuditView(UUID id, UUID actorId, String action, String resourceType, String resourceId, String details, String ipAddress,
                     String correlationId, Instant occurredAt) {}

    @PostMapping("/api/v1/reports")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Map<String, UUID> report(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody ReportRequest req) {
        return Map.of("caseId", service.openCase(req.resourceType(), req.resourceId(), req.reason(), req.details(), user.id()));
    }

    @GetMapping("/api/v1/admin/moderation-cases")
    @PreAuthorize("hasAuthority('" + Permissions.COURSE_MODERATE + "')")
    @Transactional(readOnly = true)
    PageResponse<CaseView> cases(@RequestParam(defaultValue = "OPEN") ModerationCase.Status status,
                                 @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(cases.findByStatus(status, Paging.of(page, size, Sort.by("createdAt"))), CaseView::of);
    }

    @PostMapping("/api/v1/admin/moderation-cases/{id}/resolve")
    @PreAuthorize("hasAuthority('" + Permissions.COURSE_MODERATE + "')")
    @Transactional
    CaseView resolve(@PathVariable UUID id, @Valid @RequestBody ResolveRequest req, @AuthenticationPrincipal AuthenticatedUser admin) {
        ModerationCase c = cases.findById(id).orElseThrow(() -> ApiException.notFound("Moderation case", id));
        if (c.getStatus() != ModerationCase.Status.OPEN) throw ApiException.rule("invalid_state", "Case is already closed");
        c.close(ModerationCase.Status.valueOf(req.status()), req.resolution(), admin.id());
        auditor.record("moderation.case_closed", "moderation_case", id, req.status());
        return CaseView.of(c);
    }

    @GetMapping("/api/v1/admin/audit-logs")
    @PreAuthorize("hasAuthority('" + Permissions.AUDIT_VIEW + "')")
    @Transactional(readOnly = true)
    PageResponse<AuditView> audit(@RequestParam(required = false) String resourceType, @RequestParam(required = false) String resourceId,
                                  @RequestParam(required = false) UUID actorId, @RequestParam(required = false) String action,
                                  @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return PageResponse.of(auditLogs.search(resourceType, resourceId, actorId, action,
                        Paging.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt"))),
                a -> new AuditView(a.getId(), a.getActorId(), a.getAction(), a.getResourceType(), a.getResourceId(), a.getDetails(),
                        a.getIpAddress(), a.getCorrelationId(), a.getOccurredAt()));
    }
}
