package com.pclabel.audit;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("sys_audit_log")
public class SysAuditLog {
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    private String userId;
    private String action;
    private String targetType;
    private String targetId;
    private String detail;
    private String ip;
    @TableField(fill = FieldFill.INSERT)
    private String createdAt;
}
