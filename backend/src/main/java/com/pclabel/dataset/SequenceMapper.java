package com.pclabel.dataset;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface SequenceMapper extends BaseMapper<Sequence> {

    String SELECT = """
            SELECT s.id, s.dataset_id AS datasetId, d.project_id AS projectId, d.name AS datasetName,
                   s.name, s.frame_count AS frameCount, s.fps, s.start_frame_index AS startFrameIndex,
                   s.has_image AS hasImage, s.has_calibration AS hasCalibration,
                   s.description, s.created_at AS createdAt,
                   (SELECT t.status FROM annotation_task t
                    WHERE t.sequence_id = s.id
                    ORDER BY t.created_at DESC, t.rowid DESC LIMIT 1) AS taskStatus
            FROM sequence s JOIN dataset d ON d.id = s.dataset_id
            """;

    @Select(SELECT + """
            WHERE s.dataset_id = #{datasetId}
            ORDER BY s.id DESC
            """)
    List<SequenceVo> listByDataset(@Param("datasetId") String datasetId);

    @Select(SELECT + """
            WHERE d.project_id = #{projectId} AND d.deleted = 0
            ORDER BY s.id DESC
            """)
    List<SequenceVo> listByProject(@Param("projectId") String projectId);

    @Select(SELECT + " WHERE s.id = #{id}")
    SequenceVo findVo(@Param("id") String id);

    @Select("SELECT * FROM sequence WHERE dataset_id = #{datasetId} ORDER BY created_at, name")
    List<Sequence> listEntitiesByDataset(@Param("datasetId") String datasetId);

    @Select("""
            SELECT s.* FROM sequence s JOIN dataset d ON d.id = s.dataset_id
            WHERE d.project_id = #{projectId} AND d.deleted = 0 ORDER BY s.id
            """)
    List<Sequence> listEntitiesByProject(@Param("projectId") String projectId);

    @Select("SELECT MAX(frame_index) FROM point_cloud_file WHERE sequence_id = #{sequenceId} AND deleted = 0")
    Integer selectFrameMax(@Param("sequenceId") String sequenceId);

    @Update("""
            UPDATE sequence
            SET frame_count = (SELECT COUNT(*) FROM point_cloud_file
                               WHERE sequence_id = #{sequenceId} AND deleted = 0)
            WHERE id = #{sequenceId}
            """)
    int refreshFrameCount(@Param("sequenceId") String sequenceId);
}
