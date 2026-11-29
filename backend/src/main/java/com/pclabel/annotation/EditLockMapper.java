package com.pclabel.annotation;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface EditLockMapper {

    @Select("""
            SELECT resource_type AS resourceType, resource_id AS resourceId, user_id AS userId,
                   expire_at AS expireAt, updated_at AS updatedAt
            FROM edit_lock WHERE resource_type = #{type} AND resource_id = #{id}
            """)
    EditLock find(@Param("type") String type, @Param("id") String id);

    @Insert("""
            INSERT INTO edit_lock(resource_type, resource_id, user_id, expire_at, updated_at)
            VALUES (#{type}, #{id}, #{userId}, #{expireAt}, datetime('now'))
            ON CONFLICT(resource_type, resource_id) DO UPDATE SET
              user_id = excluded.user_id,
              expire_at = excluded.expire_at,
              updated_at = excluded.updated_at
            """)
    int upsert(@Param("type") String type, @Param("id") String id, @Param("userId") String userId,
               @Param("expireAt") String expireAt);

    @Delete("DELETE FROM edit_lock WHERE resource_type = #{type} AND resource_id = #{id}")
    int delete(@Param("type") String type, @Param("id") String id);

    @Delete("""
            DELETE FROM edit_lock
            WHERE resource_type = #{type} AND resource_id = #{id} AND user_id = #{userId}
            """)
    int deleteOwned(@Param("type") String type, @Param("id") String id, @Param("userId") String userId);
}
