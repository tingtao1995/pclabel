package com.pclabel.annotation;

import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record AnnotationRequest(String taskId, String type, @NotNull String labelClassId, String trackId,
                                Boolean isKeyframe, @NotNull Map<String, Object> data, String source,
                                Double confidence) {
}
