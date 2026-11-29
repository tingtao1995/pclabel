package com.pclabel.audit;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SysAuditLogMapper extends BaseMapper<SysAuditLog> {

    @Select("""
            SELECT id, user_id AS userId, action, target_type AS targetType, target_id AS targetId,
                   detail, ip, created_at AS createdAt
            FROM sys_audit_log
            WHERE target_type = #{targetType} AND target_id = #{targetId}
            ORDER BY created_at ASC, id ASC
            """)
    List<SysAuditLog> listByTarget(@Param("targetType") String targetType, @Param("targetId") String targetId);
}
