package com.bprr.lms.instructor;

import java.io.Serializable;
import java.util.List;
import java.util.UUID;

public record InstructorInfo(UUID userId, String displayName, String headline, String bio, String avatarUrl,
                             List<String> expertise, String status) implements Serializable {}
