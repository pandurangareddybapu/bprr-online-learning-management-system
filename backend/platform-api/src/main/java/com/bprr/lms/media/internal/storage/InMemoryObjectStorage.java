package com.bprr.lms.media.internal.storage;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Test/development double for {@link ObjectStorage}. Not for production use. */
public class InMemoryObjectStorage implements ObjectStorage {
    private final Map<String, byte[]> objects = new ConcurrentHashMap<>();
    private final Map<String, String> types = new ConcurrentHashMap<>();
    private final Map<String, SortedMap<Integer, byte[]>> uploads = new ConcurrentHashMap<>();
    private final Map<String, String> uploadKeys = new ConcurrentHashMap<>();

    @Override
    public String createMultipartUpload(String key, String contentType) {
        String id = UUID.randomUUID().toString();
        uploads.put(id, new TreeMap<>());
        uploadKeys.put(id, key);
        types.put(key, contentType);
        return id;
    }

    @Override
    public String presignUploadPart(String key, String uploadId, int partNumber, Duration ttl) {
        return "memory://upload/" + uploadId + "/" + partNumber;
    }

    /** Simulates the client's direct PUT of a part to the presigned URL. */
    public String putPart(String uploadId, int partNumber, byte[] data) {
        uploads.get(uploadId).put(partNumber, data);
        return "\"etag-" + partNumber + "-" + data.length + "\"";
    }

    public void put(String key, byte[] data, String contentType) {
        objects.put(key, data);
        types.put(key, contentType);
    }

    @Override
    public List<Part> listParts(String key, String uploadId) {
        var parts = uploads.getOrDefault(uploadId, new TreeMap<>());
        List<Part> out = new ArrayList<>();
        parts.forEach((n, d) -> out.add(new Part(n, "\"etag-" + n + "-" + d.length + "\"", d.length)));
        return out;
    }

    @Override
    public void completeMultipartUpload(String key, String uploadId, List<Part> parts) {
        var stored = uploads.remove(uploadId);
        if (stored == null) throw new IllegalStateException("No such upload");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (Part p : parts) out.writeBytes(Objects.requireNonNull(stored.get(p.partNumber()), "missing part " + p.partNumber()));
        objects.put(key, out.toByteArray());
    }

    @Override
    public void abortMultipartUpload(String key, String uploadId) {
        uploads.remove(uploadId);
    }

    @Override
    public Optional<Long> size(String key) {
        return Optional.ofNullable(objects.get(key)).map(b -> (long) b.length);
    }

    @Override
    public byte[] readHead(String key, int bytes) {
        byte[] b = objects.get(key);
        return Arrays.copyOf(b, Math.min(bytes, b.length));
    }

    @Override
    public Optional<StoredObject> get(String key) {
        byte[] b = objects.get(key);
        return b == null ? Optional.empty() : Optional.of(new StoredObject(new ByteArrayInputStream(b), b.length, types.get(key)));
    }

    @Override
    public String presignGet(String key, Duration ttl, String downloadFilename) {
        return "memory://get/" + key;
    }

    @Override
    public void deletePrefix(String prefix) {
        objects.keySet().removeIf(k -> k.startsWith(prefix));
    }
}
