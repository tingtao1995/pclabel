package com.pclabel.annotation;

import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record TrackRequest(@NotNull String labelClassId, @NotNull Integer startFrame, @NotNull Integer endFrame,
                           String status, String source, Map<String, Object> attributes) {
}
