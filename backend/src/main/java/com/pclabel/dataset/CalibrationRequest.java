package com.pclabel.dataset;

public record CalibrationRequest(Object intrinsics, Object extrinsics, Object distortion,
                                 Integer imageWidth, Integer imageHeight) {
}
