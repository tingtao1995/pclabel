package com.pclabel.file;

import com.pclabel.common.BizException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Service
public class LocalStorageService {
    private final Path root;
    private final Path uploadTemp;

    public LocalStorageService(@Value("${pclabel.storage.root}") String root,
                               @Value("${pclabel.upload.temp-dir}") String uploadTemp) {
        this.root = Paths.get(root).toAbsolutePath().normalize();
        this.uploadTemp = Paths.get(uploadTemp).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.root);
            Files.createDirectories(this.uploadTemp);
        } catch (IOException e) {
            throw new UncheckedIOException("无法创建存储目录", e);
        }
    }

    public Path root() {
        return root;
    }

    public Path resolve(String relative) {
        Path path = root.resolve(relative).normalize();
        if (!path.startsWith(root)) {
            throw BizException.forbidden("非法文件路径");
        }
        return path;
    }

    public String relative(Path path) {
        return root.relativize(path).toString().replace('\\', '/');
    }

    public Path rawPath(String projectId, String datasetId, String fileId, String originalName) {
        return resolve("project/%s/dataset/%s/file/%s/raw/%s"
                .formatted(projectId, datasetId, fileId, sanitize(originalName)));
    }

    public Path convertedDir(String projectId, String datasetId, String fileId) {
        return resolve("project/%s/dataset/%s/file/%s/converted"
                .formatted(projectId, datasetId, fileId));
    }

    public Path thumbnailPath(String projectId, String datasetId, String fileId) {
        return resolve("project/%s/dataset/%s/file/%s/thumb.jpg"
                .formatted(projectId, datasetId, fileId));
    }

    public Path imagePath(String projectId, String datasetId, String sequenceId, Integer frameIndex, String name) {
        return resolve("project/%s/dataset/%s/sequence/%s/image/%d_%s"
                .formatted(projectId, datasetId, sequenceId, frameIndex == null ? 0 : frameIndex, sanitize(name)));
    }

    public Path cameraImagePath(String projectId, String datasetId, String sequenceId, String cameraId,
                                Integer frameIndex, String name) {
        return resolve("project/%s/dataset/%s/sequence/%s/camera/%s/%d_%s"
                .formatted(projectId, datasetId, sequenceId, cameraId, frameIndex == null ? 0 : frameIndex,
                        sanitize(name)));
    }

    public Path resolveStored(String storedPath) {
        Path path = Paths.get(storedPath);
        return path.isAbsolute() ? path.normalize() : resolve(storedPath);
    }

    public boolean isInsideRoot(String storedPath) {
        try {
            return resolveStored(storedPath).startsWith(root);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public Path exportDir(String jobId) {
        return resolve("exports/" + jobId);
    }

    public Path chunkDir(String uploadId) {
        Path dir = uploadTemp.resolve(uploadId).normalize();
        if (!dir.startsWith(uploadTemp)) {
            throw BizException.forbidden("非法上传会话");
        }
        return dir;
    }

    public Path chunkFile(String uploadId, int index) {
        return chunkDir(uploadId).resolve(index + ".part");
    }

    public long chunkSize(String uploadId) {
        try {
            Path dir = chunkDir(uploadId);
            if (!Files.isDirectory(dir)) {
                return 0;
            }
            try (var stream = Files.list(dir)) {
                return stream.count();
            }
        } catch (IOException e) {
            return 0;
        }
    }

    public void deleteQuietly(Path path) {
        try {
            if (path == null || !Files.exists(path)) {
                return;
            }
            if (Files.isDirectory(path)) {
                try (var stream = Files.walk(path)) {
                    stream.sorted((a, b) -> b.getNameCount() - a.getNameCount())
                            .forEach(p -> {
                                try {
                                    Files.deleteIfExists(p);
                                } catch (IOException ignored) {
                                }
                            });
                }
            } else {
                Files.deleteIfExists(path);
            }
        } catch (IOException ignored) {
        }
    }

    public void deleteChunkDir(String uploadId) {
        deleteQuietly(chunkDir(uploadId));
    }

    private String sanitize(String name) {
        if (name == null) {
            return "file";
        }
        String base = Paths.get(name).getFileName().toString();
        return base.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
