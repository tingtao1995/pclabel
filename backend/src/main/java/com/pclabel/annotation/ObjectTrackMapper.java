package com.pclabel.annotation;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ObjectTrackMapper extends BaseMapper<ObjectTrack> {

    @Select("""
            SELECT t.id, t.project_id AS projectId, t.sequence_id AS sequenceId,
                   t.label_class_id AS labelClassId,
                   COALESCE(t.label_display_path, l.display_path, l.name) AS labelName,
                   t.label_path AS labelPath, t.label_display_path AS labelDisplayPath,
                   t.scheme_version AS schemeVersion,
                   COALESCE(l.color, '#8E8E93') AS color,
                   t.start_frame AS startFrame, t.end_frame AS endFrame, t.status, t.source,
                   t.attributes, t.created_by AS createdBy, t.created_at AS createdAt,
                   t.updated_at AS updatedAt,
                   (SELECT COUNT(*) FROM annotation a WHERE a.track_id = t.id AND a.deleted = 0) AS frameCount
            FROM object_track t LEFT JOIN label_class l ON l.id = t.label_class_id
            WHERE t.sequence_id = #{sequenceId} AND t.deleted = 0
            ORDER BY t.id
            """)
    List<TrackRow> listBySequence(@Param("sequenceId") String sequenceId);

    @Select("""
            SELECT t.id, t.project_id AS projectId, t.sequence_id AS sequenceId,
                   t.label_class_id AS labelClassId,
                   COALESCE(t.label_display_path, l.display_path, l.name) AS labelName,
                   t.label_path AS labelPath, t.label_display_path AS labelDisplayPath,
                   t.scheme_version AS schemeVersion,
                   COALESCE(l.color, '#8E8E93') AS color,
                   t.start_frame AS startFrame, t.end_frame AS endFrame, t.status, t.source,
                   t.attributes, t.created_by AS createdBy, t.created_at AS createdAt,
                   t.updated_at AS updatedAt,
                   (SELECT COUNT(*) FROM annotation a WHERE a.track_id = t.id AND a.deleted = 0) AS frameCount
            FROM object_track t LEFT JOIN label_class l ON l.id = t.label_class_id
            WHERE t.id = #{id} AND t.deleted = 0
            """)
    TrackRow findRow(@Param("id") String id);
}
