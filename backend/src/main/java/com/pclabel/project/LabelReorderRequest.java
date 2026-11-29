package com.pclabel.project;

import java.util.List;

public record LabelReorderRequest(String parentId, List<String> orderedIds) {
}
