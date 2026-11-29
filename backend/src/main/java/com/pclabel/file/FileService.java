package com.pclabel.file;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pclabel.audit.AuditService;
import com.pclabel.common.BizException;
import com.pclabel.common.PageResult;
import com.pclabel.common.TimeUtil;
import com.pclabel.convert.ConversionService;
import com.pclabel.convert.SourceCloudService;
import com.pclabel.dataset.Dataset;
import com.pclabel.dataset.DatasetMapper;
import com.pclabel.dataset.SequenceContext;
import com.pclabel.dataset.SequenceService;
import com.pclabel.job.AsyncJob;
import com.pclabel.job.JobService;
import com.pclabel.project.ProjectAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FileService {
    private static final long MAX_THUMBNAIL_BYTES = 5L * 1024 * 1024;

    private final PointCloudFileMapper fileMapper;
    private final DatasetMapper datasetMapper;
    private final SequenceService sequenceService;
    private final ProjectAccess access;
    private final LocalStorageService storage;
    private final JobService jobService;
    private final ConversionService conversionService;
    private final SourceCloudService sourceCloud;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public PageResult<FileVo> list(String projectId, String datasetId, String sequenceId, String status,
                                   String keyword, int page, int size) {
        String resolvedProjectId = resolveProjectId(projectId, datasetId, sequenceId);
        access.requireMember(resolvedProjectId);
        LambdaQueryWrapper<PointCloudFile> query = new LambdaQueryWrapper<PointCloudFile>()
                .eq(PointCloudFile::getProjectId, resolvedProjectId)
                .eq(PointCloudFile::getDeleted, false);
        if (datasetId != null) {
            query.eq(PointCloudFile::getDatasetId, datasetId);
        }
        if (sequenceId != null) {
            query.eq(PointCloudFile::getSequenceId, sequenceId);
        }
        if (StringUtils.hasText(status)) {
            query.eq(PointCloudFile::getStatus, status.trim());
        }
        if (StringUtils.hasText(keyword)) {
            String value = keyword.trim();
            query.and(w -> w.like(PointCloudFile::getName, value)
                    .or().like(PointCloudFile::getOriginalName, value));
        }
        query.orderByDesc(PointCloudFile::getCreatedAt)
                .orderByAsc(PointCloudFile::getFrameIndex)
                .orderByAsc(PointCloudFile::getName);
        Page<PointCloudFile> result = fileMapper.selectPage(new Page<>(Math.max(1, page), Math.max(1, Math.min(size, 200))), query);
        List<FileVo> list = result.getRecords().stream().map(FileVo::from).toList();
        return PageResult.of(result.getTotal(), list);
    }

    public FileVo get(String fileId) {
        return FileVo.from(requireFile(fileId));
    }

    public void delete(String fileId) {
        PointCloudFile file = requireFileManager(fileId);
        fileMapper.update(null, new LambdaUpdateWrapper<PointCloudFile>()
                .eq(PointCloudFile::getId, fileId)
                .set(PointCloudFile::getDeleted, true)
                .set(PointCloudFile::getUpdatedAt, TimeUtil.now()));
        if (file.getSequenceId() != null) {
            sequenceService.refreshFrameCount(file.getSequenceId());
        }
        auditService.log("DELETE", "FILE", fileId, Map.of("name", file.getName()));
    }

    public Map<String, Object> meta(String fileId) {
        PointCloudFile file = requireFile(fileId);
        file = ensureConverted(file);
        if (!"READY".equals(file.getStatus()) || !StringUtils.hasText(file.getPotreePath())) {
            throw new BizException("文件尚未完成转换");
        }
        Path metadataFile = storage.resolve(file.getPotreePath()).resolve("metadata.json");
        if (!Files.isRegularFile(metadataFile)) {
            throw BizException.notFound("点云元数据");
        }
        try {
            Map<String, Object> metadata = objectMapper.readValue(metadataFile.toFile(),
                    new TypeReference<LinkedHashMap<String, Object>>() {
                    });
            metadata.put("fileId", file.getId());
            metadata.put("name", file.getName());
            metadata.put("sequenceId", file.getSequenceId());
            metadata.put("frameIndex", file.getFrameIndex());
            metadata.put("thumbnailUrl", file.getThumbnailPath() == null
                    ? null : "/api/files/" + file.getId() + "/thumbnail");
            metadata.put("baseUrl", "/api/files/" + file.getId() + "/points");
            return metadata;
        } catch (IOException e) {
            throw new BizException("读取点云元数据失败: " + e.getMessage());
        }
    }

    public Resource points(String fileId, String level) {
        PointCloudFile file = requireFile(fileId);
        file = ensureConverted(file);
        if (!"READY".equals(file.getStatus()) || !StringUtils.hasText(file.getPotreePath())) {
            throw new BizException("文件尚未完成转换");
        }
        Path dir = storage.resolve(file.getPotreePath());
        String fileName = levelFileName(dir, level);
        Path target = dir.resolve(fileName).normalize();
        if (!target.startsWith(dir) || !Files.isRegularFile(target)) {
            throw BizException.notFound("点云数据");
        }
        return new FileSystemResource(target);
    }

    public Resource thumbnail(String fileId) {
        PointCloudFile file = requireFile(fileId);
        if (!StringUtils.hasText(file.getThumbnailPath())) {
            throw BizException.notFound("缩略图");
        }
        Path path = storage.resolve(file.getThumbnailPath());
        if (!Files.isRegularFile(path)) {
            throw BizException.notFound("缩略图");
        }
        return new FileSystemResource(path);
    }

    public void uploadThumbnail(String fileId, MultipartFile part) {
        PointCloudFile file = requireFile(fileId);
        if (part == null || part.isEmpty()) {
            throw new BizException("缩略图内容为空");
        }
        if (part.getSize() > MAX_THUMBNAIL_BYTES) {
            throw new BizException("缩略图不能超过 5MB");
        }
        Path target = storage.thumbnailPath(file.getProjectId(), file.getDatasetId(), file.getId());
        try {
            Files.createDirectories(target.getParent());
            try (InputStream is = part.getInputStream()) {
                Files.copy(is, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new BizException("保存缩略图失败: " + e.getMessage());
        }
        fileMapper.update(null, new LambdaUpdateWrapper<PointCloudFile>()
                .eq(PointCloudFile::getId, fileId)
                .set(PointCloudFile::getThumbnailPath, storage.relative(target))
                .set(PointCloudFile::getUpdatedAt, TimeUtil.now()));
    }

    public Resource download(String fileId) {
        PointCloudFile file = requireFile(fileId);
        if (!StringUtils.hasText(file.getRawPath())) {
            throw BizException.notFound("原始文件");
        }
        Path path = storage.resolveStored(file.getRawPath());
        if (!Files.isRegularFile(path)) {
            throw BizException.notFound("原始文件");
        }
        return new FileSystemResource(path);
    }

    public Map<String, Object> downloadUrl(String fileId) {
        PointCloudFile file = requireFile(fileId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("url", "/api/files/" + file.getId() + "/download");
        result.put("fileName", file.getOriginalName() == null ? file.getName() : file.getOriginalName());
        result.put("size", file.getSizeBytes());
        return result;
    }

    public AsyncJob job(String fileId) {
        requireFile(fileId);
        AsyncJob job = jobService.latest("FILE", fileId);
        if (job == null) {
            throw BizException.notFound("处理任务");
        }
        return job;
    }

    public AsyncJob reprocess(String fileId) {
        PointCloudFile file = requireFileManager(fileId);
        if ("PROCESSING".equals(file.getStatus())) {
            throw BizException.conflict("文件正在处理中");
        }
        if (!StringUtils.hasText(file.getRawPath())) {
            throw BizException.conflict("原始文件不存在，无法重新转换");
        }
        Path raw = storage.resolveStored(file.getRawPath());
        if (!Files.isRegularFile(raw)) {
            throw BizException.conflict("原始文件不存在，无法重新转换");
        }
        fileMapper.update(null, new LambdaUpdateWrapper<PointCloudFile>()
                .eq(PointCloudFile::getId, fileId)
                .set(PointCloudFile::getStatus, "UPLOADED")
                .set(PointCloudFile::getErrorMsg, null)
                .set(PointCloudFile::getUpdatedAt, TimeUtil.now()));
        AsyncJob job = jobService.create("FILE_PROCESS", "FILE", fileId, file.getUploadedBy());
        conversionService.processAsync(fileId, job.getId());
        auditService.log("REPROCESS", "FILE", fileId, null);
        return job;
    }

    public List<FileVo> neighbors(String fileId, int count) {
        PointCloudFile file = requireFile(fileId);
        if (file.getSequenceId() == null || file.getFrameIndex() == null) {
            return List.of();
        }
        int span = Math.max(1, Math.min(count, 5));
        List<PointCloudFile> files = fileMapper.listSequenceRange(file.getSequenceId(),
                file.getFrameIndex() - span, file.getFrameIndex() + span);
        return files.stream()
                .filter(f -> !f.getId().equals(fileId))
                .map(FileVo::from)
                .toList();
    }

    public List<FrameVo> frames(String sequenceId, Integer start, Integer end) {
        sequenceService.requireSequence(sequenceId);
        if (start != null && end != null && start > end) {
            throw new BizException("起始帧号不能大于结束帧号");
        }
        return fileMapper.listFrames(sequenceId, start, end).stream()
                .map(f -> new FrameVo(f.fileId(), f.frameIndex(), f.name(), f.status(), f.pointCount(),
                        f.thumbnailUrl() == null ? null : "/api/files/" + f.fileId() + "/thumbnail",
                        f.bbox(), f.annotationCount(), f.keyframeCount(), f.trackCount()))
                .toList();
    }

    public FrameRange frameRange(String sequenceId) {
        sequenceService.requireSequence(sequenceId);
        FrameRange range = fileMapper.frameRange(sequenceId);
        return range == null ? new FrameRange(null, null, 0) : range;
    }

    private PointCloudFile ensureConverted(PointCloudFile file) {
        if (SourceCloudService.ready(file)) {
            return file;
        }
        boolean external = "SOURCE".equals(file.getStatus())
                || (StringUtils.hasText(file.getRawPath()) && Path.of(file.getRawPath()).isAbsolute());
        if (!external) {
            return file;
        }
        return sourceCloud.ensureReady(file);
    }

    private PointCloudFile requireFile(String fileId) {
        PointCloudFile file = fileMapper.selectById(fileId);
        if (file == null || Boolean.TRUE.equals(file.getDeleted())) {
            throw BizException.notFound("文件");
        }
        access.requireMember(file.getProjectId());
        return file;
    }

    private PointCloudFile requireFileManager(String fileId) {
        PointCloudFile file = fileMapper.selectById(fileId);
        if (file == null || Boolean.TRUE.equals(file.getDeleted())) {
            throw BizException.notFound("文件");
        }
        access.requireManager(file.getProjectId());
        return file;
    }

    private String resolveProjectId(String projectId, String datasetId, String sequenceId) {
        if (projectId != null) {
            return projectId;
        }
        if (sequenceId != null) {
            SequenceContext ctx = sequenceService.requireSequence(sequenceId);
            return ctx.projectId();
        }
        if (datasetId != null) {
            Dataset dataset = datasetMapper.selectById(datasetId);
            if (dataset == null || Boolean.TRUE.equals(dataset.getDeleted())) {
                throw BizException.notFound("数据集");
            }
            return dataset.getProjectId();
        }
        throw new BizException("缺少项目参数");
    }

    private String levelFileName(Path dir, String level) {
        Path metadataFile = dir.resolve("metadata.json");
        if (!Files.isRegularFile(metadataFile)) {
            throw BizException.notFound("点云元数据");
        }
        try {
            Map<String, Object> metadata = objectMapper.readValue(metadataFile.toFile(),
                    new TypeReference<LinkedHashMap<String, Object>>() {
                    });
            Object levels = metadata.get("levels");
            if (!(levels instanceof List<?> list) || list.isEmpty()) {
                throw BizException.notFound("点云层级");
            }
            String wanted = StringUtils.hasText(level) ? level.trim() : "preview";
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    Object name = map.get("name");
                    Object file = map.get("file");
                    if (file instanceof String fileName && wanted.equals(String.valueOf(name))) {
                        return fileName;
                    }
                }
            }
            Object file = ((Map<?, ?>) list.get(list.size() - 1)).get("file");
            if (file instanceof String fileName) {
                return fileName;
            }
            throw BizException.notFound("点云层级");
        } catch (IOException e) {
            throw new BizException("读取点云元数据失败: " + e.getMessage());
        }
    }
}
