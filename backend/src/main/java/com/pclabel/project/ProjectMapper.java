package com.pclabel.project;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ProjectMapper extends BaseMapper<Project> {

    @Select("""
            <script>
            SELECT DISTINCT p.* FROM project p
            LEFT JOIN project_member m ON m.project_id = p.id
            WHERE p.deleted = 0
            <if test="!admin"> AND (p.owner_id = #{uid} OR m.user_id = #{uid}) </if>
            <if test="keyword != null and keyword != ''"> AND p.name LIKE '%' || #{keyword} || '%' </if>
            ORDER BY p.id DESC LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Project> pageForUser(@Param("uid") String uid, @Param("admin") boolean admin,
                              @Param("keyword") String keyword, @Param("limit") int limit,
                              @Param("offset") int offset);

    @Select("""
            <script>
            SELECT COUNT(DISTINCT p.id) FROM project p
            LEFT JOIN project_member m ON m.project_id = p.id
            WHERE p.deleted = 0
            <if test="!admin"> AND (p.owner_id = #{uid} OR m.user_id = #{uid}) </if>
            <if test="keyword != null and keyword != ''"> AND p.name LIKE '%' || #{keyword} || '%' </if>
            </script>
            """)
    long countForUser(@Param("uid") String uid, @Param("admin") boolean admin,
                      @Param("keyword") String keyword);

    @Select("SELECT COUNT(*) FROM project_member WHERE project_id = #{projectId}")
    long countMembers(@Param("projectId") String projectId);
}
