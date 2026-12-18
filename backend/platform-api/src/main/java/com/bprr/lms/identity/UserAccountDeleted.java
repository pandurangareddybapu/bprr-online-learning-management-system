package com.bprr.lms.identity;

import java.util.UUID;

/** Published when a user deletes their account; personal data has already been anonymized. */
public record UserAccountDeleted(UUID userId) {}
