package com.pclabel.annotation;

import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record TrackFrame(@NotNull Integer frameIndex, Boolean isKeyframe, @NotNull Map<String, Object> data) {
}
