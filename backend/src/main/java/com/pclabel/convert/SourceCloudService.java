package com.pclabel.convert;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pclabel.common.BizException;
import com.pclabel.common.TimeUtil;
import com.pclabel.file.LocalStorageService;
import com.pclabel.file.PointCloudFile;
import com.pclabel.file.PointCloudFileMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Converts server-mounted source files on first access and caches the browser-ready
 * binary under the local storage root, so imported data never needs to be uploaded.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SourceCloudService {
    private final PointCloudFileMapper fileMapper;
    private final PointCloudParserFactory parserFactory;
    private final CloudWriter cloudWriter;
    private final LocalStorageService storage;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>();

    public PointCloudFile ensureReady(PointCloudFile file) {
        if (ready(file)) {
            return file;
        }
        Object lock = locks.computeIfAbsent(file.getId(), key -> new Object());
        synchronized (lock) {
            PointCloudFile current = fileMapper.selectById(file.getId());
            if (current == null || Boolean.TRUE.equals(current.getDeleted())) {
                throw BizException.notFound("文件");
            }
            if (ready(current)) {
                return current;
            }
            return convert(current);
        }
    }

    public static boolean ready(PointCloudFile file) {
        return "READY".equals(file.getStatus()) && StringUtils.hasText(file.getPotreePath());
    }

    private PointCloudFile convert(PointCloudFile file) {
        if (!StringUtils.hasText(file.getRawPath())) {
            throw BizException.notFound("源数据文件");
        }
        Path raw = storage.resolveStored(file.getRawPath());
        if (!Files.isRegularFile(raw)) {
            throw BizException.notFound("源数据文件 " + raw);
        }
        mark(file.getId(), "PROCESSING", null);
        try {
            PointCloudParser parser = parserFactory.resolve(file.getFormat());
            ParsedCloud cloud = parser.parse(raw);
            if (cloud.getCount() <= 0) {
                throw new BizException("点云中没有有效点");
            }
            Path dir = storage.convertedDir(file.getProjectId(), file.getDatasetId(), file.getId());
            Map<String, Object> metadata = cloudWriter.write(cloud, dir);
            String bboxJson = objectMapper.writeValueAsString(metadata.get("bbox"));
            fileMapper.update(null, new LambdaUpdateWrapper<PointCloudFile>()
                    .eq(PointCloudFile::getId, file.getId())
                    .set(PointCloudFile::getStatus, "READY")
                    .set(PointCloudFile::getPointCount, (long) cloud.getCount())
                    .set(PointCloudFile::getHasRgb, cloud.isRgb())
                    .set(PointCloudFile::getHasIntensity, cloud.isHasIntensity())
                    .set(PointCloudFile::getHasClassification, cloud.isHasClassification())
                    .set(PointCloudFile::getBbox, bboxJson)
                    .set(PointCloudFile::getPotreePath, storage.relative(dir))
                    .set(PointCloudFile::getErrorMsg, null)
                    .set(PointCloudFile::getUpdatedAt, TimeUtil.now()));
            return fileMapper.selectById(file.getId());
        } catch (Exception e) {
            String message = e instanceof BizException ? e.getMessage() : ("加载失败: " + e.getMessage());
            log.warn("Failed to load source file {}: {}", file.getId(), message, e);
            mark(file.getId(), "FAILED", message);
            throw e instanceof BizException biz ? biz : new BizException(message);
        }
    }

    private void mark(String fileId, String status, String error) {
        fileMapper.update(null, new LambdaUpdateWrapper<PointCloudFile>()
                .eq(PointCloudFile::getId, fileId)
                .set(PointCloudFile::getStatus, status)
                .set(PointCloudFile::getErrorMsg, error)
                .set(PointCloudFile::getUpdatedAt, TimeUtil.now()));
    }
}
