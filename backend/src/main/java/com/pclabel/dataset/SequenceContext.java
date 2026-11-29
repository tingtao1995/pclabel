package com.pclabel.dataset;

public record SequenceContext(Sequence sequence, Dataset dataset) {
    public String projectId() {
        return dataset.getProjectId();
    }
}
