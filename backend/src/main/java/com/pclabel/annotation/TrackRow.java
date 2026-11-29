package com.pclabel.annotation;

public record TrackRow(String id, String projectId, String sequenceId, String labelClassId, String labelName,
                       String labelPath, String labelDisplayPath, Integer schemeVersion,
                       String color, Integer startFrame, Integer endFrame, String status, String source,
                       String attributes, String createdBy, String createdAt, String updatedAt, int frameCount) {
}
