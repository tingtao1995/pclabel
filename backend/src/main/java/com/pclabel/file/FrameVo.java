package com.pclabel.file;

public record FrameVo(String fileId, Integer frameIndex, String name, String status, Long pointCount,
                      String thumbnailUrl, String bbox, int annotationCount, int keyframeCount,
                      int trackCount) {
}
