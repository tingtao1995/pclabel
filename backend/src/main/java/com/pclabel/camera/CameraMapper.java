package com.pclabel.camera;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface CameraMapper extends BaseMapper<Camera> {

    @Select("SELECT * FROM camera WHERE sequence_id = #{sequenceId} ORDER BY sort_order, id")
    List<Camera> listBySequence(@Param("sequenceId") String sequenceId);

    @Select("SELECT * FROM camera WHERE sequence_id = #{sequenceId} AND name = #{name}")
    Camera findByName(@Param("sequenceId") String sequenceId, @Param("name") String name);

    @Delete("DELETE FROM camera WHERE sequence_id = #{sequenceId}")
    int deleteBySequence(@Param("sequenceId") String sequenceId);
}
