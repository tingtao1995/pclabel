package com.pclabel.annotation;

import java.util.List;

public record BatchSaveResult(List<AnnotationVo> saved, List<String> deleted) {
}
