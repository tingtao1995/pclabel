package com.pclabel.dataset;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("sequence")
public class Sequence {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String datasetId;
    private String name;
    private Integer frameCount;
    private Double fps;
    private Integer startFrameIndex;
    private Boolean hasImage;
    private Boolean hasCalibration;
    private String description;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
}
