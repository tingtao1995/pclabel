package com.pclabel.export;

import com.pclabel.common.BizException;
import com.pclabel.common.SecurityUtils;
import com.pclabel.dataset.Dataset;
import com.pclabel.dataset.DatasetMapper;
import com.pclabel.dataset.Sequence;
import com.pclabel.dataset.SequenceMapper;
import com.pclabel.file.LocalStorageService;
import com.pclabel.file.PointCloudFile;
import com.pclabel.file.PointCloudFileMapper;
import com.pclabel.job.AsyncJob;
import com.pclabel.job.JobService;
import com.pclabel.project.ProjectAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ExportService {
    private static final Set<String> SCOPES = Set.of("FILE", "SEQUENCE", "DATASET", "PROJECT");
    private static final Set<String> FORMATS = Set.of("JSON", "KITTI_OBJECT", "KITTI_TRACKING");

    private final ProjectAccess access;
    private final PointCloudFileMapper fileMapper;
    private final DatasetMapper datasetMapper;
    private final SequenceMapper sequenceMapper;
    private final JobService jobService;
    private final LocalStorageService storage;

    public ExportStart start(ExportRequest req) {
        access.requireManager(req.projectId());
        access.getProject(req.projectId());
        String scope = req.scope().trim().toUpperCase();
        if (!SCOPES.contains(scope)) {
            throw new BizException("导出范围只能为 FILE、SEQUENCE、DATASET 或 PROJECT");
        }
        String format = StringUtils.hasText(req.format()) ? req.format().trim().toUpperCase() : "JSON";
        if (!FORMATS.contains(format)) {
            throw new BizException("导出格式只能为 JSON、KITTI_OBJECT 或 KITTI_TRACKING");
        }
        String targetId = resolveTarget(scope, req.targetId(), req.projectId());
        AsyncJob job = jobService.create("EXPORT", scope, targetId, SecurityUtils.currentUserId());
        return new ExportStart(job, new ExportSpec(req.projectId(), scope, targetId, format));
    }

    public ExportJobVo get(String jobId) {
        AsyncJob job = jobService.get(jobId);
        requireAccess(job);
        return ExportJobVo.from(job);
    }

    public Resource download(String jobId) {
        AsyncJob job = jobService.get(jobId);
        requireAccess(job);
        if (!"SUCCESS".equals(job.getStatus()) || !StringUtils.hasText(job.getResultPath())) {
            throw new BizException("导出文件尚未生成");
        }
        Path path = storage.resolve(job.getResultPath());
        if (!Files.isRegularFile(path)) {
            throw BizException.notFound("导出文件");
        }
        return new FileSystemResource(path);
    }

    public String downloadName(String jobId) {
        return "pclabel_export_" + jobId + ".zip";
    }

    private String resolveTarget(String scope, String targetId, String projectId) {
        switch (scope) {
            case "FILE" -> {
                PointCloudFile file = fileMapper.selectById(targetId);
                if (file == null || Boolean.TRUE.equals(file.getDeleted())) {
                    throw BizException.notFound("文件");
                }
                if (!file.getProjectId().equals(projectId)) {
                    throw new BizException("文件不属于该项目");
                }
            }
            case "SEQUENCE" -> {
                Sequence sequence = sequenceMapper.selectById(targetId);
                if (sequence == null) {
                    throw BizException.notFound("序列");
                }
                Dataset dataset = datasetMapper.selectById(sequence.getDatasetId());
                if (dataset == null || Boolean.TRUE.equals(dataset.getDeleted())
                        || !dataset.getProjectId().equals(projectId)) {
                    throw BizException.notFound("序列");
                }
            }
            case "DATASET" -> {
                Dataset dataset = datasetMapper.selectById(targetId);
                if (dataset == null || Boolean.TRUE.equals(dataset.getDeleted())
                        || !dataset.getProjectId().equals(projectId)) {
                    throw BizException.notFound("数据集");
                }
            }
            default -> {
                return projectId;
            }
        }
        return targetId;
    }

    private void requireAccess(AsyncJob job) {
        String userId = SecurityUtils.currentUserId();
        if (userId.equals(job.getCreatedBy()) || SecurityUtils.isAdmin()) {
            return;
        }
        String projectId = resolveProject(job.getBizType(), job.getBizId());
        if (projectId == null) {
            throw BizException.forbidden("无权查看该导出任务");
        }
        access.requireManager(projectId);
    }

    private String resolveProject(String scope, String targetId) {
        if (scope == null || targetId == null) {
            return null;
        }
        switch (scope) {
            case "PROJECT" -> {
                return targetId;
            }
            case "FILE" -> {
                PointCloudFile file = fileMapper.selectById(targetId);
                return file == null ? null : file.getProjectId();
            }
            case "DATASET" -> {
                Dataset dataset = datasetMapper.selectById(targetId);
                return dataset == null ? null : dataset.getProjectId();
            }
            case "SEQUENCE" -> {
                Sequence sequence = sequenceMapper.selectById(targetId);
                if (sequence == null) {
                    return null;
                }
                Dataset dataset = datasetMapper.selectById(sequence.getDatasetId());
                return dataset == null ? null : dataset.getProjectId();
            }
            default -> {
                return null;
            }
        }
    }
}
