package com.pclabel.camera;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("camera_image")
public class CameraImage {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String cameraId;
    private String sequenceId;
    private Integer frameIndex;
    private String path;
    private String originalName;
    private Integer width;
    private Integer height;
    private Long sizeBytes;
    private String source;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updatedAt;
}
