package com.bprr.lms.media.internal.storage;

import java.io.InputStream;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/** Port over S3-compatible private object storage (SeaweedFS on-prem, any S3 API in public cloud). */
public interface ObjectStorage {
    record Part(int partNumber, String etag, long size) {}

    record StoredObject(InputStream content, long length, String contentType) {}

    String createMultipartUpload(String key, String contentType);

    String presignUploadPart(String key, String uploadId, int partNumber, Duration ttl);

    List<Part> listParts(String key, String uploadId);

    void completeMultipartUpload(String key, String uploadId, List<Part> parts);

    void abortMultipartUpload(String key, String uploadId);

    Optional<Long> size(String key);

    byte[] readHead(String key, int bytes);

    Optional<StoredObject> get(String key);

    String presignGet(String key, Duration ttl, String downloadFilename);

    void deletePrefix(String prefix);
}
