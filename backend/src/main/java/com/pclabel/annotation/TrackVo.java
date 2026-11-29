package com.pclabel.annotation;

import java.util.Map;

public record TrackVo(String id, String projectId, String sequenceId, String labelClassId, String labelName,
                      String labelPath, String labelDisplayPath, Integer schemeVersion,
                      String color, Integer startFrame, Integer endFrame, String status, String source,
                      Map<String, Object> attributes, String createdBy, String createdAt, String updatedAt,
                      int frameCount) {
}
