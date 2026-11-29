package com.pclabel.dataset;

import com.pclabel.camera.CameraImage;
import com.pclabel.file.PointCloudFile;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface PurgeMapper {

    @Select("SELECT * FROM point_cloud_file WHERE sequence_id = #{sequenceId}")
    List<PointCloudFile> selectFilesBySequence(@Param("sequenceId") String sequenceId);

    @Select("SELECT * FROM camera_image WHERE sequence_id = #{sequenceId}")
    List<CameraImage> selectCameraImagesBySequence(@Param("sequenceId") String sequenceId);

    @Select("""
            SELECT id FROM async_job
            WHERE (biz_type = 'SEQUENCE' AND biz_id = #{sequenceId})
               OR (biz_type = 'FILE'
                   AND biz_id IN (SELECT id FROM point_cloud_file WHERE sequence_id = #{sequenceId}))
            """)
    List<String> selectJobIdsBySequence(@Param("sequenceId") String sequenceId);

    @Delete("""
            DELETE FROM annotation_history WHERE annotation_id IN (
                SELECT id FROM annotation
                WHERE sequence_id = #{sequenceId}
                   OR file_id IN (SELECT id FROM point_cloud_file WHERE sequence_id = #{sequenceId})
            )
            """)
    int deleteSequenceAnnotationHistory(@Param("sequenceId") String sequenceId);

    @Delete("""
            DELETE FROM review_record WHERE task_id IN (
                SELECT id FROM annotation_task
                WHERE sequence_id = #{sequenceId}
                   OR file_id IN (SELECT id FROM point_cloud_file WHERE sequence_id = #{sequenceId})
            )
            """)
    int deleteSequenceReviewRecords(@Param("sequenceId") String sequenceId);

    @Delete("""
            DELETE FROM annotation
            WHERE sequence_id = #{sequenceId}
               OR file_id IN (SELECT id FROM point_cloud_file WHERE sequence_id = #{sequenceId})
            """)
    int deleteSequenceAnnotations(@Param("sequenceId") String sequenceId);

    @Delete("""
            DELETE FROM annotation_task
            WHERE sequence_id = #{sequenceId}
               OR file_id IN (SELECT id FROM point_cloud_file WHERE sequence_id = #{sequenceId})
            """)
    int deleteSequenceTasks(@Param("sequenceId") String sequenceId);

    @Delete("DELETE FROM object_track WHERE sequence_id = #{sequenceId}")
    int deleteSequenceTracks(@Param("sequenceId") String sequenceId);

    @Delete("""
            DELETE FROM edit_lock
            WHERE (resource_type = 'SEQUENCE' AND resource_id = #{sequenceId})
               OR (resource_type = 'FILE'
                   AND resource_id IN (SELECT id FROM point_cloud_file WHERE sequence_id = #{sequenceId}))
            """)
    int deleteSequenceLocks(@Param("sequenceId") String sequenceId);

    @Delete("""
            DELETE FROM async_job
            WHERE (biz_type = 'SEQUENCE' AND biz_id = #{sequenceId})
               OR (biz_type = 'FILE'
                   AND biz_id IN (SELECT id FROM point_cloud_file WHERE sequence_id = #{sequenceId}))
            """)
    int deleteSequenceJobs(@Param("sequenceId") String sequenceId);

    @Delete("DELETE FROM camera_image WHERE sequence_id = #{sequenceId}")
    int deleteSequenceCameraImages(@Param("sequenceId") String sequenceId);

    @Delete("DELETE FROM camera WHERE sequence_id = #{sequenceId}")
    int deleteSequenceCameras(@Param("sequenceId") String sequenceId);

    @Delete("DELETE FROM image_file WHERE sequence_id = #{sequenceId}")
    int deleteSequenceImages(@Param("sequenceId") String sequenceId);

    @Delete("DELETE FROM calibration WHERE sequence_id = #{sequenceId}")
    int deleteSequenceCalibration(@Param("sequenceId") String sequenceId);

    @Delete("DELETE FROM point_cloud_file WHERE sequence_id = #{sequenceId}")
    int deleteSequenceFiles(@Param("sequenceId") String sequenceId);

    @Delete("DELETE FROM sequence WHERE id = #{sequenceId}")
    int deleteSequence(@Param("sequenceId") String sequenceId);

    @Select("SELECT * FROM point_cloud_file WHERE dataset_id = #{datasetId}")
    List<PointCloudFile> selectFilesByDataset(@Param("datasetId") String datasetId);

    @Select("""
            SELECT ci.* FROM camera_image ci
            JOIN sequence s ON s.id = ci.sequence_id
            WHERE s.dataset_id = #{datasetId}
            """)
    List<CameraImage> selectCameraImagesByDataset(@Param("datasetId") String datasetId);

    @Select("""
            SELECT id FROM async_job
            WHERE (biz_type = 'DATASET' AND biz_id = #{datasetId})
               OR (biz_type = 'SEQUENCE'
                   AND biz_id IN (SELECT id FROM sequence WHERE dataset_id = #{datasetId}))
               OR (biz_type = 'FILE'
                   AND biz_id IN (SELECT id FROM point_cloud_file WHERE dataset_id = #{datasetId}))
            """)
    List<String> selectJobIdsByDataset(@Param("datasetId") String datasetId);

    @Delete("""
            DELETE FROM annotation_history WHERE annotation_id IN (
                SELECT id FROM annotation
                WHERE file_id IN (SELECT id FROM point_cloud_file WHERE dataset_id = #{datasetId})
                   OR sequence_id IN (SELECT id FROM sequence WHERE dataset_id = #{datasetId})
            )
            """)
    int deleteDatasetAnnotationHistory(@Param("datasetId") String datasetId);

    @Delete("""
            DELETE FROM review_record WHERE task_id IN (
                SELECT id FROM annotation_task
                WHERE file_id IN (SELECT id FROM point_cloud_file WHERE dataset_id = #{datasetId})
                   OR sequence_id IN (SELECT id FROM sequence WHERE dataset_id = #{datasetId})
            )
            """)
    int deleteDatasetReviewRecords(@Param("datasetId") String datasetId);

    @Delete("""
            DELETE FROM annotation
            WHERE file_id IN (SELECT id FROM point_cloud_file WHERE dataset_id = #{datasetId})
               OR sequence_id IN (SELECT id FROM sequence WHERE dataset_id = #{datasetId})
            """)
    int deleteDatasetAnnotations(@Param("datasetId") String datasetId);

    @Delete("""
            DELETE FROM annotation_task
            WHERE file_id IN (SELECT id FROM point_cloud_file WHERE dataset_id = #{datasetId})
               OR sequence_id IN (SELECT id FROM sequence WHERE dataset_id = #{datasetId})
            """)
    int deleteDatasetTasks(@Param("datasetId") String datasetId);

    @Delete("""
            DELETE FROM object_track
            WHERE sequence_id IN (SELECT id FROM sequence WHERE dataset_id = #{datasetId})
            """)
    int deleteDatasetTracks(@Param("datasetId") String datasetId);

    @Delete("""
            DELETE FROM edit_lock
            WHERE (resource_type = 'FILE'
                   AND resource_id IN (SELECT id FROM point_cloud_file WHERE dataset_id = #{datasetId}))
               OR (resource_type = 'SEQUENCE'
                   AND resource_id IN (SELECT id FROM sequence WHERE dataset_id = #{datasetId}))
            """)
    int deleteDatasetLocks(@Param("datasetId") String datasetId);

    @Delete("""
            DELETE FROM async_job
            WHERE (biz_type = 'DATASET' AND biz_id = #{datasetId})
               OR (biz_type = 'SEQUENCE'
                   AND biz_id IN (SELECT id FROM sequence WHERE dataset_id = #{datasetId}))
               OR (biz_type = 'FILE'
                   AND biz_id IN (SELECT id FROM point_cloud_file WHERE dataset_id = #{datasetId}))
            """)
    int deleteDatasetJobs(@Param("datasetId") String datasetId);

    @Delete("""
            DELETE FROM camera_image
            WHERE sequence_id IN (SELECT id FROM sequence WHERE dataset_id = #{datasetId})
            """)
    int deleteDatasetCameraImages(@Param("datasetId") String datasetId);

    @Delete("""
            DELETE FROM camera
            WHERE sequence_id IN (SELECT id FROM sequence WHERE dataset_id = #{datasetId})
            """)
    int deleteDatasetCameras(@Param("datasetId") String datasetId);

    @Delete("""
            DELETE FROM image_file
            WHERE dataset_id = #{datasetId}
               OR sequence_id IN (SELECT id FROM sequence WHERE dataset_id = #{datasetId})
            """)
    int deleteDatasetImages(@Param("datasetId") String datasetId);

    @Delete("""
            DELETE FROM calibration
            WHERE dataset_id = #{datasetId}
               OR sequence_id IN (SELECT id FROM sequence WHERE dataset_id = #{datasetId})
            """)
    int deleteDatasetCalibration(@Param("datasetId") String datasetId);

    @Delete("DELETE FROM point_cloud_file WHERE dataset_id = #{datasetId}")
    int deleteDatasetFiles(@Param("datasetId") String datasetId);

    @Delete("DELETE FROM sequence WHERE dataset_id = #{datasetId}")
    int deleteDatasetSequences(@Param("datasetId") String datasetId);

    @Delete("DELETE FROM dataset WHERE id = #{datasetId}")
    int deleteDataset(@Param("datasetId") String datasetId);

    @Select("SELECT * FROM point_cloud_file WHERE project_id = #{projectId}")
    List<PointCloudFile> selectFilesByProject(@Param("projectId") String projectId);

    @Select("""
            SELECT ci.* FROM camera_image ci
            WHERE ci.sequence_id IN (
                SELECT s.id FROM sequence s
                JOIN dataset d ON d.id = s.dataset_id
                WHERE d.project_id = #{projectId})
            """)
    List<CameraImage> selectCameraImagesByProject(@Param("projectId") String projectId);

    @Select("""
            SELECT id FROM async_job
            WHERE (biz_type = 'PROJECT' AND biz_id = #{projectId})
               OR (biz_type = 'DATASET'
                   AND biz_id IN (SELECT id FROM dataset WHERE project_id = #{projectId}))
               OR (biz_type = 'SEQUENCE'
                   AND biz_id IN (
                       SELECT s.id FROM sequence s
                       JOIN dataset d ON d.id = s.dataset_id
                       WHERE d.project_id = #{projectId}))
               OR (biz_type = 'FILE'
                   AND biz_id IN (SELECT id FROM point_cloud_file WHERE project_id = #{projectId}))
            """)
    List<String> selectJobIdsByProject(@Param("projectId") String projectId);

    @Delete("""
            DELETE FROM annotation_history WHERE annotation_id IN (
                SELECT id FROM annotation WHERE project_id = #{projectId})
            """)
    int deleteProjectAnnotationHistory(@Param("projectId") String projectId);

    @Delete("""
            DELETE FROM review_record WHERE task_id IN (
                SELECT id FROM annotation_task WHERE project_id = #{projectId})
            """)
    int deleteProjectReviewRecords(@Param("projectId") String projectId);

    @Delete("DELETE FROM annotation WHERE project_id = #{projectId}")
    int deleteProjectAnnotations(@Param("projectId") String projectId);

    @Delete("DELETE FROM annotation_task WHERE project_id = #{projectId}")
    int deleteProjectTasks(@Param("projectId") String projectId);

    @Delete("DELETE FROM object_track WHERE project_id = #{projectId}")
    int deleteProjectTracks(@Param("projectId") String projectId);

    @Delete("""
            DELETE FROM edit_lock
            WHERE (resource_type = 'FILE'
                   AND resource_id IN (SELECT id FROM point_cloud_file WHERE project_id = #{projectId}))
               OR (resource_type = 'SEQUENCE'
                   AND resource_id IN (
                       SELECT s.id FROM sequence s
                       JOIN dataset d ON d.id = s.dataset_id
                       WHERE d.project_id = #{projectId}))
               OR (resource_type = 'DATASET'
                   AND resource_id IN (SELECT id FROM dataset WHERE project_id = #{projectId}))
               OR (resource_type = 'PROJECT' AND resource_id = #{projectId})
            """)
    int deleteProjectLocks(@Param("projectId") String projectId);

    @Delete("""
            DELETE FROM async_job
            WHERE (biz_type = 'PROJECT' AND biz_id = #{projectId})
               OR (biz_type = 'DATASET'
                   AND biz_id IN (SELECT id FROM dataset WHERE project_id = #{projectId}))
               OR (biz_type = 'SEQUENCE'
                   AND biz_id IN (
                       SELECT s.id FROM sequence s
                       JOIN dataset d ON d.id = s.dataset_id
                       WHERE d.project_id = #{projectId}))
               OR (biz_type = 'FILE'
                   AND biz_id IN (SELECT id FROM point_cloud_file WHERE project_id = #{projectId}))
            """)
    int deleteProjectJobs(@Param("projectId") String projectId);

    @Delete("""
            DELETE FROM camera_image
            WHERE sequence_id IN (
                SELECT s.id FROM sequence s
                JOIN dataset d ON d.id = s.dataset_id
                WHERE d.project_id = #{projectId})
            """)
    int deleteProjectCameraImages(@Param("projectId") String projectId);

    @Delete("""
            DELETE FROM camera
            WHERE sequence_id IN (
                SELECT s.id FROM sequence s
                JOIN dataset d ON d.id = s.dataset_id
                WHERE d.project_id = #{projectId})
            """)
    int deleteProjectCameras(@Param("projectId") String projectId);

    @Delete("""
            DELETE FROM image_file
            WHERE dataset_id IN (SELECT id FROM dataset WHERE project_id = #{projectId})
               OR sequence_id IN (
                   SELECT s.id FROM sequence s
                   JOIN dataset d ON d.id = s.dataset_id
                   WHERE d.project_id = #{projectId})
            """)
    int deleteProjectImages(@Param("projectId") String projectId);

    @Delete("""
            DELETE FROM calibration
            WHERE dataset_id IN (SELECT id FROM dataset WHERE project_id = #{projectId})
               OR sequence_id IN (
                   SELECT s.id FROM sequence s
                   JOIN dataset d ON d.id = s.dataset_id
                   WHERE d.project_id = #{projectId})
            """)
    int deleteProjectCalibration(@Param("projectId") String projectId);

    @Delete("DELETE FROM point_cloud_file WHERE project_id = #{projectId}")
    int deleteProjectFiles(@Param("projectId") String projectId);

    @Delete("""
            DELETE FROM sequence
            WHERE dataset_id IN (SELECT id FROM dataset WHERE project_id = #{projectId})
            """)
    int deleteProjectSequences(@Param("projectId") String projectId);

    @Delete("DELETE FROM dataset WHERE project_id = #{projectId}")
    int deleteProjectDatasets(@Param("projectId") String projectId);

    @Delete("DELETE FROM label_class WHERE project_id = #{projectId}")
    int deleteProjectLabels(@Param("projectId") String projectId);

    @Delete("DELETE FROM label_scheme WHERE project_id = #{projectId}")
    int deleteProjectScheme(@Param("projectId") String projectId);

    @Delete("DELETE FROM project_member WHERE project_id = #{projectId}")
    int deleteProjectMembers(@Param("projectId") String projectId);

    @Delete("DELETE FROM project WHERE id = #{projectId}")
    int deleteProject(@Param("projectId") String projectId);
}
