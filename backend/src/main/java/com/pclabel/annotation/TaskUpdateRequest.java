package com.pclabel.annotation;

public record TaskUpdateRequest(String assigneeId, String reviewerId, Integer priority, String instruction,
                                String dueAt) {
}
