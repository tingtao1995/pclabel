package com.pclabel.annotation;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface TaskMapper extends BaseMapper<AnnotationTask> {

    String SELECT = """
            SELECT t.id, t.project_id AS projectId, t.file_id AS fileId, f.name AS fileName,
                   f.frame_index AS frameIndex, t.sequence_id AS sequenceId, s.name AS sequenceName,
                   t.frame_start AS frameStart, t.frame_end AS frameEnd, t.assignee_id AS assigneeId,
                   au.username AS assigneeName, t.reviewer_id AS reviewerId, ru.username AS reviewerName,
                   t.status, t.priority, t.instruction, t.due_at AS dueAt, t.submitted_at AS submittedAt,
                   t.reviewed_at AS reviewedAt, t.created_by AS createdBy, t.created_at AS createdAt,
                   t.updated_at AS updatedAt
            FROM annotation_task t
            LEFT JOIN point_cloud_file f ON f.id = t.file_id
            LEFT JOIN sequence s ON s.id = t.sequence_id
            LEFT JOIN sys_user au ON au.id = t.assignee_id
            LEFT JOIN sys_user ru ON ru.id = t.reviewer_id
            """;

    @Select("""
            <script>
            """ + SELECT + """
            WHERE 1 = 1
            <if test="projectId != null"> AND t.project_id = #{projectId} </if>
            <if test="projectId == null and userId != null">
              AND (t.assignee_id = #{userId} OR t.reviewer_id = #{userId})
            </if>
            <if test="assigneeId != null"> AND t.assignee_id = #{assigneeId} </if>
            <if test="reviewerId != null"> AND t.reviewer_id = #{reviewerId} </if>
            <if test="status != null and status != ''"> AND t.status = #{status} </if>
            ORDER BY t.priority DESC, t.id DESC
            </script>
            """)
    Page<TaskVo> pageTasks(Page<TaskVo> page, @Param("projectId") String projectId,
                           @Param("userId") String userId, @Param("assigneeId") String assigneeId,
                           @Param("reviewerId") String reviewerId, @Param("status") String status);

    @Select(SELECT + " WHERE t.id = #{id}")
    TaskVo findVo(@Param("id") String id);
}
