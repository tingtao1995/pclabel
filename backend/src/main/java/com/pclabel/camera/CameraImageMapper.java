package com.pclabel.camera;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface CameraImageMapper extends BaseMapper<CameraImage> {

    @Select("SELECT * FROM camera_image WHERE camera_id = #{cameraId} AND frame_index = #{frameIndex}")
    CameraImage findByCameraAndFrame(@Param("cameraId") String cameraId, @Param("frameIndex") Integer frameIndex);

    @Select("SELECT * FROM camera_image WHERE sequence_id = #{sequenceId} AND frame_index = #{frameIndex}")
    List<CameraImage> listByFrame(@Param("sequenceId") String sequenceId, @Param("frameIndex") Integer frameIndex);

    @Select("SELECT COUNT(*) FROM camera_image WHERE camera_id = #{cameraId}")
    long countByCamera(@Param("cameraId") String cameraId);

    @Select("SELECT COUNT(*) FROM camera_image WHERE sequence_id = #{sequenceId}")
    long countBySequence(@Param("sequenceId") String sequenceId);

    @Delete("DELETE FROM camera_image WHERE camera_id = #{cameraId}")
    int deleteByCamera(@Param("cameraId") String cameraId);

    @Delete("DELETE FROM camera_image WHERE sequence_id = #{sequenceId}")
    int deleteBySequence(@Param("sequenceId") String sequenceId);
}
