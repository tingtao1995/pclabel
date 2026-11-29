package com.pclabel.export;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pclabel.annotation.Annotation;
import com.pclabel.annotation.AnnotationMapper;
import com.pclabel.annotation.BoxGeometry;
import com.pclabel.annotation.ObjectTrack;
import com.pclabel.annotation.ObjectTrackMapper;
import com.pclabel.camera.Camera;
import com.pclabel.camera.CameraMapper;
import com.pclabel.common.BizException;
import com.pclabel.common.TimeUtil;
import com.pclabel.dataset.Calibration;
import com.pclabel.dataset.CalibrationMapper;
import com.pclabel.dataset.DatasetMapper;
import com.pclabel.dataset.Sequence;
import com.pclabel.dataset.SequenceMapper;
import com.pclabel.file.LocalStorageService;
import com.pclabel.file.PointCloudFile;
import com.pclabel.file.PointCloudFileMapper;
import com.pclabel.job.AsyncJob;
import com.pclabel.job.JobService;
import com.pclabel.project.LabelClass;
import com.pclabel.project.LabelClassMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExportWorker {
    private final JobService jobService;
    private final LocalStorageService storage;
    private final PointCloudFileMapper fileMapper;
    private final DatasetMapper datasetMapper;
    private final SequenceMapper sequenceMapper;
    private final AnnotationMapper annotationMapper;
    private final ObjectTrackMapper trackMapper;
    private final LabelClassMapper labelMapper;
    private final CalibrationMapper calibrationMapper;
    private final CameraMapper cameraMapper;
    private final ObjectMapper objectMapper;

    @Async("jobExecutor")
    public void process(String jobId, ExportSpec spec) {
        jobService.update(jobId, "RUNNING", 5, "准备导出数据");
        try {
            AsyncJob job = jobService.get(jobId);
            List<PointCloudFile> files = loadFiles(spec);
            List<Sequence> sequences = loadSequences(spec, files);
            Map<String, LabelClass> labels = labelMapper.selectList(new LambdaQueryWrapper<LabelClass>()
                            .eq(LabelClass::getProjectId, spec.projectId())).stream()
                    .collect(Collectors.toMap(LabelClass::getId, l -> l));
            Map<String, Calibration> calibrations = new HashMap<>();
            Stats stats = new Stats();
            stats.files = files.size();
            stats.sequences = sequences.size();

            jobService.update(jobId, "RUNNING", 25, "写入导出文件");
            Path dir = storage.exportDir(jobId);
            Files.createDirectories(dir);
            Path zip = dir.resolve("export_" + jobId + ".zip");
            Set<String> entries = new LinkedHashSet<>();
            try (OutputStream fileOut = Files.newOutputStream(zip, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
                 ZipOutputStream zipOut = new ZipOutputStream(new BufferedOutputStream(fileOut),
                         StandardCharsets.UTF_8)) {
                switch (spec.format()) {
                    case "KITTI_OBJECT" -> writeKittiObject(zipOut, spec, files, labels, calibrations, entries, stats);
                    case "KITTI_TRACKING" -> writeKittiTracking(zipOut, spec, files, sequences, labels,
                            calibrations, entries, stats);
                    default -> writeJson(zipOut, spec, files, sequences, labels, entries, stats);
                }
                writeManifest(zipOut, spec, job, stats, entries);
            }
            jobService.update(jobId, "RUNNING", 95, "打包完成");
            jobService.success(jobId, "导出完成，共 " + stats.annotations + " 条标注",
                    storage.relative(zip));
        } catch (Exception e) {
            String message = e instanceof BizException ? e.getMessage() : ("导出失败: " + e.getMessage());
            log.warn("Export job {} failed: {}", jobId, message, e);
            jobService.fail(jobId, message);
        }
    }

    private List<PointCloudFile> loadFiles(ExportSpec spec) {
        LambdaQueryWrapper<PointCloudFile> query = new LambdaQueryWrapper<PointCloudFile>()
                .eq(PointCloudFile::getDeleted, false)
                .orderByAsc(PointCloudFile::getFrameIndex)
                .orderByAsc(PointCloudFile::getName);
        switch (spec.scope()) {
            case "FILE" -> {
                PointCloudFile file = fileMapper.selectById(spec.targetId());
                if (file == null || Boolean.TRUE.equals(file.getDeleted())) {
                    throw BizException.notFound("文件");
                }
                if (!file.getProjectId().equals(spec.projectId())) {
                    throw new BizException("文件不属于该项目");
                }
                return List.of(file);
            }
            case "SEQUENCE" -> query.eq(PointCloudFile::getSequenceId, spec.targetId());
            case "DATASET" -> query.eq(PointCloudFile::getDatasetId, spec.targetId());
            default -> query.eq(PointCloudFile::getProjectId, spec.projectId());
        }
        return fileMapper.selectList(query);
    }

    private List<Sequence> loadSequences(ExportSpec spec, List<PointCloudFile> files) {
        switch (spec.scope()) {
            case "SEQUENCE" -> {
                return List.of(sequenceMapper.selectById(spec.targetId()));
            }
            case "DATASET" -> {
                return sequenceMapper.listEntitiesByDataset(spec.targetId());
            }
            case "PROJECT" -> {
                return sequenceMapper.listEntitiesByProject(spec.projectId());
            }
            default -> {
                Set<String> sequenceIds = files.stream().map(PointCloudFile::getSequenceId)
                        .filter(id -> id != null).collect(Collectors.toCollection(LinkedHashSet::new));
                List<Sequence> result = new ArrayList<>();
                for (String sequenceId : sequenceIds) {
                    Sequence sequence = sequenceMapper.selectById(sequenceId);
                    if (sequence != null) {
                        result.add(sequence);
                    }
                }
                return result;
            }
        }
    }

    private void writeKittiObject(ZipOutputStream zip, ExportSpec spec, List<PointCloudFile> files,
                                  Map<String, LabelClass> labels, Map<String, Calibration> calibrations,
                                  Set<String> entries, Stats stats) throws IOException {
        List<PointCloudFile> ready = files.stream().filter(f -> "READY".equals(f.getStatus())).toList();
        if (ready.isEmpty()) {
            throw new BizException("没有可导出的已完成文件");
        }
        for (PointCloudFile file : ready) {
            Calibration calibration = requireCalibration(file, calibrations);
            List<Annotation> annotations = annotationsByFile(file.getId()).stream()
                    .filter(a -> "BOX".equals(a.getType())).toList();
            StringBuilder content = new StringBuilder();
            for (Annotation annotation : annotations) {
                content.append(kittiFields(annotation, calibration, labels)).append('\n');
                stats.annotations++;
            }
            String name = spec.scope().equals("SEQUENCE") || spec.scope().equals("FILE")
                    ? frameName(file)
                    : (file.getSequenceId() == null ? "file_" + file.getId()
                    : file.getSequenceId() + "_" + frameName(file));
            putEntry(zip, entries, "labels/" + name + ".txt", content.toString());
        }
    }

    private void writeKittiTracking(ZipOutputStream zip, ExportSpec spec, List<PointCloudFile> files,
                                    List<Sequence> sequences, Map<String, LabelClass> labels,
                                    Map<String, Calibration> calibrations, Set<String> entries,
                                    Stats stats) throws IOException {
        if (sequences.isEmpty()) {
            throw new BizException("KITTI Tracking 需要序列数据");
        }
        for (Sequence sequence : sequences) {
            Calibration calibration = calibrationFor(sequence.getId(), calibrations);
            if (calibration == null) {
                throw new BizException("序列 " + sequence.getName() + " 缺少标定信息，无法导出 KITTI");
            }
            List<Annotation> annotations = annotationsBySequence(sequence.getId()).stream()
                    .filter(a -> "BOX".equals(a.getType())).toList();
            if (annotations.isEmpty()) {
                continue;
            }
            int base = annotations.stream().map(Annotation::getFrameIndex)
                    .filter(i -> i != null).min(Integer::compareTo).orElse(0);
            Map<String, Integer> synthetic = new HashMap<>();
            Map<String, Integer> trackIds = new HashMap<>();
            int nextSynthetic = -1;
            StringBuilder content = new StringBuilder();
            for (Annotation annotation : annotations) {
                int trackId;
                if (annotation.getTrackId() != null) {
                    // KITTI expects numeric track ids; map each UUID to a stable per-sequence integer.
                    trackId = trackIds.computeIfAbsent(annotation.getTrackId(), key -> trackIds.size());
                } else {
                    Integer existing = synthetic.get(annotation.getId());
                    if (existing == null) {
                        existing = nextSynthetic--;
                        synthetic.put(annotation.getId(), existing);
                    }
                    trackId = existing;
                }
                int frame = annotation.getFrameIndex() == null ? 0 : annotation.getFrameIndex() - base;
                content.append(frame).append(' ').append(trackId).append(' ')
                        .append(kittiFields(annotation, calibration, labels)).append('\n');
                stats.annotations++;
            }
            String name = spec.scope().equals("SEQUENCE") || spec.scope().equals("FILE")
                    ? sanitize(sequence.getName())
                    : sequence.getId() + "_" + sanitize(sequence.getName());
            putEntry(zip, entries, "tracking/" + name + ".txt", content.toString());
            trackMapper.selectList(new LambdaQueryWrapper<ObjectTrack>()
                    .eq(ObjectTrack::getSequenceId, sequence.getId())
                    .eq(ObjectTrack::getDeleted, false)).forEach(t -> stats.tracks++);
        }
    }

    private void writeJson(ZipOutputStream zip, ExportSpec spec, List<PointCloudFile> files,
                           List<Sequence> sequences, Map<String, LabelClass> labels, Set<String> entries,
                           Stats stats) throws IOException {
        if ("FILE".equals(spec.scope())) {
            PointCloudFile file = files.get(0);
            Map<String, Object> root = singleFileJson(file, labels);
            stats.annotations += (int) (long) root.get("annotationCount");
            putJson(zip, entries, "files/" + file.getId() + ".json", root);
            return;
        }
        Set<String> sequenceIds = sequences.stream().map(Sequence::getId).collect(Collectors.toSet());
        for (Sequence sequence : sequences) {
            Map<String, Object> root = sequenceJson(sequence, labels);
            stats.annotations += (int) (long) root.get("annotationCount");
            stats.tracks += (int) (long) root.get("trackCount");
            String name = "SEQUENCE".equals(spec.scope()) ? sanitize(sequence.getName())
                    : sequence.getId() + "_" + sanitize(sequence.getName());
            putJson(zip, entries, ("SEQUENCE".equals(spec.scope()) ? "" : "sequences/") + name + ".json", root);
        }
        for (PointCloudFile file : files) {
            if (file.getSequenceId() != null && sequenceIds.contains(file.getSequenceId())) {
                continue;
            }
            Map<String, Object> root = singleFileJson(file, labels);
            stats.annotations += (int) (long) root.get("annotationCount");
            putJson(zip, entries, "files/" + file.getId() + ".json", root);
        }
    }

    private Map<String, Object> singleFileJson(PointCloudFile file, Map<String, LabelClass> labels) {
        List<Annotation> annotations = annotationsByFile(file.getId());
        List<Map<String, Object>> items = new ArrayList<>();
        for (Annotation annotation : annotations) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", annotation.getId());
            item.put("type", annotation.getType());
            item.put("label", snapshotLabel(annotation.getLabelDisplayPath(), labels,
                    annotation.getLabelClassId()));
            item.put("labelClassId", annotation.getLabelClassId());
            item.put("labelPath", annotation.getLabelPath());
            item.put("labelDisplayPath", annotation.getLabelDisplayPath());
            item.put("schemeVersion", annotation.getSchemeVersion());
            item.put("trackId", annotation.getTrackId());
            item.put("isKeyframe", Boolean.TRUE.equals(annotation.getIsKeyframe()));
            item.put("source", annotation.getSource());
            item.put("confidence", annotation.getConfidence());
            item.put("data", annotation.getData());
            items.add(item);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("fileId", file.getId());
        root.put("name", file.getName());
        root.put("frameIndex", file.getFrameIndex());
        root.put("sequenceId", file.getSequenceId());
        root.put("coordinateSystem", "LIDAR_Z_UP");
        root.put("annotationCount", (long) items.size());
        root.put("annotations", items);
        return root;
    }

    private Map<String, Object> sequenceJson(Sequence sequence, Map<String, LabelClass> labels) {
        List<Annotation> annotations = annotationsBySequence(sequence.getId());
        Map<String, List<Annotation>> byTrack = new HashMap<>();
        List<Map<String, Object>> staticAnnotations = new ArrayList<>();
        List<Map<String, Object>> tracks = new ArrayList<>();
        for (Annotation annotation : annotations) {
            if (annotation.getTrackId() != null) {
                byTrack.computeIfAbsent(annotation.getTrackId(), k -> new ArrayList<>()).add(annotation);
            } else {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("frameIndex", annotation.getFrameIndex());
                item.put("type", annotation.getType());
                item.put("label", snapshotLabel(annotation.getLabelDisplayPath(), labels,
                        annotation.getLabelClassId()));
                item.put("labelPath", annotation.getLabelPath());
                item.put("labelDisplayPath", annotation.getLabelDisplayPath());
                item.put("schemeVersion", annotation.getSchemeVersion());
                item.put("source", annotation.getSource());
                item.put("confidence", annotation.getConfidence());
                item.put("data", annotation.getData());
                staticAnnotations.add(item);
            }
        }
        List<ObjectTrack> trackEntities = trackMapper.selectList(new LambdaQueryWrapper<ObjectTrack>()
                .eq(ObjectTrack::getSequenceId, sequence.getId())
                .eq(ObjectTrack::getDeleted, false)
                .orderByAsc(ObjectTrack::getCreatedAt));
        for (ObjectTrack track : trackEntities) {
            List<Annotation> frames = new ArrayList<>(byTrack.getOrDefault(track.getId(), List.of()));
            frames.sort((a, b) -> Integer.compare(
                    a.getFrameIndex() == null ? 0 : a.getFrameIndex(),
                    b.getFrameIndex() == null ? 0 : b.getFrameIndex()));
            List<Map<String, Object>> frameItems = new ArrayList<>();
            for (Annotation frame : frames) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("frameIndex", frame.getFrameIndex());
                item.put("isKeyframe", Boolean.TRUE.equals(frame.getIsKeyframe()));
                item.put("data", frame.getData());
                frameItems.add(item);
            }
            Map<String, Object> trackJson = new LinkedHashMap<>();
            trackJson.put("trackId", track.getId());
            trackJson.put("label", snapshotLabel(track.getLabelDisplayPath(), labels, track.getLabelClassId()));
            trackJson.put("labelPath", track.getLabelPath());
            trackJson.put("labelDisplayPath", track.getLabelDisplayPath());
            trackJson.put("schemeVersion", track.getSchemeVersion());
            trackJson.put("startFrame", track.getStartFrame());
            trackJson.put("endFrame", track.getEndFrame());
            trackJson.put("status", track.getStatus());
            trackJson.put("source", track.getSource());
            trackJson.put("attributes", track.getAttributes());
            trackJson.put("frames", frameItems);
            tracks.add(trackJson);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("sequenceId", sequence.getId());
        root.put("sequenceName", sequence.getName());
        root.put("frameCount", sequence.getFrameCount());
        root.put("fps", sequence.getFps());
        root.put("coordinateSystem", "LIDAR_Z_UP");
        root.put("annotationCount", (long) annotations.size());
        root.put("trackCount", (long) tracks.size());
        root.put("tracks", tracks);
        root.put("staticAnnotations", staticAnnotations);
        return root;
    }

    private void writeManifest(ZipOutputStream zip, ExportSpec spec, AsyncJob job, Stats stats,
                               Set<String> entries) throws IOException {
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("projectId", spec.projectId());
        manifest.put("scope", spec.scope());
        manifest.put("targetId", spec.targetId());
        manifest.put("format", spec.format());
        manifest.put("files", stats.files);
        manifest.put("sequences", stats.sequences);
        manifest.put("annotations", stats.annotations);
        manifest.put("tracks", stats.tracks);
        manifest.put("exportedAt", TimeUtil.now());
        manifest.put("exportedBy", job.getCreatedBy());
        putJson(zip, entries, "manifest.json", manifest);
    }

    private String kittiFields(Annotation annotation, Calibration calibration, Map<String, LabelClass> labels) {
        Map<String, Object> data = annotation.getData();
        double[] center = BoxGeometry.center(data);
        double[] size = BoxGeometry.size(data);
        double yaw = BoxGeometry.angle(data, "yaw");
        double[][] extrinsics = matrix(calibration.getExtrinsics(), 4, 4);
        double[][] intrinsics = calibration.getIntrinsics() == null ? null
                : matrix(calibration.getIntrinsics(), 3, 3);

        double[] bottom = apply(extrinsics, center[0], center[1], center[2] - size[2] / 2);
        double[] forward = rotate(extrinsics, Math.cos(yaw), Math.sin(yaw), 0);
        double ry = Math.atan2(forward[0], forward[2]);
        double alpha = Math.atan2(Math.sin(ry - Math.atan2(bottom[0], bottom[2])),
                Math.cos(ry - Math.atan2(bottom[0], bottom[2])));
        Projection projection = project(center, size, yaw, extrinsics, intrinsics,
                calibration.getImageWidth(), calibration.getImageHeight());

        Map<String, Object> attributes = data.get("attributes") instanceof Map<?, ?> map
                ? castMap(map) : Map.of();
        double truncated = number(attributes.get("truncated"), projection.clipped ? 1 : 0);
        int occluded = (int) number(attributes.get("occluded"), 0);
        String label = sanitize(labelName(labels, annotation.getLabelClassId()));
        return String.format(Locale.ROOT,
                "%s %.2f %d %.2f %.2f %.2f %.2f %.2f %.2f %.2f %.2f %.2f %.2f %.2f %.2f",
                label, truncated, occluded, alpha, projection.left, projection.top, projection.right,
                projection.bottom, size[2], size[1], size[0], bottom[0], bottom[1], bottom[2], ry);
    }

    private Projection project(double[] center, double[] size, double yaw, double[][] extrinsics,
                               double[][] intrinsics, Integer imageWidth, Integer imageHeight) {
        Projection projection = new Projection();
        if (intrinsics == null) {
            return projection;
        }
        double fx = intrinsics[0][0];
        double cx = intrinsics[0][2];
        double fy = intrinsics[1][1];
        double cy = intrinsics[1][2];
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        boolean any = false;
        boolean clipped = false;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    double dx = sx * size[0] / 2;
                    double dy = sy * size[1] / 2;
                    double dz = sz * size[2] / 2;
                    double rx = cos * dx - sin * dy;
                    double ry = sin * dx + cos * dy;
                    double[] cam = apply(extrinsics, center[0] + rx, center[1] + ry, center[2] + dz);
                    if (cam[2] <= 1e-3) {
                        clipped = true;
                        continue;
                    }
                    double u = fx * cam[0] / cam[2] + cx;
                    double v = fy * cam[1] / cam[2] + cy;
                    if (imageWidth != null && imageWidth > 0 && (u < 0 || u > imageWidth)) {
                        clipped = true;
                    }
                    if (imageHeight != null && imageHeight > 0 && (v < 0 || v > imageHeight)) {
                        clipped = true;
                    }
                    minX = Math.min(minX, u);
                    minY = Math.min(minY, v);
                    maxX = Math.max(maxX, u);
                    maxY = Math.max(maxY, v);
                    any = true;
                }
            }
        }
        if (!any) {
            return projection;
        }
        if (imageWidth != null && imageWidth > 0) {
            minX = Math.max(0, Math.min(imageWidth, minX));
            maxX = Math.max(0, Math.min(imageWidth, maxX));
        }
        if (imageHeight != null && imageHeight > 0) {
            minY = Math.max(0, Math.min(imageHeight, minY));
            maxY = Math.max(0, Math.min(imageHeight, maxY));
        }
        projection.left = minX;
        projection.top = minY;
        projection.right = maxX;
        projection.bottom = maxY;
        projection.clipped = clipped;
        return projection;
    }

    private Calibration requireCalibration(PointCloudFile file, Map<String, Calibration> calibrations) {
        if (file.getSequenceId() == null) {
            throw new BizException("KITTI 导出需要序列标定，文件 " + file.getName() + " 不属于任何序列");
        }
        Calibration calibration = calibrationFor(file.getSequenceId(), calibrations);
        if (calibration == null) {
            throw new BizException("序列 " + file.getSequenceId() + " 缺少标定信息，无法导出 KITTI");
        }
        return calibration;
    }

    private Calibration calibrationFor(String sequenceId, Map<String, Calibration> cache) {
        return cache.computeIfAbsent(sequenceId, id -> {
            Calibration camera = cameraCalibration(id);
            return camera != null ? camera : calibrationMapper.findBySequenceId(id);
        });
    }

    private Calibration cameraCalibration(String sequenceId) {
        Camera chosen = null;
        for (Camera camera : cameraMapper.listBySequence(sequenceId)) {
            if (camera.getIntrinsics() == null || camera.getExtrinsics() == null) {
                continue;
            }
            if ("image_2".equals(camera.getName())) {
                chosen = camera;
                break;
            }
            if (chosen == null) {
                chosen = camera;
            }
        }
        if (chosen == null) {
            return null;
        }
        Calibration calibration = new Calibration();
        calibration.setSequenceId(sequenceId);
        calibration.setIntrinsics(chosen.getIntrinsics());
        calibration.setExtrinsics(chosen.getExtrinsics());
        calibration.setImageWidth(chosen.getImageWidth());
        calibration.setImageHeight(chosen.getImageHeight());
        return calibration;
    }

    private List<Annotation> annotationsByFile(String fileId) {
        return annotationMapper.selectList(new LambdaQueryWrapper<Annotation>()
                .eq(Annotation::getFileId, fileId)
                .eq(Annotation::getDeleted, false)
                .orderByAsc(Annotation::getCreatedAt));
    }

    private List<Annotation> annotationsBySequence(String sequenceId) {
        return annotationMapper.selectList(new LambdaQueryWrapper<Annotation>()
                .eq(Annotation::getSequenceId, sequenceId)
                .eq(Annotation::getDeleted, false)
                .orderByAsc(Annotation::getFrameIndex)
                .orderByAsc(Annotation::getCreatedAt));
    }

    private void putEntry(ZipOutputStream zip, Set<String> entries, String name, String content)
            throws IOException {
        String unique = unique(entries, name);
        zip.putNextEntry(new ZipEntry(unique));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private void putJson(ZipOutputStream zip, Set<String> entries, String name, Object value)
            throws IOException {
        putEntry(zip, entries, name, objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(value));
    }

    private String unique(Set<String> entries, String name) {
        String candidate = name;
        int index = 1;
        while (!entries.add(candidate)) {
            int dot = name.lastIndexOf('.');
            candidate = dot < 0 ? name + "_" + index : name.substring(0, dot) + "_" + index + name.substring(dot);
            index++;
        }
        return candidate;
    }

    private String frameName(PointCloudFile file) {
        if (file.getFrameIndex() != null) {
            return String.format("%06d", file.getFrameIndex());
        }
        return "file_" + file.getId();
    }

    private String labelName(Map<String, LabelClass> labels, String labelId) {
        LabelClass label = labels.get(labelId);
        if (label == null) {
            return "Object";
        }
        return label.getExportName() == null || label.getExportName().isBlank()
                ? label.getName() : label.getExportName();
    }

    private String snapshotLabel(String displayPath, Map<String, LabelClass> labels, String labelId) {
        if (displayPath != null && !displayPath.isBlank()) {
            return displayPath;
        }
        return labelName(labels, labelId);
    }

    private String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private double[][] matrix(String json, int rows, int cols) {
        try {
            var node = objectMapper.readTree(json);
            if (!node.isArray() || node.size() != rows) {
                throw new BizException("标定矩阵维度不正确");
            }
            double[][] result = new double[rows][cols];
            for (int r = 0; r < rows; r++) {
                var row = node.get(r);
                if (!row.isArray() || row.size() != cols) {
                    throw new BizException("标定矩阵维度不正确");
                }
                for (int c = 0; c < cols; c++) {
                    result[r][c] = row.get(c).asDouble();
                }
            }
            return result;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("标定数据损坏");
        }
    }

    private double[] apply(double[][] t, double x, double y, double z) {
        return new double[]{
                t[0][0] * x + t[0][1] * y + t[0][2] * z + t[0][3],
                t[1][0] * x + t[1][1] * y + t[1][2] * z + t[1][3],
                t[2][0] * x + t[2][1] * y + t[2][2] * z + t[2][3]
        };
    }

    private double[] rotate(double[][] t, double x, double y, double z) {
        return new double[]{
                t[0][0] * x + t[0][1] * y + t[0][2] * z,
                t[1][0] * x + t[1][1] * y + t[1][2] * z,
                t[2][0] * x + t[2][1] * y + t[2][2] * z
        };
    }

    private double number(Object value, double fallback) {
        return value instanceof Number n ? n.doubleValue() : fallback;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Map<?, ?> map) {
        return (Map<String, Object>) map;
    }

    private static final class Projection {
        private double left;
        private double top;
        private double right;
        private double bottom;
        private boolean clipped;
    }

    private static final class Stats {
        private int files;
        private int sequences;
        private int annotations;
        private int tracks;
    }
}
