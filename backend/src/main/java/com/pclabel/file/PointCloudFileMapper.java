package com.pclabel.file;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface PointCloudFileMapper extends BaseMapper<PointCloudFile> {

    @Select("""
            <script>
            SELECT f.id AS fileId, f.frame_index AS frameIndex, f.name, f.status,
                   f.point_count AS pointCount, f.thumbnail_path AS thumbnailUrl, f.bbox,
                   (SELECT COUNT(*) FROM annotation a WHERE a.file_id = f.id AND a.deleted = 0) AS annotationCount,
                   (SELECT COUNT(*) FROM annotation a WHERE a.file_id = f.id AND a.deleted = 0 AND a.is_keyframe = 1) AS keyframeCount,
                   (SELECT COUNT(DISTINCT a.track_id) FROM annotation a WHERE a.file_id = f.id AND a.deleted = 0 AND a.track_id IS NOT NULL) AS trackCount
            FROM point_cloud_file f
            WHERE f.sequence_id = #{sequenceId} AND f.deleted = 0
            <if test="start != null"> AND f.frame_index &gt;= #{start} </if>
            <if test="end != null"> AND f.frame_index &lt;= #{end} </if>
            ORDER BY f.frame_index
            </script>
            """)
    List<FrameVo> listFrames(@Param("sequenceId") String sequenceId,
                             @Param("start") Integer start,
                             @Param("end") Integer end);

    @Select("""
            SELECT MIN(frame_index) AS minFrame, MAX(frame_index) AS maxFrame, COUNT(*) AS total
            FROM point_cloud_file
            WHERE sequence_id = #{sequenceId} AND deleted = 0
            """)
    FrameRange frameRange(@Param("sequenceId") String sequenceId);

    @Select("""
            SELECT * FROM point_cloud_file
            WHERE project_id = #{projectId} AND md5 = #{md5} AND size_bytes = #{size}
              AND status = 'READY' AND deleted = 0
            ORDER BY created_at DESC LIMIT 1
            """)
    PointCloudFile findReadyByMd5(@Param("projectId") String projectId, @Param("md5") String md5,
                                  @Param("size") Long size);

    @Select("""
            SELECT * FROM point_cloud_file
            WHERE sequence_id = #{sequenceId} AND deleted = 0
              AND frame_index BETWEEN #{from} AND #{to}
            ORDER BY frame_index
            """)
    List<PointCloudFile> listSequenceRange(@Param("sequenceId") String sequenceId,
                                           @Param("from") int from, @Param("to") int to);
}
