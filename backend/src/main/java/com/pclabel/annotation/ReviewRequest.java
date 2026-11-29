package com.pclabel.annotation;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record ReviewRequest(@NotBlank String result, String comment, Map<String, Object> detail) {
}
