package com.pclabel.export;

import com.pclabel.job.AsyncJob;

public record ExportJobVo(String id, String status, Integer progress, String message, String resultPath,
                          String downloadUrl, String createdBy, String createdAt, String finishedAt) {
    public static ExportJobVo from(AsyncJob job) {
        return new ExportJobVo(job.getId(), job.getStatus(), job.getProgress(), job.getMessage(),
                job.getResultPath(),
                "SUCCESS".equals(job.getStatus()) ? "/api/exports/" + job.getId() + "/download" : null,
                job.getCreatedBy(), job.getCreatedAt(), job.getFinishedAt());
    }
}
