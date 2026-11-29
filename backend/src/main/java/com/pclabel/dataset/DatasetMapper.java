package com.pclabel.dataset;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface DatasetMapper extends BaseMapper<Dataset> {

    @Select("""
            SELECT d.id, d.project_id AS projectId, d.name, d.type, d.description,
                   d.created_at AS createdAt,
                   (SELECT COUNT(*) FROM point_cloud_file f WHERE f.dataset_id = d.id AND f.deleted = 0) AS fileCount,
                   (SELECT COUNT(*) FROM sequence s WHERE s.dataset_id = d.id) AS sequenceCount
            FROM dataset d
            WHERE d.project_id = #{projectId} AND d.deleted = 0
            ORDER BY d.id DESC
            """)
    List<DatasetVo> listByProject(@Param("projectId") String projectId);

    @Select("SELECT COUNT(*) FROM point_cloud_file WHERE dataset_id = #{datasetId} AND deleted = 0")
    long countFiles(@Param("datasetId") String datasetId);

    @Select("SELECT COUNT(*) FROM sequence WHERE dataset_id = #{datasetId}")
    long countSequences(@Param("datasetId") String datasetId);
}
