package com.pclabel.project;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ProjectMemberMapper extends BaseMapper<ProjectMember> {

    @Select("""
            SELECT m.user_id AS userId, u.username AS username, u.nickname AS nickname,
                   u.system_role AS systemRole, m.project_role AS projectRole, m.created_at AS createdAt
            FROM project_member m JOIN sys_user u ON u.id = m.user_id
            WHERE m.project_id = #{projectId}
            ORDER BY m.created_at
            """)
    List<MemberVo> listMembers(@Param("projectId") String projectId);
}
