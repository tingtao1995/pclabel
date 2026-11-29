package com.pclabel.annotation;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("review_record")
public class ReviewRecord {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String taskId;
    private String reviewerId;
    private String result;
    private String comment;
    private String detail;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
}
