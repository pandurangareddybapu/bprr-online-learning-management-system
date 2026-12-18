package com.bprr.lms.media.internal;

import java.util.UUID;

/** Internal event: a job row was committed and must be dispatched to the worker queue (outbox-backed). */
record MediaJobQueued(UUID jobId) {}
