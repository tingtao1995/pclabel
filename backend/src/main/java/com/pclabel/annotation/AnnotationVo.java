package com.pclabel.annotation;

import java.util.List;
import java.util.Map;

public record AnnotationVo(String id, String projectId, String taskId, String fileId, String sequenceId,
                           Integer frameIndex, String type, String labelClassId, String trackId,
                           Boolean isKeyframe, Map<String, Object> data, String source, Double confidence,
                           String labelPath, String labelDisplayPath, Integer schemeVersion,
                           Integer version, String createdBy, String updatedBy, String createdAt, String updatedAt) {
    public static AnnotationVo from(Annotation a) {
        return new AnnotationVo(a.getId(), a.getProjectId(), a.getTaskId(), a.getFileId(), a.getSequenceId(),
                a.getFrameIndex(), a.getType(), a.getLabelClassId(), a.getTrackId(), a.getIsKeyframe(),
                a.getData(), a.getSource(), a.getConfidence(), a.getLabelPath(), a.getLabelDisplayPath(),
                a.getSchemeVersion(), a.getVersion(), a.getCreatedBy(),
                a.getUpdatedBy(), a.getCreatedAt(), a.getUpdatedAt());
    }

    public static List<AnnotationVo> from(List<Annotation> list) {
        return list.stream().map(AnnotationVo::from).toList();
    }
}
