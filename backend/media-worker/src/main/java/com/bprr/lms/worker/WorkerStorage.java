package com.bprr.lms.worker;

import java.io.IOException;
import java.nio.file.Path;

public interface WorkerStorage {
    void download(String key, Path target) throws IOException;

    void upload(Path source, String key, String contentType) throws IOException;
}
