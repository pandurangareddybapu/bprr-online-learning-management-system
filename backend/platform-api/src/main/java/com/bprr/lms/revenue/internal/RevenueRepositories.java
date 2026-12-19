package com.bprr.lms.revenue.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface CommissionRuleRepository extends JpaRepository<CommissionRule, UUID> {
    List<CommissionRule> findByScope(CommissionRule.Scope scope);

    List<CommissionRule> findByScopeAndInstructorId(CommissionRule.Scope scope, UUID instructorId);

    List<CommissionRule> findByScopeAndCourseId(CommissionRule.Scope scope, UUID courseId);
}

interface LedgerRepository extends JpaRepository<LedgerEntry, UUID> {
    boolean existsByEntryTypeAndReference(LedgerEntry.Type type, String reference);

    Optional<LedgerEntry> findByEntryTypeAndReference(LedgerEntry.Type type, String reference);

    Page<LedgerEntry> findByInstructorId(UUID instructorId, Pageable pageable);

    @Query("select coalesce(sum(e.amountMinor), 0) from LedgerEntry e where e.instructorId = :id and e.availableAt <= :at")
    long availableBalance(@Param("id") UUID instructorId, @Param("at") Instant at);

    @Query("select coalesce(sum(e.amountMinor), 0) from LedgerEntry e where e.instructorId = :id and e.availableAt > :at")
    long pendingBalance(@Param("id") UUID instructorId, @Param("at") Instant at);

    @Query("select coalesce(sum(e.amountMinor), 0) from LedgerEntry e where e.instructorId = :id and e.entryType in :types")
    long sumByTypes(@Param("id") UUID instructorId, @Param("types") List<LedgerEntry.Type> types);

    @Query("select distinct e.instructorId from LedgerEntry e")
    List<UUID> instructorsWithEntries();
}

interface PayoutRepository extends JpaRepository<Payout, UUID> {
    Page<Payout> findByInstructorId(UUID instructorId, Pageable pageable);

    Page<Payout> findByStatus(Payout.Status status, Pageable pageable);

    List<Payout> findTop100ByStatus(Payout.Status status);

    boolean existsByInstructorIdAndRunKey(UUID instructorId, String runKey);
}

interface PayoutReconciliationRepository extends JpaRepository<PayoutReconciliation, UUID> {
    List<PayoutReconciliation> findByPayoutIdOrderByCheckedAtDesc(UUID payoutId);
}
