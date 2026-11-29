package com.pclabel.annotation;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("annotation_history")
public class AnnotationHistory {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String annotationId;
    private String action;
    private String snapshot;
    private String operatorId;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
}
