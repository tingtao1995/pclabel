package com.pclabel.convert;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pclabel.common.BizException;
import com.pclabel.common.TimeUtil;
import com.pclabel.dataset.SequenceService;
import com.pclabel.file.LocalStorageService;
import com.pclabel.file.PointCloudFile;
import com.pclabel.file.PointCloudFileMapper;
import com.pclabel.job.JobService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.Semaphore;

@Slf4j
@Service
public class ConversionService {
    private final PointCloudFileMapper fileMapper;
    private final PointCloudParserFactory parserFactory;
    private final CloudWriter cloudWriter;
    private final LocalStorageService storage;
    private final JobService jobService;
    private final SequenceService sequenceService;
    private final ObjectMapper objectMapper;
    private final Semaphore semaphore;

    public ConversionService(PointCloudFileMapper fileMapper, PointCloudParserFactory parserFactory,
                             CloudWriter cloudWriter, LocalStorageService storage, JobService jobService,
                             SequenceService sequenceService, ObjectMapper objectMapper,
                             @Value("${pclabel.convert.max-concurrency:2}") int maxConcurrency) {
        this.fileMapper = fileMapper;
        this.parserFactory = parserFactory;
        this.cloudWriter = cloudWriter;
        this.storage = storage;
        this.jobService = jobService;
        this.sequenceService = sequenceService;
        this.objectMapper = objectMapper;
        this.semaphore = new Semaphore(Math.max(1, maxConcurrency));
    }

    @Async("jobExecutor")
    public void processAsync(String fileId, String jobId) {
        try {
            semaphore.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            jobService.fail(jobId, "任务被中断");
            return;
        }
        try {
            process(fileId, jobId);
        } finally {
            semaphore.release();
        }
    }

    private void process(String fileId, String jobId) {
        PointCloudFile file = fileMapper.selectById(fileId);
        if (file == null || Boolean.TRUE.equals(file.getDeleted())) {
            jobService.fail(jobId, "文件不存在");
            return;
        }
        jobService.update(jobId, "RUNNING", 5, "读取文件");
        markProcessing(fileId);
        try {
            Path raw = storage.resolveStored(file.getRawPath());
            if (!Files.exists(raw)) {
                throw new BizException("原始文件缺失");
            }
            jobService.update(jobId, "RUNNING", 15, "解析点云元数据");
            PointCloudParser parser = parserFactory.resolve(file.getFormat());
            ParsedCloud cloud = parser.parse(raw);
            if (cloud.getCount() <= 0) {
                throw new BizException("点云中没有有效点");
            }
            jobService.update(jobId, "RUNNING", 70, "生成预览与浏览器数据");
            Path dir = storage.convertedDir(file.getProjectId(), file.getDatasetId(), file.getId());
            Map<String, Object> metadata = cloudWriter.write(cloud, dir);
            String bboxJson = objectMapper.writeValueAsString(metadata.get("bbox"));

            fileMapper.update(null, new LambdaUpdateWrapper<PointCloudFile>()
                    .eq(PointCloudFile::getId, fileId)
                    .set(PointCloudFile::getStatus, "READY")
                    .set(PointCloudFile::getPointCount, (long) cloud.getCount())
                    .set(PointCloudFile::getHasRgb, cloud.isRgb())
                    .set(PointCloudFile::getHasIntensity, cloud.isHasIntensity())
                    .set(PointCloudFile::getHasClassification, cloud.isHasClassification())
                    .set(PointCloudFile::getBbox, bboxJson)
                    .set(PointCloudFile::getPotreePath, storage.relative(dir))
                    .set(PointCloudFile::getErrorMsg, null)
                    .set(PointCloudFile::getUpdatedAt, TimeUtil.now()));
            if (file.getSequenceId() != null) {
                sequenceService.refreshFrameCount(file.getSequenceId());
            }
            jobService.success(jobId, "转换完成，共 " + cloud.getCount() + " 点", storage.relative(dir));
        } catch (Exception e) {
            String message = e instanceof BizException ? e.getMessage() : ("转换失败: " + e.getMessage());
            log.warn("Failed to process file {}: {}", fileId, message, e);
            markFailed(fileId, message);
            jobService.fail(jobId, message);
        }
    }

    private void markProcessing(String fileId) {
        fileMapper.update(null, new LambdaUpdateWrapper<PointCloudFile>()
                .eq(PointCloudFile::getId, fileId)
                .set(PointCloudFile::getStatus, "PROCESSING")
                .set(PointCloudFile::getErrorMsg, null)
                .set(PointCloudFile::getUpdatedAt, TimeUtil.now()));
    }

    private void markFailed(String fileId, String message) {
        String trimmed = message == null ? "转换失败" : message.substring(0, Math.min(500, message.length()));
        fileMapper.update(null, new LambdaUpdateWrapper<PointCloudFile>()
                .eq(PointCloudFile::getId, fileId)
                .set(PointCloudFile::getStatus, "FAILED")
                .set(PointCloudFile::getErrorMsg, trimmed)
                .set(PointCloudFile::getUpdatedAt, TimeUtil.now()));
    }
}
