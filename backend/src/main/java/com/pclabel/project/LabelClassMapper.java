package com.pclabel.project;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface LabelClassMapper extends BaseMapper<LabelClass> {

    @Select("SELECT COUNT(*) FROM annotation WHERE label_class_id = #{labelId} AND deleted = 0")
    long countAnnotations(@Param("labelId") String labelId);

    @Select("SELECT COUNT(*) FROM object_track WHERE label_class_id = #{labelId} AND deleted = 0")
    long countTracks(@Param("labelId") String labelId);

    @Select("SELECT COUNT(*) FROM annotation WHERE project_id = #{projectId} AND deleted = 0")
    long countAnnotationsByProject(@Param("projectId") String projectId);

    @Select("SELECT COUNT(*) FROM object_track WHERE project_id = #{projectId} AND deleted = 0")
    long countTracksByProject(@Param("projectId") String projectId);
}
