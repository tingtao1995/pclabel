package com.pclabel.dataset;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CalibrationMapper extends BaseMapper<Calibration> {

    @Select("SELECT * FROM calibration WHERE sequence_id = #{sequenceId}")
    Calibration findBySequenceId(@Param("sequenceId") String sequenceId);
}
