package com.pclabel.annotation;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("annotation_task")
public class AnnotationTask {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String projectId;
    private String fileId;
    private String sequenceId;
    private Integer frameStart;
    private Integer frameEnd;
    private String assigneeId;
    private String reviewerId;
    private String status;
    private Integer priority;
    private String instruction;
    private String dueAt;
    private String submittedAt;
    private String reviewedAt;
    private String createdBy;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updatedAt;
}
