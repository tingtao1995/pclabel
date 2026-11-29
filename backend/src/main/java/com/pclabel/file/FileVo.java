package com.pclabel.file;

public record FileVo(String id, String projectId, String datasetId, String name, String originalName,
                     String format, String sequenceId, Integer frameIndex, Long sizeBytes, Long pointCount,
                     Boolean hasRgb, Boolean hasIntensity, Boolean hasClassification, String bbox,
                     String status, String errorMsg, String thumbnailUrl, String createdAt, String updatedAt) {
    public static FileVo from(PointCloudFile f) {
        return new FileVo(f.getId(), f.getProjectId(), f.getDatasetId(), f.getName(), f.getOriginalName(),
                f.getFormat(), f.getSequenceId(), f.getFrameIndex(), f.getSizeBytes(), f.getPointCount(),
                f.getHasRgb(), f.getHasIntensity(), f.getHasClassification(), f.getBbox(),
                f.getStatus(), f.getErrorMsg(),
                f.getThumbnailPath() == null ? null : "/api/files/" + f.getId() + "/thumbnail",
                f.getCreatedAt(), f.getUpdatedAt());
    }
}
