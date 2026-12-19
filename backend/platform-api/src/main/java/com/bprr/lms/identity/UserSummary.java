package com.bprr.lms.identity;

import java.io.Serializable;
import java.util.UUID;

public record UserSummary(UUID id, String email, String displayName, String avatarUrl, String status, String locale,
                          String timeZone) implements Serializable {}
