package com.pclabel.annotation;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pclabel.audit.AuditService;
import com.pclabel.common.BizException;
import com.pclabel.common.SecurityUtils;
import com.pclabel.common.TimeUtil;
import com.pclabel.dataset.SequenceContext;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class TrackService {
    private static final Set<String> STATUSES = Set.of("ACTIVE", "OCCLUDED", "LOST", "DONE");
    private static final int MAX_GENERATED_FRAMES = 500;

    private final ObjectTrackMapper trackMapper;
    private final AnnotationMapper annotationMapper;
    private final AnnotationHistoryMapper historyMapper;
    private final PointCloudFileMapper fileMapper;
    private final LabelService labelService;
    private final SequenceService sequenceService;
    private final ProjectAccess access;
    private final LockService lockService;
    private final AuditService auditService;
    private final TrackConverter converter;
    private final ObjectMapper objectMapper;

    public List<TrackVo> list(String sequenceId) {
        sequenceService.requireSequence(sequenceId);
        return trackMapper.listBySequence(sequenceId).stream().map(converter::toVo).toList();
    }

    public TrackVo get(String trackId) {
        ObjectTrack track = requireTrack(trackId);
        access.requireMember(track.getProjectId());
        return converter.toVo(trackMapper.findRow(trackId));
    }

    public void refreshRange(String trackId) {
        recalcRange(trackId);
    }

    public TrackVo create(String sequenceId, TrackRequest req) {
        SequenceContext ctx = sequenceService.requireSequence(sequenceId);
        access.requireAnnotator(ctx.projectId());
        LabelResolution label = labelService.resolveForAnnotation(ctx.projectId(), req.labelClassId());
        validateRange(req.startFrame(), req.endFrame());
        lockService.assertUnlocked(LockService.TYPE_SEQUENCE, sequenceId);

        ObjectTrack track = new ObjectTrack();
        track.setProjectId(ctx.projectId());
        track.setSequenceId(sequenceId);
        track.setLabelClassId(req.labelClassId());
        track.setLabelPath(label.node().getPath());
        track.setLabelDisplayPath(label.node().getDisplayPath());
        track.setSchemeVersion(label.scheme().getVersion());
        track.setStartFrame(req.startFrame());
        track.setEndFrame(req.endFrame());
        track.setStatus(validateStatus(req.status()));
        track.setSource(StringUtils.hasText(req.source()) ? req.source().trim() : "MANUAL");
        track.setAttributes(labelService.validateAndFillAttributes(label, req.attributes()));
        track.setCreatedBy(SecurityUtils.currentUserId());
        track.setDeleted(false);
        trackMapper.insert(track);
        auditService.log("CREATE", "TRACK", track.getId(), Map.of("sequenceId", sequenceId));
        return get(track.getId());
    }

    public TrackVo update(String trackId, TrackUpdateRequest req) {
        ObjectTrack track = requireTrack(trackId);
        access.requireAnnotator(track.getProjectId());
        lockService.assertUnlocked(LockService.TYPE_SEQUENCE, track.getSequenceId());

        LabelResolution newLabel = null;
        if (req.labelClassId() != null && !req.labelClassId().equals(track.getLabelClassId())) {
            newLabel = labelService.resolveForAnnotation(track.getProjectId(), req.labelClassId());
            track.setLabelClassId(req.labelClassId());
            track.setLabelPath(newLabel.node().getPath());
            track.setLabelDisplayPath(newLabel.node().getDisplayPath());
            track.setSchemeVersion(newLabel.scheme().getVersion());
            annotationMapper.update(null, new LambdaUpdateWrapper<Annotation>()
                    .eq(Annotation::getTrackId, trackId)
                    .eq(Annotation::getDeleted, false)
                    .set(Annotation::getLabelClassId, req.labelClassId())
                    .set(Annotation::getLabelPath, newLabel.node().getPath())
                    .set(Annotation::getLabelDisplayPath, newLabel.node().getDisplayPath())
                    .set(Annotation::getSchemeVersion, newLabel.scheme().getVersion())
                    .set(Annotation::getUpdatedAt, TimeUtil.now()));
        }
        if (req.startFrame() != null) {
            track.setStartFrame(req.startFrame());
        }
        if (req.endFrame() != null) {
            track.setEndFrame(req.endFrame());
        }
        validateRange(track.getStartFrame(), track.getEndFrame());
        if (req.status() != null) {
            track.setStatus(validateStatus(req.status()));
        }
        if (req.attributes() != null) {
            LabelResolution attributeLabel = newLabel != null ? newLabel
                    : labelService.resolveExisting(track.getProjectId(), track.getLabelClassId());
            track.setAttributes(labelService.validateAndFillAttributes(attributeLabel, req.attributes()));
        }
        trackMapper.updateById(track);
        auditService.log("UPDATE", "TRACK", trackId, null);
        return converter.toVo(trackMapper.findRow(trackId));
    }

    @Transactional
    public void delete(String trackId) {
        ObjectTrack track = requireTrack(trackId);
        access.requireAnnotator(track.getProjectId());
        lockService.assertUnlocked(LockService.TYPE_SEQUENCE, track.getSequenceId());
        annotationMapper.update(null, new LambdaUpdateWrapper<Annotation>()
                .eq(Annotation::getTrackId, trackId)
                .eq(Annotation::getDeleted, false)
                .set(Annotation::getDeleted, true)
                .set(Annotation::getUpdatedAt, TimeUtil.now()));
        track.setDeleted(true);
        trackMapper.updateById(track);
        auditService.log("DELETE", "TRACK", trackId, null);
    }

    @Transactional
    public List<AnnotationVo> writeFrames(String trackId, TrackFramesRequest req) {
        ObjectTrack track = requireTrack(trackId);
        access.requireAnnotator(track.getProjectId());
        lockService.assertUnlocked(LockService.TYPE_SEQUENCE, track.getSequenceId());
        boolean overwrite = req.overwrite() == null || req.overwrite();
        Set<Integer> seen = new HashSet<>();
        List<AnnotationVo> result = new ArrayList<>();
        for (TrackFrame frame : req.frames()) {
            if (!seen.add(frame.frameIndex())) {
                throw new BizException("帧 " + frame.frameIndex() + " 重复提交");
            }
            BoxGeometry.validate("BOX", frame.data());
            PointCloudFile file = requireFrameFile(track.getSequenceId(), frame.frameIndex());
            Annotation existing = findTrackAnnotation(trackId, file.getId());
            if (existing != null && !overwrite) {
                result.add(AnnotationVo.from(existing));
                continue;
            }
            Annotation saved = upsert(track, file, frame.data(),
                    frame.isKeyframe() != null && frame.isKeyframe(), overwrite);
            result.add(AnnotationVo.from(saved));
        }
        recalcRange(trackId);
        auditService.log("WRITE_FRAMES", "TRACK", trackId, Map.of("count", req.frames().size()));
        return result;
    }

    @Transactional
    public List<AnnotationVo> propagate(String trackId, PropagateRequest req) {
        ObjectTrack track = requireTrack(trackId);
        access.requireAnnotator(track.getProjectId());
        lockService.assertUnlocked(LockService.TYPE_SEQUENCE, track.getSequenceId());
        int from = req.fromFrame() != null ? req.fromFrame() : track.getEndFrame();
        int to = req.toFrame() != null ? req.toFrame() : from + 1;
        if (to <= from) {
            throw new BizException("传播目标帧必须大于起始帧");
        }
        if (to - from > MAX_GENERATED_FRAMES) {
            throw new BizException("单次传播帧数不能超过 " + MAX_GENERATED_FRAMES);
        }
        boolean overwrite = req.overwrite() != null && req.overwrite();
        boolean keyframe = req.keyframe() != null && req.keyframe();

        Annotation base = findByFrame(trackId, from);
        if (base == null) {
            throw BizException.notFound("起始帧 " + from + " 的轨迹标注");
        }
        Annotation previous = findByFrame(trackId, from - 1);
        double[] baseCenter = BoxGeometry.center(base.getData());
        double[] velocity = previous == null ? new double[]{0, 0, 0}
                : subtract(baseCenter, BoxGeometry.center(previous.getData()));
        double yawVelocity = previous == null ? 0
                : BoxGeometry.shortestDelta(BoxGeometry.angle(previous.getData(), "yaw"),
                BoxGeometry.angle(base.getData(), "yaw"));

        double[] center = baseCenter.clone();
        double yaw = BoxGeometry.angle(base.getData(), "yaw");
        Map<String, Object> template = BoxGeometry.copy(base.getData());
        List<AnnotationVo> generated = new ArrayList<>();
        for (int frame = from + 1; frame <= to; frame++) {
            center = new double[]{center[0] + velocity[0], center[1] + velocity[1], center[2] + velocity[2]};
            yaw = BoxGeometry.normalizeAngle(yaw + yawVelocity);
            Map<String, Object> data = BoxGeometry.copy(template);
            data.put("center", BoxGeometry.vectorList(center[0], center[1], center[2]));
            data.put("yaw", yaw);
            PointCloudFile file = requireFrameFile(track.getSequenceId(), frame);
            Annotation existing = findTrackAnnotation(trackId, file.getId());
            if (existing != null && !overwrite) {
                continue;
            }
            Annotation saved = upsert(track, file, data, keyframe, true);
            generated.add(AnnotationVo.from(saved));
        }
        recalcRange(trackId);
        auditService.log("PROPAGATE", "TRACK", trackId, Map.of("from", from, "to", to));
        return generated;
    }

    @Transactional
    public List<AnnotationVo> interpolate(String trackId, InterpolateRequest req) {
        ObjectTrack track = requireTrack(trackId);
        access.requireAnnotator(track.getProjectId());
        lockService.assertUnlocked(LockService.TYPE_SEQUENCE, track.getSequenceId());
        int start = req.startFrame();
        int end = req.endFrame();
        if (end <= start) {
            throw new BizException("结束帧必须大于起始帧");
        }
        if (end - start > MAX_GENERATED_FRAMES) {
            throw new BizException("单次插值帧数不能超过 " + MAX_GENERATED_FRAMES);
        }
        boolean overwrite = req.overwrite() != null && req.overwrite();
        Annotation startAnnotation = findByFrame(trackId, start);
        Annotation endAnnotation = findByFrame(trackId, end);
        if (startAnnotation == null || endAnnotation == null) {
            throw new BizException("起始帧与结束帧都必须有关键标注");
        }
        List<AnnotationVo> generated = new ArrayList<>();
        for (int frame = start + 1; frame < end; frame++) {
            PointCloudFile file = findFrameFile(track.getSequenceId(), frame);
            if (file == null) {
                continue;
            }
            Annotation existing = findTrackAnnotation(trackId, file.getId());
            if (existing != null && !overwrite) {
                continue;
            }
            double t = (double) (frame - start) / (double) (end - start);
            Map<String, Object> data = BoxGeometry.interpolate(startAnnotation.getData(),
                    endAnnotation.getData(), t);
            Annotation saved = upsert(track, file, data, false, true);
            generated.add(AnnotationVo.from(saved));
        }
        recalcRange(trackId);
        auditService.log("INTERPOLATE", "TRACK", trackId, Map.of("start", start, "end", end));
        return generated;
    }

    public Map<String, Object> validate(String trackId, Double maxJump) {
        ObjectTrack track = requireTrack(trackId);
        access.requireMember(track.getProjectId());
        double jumpLimit = maxJump == null || maxJump <= 0 ? 5.0 : maxJump;
        List<Annotation> list = annotationMapper.selectList(new LambdaQueryWrapper<Annotation>()
                .eq(Annotation::getTrackId, trackId)
                .eq(Annotation::getDeleted, false)
                .orderByAsc(Annotation::getFrameIndex));
        List<Map<String, Object>> warnings = new ArrayList<>();
        if (list.isEmpty()) {
            warnings.add(warning(null, "EMPTY", "轨迹没有任何标注"));
        }
        for (int i = 1; i < list.size(); i++) {
            Annotation prev = list.get(i - 1);
            Annotation curr = list.get(i);
            int gap = curr.getFrameIndex() - prev.getFrameIndex();
            if (gap <= 0) {
                warnings.add(warning(curr.getFrameIndex(), "DUPLICATE", "同一帧存在重复标注"));
                continue;
            }
            if (gap > 1) {
                warnings.add(warning(curr.getFrameIndex(), "GAP", "帧 " + prev.getFrameIndex() + " 与 "
                        + curr.getFrameIndex() + " 之间存在缺帧"));
            }
            double[] a = BoxGeometry.center(prev.getData());
            double[] b = BoxGeometry.center(curr.getData());
            double distance = Math.sqrt(Math.pow(a[0] - b[0], 2) + Math.pow(a[1] - b[1], 2)
                    + Math.pow(a[2] - b[2], 2));
            if (distance > jumpLimit * Math.max(1, gap)) {
                warnings.add(warning(curr.getFrameIndex(), "JUMP",
                        String.format("位移跳变 %.2fm 超过阈值 %.2fm", distance, jumpLimit)));
            }
            double yawDelta = Math.abs(BoxGeometry.shortestDelta(
                    BoxGeometry.angle(prev.getData(), "yaw"), BoxGeometry.angle(curr.getData(), "yaw")));
            if (yawDelta > Math.PI / 2) {
                warnings.add(warning(curr.getFrameIndex(), "YAW",
                        String.format("朝向跳变 %.0f°", Math.toDegrees(yawDelta))));
            }
            double[] s0 = BoxGeometry.size(prev.getData());
            double[] s1 = BoxGeometry.size(curr.getData());
            for (int k = 0; k < 3; k++) {
                if (s0[k] > 0 && Math.abs(s1[k] - s0[k]) / s0[k] > 0.5) {
                    warnings.add(warning(curr.getFrameIndex(), "SIZE", "尺寸变化超过 50%"));
                    break;
                }
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("trackId", trackId);
        result.put("annotationCount", list.size());
        result.put("ok", warnings.isEmpty());
        result.put("warnings", warnings);
        return result;
    }

    private Map<String, Object> warning(Integer frameIndex, String type, String message) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("frameIndex", frameIndex);
        item.put("type", type);
        item.put("message", message);
        return item;
    }

    private Annotation upsert(ObjectTrack track, PointCloudFile file, Map<String, Object> data,
                              boolean keyframe, boolean overwrite) {
        String userId = SecurityUtils.currentUserId();
        Annotation existing = findTrackAnnotation(track.getId(), file.getId());
        if (existing != null) {
            if (!overwrite) {
                return existing;
            }
            existing.setData(data);
            existing.setIsKeyframe(keyframe);
            existing.setLabelClassId(track.getLabelClassId());
            existing.setLabelPath(track.getLabelPath());
            existing.setLabelDisplayPath(track.getLabelDisplayPath());
            existing.setSchemeVersion(track.getSchemeVersion());
            existing.setUpdatedBy(userId);
            int rows = annotationMapper.updateById(existing);
            if (rows == 0) {
                throw BizException.conflict("标注版本冲突，请刷新后重试");
            }
            history(existing, "UPDATE", userId);
            return existing;
        }
        Annotation annotation = new Annotation();
        annotation.setProjectId(track.getProjectId());
        annotation.setFileId(file.getId());
        annotation.setSequenceId(track.getSequenceId());
        annotation.setFrameIndex(file.getFrameIndex());
        annotation.setType("BOX");
        annotation.setLabelClassId(track.getLabelClassId());
        annotation.setLabelPath(track.getLabelPath());
        annotation.setLabelDisplayPath(track.getLabelDisplayPath());
        annotation.setSchemeVersion(track.getSchemeVersion());
        annotation.setTrackId(track.getId());
        annotation.setIsKeyframe(keyframe);
        annotation.setData(data);
        annotation.setSource("MANUAL");
        annotation.setVersion(0);
        annotation.setCreatedBy(userId);
        annotation.setUpdatedBy(userId);
        annotation.setDeleted(false);
        annotationMapper.insert(annotation);
        history(annotation, "CREATE", userId);
        return annotation;
    }

    private void history(Annotation annotation, String action, String userId) {
        try {
            AnnotationHistory history = new AnnotationHistory();
            history.setAnnotationId(annotation.getId());
            history.setAction(action);
            history.setSnapshot(objectMapper.writeValueAsString(AnnotationVo.from(annotation)));
            history.setOperatorId(userId);
            historyMapper.insert(history);
        } catch (Exception ignored) {
        }
    }

    private void recalcRange(String trackId) {
        List<Annotation> list = annotationMapper.selectList(new LambdaQueryWrapper<Annotation>()
                .select(Annotation::getFrameIndex)
                .eq(Annotation::getTrackId, trackId)
                .eq(Annotation::getDeleted, false));
        if (list.isEmpty()) {
            return;
        }
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (Annotation a : list) {
            if (a.getFrameIndex() == null) {
                continue;
            }
            min = Math.min(min, a.getFrameIndex());
            max = Math.max(max, a.getFrameIndex());
        }
        if (min == Integer.MAX_VALUE) {
            return;
        }
        trackMapper.update(null, new LambdaUpdateWrapper<ObjectTrack>()
                .eq(ObjectTrack::getId, trackId)
                .set(ObjectTrack::getStartFrame, min)
                .set(ObjectTrack::getEndFrame, max)
                .set(ObjectTrack::getUpdatedAt, TimeUtil.now()));
    }

    private Annotation findByFrame(String trackId, int frameIndex) {
        return annotationMapper.selectOne(new LambdaQueryWrapper<Annotation>()
                .eq(Annotation::getTrackId, trackId)
                .eq(Annotation::getFrameIndex, frameIndex)
                .eq(Annotation::getDeleted, false)
                .last("LIMIT 1"));
    }

    private Annotation findTrackAnnotation(String trackId, String fileId) {
        return annotationMapper.selectOne(new LambdaQueryWrapper<Annotation>()
                .eq(Annotation::getTrackId, trackId)
                .eq(Annotation::getFileId, fileId)
                .eq(Annotation::getDeleted, false)
                .last("LIMIT 1"));
    }

    public PointCloudFile requireFrameFile(String sequenceId, Integer frameIndex) {
        PointCloudFile file = findFrameFile(sequenceId, frameIndex);
        if (file == null) {
            throw BizException.notFound("帧 " + frameIndex);
        }
        if (!"READY".equals(file.getStatus())) {
            throw BizException.conflict("帧 " + frameIndex + " 尚未完成转换");
        }
        return file;
    }

    private PointCloudFile findFrameFile(String sequenceId, Integer frameIndex) {
        return fileMapper.selectOne(new LambdaQueryWrapper<PointCloudFile>()
                .eq(PointCloudFile::getSequenceId, sequenceId)
                .eq(PointCloudFile::getFrameIndex, frameIndex)
                .eq(PointCloudFile::getDeleted, false)
                .last("LIMIT 1"));
    }

    private ObjectTrack requireTrack(String trackId) {
        ObjectTrack track = trackMapper.selectById(trackId);
        if (track == null || Boolean.TRUE.equals(track.getDeleted())) {
            throw BizException.notFound("轨迹");
        }
        return track;
    }

    private String validateStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return "ACTIVE";
        }
        String upper = status.trim().toUpperCase();
        if (!STATUSES.contains(upper)) {
            throw new BizException("轨迹状态只能为 ACTIVE、OCCLUDED、LOST 或 DONE");
        }
        return upper;
    }

    private void validateRange(Integer start, Integer end) {
        if (start == null || end == null) {
            throw new BizException("轨迹起止帧不能为空");
        }
        if (start < 0 || end < 0) {
            throw new BizException("帧号不能为负数");
        }
        if (start > end) {
            throw new BizException("起始帧不能大于结束帧");
        }
    }

    private static double[] subtract(double[] a, double[] b) {
        return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }
}
