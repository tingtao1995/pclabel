package com.pclabel.annotation;

public record TaskVo(String id, String projectId, String fileId, String fileName, Integer frameIndex,
                     String sequenceId, String sequenceName, Integer frameStart, Integer frameEnd,
                     String assigneeId, String assigneeName, String reviewerId, String reviewerName,
                     String status, Integer priority, String instruction, String dueAt,
                     String submittedAt, String reviewedAt, String createdBy, String createdAt,
                     String updatedAt) {
    public static TaskVo from(AnnotationTask t) {
        return new TaskVo(t.getId(), t.getProjectId(), t.getFileId(), null, null, t.getSequenceId(), null,
                t.getFrameStart(), t.getFrameEnd(), t.getAssigneeId(), null, t.getReviewerId(), null,
                t.getStatus(), t.getPriority(), t.getInstruction(), t.getDueAt(), t.getSubmittedAt(),
                t.getReviewedAt(), t.getCreatedBy(), t.getCreatedAt(), t.getUpdatedAt());
    }
}
