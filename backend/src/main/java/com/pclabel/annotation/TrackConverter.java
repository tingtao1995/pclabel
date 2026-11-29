package com.pclabel.annotation;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class TrackConverter {
    private final ObjectMapper objectMapper;

    public TrackVo toVo(TrackRow row) {
        return new TrackVo(row.id(), row.projectId(), row.sequenceId(), row.labelClassId(), row.labelName(),
                row.labelPath(), row.labelDisplayPath(), row.schemeVersion(),
                row.color(), row.startFrame(), row.endFrame(), row.status(), row.source(),
                parseAttributes(row.attributes()), row.createdBy(), row.createdAt(), row.updatedAt(),
                row.frameCount());
    }

    private Map<String, Object> parseAttributes(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }
}
