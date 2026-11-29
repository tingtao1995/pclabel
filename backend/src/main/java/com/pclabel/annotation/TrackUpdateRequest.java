package com.pclabel.annotation;

import java.util.Map;

public record TrackUpdateRequest(String labelClassId, Integer startFrame, Integer endFrame,
                                 String status, Map<String, Object> attributes) {
}
