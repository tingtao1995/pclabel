package com.pclabel.ingest;

import jakarta.validation.constraints.NotBlank;

public record ServerImportRequest(@NotBlank String path, Double fps) {
}
