package com.pclabel.annotation;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface AnnotationHistoryMapper extends BaseMapper<AnnotationHistory> {

    @Select("""
            SELECT h.id, h.annotation_id AS annotationId, h.action, h.snapshot,
                   h.operator_id AS operatorId, h.created_at AS createdAt
            FROM annotation_history h
            JOIN annotation a ON a.id = h.annotation_id
            WHERE a.file_id = #{fileId}
            ORDER BY h.id DESC
            LIMIT 500
            """)
    List<AnnotationHistory> listByFile(@Param("fileId") String fileId);

    @Select("""
            <script>
            SELECT h.action, h.operator_id AS operatorId, h.created_at AS createdAt
            FROM annotation_history h
            JOIN annotation a ON a.id = h.annotation_id
            WHERE h.operator_id = #{operatorId}
              AND h.created_at &gt;= #{since}
            <if test="fileId != null"> AND a.file_id = #{fileId} </if>
            <if test="fileId == null and sequenceId != null">
              AND a.sequence_id = #{sequenceId}
              <if test="frameStart != null"> AND a.frame_index &gt;= #{frameStart} </if>
              <if test="frameEnd != null"> AND a.frame_index &lt;= #{frameEnd} </if>
            </if>
            ORDER BY h.created_at ASC
            </script>
            """)
    List<AnnotationHistory> listTaskActivity(@Param("fileId") String fileId,
                                             @Param("sequenceId") String sequenceId,
                                             @Param("frameStart") Integer frameStart,
                                             @Param("frameEnd") Integer frameEnd,
                                             @Param("operatorId") String operatorId,
                                             @Param("since") String since);
}
