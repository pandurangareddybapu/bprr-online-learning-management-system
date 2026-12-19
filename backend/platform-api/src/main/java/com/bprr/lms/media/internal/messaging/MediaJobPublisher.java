package com.bprr.lms.media.internal.messaging;

import com.bprr.lms.media.contracts.MediaJobRequest;

public interface MediaJobPublisher {
    void publish(MediaJobRequest request);
}
