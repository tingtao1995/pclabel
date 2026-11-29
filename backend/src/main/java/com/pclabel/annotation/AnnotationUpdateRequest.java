package com.pclabel.annotation;

import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record AnnotationUpdateRequest(@NotNull Integer version, Map<String, Object> data, Boolean isKeyframe,
                                      String labelClassId, Double confidence) {
}
