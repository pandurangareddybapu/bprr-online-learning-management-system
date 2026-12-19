package com.bprr.lms.governance.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {
    @Query("""
            select a from AuditLog a
            where (:resourceType is null or a.resourceType = :resourceType)
              and (:resourceId is null or a.resourceId = :resourceId)
              and (:actorId is null or a.actorId = :actorId)
              and (:action is null or a.action = :action)
            """)
    Page<AuditLog> search(@Param("resourceType") String resourceType, @Param("resourceId") String resourceId,
                          @Param("actorId") UUID actorId, @Param("action") String action, Pageable pageable);
}

interface ModerationCaseRepository extends JpaRepository<ModerationCase, UUID> {
    Page<ModerationCase> findByStatus(ModerationCase.Status status, Pageable pageable);

    List<ModerationCase> findByResourceTypeAndResourceIdAndStatus(String resourceType, UUID resourceId, ModerationCase.Status status);
}
