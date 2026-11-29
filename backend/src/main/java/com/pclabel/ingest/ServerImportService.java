package com.pclabel.ingest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pclabel.audit.AuditService;
import com.pclabel.camera.Camera;
import com.pclabel.camera.CameraImage;
import com.pclabel.camera.CameraImageMapper;
import com.pclabel.camera.CameraMapper;
import com.pclabel.camera.KittiCalibParser;
import com.pclabel.common.BizException;
import com.pclabel.common.SecurityUtils;
import com.pclabel.dataset.Dataset;
import com.pclabel.dataset.DatasetMapper;
import com.pclabel.dataset.Sequence;
import com.pclabel.dataset.SequenceMapper;
import com.pclabel.file.PointCloudFile;
import com.pclabel.file.PointCloudFileMapper;
import com.pclabel.project.ProjectAccess;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Registers sequences that already live on a server-mounted directory. Point cloud files are
 * referenced in place and converted on first access; camera images are read in place.
 *
 * <p>Every sequence directory must contain {@code pcd/}, {@code images/} and {@code calib/}.
 * The selected path is imported as one sequence when it is itself a sequence directory,
 * otherwise each immediate subdirectory is imported as a sequence.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ServerImportService {
    private static final Pattern FRAME_TOKEN = Pattern.compile("(\\d+)$");
    private static final Set<String> CLOUD_EXTENSIONS = Set.of("pcd", "ply", "bin", "las", "laz", "xyz");
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "webp", "bmp");
    private static final Set<String> NON_CAMERA_DIRS =
            Set.of("pcd", "calib", "images", "gps_odom", "gps", "odom", "raw", "calibration");
    private static final int MAX_WARNINGS = 50;

    private final ProjectAccess access;
    private final DatasetMapper datasetMapper;
    private final SequenceMapper sequenceMapper;
    private final PointCloudFileMapper fileMapper;
    private final CameraMapper cameraMapper;
    private final CameraImageMapper imageMapper;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Value("${pclabel.import.allowed-roots:}")
    private String allowedRoots;

    private record CameraDir(String name, Path dir) {
    }

    @Transactional(rollbackFor = Exception.class)
    public ServerImportBatchResult importSequences(String datasetId, ServerImportRequest req) {
        Dataset dataset = datasetMapper.selectById(datasetId);
        if (dataset == null || Boolean.TRUE.equals(dataset.getDeleted())) {
            throw BizException.notFound("数据集");
        }
        access.requireManager(dataset.getProjectId());
        if (!"SEQUENCE".equals(dataset.getType())) {
            throw new BizException("仅序列类型的数据集可以导入序列");
        }

        Path root = resolveRoot(req.path());
        List<Path> sequenceDirs = resolveSequenceDirs(root);
        validateSequenceNames(datasetId, sequenceDirs);

        double fps = req.fps() != null && req.fps() > 0 ? req.fps() : 10.0;
        String projectId = dataset.getProjectId();
        String userId = SecurityUtils.currentUserId();

        List<ImportedSequence> imported = new ArrayList<>();
        for (Path dir : sequenceDirs) {
            imported.add(importOne(projectId, dataset, dir, fps, userId));
        }

        auditService.log("IMPORT", "DATASET", datasetId, Map.of(
                "directory", root.toString(), "sequences", imported.size(),
                "names", imported.stream().map(ImportedSequence::sequenceName).toList()));

        return new ServerImportBatchResult(datasetId, dataset.getName(), imported);
    }

    private List<Path> resolveSequenceDirs(Path root) {
        if (isSequenceDir(root)) {
            return List.of(root);
        }
        List<Path> subdirs = listSubdirs(root);
        if (subdirs.isEmpty()) {
            throw new BizException("未找到序列文件夹：目录需包含 pcd、images、calib 子目录，或包含多个这样的子目录: " + root);
        }
        List<String> invalid = subdirs.stream()
                .filter(dir -> !isSequenceDir(dir))
                .map(dir -> dir.getFileName().toString())
                .toList();
        if (!invalid.isEmpty()) {
            throw new BizException("以下文件夹缺少 pcd、images、calib 子目录，本次导入已取消: " + String.join("、", invalid));
        }
        return subdirs;
    }

    private boolean isSequenceDir(Path dir) {
        return Files.isDirectory(dir.resolve("pcd"))
                && Files.isDirectory(dir.resolve("images"))
                && Files.isDirectory(dir.resolve("calib"));
    }

    private List<Path> listSubdirs(Path parent) {
        try (Stream<Path> entries = Files.list(parent)) {
            return entries
                    .filter(Files::isDirectory)
                    .filter(path -> !path.getFileName().toString().startsWith("."))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
        } catch (IOException e) {
            throw new BizException("读取目录失败: " + parent);
        }
    }

    private void validateSequenceNames(String datasetId, List<Path> dirs) {
        Set<String> seen = new HashSet<>();
        for (Path dir : dirs) {
            String name = dir.getFileName().toString();
            if (!seen.add(name)) {
                throw BizException.conflict("待导入的序列名称重复: " + name);
            }
            long existing = sequenceMapper.selectCount(new LambdaQueryWrapper<Sequence>()
                    .eq(Sequence::getDatasetId, datasetId)
                    .eq(Sequence::getName, name));
            if (existing > 0) {
                throw BizException.conflict("序列名称已存在: " + name);
            }
        }
    }

    private ImportedSequence importOne(String projectId, Dataset dataset, Path root, double fps, String userId) {
        String name = root.getFileName().toString();
        List<Path> clouds = listFiles(root.resolve("pcd"), CLOUD_EXTENSIONS);
        if (clouds.isEmpty()) {
            throw new BizException("序列「" + name + "」的 pcd 目录下未找到点云文件");
        }

        Map<String, Integer> tokenToFrame = new LinkedHashMap<>();
        for (int index = 0; index < clouds.size(); index++) {
            String token = frameToken(clouds.get(index));
            if (token != null) {
                tokenToFrame.putIfAbsent(token, index);
            }
        }

        Sequence sequence = new Sequence();
        sequence.setDatasetId(dataset.getId());
        sequence.setName(name);
        sequence.setFrameCount(clouds.size());
        sequence.setFps(fps);
        sequence.setStartFrameIndex(0);
        sequence.setHasImage(false);
        sequence.setHasCalibration(false);
        sequence.setDescription(root.toString());
        sequenceMapper.insert(sequence);

        for (int index = 0; index < clouds.size(); index++) {
            Path cloud = clouds.get(index);
            PointCloudFile file = new PointCloudFile();
            file.setProjectId(projectId);
            file.setDatasetId(dataset.getId());
            file.setName(cloud.getFileName().toString());
            file.setOriginalName(cloud.getFileName().toString());
            file.setFormat(extension(cloud.getFileName().toString()));
            file.setSequenceId(sequence.getId());
            file.setFrameIndex(index);
            file.setSizeBytes(sizeOf(cloud));
            file.setMd5("");
            file.setRawPath(cloud.toAbsolutePath().toString());
            file.setStatus("SOURCE");
            file.setUploadedBy(userId);
            file.setDeleted(false);
            fileMapper.insert(file);
        }

        List<String> warnings = new ArrayList<>();
        List<CameraDir> cameraDirs = cameraDirs(root);
        int cameraCount = 0;
        int imageCount = 0;
        int skipped = 0;
        int order = 0;
        for (CameraDir cameraDir : cameraDirs) {
            String cameraName = cameraDir.name();
            if (!cameraName.matches("^[A-Za-z0-9_.-]{1,64}$")) {
                addWarning(warnings, cameraName + ": 相机名称包含不支持的字符，已跳过");
                continue;
            }
            KittiCalibParser.ParsedCamera calib = parseCalib(root, cameraDir.dir(), cameraName, warnings);
            List<Path> images = listFiles(cameraDir.dir(), IMAGE_EXTENSIONS);
            if (images.isEmpty()) {
                continue;
            }
            Camera camera = new Camera();
            camera.setSequenceId(sequence.getId());
            camera.setName(cameraName);
            camera.setSortOrder(order++);
            camera.setSource(calib != null ? "KITTI" : "SCAN");
            if (calib != null) {
                camera.setIntrinsics(toJson(calib.intrinsics()));
                camera.setExtrinsics(toJson(calib.extrinsics()));
            }
            Integer[] dimensions = imageSize(images.get(0));
            camera.setImageWidth(dimensions[0]);
            camera.setImageHeight(dimensions[1]);
            cameraMapper.insert(camera);
            cameraCount++;

            Set<Integer> usedFrames = new HashSet<>();
            for (int position = 0; position < images.size(); position++) {
                Path image = images.get(position);
                Integer frame = frameFor(image, tokenToFrame, position, clouds.size(), images.size());
                if (frame == null || !usedFrames.add(frame)) {
                    skipped++;
                    continue;
                }
                CameraImage record = new CameraImage();
                record.setCameraId(camera.getId());
                record.setSequenceId(sequence.getId());
                record.setFrameIndex(frame);
                record.setPath(image.toAbsolutePath().toString());
                record.setOriginalName(image.getFileName().toString());
                record.setWidth(dimensions[0]);
                record.setHeight(dimensions[1]);
                record.setSizeBytes(sizeOf(image));
                record.setSource("SCAN");
                imageMapper.insert(record);
                imageCount++;
            }
        }

        sequence.setHasImage(imageCount > 0);
        sequence.setHasCalibration(cameraCount > 0 && cameraMapper.listBySequence(sequence.getId()).stream()
                .anyMatch(c -> StringUtils.hasText(c.getIntrinsics()) && StringUtils.hasText(c.getExtrinsics())));
        sequenceMapper.updateById(sequence);
        sequenceMapper.refreshFrameCount(sequence.getId());

        return new ImportedSequence(sequence.getId(), name, clouds.size(), cameraCount, imageCount, skipped, warnings);
    }

    private Path resolveRoot(String rawPath) {
        if (!StringUtils.hasText(rawPath)) {
            throw new BizException("请填写服务器数据目录");
        }
        Path given = Paths.get(rawPath.trim());
        if (!given.isAbsolute()) {
            throw new BizException("请填写绝对路径，例如 /Data_two/tingtao/02_data/dataset_root");
        }
        Path root;
        try {
            root = given.toRealPath();
        } catch (IOException e) {
            throw new BizException("目录不存在或无法访问: " + rawPath);
        }
        if (!Files.isDirectory(root) || !Files.isReadable(root)) {
            throw new BizException("目录不存在或无法访问: " + rawPath);
        }
        if (StringUtils.hasText(allowedRoots)) {
            boolean allowed = false;
            for (String candidate : allowedRoots.split(",")) {
                if (!StringUtils.hasText(candidate)) {
                    continue;
                }
                try {
                    if (root.startsWith(Paths.get(candidate.trim()).toRealPath())) {
                        allowed = true;
                        break;
                    }
                } catch (IOException ignored) {
                }
            }
            if (!allowed) {
                throw BizException.forbidden("数据目录必须位于 " + allowedRoots);
            }
        }
        return root;
    }

    private List<Path> listFiles(Path dir, Set<String> extensions) {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(dir)) {
            return entries
                    .filter(Files::isRegularFile)
                    .filter(path -> extensions.contains(extension(path.getFileName().toString())))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
        } catch (IOException e) {
            throw new BizException("读取目录失败: " + dir);
        }
    }

    private List<CameraDir> cameraDirs(Path root) {
        Path imagesRoot = root.resolve("images");
        List<CameraDir> subdirs = cameraSubdirs(imagesRoot);
        if (!subdirs.isEmpty()) {
            return subdirs;
        }
        if (!listFiles(imagesRoot, IMAGE_EXTENSIONS).isEmpty()) {
            return List.of(new CameraDir("camera", imagesRoot));
        }
        return List.of();
    }

    private List<CameraDir> cameraSubdirs(Path parent) {
        if (!Files.isDirectory(parent)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(parent)) {
            return entries
                    .filter(Files::isDirectory)
                    .filter(path -> !NON_CAMERA_DIRS.contains(path.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .filter(path -> !listFiles(path, IMAGE_EXTENSIONS).isEmpty())
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .map(path -> new CameraDir(path.getFileName().toString(), path))
                    .toList();
        } catch (IOException e) {
            throw new BizException("读取目录失败: " + parent);
        }
    }

    private KittiCalibParser.ParsedCamera parseCalib(Path root, Path cameraDir, String name, List<String> warnings) {
        Path file = root.resolve("calib").resolve(name + ".txt");
        if (!Files.isRegularFile(file)) {
            file = cameraDir.resolve("calib.txt");
        }
        if (!Files.isRegularFile(file)) {
            file = root.resolve("calib.txt");
        }
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            return KittiCalibParser.parseCamera(Files.readString(file), name);
        } catch (Exception e) {
            addWarning(warnings, name + ": 标定解析失败 " + e.getMessage());
            return null;
        }
    }

    private Integer frameFor(Path image, Map<String, Integer> tokenToFrame, int position,
                             int frameCount, int imageCount) {
        String token = frameToken(image);
        if (token != null) {
            Integer frame = tokenToFrame.get(token);
            if (frame != null) {
                return frame;
            }
        }
        if (imageCount == frameCount) {
            return position;
        }
        return null;
    }

    private String frameToken(Path file) {
        String stem = file.getFileName().toString();
        int dot = stem.lastIndexOf('.');
        if (dot > 0) {
            stem = stem.substring(0, dot);
        }
        Matcher matcher = FRAME_TOKEN.matcher(stem);
        return matcher.find() ? matcher.group(1) : null;
    }

    private Integer[] imageSize(Path image) {
        try {
            BufferedImage read = ImageIO.read(image.toFile());
            if (read != null) {
                return new Integer[]{read.getWidth(), read.getHeight()};
            }
        } catch (IOException e) {
            log.debug("Unable to read image size {}", image, e);
        }
        return new Integer[]{null, null};
    }

    private long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return 0;
        }
    }

    private String toJson(double[][] matrix) {
        try {
            return objectMapper.writeValueAsString(matrix);
        } catch (Exception e) {
            throw new BizException("标定序列化失败");
        }
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static void addWarning(List<String> warnings, String message) {
        if (warnings.size() < MAX_WARNINGS) {
            warnings.add(message);
        }
    }
}
