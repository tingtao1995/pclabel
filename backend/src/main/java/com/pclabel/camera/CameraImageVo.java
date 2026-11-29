package com.pclabel.camera;

public record CameraImageVo(String id, Integer frameIndex, String originalName, Integer width,
                            Integer height, String updatedAt) {
}
