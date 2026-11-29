package com.pclabel.dataset;

import jakarta.validation.constraints.NotBlank;

public record DatasetRequest(@NotBlank String name, String type, String description) {
}
