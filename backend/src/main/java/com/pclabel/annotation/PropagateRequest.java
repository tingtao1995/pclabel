package com.pclabel.annotation;

public record PropagateRequest(Integer fromFrame, Integer toFrame, Boolean overwrite, Boolean keyframe) {
}
