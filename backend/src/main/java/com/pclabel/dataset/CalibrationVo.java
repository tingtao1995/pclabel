package com.pclabel.dataset;

import com.fasterxml.jackson.databind.JsonNode;

public record CalibrationVo(String id, String datasetId, String sequenceId, JsonNode intrinsics,
                            JsonNode extrinsics, JsonNode distortion, Integer imageWidth,
                            Integer imageHeight, String createdAt) {
}
