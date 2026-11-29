package com.pclabel.annotation;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record BatchChange(@NotBlank String op, String fileId, String id, Integer version, String taskId,
                          String type, String labelClassId, String trackId, Boolean isKeyframe,
                          Map<String, Object> data, String source, Double confidence) {
}
