package com.pclabel.project;

public record LabelResolution(LabelClass node, LabelScheme scheme, java.util.Map<String, Object> attributeSchema,
                              String geometrySchema, String geometryCheck) {
}
