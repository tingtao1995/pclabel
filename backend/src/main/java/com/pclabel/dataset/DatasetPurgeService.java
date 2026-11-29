package com.pclabel.dataset;

import com.pclabel.camera.CameraImage;
import com.pclabel.file.LocalStorageService;
import com.pclabel.file.PointCloudFile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DatasetPurgeService {
    private final PurgeMapper purgeMapper;
    private final LocalStorageService storage;

    @Transactional
    public void deleteSequenceContent(String sequenceId) {
        List<PointCloudFile> files = purgeMapper.selectFilesBySequence(sequenceId);
        List<CameraImage> images = purgeMapper.selectCameraImagesBySequence(sequenceId);
        List<String> jobIds = purgeMapper.selectJobIdsBySequence(sequenceId);

        purgeMapper.deleteSequenceAnnotationHistory(sequenceId);
        purgeMapper.deleteSequenceReviewRecords(sequenceId);
        purgeMapper.deleteSequenceAnnotations(sequenceId);
        purgeMapper.deleteSequenceTasks(sequenceId);
        purgeMapper.deleteSequenceTracks(sequenceId);
        purgeMapper.deleteSequenceLocks(sequenceId);
        purgeMapper.deleteSequenceJobs(sequenceId);
        purgeMapper.deleteSequenceCameraImages(sequenceId);
        purgeMapper.deleteSequenceCameras(sequenceId);
        purgeMapper.deleteSequenceImages(sequenceId);
        purgeMapper.deleteSequenceCalibration(sequenceId);
        purgeMapper.deleteSequenceFiles(sequenceId);
        purgeMapper.deleteSequence(sequenceId);

        deleteStoredFiles(files);
        deleteStoredImages(images);
        deleteJobResults(jobIds);
    }

    @Transactional
    public void deleteDatasetContent(Dataset dataset) {
        String datasetId = dataset.getId();
        List<PointCloudFile> files = purgeMapper.selectFilesByDataset(datasetId);
        List<CameraImage> images = purgeMapper.selectCameraImagesByDataset(datasetId);
        List<String> jobIds = purgeMapper.selectJobIdsByDataset(datasetId);

        purgeMapper.deleteDatasetAnnotationHistory(datasetId);
        purgeMapper.deleteDatasetReviewRecords(datasetId);
        purgeMapper.deleteDatasetAnnotations(datasetId);
        purgeMapper.deleteDatasetTasks(datasetId);
        purgeMapper.deleteDatasetTracks(datasetId);
        purgeMapper.deleteDatasetLocks(datasetId);
        purgeMapper.deleteDatasetJobs(datasetId);
        purgeMapper.deleteDatasetCameraImages(datasetId);
        purgeMapper.deleteDatasetCameras(datasetId);
        purgeMapper.deleteDatasetImages(datasetId);
        purgeMapper.deleteDatasetCalibration(datasetId);
        purgeMapper.deleteDatasetFiles(datasetId);
        purgeMapper.deleteDatasetSequences(datasetId);
        purgeMapper.deleteDataset(datasetId);

        deleteStoredFiles(files);
        deleteStoredImages(images);
        deleteJobResults(jobIds);
    }

    @Transactional
    public void deleteProjectContent(String projectId) {
        List<PointCloudFile> files = purgeMapper.selectFilesByProject(projectId);
        List<CameraImage> images = purgeMapper.selectCameraImagesByProject(projectId);
        List<String> jobIds = purgeMapper.selectJobIdsByProject(projectId);

        purgeMapper.deleteProjectAnnotationHistory(projectId);
        purgeMapper.deleteProjectReviewRecords(projectId);
        purgeMapper.deleteProjectAnnotations(projectId);
        purgeMapper.deleteProjectTasks(projectId);
        purgeMapper.deleteProjectTracks(projectId);
        purgeMapper.deleteProjectLocks(projectId);
        purgeMapper.deleteProjectJobs(projectId);
        purgeMapper.deleteProjectCameraImages(projectId);
        purgeMapper.deleteProjectCameras(projectId);
        purgeMapper.deleteProjectImages(projectId);
        purgeMapper.deleteProjectCalibration(projectId);
        purgeMapper.deleteProjectFiles(projectId);
        purgeMapper.deleteProjectSequences(projectId);
        purgeMapper.deleteProjectDatasets(projectId);
        purgeMapper.deleteProjectLabels(projectId);
        purgeMapper.deleteProjectScheme(projectId);
        purgeMapper.deleteProjectMembers(projectId);
        purgeMapper.deleteProject(projectId);

        deleteStoredFiles(files);
        deleteStoredImages(images);
        deleteJobResults(jobIds);
    }

    private void deleteStoredFiles(List<PointCloudFile> files) {
        for (PointCloudFile file : files) {
            deleteStored(file.getRawPath());
            deleteStored(file.getPotreePath());
            deleteStored(file.getThumbnailPath());
        }
    }

    private void deleteStoredImages(List<CameraImage> images) {
        for (CameraImage image : images) {
            if ("UPLOAD".equals(image.getSource())) {
                deleteStored(image.getPath());
            }
        }
    }

    private void deleteJobResults(List<String> jobIds) {
        for (String jobId : jobIds) {
            storage.deleteQuietly(storage.exportDir(jobId));
        }
    }

    private void deleteStored(String path) {
        if (insideRoot(path)) {
            storage.deleteQuietly(storage.resolveStored(path));
        }
    }

    private boolean insideRoot(String path) {
        return StringUtils.hasText(path) && storage.isInsideRoot(path);
    }
}
