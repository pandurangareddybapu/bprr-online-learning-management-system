package com.bprr.lms.media.internal.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("lms.storage")
public record StorageProperties(String type, String endpoint, String publicEndpoint, String region, String bucket,
                                String accessKey, String secretKey, boolean pathStyle) {}
