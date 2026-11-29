package com.pclabel.annotation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record BatchAnnotationRequest(Integer fileVersionHint, @NotEmpty @Valid List<BatchChange> changes) {
}
