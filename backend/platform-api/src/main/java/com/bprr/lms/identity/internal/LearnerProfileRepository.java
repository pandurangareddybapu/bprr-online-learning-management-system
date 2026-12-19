package com.bprr.lms.identity.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface LearnerProfileRepository extends JpaRepository<LearnerProfile, UUID> {}
