package com.pclabel.camera;

import com.fasterxml.jackson.databind.JsonNode;

public record CameraFrameViewVo(String cameraId, String name, boolean calibrated, JsonNode intrinsics,
                                JsonNode extrinsics, JsonNode distortion, Integer imageWidth,
                                Integer imageHeight, CameraImageVo image) {
}
