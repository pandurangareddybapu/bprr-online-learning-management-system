package com.bprr.lms.governance.internal;

import com.bprr.lms.governance.GovernanceApi;
import com.bprr.lms.shared.audit.AuditEvent;
import com.bprr.lms.shared.domain.Ids;
import com.bprr.lms.shared.web.ClientIp;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

@Service
class GovernanceService implements GovernanceApi {
    private final AuditLogRepository auditLogs;
    private final ModerationCaseRepository cases;

    GovernanceService(AuditLogRepository auditLogs, ModerationCaseRepository cases) {
        this.auditLogs = auditLogs;
        this.cases = cases;
    }

    /** Synchronous listener: the audit record commits or rolls back with the audited business change. */
    @EventListener
    @Transactional(propagation = Propagation.REQUIRED)
    void on(AuditEvent e) {
        String ip = null;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) ip = ClientIp.of(attrs.getRequest());
        String details = e.details() != null && e.details().length() > 4000 ? e.details().substring(0, 4000) : e.details();
        auditLogs.save(new AuditLog(Ids.newId(), e.actorId(), e.action(), e.resourceType(), e.resourceId(), details, ip,
                e.correlationId(), e.occurredAt()));
    }

    @Override
    @Transactional
    public UUID openCase(String resourceType, UUID resourceId, String reason, String details, UUID reportedBy) {
        var open = cases.findByResourceTypeAndResourceIdAndStatus(resourceType, resourceId, ModerationCase.Status.OPEN);
        if (!open.isEmpty()) return open.getFirst().getId();
        return cases.save(new ModerationCase(resourceType, resourceId, reason, details, reportedBy)).getId();
    }

    @Override
    @Transactional
    public void resolveCasesFor(String resourceType, UUID resourceId, String resolution, UUID resolvedBy) {
        cases.findByResourceTypeAndResourceIdAndStatus(resourceType, resourceId, ModerationCase.Status.OPEN)
                .forEach(c -> c.close(ModerationCase.Status.RESOLVED, resolution, resolvedBy));
    }
}
