package com.pclabel.dataset;

public record SequenceVo(String id, String datasetId, String projectId, String datasetName, String name,
                         Integer frameCount, Double fps, Integer startFrameIndex, Boolean hasImage,
                         Boolean hasCalibration, String description, String createdAt, String taskStatus) {
}
