package com.pclabel.project;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

public record LabelSchemeRequest(String name, List<String> levelNames, Boolean leafOnly,
                                 Boolean requireFullDepth, Boolean allowEarlyLeaf, Boolean unknownEnabled,
                                 String unknownNodeId, String geometryCheck, Integer maxNodes,
                                 Boolean lockSchemeWhenTaskActive, Boolean defaultAttributesRequired,
                                 Integer version) {
}
