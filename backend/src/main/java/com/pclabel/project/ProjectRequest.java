package com.pclabel.project;

import jakarta.validation.constraints.NotBlank;

public record ProjectRequest(@NotBlank String name, String description, Integer status) {
}
