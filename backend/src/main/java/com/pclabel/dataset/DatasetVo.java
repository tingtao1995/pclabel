package com.pclabel.dataset;

public record DatasetVo(String id, String projectId, String name, String type, String description,
                        String createdAt, long fileCount, long sequenceCount) {
}
