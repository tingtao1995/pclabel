package com.pclabel.project;

import jakarta.validation.constraints.NotBlank;

public record LabelNodeRequest(String parentId, String code, @NotBlank String name, String englishName,
                               String color, Boolean inheritColor, String icon, String shapeType,
                               Boolean allowAnnotate, String attributeSchema, String geometrySchema,
                               String exportName, String hotkey, String description, Integer sortOrder,
                               Boolean enabled) {
}
