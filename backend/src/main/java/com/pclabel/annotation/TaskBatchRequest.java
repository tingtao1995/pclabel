package com.pclabel.annotation;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public record TaskBatchRequest(@NotNull String projectId, List<String> fileIds, String sequenceId,
                               Integer frameStart, Integer frameEnd, String assigneeId, String reviewerId,
                               Integer priority, String instruction, String dueAt) {
}
