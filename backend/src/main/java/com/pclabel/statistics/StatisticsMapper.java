package com.pclabel.statistics;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface StatisticsMapper {

    @Select("SELECT status, COUNT(*) AS count FROM point_cloud_file " +
            "WHERE project_id = #{projectId} AND deleted = 0 GROUP BY status")
    List<Map<String, Object>> fileStatus(@Param("projectId") String projectId);

    @Select("SELECT status, COUNT(*) AS count FROM annotation_task " +
            "WHERE project_id = #{projectId} GROUP BY status")
    List<Map<String, Object>> taskStatus(@Param("projectId") String projectId);

    @Select("""
            SELECT l.id AS labelClassId, COALESCE(l.display_path, l.name) AS label,
                   COALESCE(l.color, '#8E8E93') AS color, l.level AS level, COUNT(a.id) AS count
            FROM label_class l
            LEFT JOIN annotation a ON a.label_class_id = l.id AND a.deleted = 0
            WHERE l.project_id = #{projectId} AND l.allow_annotate = 1
            GROUP BY l.id, l.display_path, l.name, l.color, l.level
            ORDER BY count DESC, l.display_path
            """)
    List<Map<String, Object>> labelCounts(@Param("projectId") String projectId);

    @Select("""
            SELECT COUNT(*) AS total,
                   COUNT(CASE WHEN is_keyframe = 1 THEN 1 END) AS keyframes,
                   COUNT(DISTINCT file_id) AS files,
                   COUNT(DISTINCT track_id) AS tracks
            FROM annotation
            WHERE project_id = #{projectId} AND deleted = 0
            """)
    Map<String, Object> annotationTotals(@Param("projectId") String projectId);

    @Select("""
            SELECT COUNT(*) AS total, COALESCE(AVG(cnt), 0) AS avgLength
            FROM (
              SELECT t.id, COUNT(a.id) AS cnt
              FROM object_track t
              LEFT JOIN annotation a ON a.track_id = t.id AND a.deleted = 0
              WHERE t.project_id = #{projectId} AND t.deleted = 0
              GROUP BY t.id
            )
            """)
    Map<String, Object> trackStats(@Param("projectId") String projectId);

    @Select("""
            SELECT substr(submitted_at, 1, 10) AS day, COUNT(*) AS count
            FROM annotation_task
            WHERE project_id = #{projectId} AND submitted_at IS NOT NULL
            GROUP BY day
            ORDER BY day
            """)
    List<Map<String, Object>> dailySubmissions(@Param("projectId") String projectId);

    @Select("""
            SELECT u.id AS userId, u.username AS username, u.nickname AS nickname,
                   COUNT(a.id) AS annotations, COUNT(DISTINCT a.file_id) AS files
            FROM annotation a JOIN sys_user u ON u.id = a.created_by
            WHERE a.project_id = #{projectId} AND a.deleted = 0
            GROUP BY u.id, u.username, u.nickname
            ORDER BY annotations DESC
            """)
    List<Map<String, Object>> memberWorkload(@Param("projectId") String projectId);

    @Select("""
            SELECT s.id AS sequenceId, s.name AS name, s.frame_count AS frameCount,
                   (SELECT COUNT(*) FROM point_cloud_file f
                    WHERE f.sequence_id = s.id AND f.deleted = 0) AS fileCount,
                   (SELECT COUNT(DISTINCT a.file_id) FROM annotation a
                    WHERE a.sequence_id = s.id AND a.deleted = 0) AS annotatedFrames,
                   (SELECT COUNT(*) FROM annotation a
                    WHERE a.sequence_id = s.id AND a.deleted = 0 AND a.is_keyframe = 1) AS keyframeCount,
                   (SELECT COUNT(*) FROM object_track t
                    WHERE t.sequence_id = s.id AND t.deleted = 0) AS trackCount
            FROM sequence s JOIN dataset d ON d.id = s.dataset_id
            WHERE d.project_id = #{projectId} AND d.deleted = 0
            ORDER BY s.id
            """)
    List<Map<String, Object>> sequenceStats(@Param("projectId") String projectId);
}
