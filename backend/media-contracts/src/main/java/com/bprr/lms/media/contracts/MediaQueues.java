package com.bprr.lms.media.contracts;

/** RabbitMQ topology shared by the platform API (producer of jobs) and the media worker (consumer). */
public final class MediaQueues {
    public static final String EXCHANGE = "lms.media";
    public static final String DLX = "lms.media.dlx";
    public static final String JOB_QUEUE = "lms.media.jobs";
    public static final String JOB_DLQ = "lms.media.jobs.dlq";
    public static final String JOB_ROUTING_KEY = "media.job";
    public static final String RESULT_QUEUE = "lms.media.results";
    public static final String RESULT_DLQ = "lms.media.results.dlq";
    public static final String RESULT_ROUTING_KEY = "media.result";

    private MediaQueues() {}
}
