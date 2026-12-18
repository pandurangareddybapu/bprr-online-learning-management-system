package com.bprr.lms.media.contracts;

public enum MediaJobType {
    /** Validate, scan and transcode a video into adaptive HLS renditions. */
    TRANSCODE_VIDEO,
    /** Validate and scan a non-video file (image, document, subtitle). */
    SCAN_FILE
}
