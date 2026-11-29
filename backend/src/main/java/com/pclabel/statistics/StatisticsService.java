package com.pclabel.statistics;

import com.pclabel.common.TimeUtil;
import com.pclabel.project.ProjectAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class StatisticsService {
    private final StatisticsMapper mapper;
    private final ProjectAccess access;

    public Map<String, Object> project(String projectId) {
        access.requireMember(projectId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("projectId", projectId);
        result.put("fileStatus", mapper.fileStatus(projectId));
        result.put("taskStatus", mapper.taskStatus(projectId));
        result.put("labelCounts", mapper.labelCounts(projectId));
        result.put("annotationTotals", mapper.annotationTotals(projectId));
        result.put("trackStats", mapper.trackStats(projectId));
        result.put("dailySubmissions", mapper.dailySubmissions(projectId));
        result.put("memberWorkload", mapper.memberWorkload(projectId));
        result.put("sequences", mapper.sequenceStats(projectId));
        result.put("generatedAt", TimeUtil.now());
        return result;
    }
}
