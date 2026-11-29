package com.pclabel.annotation;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.Data;

import java.util.Map;

@Data
@TableName(value = "annotation", autoResultMap = true)
public class Annotation {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String projectId;
    private String taskId;
    private String fileId;
    private String sequenceId;
    private Integer frameIndex;
    private String type;
    private String labelClassId;
    private String trackId;
    private Boolean isKeyframe;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> data;
    private byte[] mask;
    private String source;
    private Double confidence;
    private String labelPath;
    private String labelDisplayPath;
    private Integer schemeVersion;
    @Version
    private Integer version;
    private String createdBy;
    private String updatedBy;
    private Boolean deleted;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updatedAt;
}
