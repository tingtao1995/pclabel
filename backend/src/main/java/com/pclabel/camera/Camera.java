package com.pclabel.camera;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("camera")
public class Camera {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String sequenceId;
    private String name;
    private Integer sortOrder;
    private String intrinsics;
    private String extrinsics;
    private String distortion;
    private Integer imageWidth;
    private Integer imageHeight;
    private String source;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updatedAt;
}
