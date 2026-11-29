package com.pclabel.annotation;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.Data;

import java.util.Map;

@Data
@TableName(value = "object_track", autoResultMap = true)
public class ObjectTrack {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String projectId;
    private String sequenceId;
    private String labelClassId;
    private Integer startFrame;
    private Integer endFrame;
    private String status;
    private String source;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> attributes;
    private String labelPath;
    private String labelDisplayPath;
    private Integer schemeVersion;
    private String createdBy;
    private Boolean deleted;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updatedAt;
}
