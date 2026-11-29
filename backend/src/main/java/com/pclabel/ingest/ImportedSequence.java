package com.pclabel.ingest;

import java.util.List;

public record ImportedSequence(String sequenceId, String sequenceName, int frameCount, int cameraCount,
                               int imageCount, int skippedImages, List<String> warnings) {
}
