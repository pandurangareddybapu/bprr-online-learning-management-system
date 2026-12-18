package com.bprr.lms.media.internal.messaging;

import com.bprr.lms.media.contracts.MediaJobResult;

/** Implemented by the processing service; applies worker results idempotently. */
public interface MediaResultHandler {
    void apply(MediaJobResult result);
}
