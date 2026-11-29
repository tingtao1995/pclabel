package com.pclabel.dataset;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("calibration")
public class Calibration {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String datasetId;
    private String sequenceId;
    private String intrinsics;
    private String extrinsics;
    private String distortion;
    private Integer imageWidth;
    private Integer imageHeight;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
}
