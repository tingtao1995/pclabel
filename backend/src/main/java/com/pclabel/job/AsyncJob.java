package com.pclabel.job;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("async_job")
public class AsyncJob {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String type;
    private String bizType;
    private String bizId;
    private String status;
    private Integer progress;
    private String message;
    private String resultPath;
    private String createdBy;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
    private String finishedAt;
}
