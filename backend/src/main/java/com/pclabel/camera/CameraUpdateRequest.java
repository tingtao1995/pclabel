package com.pclabel.camera;

public record CameraUpdateRequest(String name, Integer sortOrder, Object intrinsics, Object extrinsics,
                                  Object distortion, Integer imageWidth, Integer imageHeight) {
}
