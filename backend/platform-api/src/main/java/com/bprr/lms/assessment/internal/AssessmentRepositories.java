package com.bprr.lms.assessment.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface AssessmentRepository extends JpaRepository<Assessment, UUID> {
    List<Assessment> findByCourseIdOrderByCreatedAtAsc(UUID courseId);
}

interface SubmissionRepository extends JpaRepository<Submission, UUID> {
    List<Submission> findByAssessmentIdAndUserIdOrderByAttemptNoDesc(UUID assessmentId, UUID userId);

    List<Submission> findByUserIdAndCourseId(UUID userId, UUID courseId);

    Page<Submission> findByAssessmentIdAndStatus(UUID assessmentId, Submission.Status status, Pageable pageable);
}

interface CertificateRepository extends JpaRepository<Certificate, UUID> {
    Optional<Certificate> findBySerial(String serial);

    Optional<Certificate> findByUserIdAndCourseId(UUID userId, UUID courseId);

    List<Certificate> findByUserIdOrderByIssuedAtDesc(UUID userId);

    List<Certificate> findByCourseId(UUID courseId);
}
