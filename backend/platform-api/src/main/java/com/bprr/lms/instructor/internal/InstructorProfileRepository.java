package com.bprr.lms.instructor.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface InstructorProfileRepository extends JpaRepository<InstructorProfile, UUID> {
    Optional<InstructorProfile> findByUserId(UUID userId);

    List<InstructorProfile> findByUserIdIn(Collection<UUID> userIds);

    Page<InstructorProfile> findByStatus(InstructorProfile.Status status, Pageable pageable);
}
