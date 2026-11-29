package com.pclabel.annotation;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pclabel.common.BizException;
import com.pclabel.common.SecurityUtils;
import com.pclabel.common.TimeUtil;
import com.pclabel.dataset.SequenceService;
import com.pclabel.file.PointCloudFile;
import com.pclabel.file.PointCloudFileMapper;
import com.pclabel.project.LabelResolution;
import com.pclabel.project.LabelService;
import com.pclabel.project.ProjectAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AnnotationService {
    private static final Set<String> TYPES = Set.of("BOX", "SEGMENT", "POLYGON", "IMAGE_BOX");
    private static final int MAX_BATCH_CHANGES = 500;

    private final AnnotationMapper annotationMapper;
    private final AnnotationHistoryMapper historyMapper;
    private final TaskMapper taskMapper;
    private final PointCloudFileMapper fileMapper;
    private final LabelService labelService;
    private final ObjectTrackMapper trackMapper;
    private final SequenceService sequenceService;
    private final ProjectAccess access;
    private final LockService lockService;
    private final TrackService trackService;
    private final ObjectMapper objectMapper;

    public List<AnnotationVo> listByFile(String fileId) {
        requireFile(fileId);
        return AnnotationVo.from(annotationMapper.selectList(new LambdaQueryWrapper<Annotation>()
                .eq(Annotation::getFileId, fileId)
                .eq(Annotation::getDeleted, false)
                .orderByAsc(Annotation::getCreatedAt)
                .orderByAsc(Annotation::getId)));
    }

    public SequenceAnnotationsVo sequenceAnnotations(String sequenceId, Integer frameStart, Integer frameEnd) {
        sequenceService.requireSequence(sequenceId);
        if (frameStart != null && frameEnd != null && frameStart > frameEnd) {
            throw new BizException("起始帧不能大于结束帧");
        }
        LambdaQueryWrapper<Annotation> query = new LambdaQueryWrapper<Annotation>()
                .eq(Annotation::getSequenceId, sequenceId)
                .eq(Annotation::getDeleted, false)
                .orderByAsc(Annotation::getFrameIndex)
                .orderByAsc(Annotation::getCreatedAt)
                .orderByAsc(Annotation::getId);
        if (frameStart != null) {
            query.ge(Annotation::getFrameIndex, frameStart);
        }
        if (frameEnd != null) {
            query.le(Annotation::getFrameIndex, frameEnd);
        }
        return new SequenceAnnotationsVo(AnnotationVo.from(annotationMapper.selectList(query)),
                trackService.list(sequenceId));
    }

    public AnnotationVo create(String fileId, AnnotationRequest req) {
        PointCloudFile file = requireFileForWrite(fileId);
        String type = normalizeType(req.type());
        LabelResolution label = labelService.resolveForAnnotation(file.getProjectId(), req.labelClassId());
        BoxGeometry.validate(type, req.data());
        labelService.checkGeometry(label, req.data());
        validateTask(req.taskId(), file);

        ObjectTrack track = null;
        if (req.trackId() != null) {
            track = requireTrackForFile(req.trackId(), file);
            if (!track.getLabelClassId().equals(label.node().getId())) {
                throw new BizException("轨迹标注的类别必须与轨迹类别一致");
            }
            if (findTrackAnnotation(track.getId(), fileId) != null) {
                throw BizException.conflict("该轨迹在当前帧已存在标注");
            }
        }

        Annotation annotation = new Annotation();
        annotation.setProjectId(file.getProjectId());
        annotation.setTaskId(req.taskId());
        annotation.setFileId(file.getId());
        annotation.setSequenceId(file.getSequenceId());
        annotation.setFrameIndex(file.getFrameIndex());
        annotation.setType(type);
        annotation.setLabelClassId(label.node().getId());
        annotation.setLabelPath(label.node().getPath());
        annotation.setLabelDisplayPath(label.node().getDisplayPath());
        annotation.setSchemeVersion(label.scheme().getVersion());
        annotation.setTrackId(req.trackId());
        annotation.setIsKeyframe(Boolean.TRUE.equals(req.isKeyframe()));
        annotation.setData(req.data());
        annotation.setSource(StringUtils.hasText(req.source()) ? req.source().trim() : "MANUAL");
        annotation.setConfidence(req.confidence());
        annotation.setVersion(0);
        annotation.setCreatedBy(SecurityUtils.currentUserId());
        annotation.setUpdatedBy(SecurityUtils.currentUserId());
        annotation.setDeleted(false);
        annotationMapper.insert(annotation);
        history(annotation, "CREATE");
        if (track != null) {
            trackService.refreshRange(track.getId());
        }
        return AnnotationVo.from(annotation);
    }

    public AnnotationVo update(String annotationId, AnnotationUpdateRequest req) {
        Annotation annotation = requireAnnotation(annotationId);
        PointCloudFile file = requireFileForWrite(annotation.getFileId());
        if (!req.version().equals(annotation.getVersion())) {
            throw BizException.conflict("标注已被他人修改，请刷新后重试");
        }
        LabelResolution newLabel = null;
        if (req.labelClassId() != null) {
            if (annotation.getTrackId() != null) {
                ObjectTrack track = requireTrack(annotation.getTrackId());
                if (!track.getLabelClassId().equals(req.labelClassId())) {
                    throw new BizException("轨迹标注的类别需在轨迹上修改");
                }
            } else if (!req.labelClassId().equals(annotation.getLabelClassId())) {
                newLabel = labelService.resolveForAnnotation(file.getProjectId(), req.labelClassId());
                annotation.setLabelClassId(req.labelClassId());
                annotation.setLabelPath(newLabel.node().getPath());
                annotation.setLabelDisplayPath(newLabel.node().getDisplayPath());
                annotation.setSchemeVersion(newLabel.scheme().getVersion());
            }
        }
        if (req.data() != null) {
            BoxGeometry.validate(annotation.getType(), req.data());
            LabelResolution geometry = newLabel != null ? newLabel
                    : labelService.resolveExisting(annotation.getProjectId(), annotation.getLabelClassId());
            labelService.checkGeometry(geometry, req.data());
            annotation.setData(req.data());
        }
        if (req.isKeyframe() != null) {
            annotation.setIsKeyframe(req.isKeyframe());
        }
        if (req.confidence() != null) {
            annotation.setConfidence(req.confidence());
        }
        annotation.setUpdatedBy(SecurityUtils.currentUserId());
        int rows = annotationMapper.updateById(annotation);
        if (rows == 0) {
            throw BizException.conflict("标注已被他人修改，请刷新后重试");
        }
        history(annotation, "UPDATE");
        return AnnotationVo.from(annotation);
    }

    public void delete(String annotationId, Integer version) {
        Annotation annotation = requireAnnotation(annotationId);
        requireFileForWrite(annotation.getFileId());
        if (version == null || !version.equals(annotation.getVersion())) {
            throw BizException.conflict("标注已被他人修改，请刷新后重试");
        }
        int rows = annotationMapper.update(null, new LambdaUpdateWrapper<Annotation>()
                .eq(Annotation::getId, annotationId)
                .eq(Annotation::getVersion, version)
                .eq(Annotation::getDeleted, false)
                .set(Annotation::getDeleted, true)
                .set(Annotation::getVersion, version + 1)
                .set(Annotation::getUpdatedBy, SecurityUtils.currentUserId())
                .set(Annotation::getUpdatedAt, TimeUtil.now()));
        if (rows == 0) {
            throw BizException.conflict("标注已被他人修改，请刷新后重试");
        }
        history(annotation, "DELETE");
        if (annotation.getTrackId() != null) {
            trackService.refreshRange(annotation.getTrackId());
        }
    }

    @Transactional
    public BatchSaveResult batchSave(String pathFileId, BatchAnnotationRequest req) {
        if (pathFileId != null) {
            requireFileForWrite(pathFileId);
        }
        if (req.changes().size() > MAX_BATCH_CHANGES) {
            throw new BizException("单次批量保存不能超过 " + MAX_BATCH_CHANGES + " 项");
        }
        List<AnnotationVo> saved = new ArrayList<>();
        List<String> deleted = new ArrayList<>();
        for (BatchChange change : req.changes()) {
            String op = change.op().trim().toLowerCase(Locale.ROOT);
            switch (op) {
                case "create" -> {
                    String fileId = change.fileId() != null ? change.fileId() : pathFileId;
                    if (fileId == null) {
                        throw new BizException("新增标注缺少文件 ID");
                    }
                    if (change.labelClassId() == null || change.data() == null) {
                        throw new BizException("新增标注缺少类别或几何数据");
                    }
                    saved.add(create(fileId, new AnnotationRequest(change.taskId(), change.type(),
                            change.labelClassId(), change.trackId(), change.isKeyframe(), change.data(),
                            change.source(), change.confidence())));
                }
                case "update" -> {
                    if (change.id() == null || change.version() == null) {
                        throw new BizException("更新标注缺少 ID 或版本号");
                    }
                    saved.add(update(change.id(), new AnnotationUpdateRequest(change.version(), change.data(),
                            change.isKeyframe(), change.labelClassId(), change.confidence())));
                }
                case "delete" -> {
                    if (change.id() == null || change.version() == null) {
                        throw new BizException("删除标注缺少 ID 或版本号");
                    }
                    delete(change.id(), change.version());
                    deleted.add(change.id());
                }
                default -> throw new BizException("不支持的操作: " + change.op());
            }
        }
        return new BatchSaveResult(saved, deleted);
    }

    public List<AnnotationHistory> history(String fileId) {
        requireFile(fileId);
        return historyMapper.listByFile(fileId);
    }

    private PointCloudFile requireFile(String fileId) {
        PointCloudFile file = fileMapper.selectById(fileId);
        if (file == null || Boolean.TRUE.equals(file.getDeleted())) {
            throw BizException.notFound("文件");
        }
        access.requireMember(file.getProjectId());
        return file;
    }

    private PointCloudFile requireFileForWrite(String fileId) {
        PointCloudFile file = requireFile(fileId);
        access.requireAnnotator(file.getProjectId());
        if (!"READY".equals(file.getStatus())) {
            throw BizException.conflict("文件尚未完成转换，无法标注");
        }
        if (file.getSequenceId() != null) {
            lockService.assertUnlocked(LockService.TYPE_SEQUENCE, file.getSequenceId());
        }
        lockService.assertUnlocked(LockService.TYPE_FILE, file.getId());
        return file;
    }

    private Annotation requireAnnotation(String annotationId) {
        Annotation annotation = annotationMapper.selectById(annotationId);
        if (annotation == null || Boolean.TRUE.equals(annotation.getDeleted())) {
            throw BizException.notFound("标注");
        }
        access.requireMember(annotation.getProjectId());
        return annotation;
    }

    private ObjectTrack requireTrackForFile(String trackId, PointCloudFile file) {
        ObjectTrack track = requireTrack(trackId);
        if (!track.getProjectId().equals(file.getProjectId())) {
            throw new BizException("轨迹与文件不属于同一项目");
        }
        if (file.getSequenceId() == null || !track.getSequenceId().equals(file.getSequenceId())) {
            throw new BizException("轨迹与文件不属于同一序列");
        }
        return track;
    }

    private ObjectTrack requireTrack(String trackId) {
        ObjectTrack track = trackMapper.selectById(trackId);
        if (track == null || Boolean.TRUE.equals(track.getDeleted())) {
            throw BizException.notFound("轨迹");
        }
        return track;
    }

    private Annotation findTrackAnnotation(String trackId, String fileId) {
        return annotationMapper.selectOne(new LambdaQueryWrapper<Annotation>()
                .eq(Annotation::getTrackId, trackId)
                .eq(Annotation::getFileId, fileId)
                .eq(Annotation::getDeleted, false)
                .last("LIMIT 1"));
    }

    private void validateTask(String taskId, PointCloudFile file) {
        if (taskId == null) {
            return;
        }
        AnnotationTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw BizException.notFound("任务");
        }
        if (!task.getProjectId().equals(file.getProjectId())) {
            throw new BizException("任务与文件不属于同一项目");
        }
        if (task.getFileId() != null && !task.getFileId().equals(file.getId())) {
            throw new BizException("任务与文件不匹配");
        }
        if (task.getSequenceId() != null && (file.getSequenceId() == null
                || !task.getSequenceId().equals(file.getSequenceId()))) {
            throw new BizException("任务与序列不匹配");
        }
        if ("APPROVED".equals(task.getStatus())) {
            throw BizException.conflict("任务已审核通过，标注只读");
        }
    }

    private void history(Annotation annotation, String action) {
        try {
            AnnotationHistory entry = new AnnotationHistory();
            entry.setAnnotationId(annotation.getId());
            entry.setAction(action);
            entry.setSnapshot(objectMapper.writeValueAsString(AnnotationVo.from(annotation)));
            entry.setOperatorId(SecurityUtils.currentUserId());
            historyMapper.insert(entry);
        } catch (Exception ignored) {
        }
    }

    private String normalizeType(String type) {
        String value = StringUtils.hasText(type) ? type.trim().toUpperCase(Locale.ROOT) : "BOX";
        if (!TYPES.contains(value)) {
            throw new BizException("不支持的标注类型: " + type);
        }
        return value;
    }
}
