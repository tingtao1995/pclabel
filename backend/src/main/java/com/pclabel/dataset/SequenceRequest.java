package com.pclabel.dataset;

import jakarta.validation.constraints.NotBlank;

public record SequenceRequest(@NotBlank String name, Double fps, Integer startFrameIndex, String description) {
}
