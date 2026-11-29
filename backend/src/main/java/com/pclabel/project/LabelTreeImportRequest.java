package com.pclabel.project;

import java.util.List;

public record LabelTreeImportRequest(String mode, List<LabelNodeImport> nodes) {

    public record LabelNodeImport(String code, String name, String englishName, String color, String exportName,
                                  String hotkey, String attributeSchema, String geometrySchema,
                                  Boolean allowAnnotate, List<LabelNodeImport> children) {
    }
}
