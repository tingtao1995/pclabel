package com.pclabel.camera;

import com.fasterxml.jackson.databind.JsonNode;

public record CameraVo(String id, String sequenceId, String name, Integer sortOrder, String source,
                       JsonNode intrinsics, JsonNode extrinsics, JsonNode distortion,
                       Integer imageWidth, Integer imageHeight, boolean calibrated, long imageCount,
                       String createdAt) {
}
