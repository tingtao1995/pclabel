package com.pclabel.annotation;

import jakarta.validation.constraints.NotNull;

public record InterpolateRequest(@NotNull Integer startFrame, @NotNull Integer endFrame, Boolean overwrite) {
}
