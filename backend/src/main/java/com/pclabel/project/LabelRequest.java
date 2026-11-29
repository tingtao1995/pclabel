package com.pclabel.project;

import jakarta.validation.constraints.NotBlank;

public record LabelRequest(@NotBlank String name, String color, String shapeType,
                           String attributeSchema, Integer sortOrder, Boolean enabled) {
}
