package com.pclabel.export;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ExportRequest(@NotNull String projectId, @NotBlank String scope, @NotNull String targetId,
                            String format) {
}
