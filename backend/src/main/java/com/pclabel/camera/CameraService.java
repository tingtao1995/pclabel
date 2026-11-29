package com.pclabel.camera;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pclabel.audit.AuditService;
import com.pclabel.common.BizException;
import com.pclabel.dataset.SequenceContext;
import com.pclabel.dataset.SequenceService;
import com.pclabel.file.LocalStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class CameraService {
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "webp", "bmp");
    private static final int MAX_SCAN_FILES = 20000;
    private static final int MAX_ERRORS = 50;
    private static final Pattern FRAME_PATTERN = Pattern.compile("(\\d+)(?!.*\\d)");
    private static final Pattern NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]{1,64}$");

    private final CameraMapper cameraMapper;
    private final CameraImageMapper imageMapper;
    private final SequenceService sequenceService;
    private final LocalStorageService storage;
    private final ObjectMapper objectMapper;
    private final AuditService auditService;

    @Value("${pclabel.camera.scan-root:}")
    private String scanRoot;

    public List<CameraVo> list(String sequenceId) {
        sequenceService.requireSequence(sequenceId);
        return cameraMapper.listBySequence(sequenceId).stream().map(this::toVo).toList();
    }

    public CameraVo create(String sequenceId, CameraCreateRequest req) {
        SequenceContext ctx = sequenceService.requireSequenceManager(sequenceId);
        String name = validateName(req.name());
        if (cameraMapper.findByName(sequenceId, name) != null) {
            throw BizException.conflict("相机 " + name + " 已存在");
        }
        List<Camera> cameras = cameraMapper.listBySequence(sequenceId);
        Camera camera = new Camera();
        camera.setSequenceId(sequenceId);
        camera.setName(name);
        camera.setSortOrder(req.sortOrder() != null ? req.sortOrder() : cameras.size());
        camera.setSource("MANUAL");
        cameraMapper.insert(camera);
        auditService.log("CREATE", "CAMERA", camera.getId(), Map.of("sequenceId", sequenceId, "projectId", ctx.projectId()));
        return toVo(camera);
    }

    public CameraVo update(String cameraId, CameraUpdateRequest req) {
        Camera camera = requireCamera(cameraId);
        sequenceService.requireSequenceManager(camera.getSequenceId());
        boolean calibrationChanged = false;
        if (req.name() != null) {
            String name = validateName(req.name());
            Camera other = cameraMapper.findByName(camera.getSequenceId(), name);
            if (other != null && !other.getId().equals(cameraId)) {
                throw BizException.conflict("相机 " + name + " 已存在");
            }
            camera.setName(name);
        }
        if (req.sortOrder() != null) {
            camera.setSortOrder(req.sortOrder());
        }
        if (req.intrinsics() != null || req.extrinsics() != null) {
            if (req.intrinsics() == null || req.extrinsics() == null) {
                throw new BizException("内参与外参必须同时提供");
            }
            JsonNode intrinsics = validateMatrix(req.intrinsics(), 3, 3, "内参");
            JsonNode extrinsics = validateMatrix(req.extrinsics(), 4, 4, "外参");
            camera.setIntrinsics(intrinsics.toString());
            camera.setExtrinsics(extrinsics.toString());
            camera.setSource("MANUAL");
            calibrationChanged = true;
        }
        if (req.distortion() != null) {
            camera.setDistortion(validateNumbers(req.distortion(), "畸变参数").toString());
        }
        if (req.imageWidth() != null) {
            camera.setImageWidth(req.imageWidth());
        }
        if (req.imageHeight() != null) {
            camera.setImageHeight(req.imageHeight());
        }
        cameraMapper.updateById(camera);
        if (calibrationChanged) {
            sequenceService.markHasCalibration(camera.getSequenceId(), anyCalibrated(camera.getSequenceId()));
        }
        auditService.log("UPDATE", "CAMERA", cameraId, Map.of("sequenceId", camera.getSequenceId()));
        return toVo(camera);
    }

    public void delete(String cameraId) {
        Camera camera = requireCamera(cameraId);
        sequenceService.requireSequenceManager(camera.getSequenceId());
        List<CameraImage> images = imageMapper.selectList(new LambdaQueryWrapper<CameraImage>()
                .eq(CameraImage::getCameraId, cameraId));
        imageMapper.deleteByCamera(cameraId);
        cameraMapper.deleteById(cameraId);
        for (CameraImage image : images) {
            deleteUploadedFile(image);
        }
        String sequenceId = camera.getSequenceId();
        sequenceService.markHasImage(sequenceId, imageMapper.countBySequence(sequenceId) > 0);
        sequenceService.markHasCalibration(sequenceId, anyCalibrated(sequenceId));
        auditService.log("DELETE", "CAMERA", cameraId, Map.of("sequenceId", sequenceId));
    }

    public List<CameraVo> importKitti(String sequenceId, KittiImportRequest req) {
        sequenceService.requireSequenceManager(sequenceId);
        List<KittiCalibParser.ParsedCamera> parsed = KittiCalibParser.parse(req.calibText());
        int order = 0;
        for (KittiCalibParser.ParsedCamera item : parsed) {
            Camera camera = cameraMapper.findByName(sequenceId, item.name());
            boolean create = camera == null;
            if (create) {
                camera = new Camera();
                camera.setSequenceId(sequenceId);
                camera.setName(item.name());
                camera.setSortOrder(order);
            }
            camera.setIntrinsics(toJson(item.intrinsics()));
            camera.setExtrinsics(toJson(item.extrinsics()));
            camera.setSource("KITTI");
            if (create) {
                cameraMapper.insert(camera);
            } else {
                cameraMapper.updateById(camera);
            }
            order++;
        }
        sequenceService.markHasCalibration(sequenceId, true);
        auditService.log("IMPORT", "CAMERA", sequenceId, Map.of("count", parsed.size()));
        return list(sequenceId);
    }

    public CameraFrameViewVo[] frameViews(String sequenceId, Integer frameIndex) {
        sequenceService.requireSequence(sequenceId);
        List<Camera> cameras = cameraMapper.listBySequence(sequenceId);
        Map<String, CameraImage> images = new LinkedHashMap<>();
        for (CameraImage image : imageMapper.listByFrame(sequenceId, frameIndex)) {
            images.put(image.getCameraId(), image);
        }
        return cameras.stream().map(camera -> {
            CameraImage image = images.get(camera.getId());
            return new CameraFrameViewVo(camera.getId(), camera.getName(), calibrated(camera),
                    node(camera.getIntrinsics()), node(camera.getExtrinsics()), node(camera.getDistortion()),
                    camera.getImageWidth(), camera.getImageHeight(),
                    image == null ? null : toImageVo(image));
        }).toArray(CameraFrameViewVo[]::new);
    }

    public CameraImageVo uploadImage(String cameraId, MultipartFile file, Integer frameIndex, boolean overwrite) {
        Camera camera = requireCamera(cameraId);
        SequenceContext ctx = sequenceService.requireSequenceManager(camera.getSequenceId());
        if (file == null || file.isEmpty()) {
            throw new BizException("图片文件不能为空");
        }
        String originalName = StringUtils.hasText(file.getOriginalFilename())
                ? Paths.get(file.getOriginalFilename()).getFileName().toString() : "image";
        String extension = extension(originalName);
        if (!IMAGE_EXTENSIONS.contains(extension)) {
            throw new BizException("不支持的图片格式，允许: " + String.join(",", IMAGE_EXTENSIONS));
        }
        Integer resolvedFrame = frameIndex != null ? frameIndex : parseFrameIndex(originalName);
        if (resolvedFrame == null || resolvedFrame < 0) {
            throw new BizException("无法从文件名识别帧号，请手动指定帧号");
        }
        CameraImage existing = imageMapper.findByCameraAndFrame(cameraId, resolvedFrame);
        if (existing != null && !overwrite) {
            throw BizException.conflict("帧 " + resolvedFrame + " 已有图片，可选择覆盖");
        }
        Path dest = storage.cameraImagePath(ctx.projectId(), ctx.dataset().getId(),
                camera.getSequenceId(), cameraId, resolvedFrame, originalName);
        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(dest.getParent());
            Files.copy(in, dest, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new BizException("保存图片失败: " + e.getMessage());
        }
        if (!Files.isRegularFile(dest)) {
            throw new BizException("保存图片失败: 文件未写入 " + dest);
        }
        Integer[] size = imageSize(dest);
        if (camera.getImageWidth() == null && size[0] != null && size[1] != null) {
            camera.setImageWidth(size[0]);
            camera.setImageHeight(size[1]);
            cameraMapper.updateById(camera);
        }
        CameraImage image = existing != null ? existing : new CameraImage();
        image.setCameraId(cameraId);
        image.setSequenceId(camera.getSequenceId());
        image.setFrameIndex(resolvedFrame);
        String oldPath = existing == null ? null : existing.getPath();
        image.setPath(storage.relative(dest));
        image.setOriginalName(originalName);
        image.setWidth(size[0]);
        image.setHeight(size[1]);
        try {
            image.setSizeBytes(Files.size(dest));
        } catch (IOException e) {
            image.setSizeBytes(file.getSize());
        }
        image.setSource("UPLOAD");
        if (existing == null) {
            imageMapper.insert(image);
        } else {
            image.setUpdatedAt(null);
            imageMapper.updateById(image);
            if (oldPath != null && !oldPath.equals(image.getPath())) {
                deleteUploadedFile(existing);
            }
        }
        sequenceService.markHasImage(camera.getSequenceId(), true);
        auditService.log("UPLOAD", "CAMERA_IMAGE", image.getId(),
                Map.of("cameraId", cameraId, "frameIndex", resolvedFrame));
        return toImageVo(image);
    }

    public void deleteImage(String imageId) {
        CameraImage image = requireImage(imageId);
        Camera camera = requireCamera(image.getCameraId());
        sequenceService.requireSequenceManager(camera.getSequenceId());
        imageMapper.deleteById(imageId);
        deleteUploadedFile(image);
        sequenceService.markHasImage(camera.getSequenceId(), imageMapper.countBySequence(camera.getSequenceId()) > 0);
        auditService.log("DELETE", "CAMERA_IMAGE", imageId, Map.of("cameraId", camera.getId()));
    }

    public ImageContent content(String imageId) {
        CameraImage image = requireImage(imageId);
        Camera camera = cameraMapper.selectById(image.getCameraId());
        if (camera == null) {
            throw BizException.notFound("相机图片");
        }
        sequenceService.requireSequence(camera.getSequenceId());
        Path path = storage.resolveStored(image.getPath());
        if (!Files.isRegularFile(path)) {
            throw BizException.notFound("相机图片文件");
        }
        return new ImageContent(path, contentType(path, image.getOriginalName()), image.getUpdatedAt());
    }

    public ScanResult scan(String sequenceId, ScanRequest req) {
        SequenceContext ctx = sequenceService.requireSequenceManager(sequenceId);
        if (req == null || !StringUtils.hasText(req.directory())) {
            throw new BizException("扫描目录不能为空");
        }
        Path root;
        try {
            root = Paths.get(req.directory().trim()).toRealPath();
        } catch (IOException e) {
            throw new BizException("目录不存在或无法访问: " + req.directory());
        }
        if (!Files.isDirectory(root)) {
            throw new BizException("扫描路径不是目录: " + req.directory());
        }
        enforceScanRoot(root);
        boolean overwrite = Boolean.TRUE.equals(req.overwrite());

        Map<String, KittiCalibParser.ParsedCamera> parsed = parseCalibIfPresent(root);
        List<String> errors = new ArrayList<>();
        List<String> camerasTouched = new ArrayList<>();
        int imported = 0;
        int updated = 0;
        int skipped = 0;

        List<Path> cameraDirs = new ArrayList<>();
        List<Path> flatFiles = new ArrayList<>();
        try (Stream<Path> entries = Files.list(root)) {
            List<Path> sorted = entries.sorted(Comparator.comparing(Path::toString)).toList();
            for (Path entry : sorted) {
                if (Files.isDirectory(entry)) {
                    String folder = entry.getFileName().toString();
                    if (!folder.startsWith(".") && !"calib".equalsIgnoreCase(folder)) {
                        cameraDirs.add(entry);
                    }
                } else if (Files.isRegularFile(entry) && isImageFile(entry)) {
                    flatFiles.add(entry);
                }
            }
        } catch (IOException e) {
            throw new BizException("读取目录失败: " + e.getMessage());
        }

        int[] budget = {MAX_SCAN_FILES};
        if (!cameraDirs.isEmpty()) {
            int order = 0;
            for (Path dir : cameraDirs) {
                String name = dir.getFileName().toString();
                KittiCalibParser.ParsedCamera calib = findParsed(parsed, name);
                Camera camera;
                try {
                    camera = upsertScannedCamera(sequenceId, name, order, calib);
                } catch (BizException e) {
                    addError(errors, name + ": " + e.getMessage());
                    order++;
                    continue;
                }
                order++;
                camerasTouched.add(camera.getName());
                ScanCounter counter = scanFiles(sequenceId, camera, dir, overwrite, budget, errors);
                imported += counter.imported;
                updated += counter.updated;
                skipped += counter.skipped;
            }
        }
        if (!flatFiles.isEmpty()) {
            String name = StringUtils.hasText(req.cameraName())
                    ? req.cameraName().trim() : root.getFileName().toString();
            KittiCalibParser.ParsedCamera calib = findParsed(parsed, name);
            if (calib == null && parsed.size() == 1) {
                calib = parsed.values().iterator().next();
            }
            Camera camera;
            try {
                camera = upsertScannedCamera(sequenceId, name, cameraDirs.size(), calib);
            } catch (BizException e) {
                throw new BizException("相机名称无效: " + e.getMessage());
            }
            camerasTouched.add(camera.getName());
            for (Path file : flatFiles) {
                if (budget[0] <= 0) {
                    addError(errors, "已达到单次扫描文件上限 " + MAX_SCAN_FILES);
                    break;
                }
                ScanCounter counter = importScannedFile(sequenceId, camera, file, overwrite, errors);
                imported += counter.imported;
                updated += counter.updated;
                skipped += counter.skipped;
                budget[0]--;
            }
        }
        if (camerasTouched.isEmpty()) {
            throw new BizException("目录下未找到图片（支持 png/jpg/jpeg/webp/bmp）");
        }
        if (imageMapper.countBySequence(sequenceId) > 0) {
            sequenceService.markHasImage(sequenceId, true);
        }
        sequenceService.markHasCalibration(sequenceId, anyCalibrated(sequenceId));
        auditService.log("SCAN", "CAMERA", sequenceId, Map.of("directory", root.toString(),
                "projectId", ctx.projectId(), "imported", imported));
        return new ScanResult(camerasTouched, imported, updated, skipped, errors);
    }

    public record ImageContent(Path path, String contentType, String updatedAt) {
    }

    private record ScanCounter(int imported, int updated, int skipped) {
    }

    private ScanCounter scanFiles(String sequenceId, Camera camera, Path dir, boolean overwrite,
                                  int[] budget, List<String> errors) {
        int imported = 0;
        int updated = 0;
        int skipped = 0;
        try (Stream<Path> files = Files.list(dir)) {
            List<Path> sorted = files.filter(Files::isRegularFile).filter(this::isImageFile)
                    .sorted(Comparator.comparing(Path::toString)).toList();
            for (Path file : sorted) {
                if (budget[0] <= 0) {
                    addError(errors, "已达到单次扫描文件上限 " + MAX_SCAN_FILES);
                    break;
                }
                ScanCounter counter = importScannedFile(sequenceId, camera, file, overwrite, errors);
                imported += counter.imported;
                updated += counter.updated;
                skipped += counter.skipped;
                budget[0]--;
            }
        } catch (IOException e) {
            addError(errors, dir.getFileName() + ": " + e.getMessage());
        }
        return new ScanCounter(imported, updated, skipped);
    }

    private ScanCounter importScannedFile(String sequenceId, Camera camera, Path file, boolean overwrite,
                                          List<String> errors) {
        Integer frame = parseFrameIndex(file.getFileName().toString());
        if (frame == null || frame < 0) {
            addError(errors, file.getFileName() + ": 文件名中没有可用帧号");
            return new ScanCounter(0, 0, 1);
        }
        CameraImage existing = imageMapper.findByCameraAndFrame(camera.getId(), frame);
        if (existing != null && !overwrite) {
            return new ScanCounter(0, 0, 1);
        }
        Path real;
        try {
            real = file.toRealPath();
        } catch (IOException e) {
            addError(errors, file.getFileName() + ": " + e.getMessage());
            return new ScanCounter(0, 0, 1);
        }
        Integer[] size = imageSize(real);
        if (camera.getImageWidth() == null && size[0] != null && size[1] != null) {
            camera.setImageWidth(size[0]);
            camera.setImageHeight(size[1]);
            cameraMapper.updateById(camera);
        }
        CameraImage image = existing != null ? existing : new CameraImage();
        image.setCameraId(camera.getId());
        image.setSequenceId(sequenceId);
        image.setFrameIndex(frame);
        image.setPath(real.toString());
        image.setOriginalName(file.getFileName().toString());
        image.setWidth(size[0]);
        image.setHeight(size[1]);
        try {
            image.setSizeBytes(Files.size(real));
        } catch (IOException e) {
            image.setSizeBytes(0L);
        }
        image.setSource("SCAN");
        if (existing == null) {
            imageMapper.insert(image);
            return new ScanCounter(1, 0, 0);
        }
        image.setUpdatedAt(null);
        imageMapper.updateById(image);
        return new ScanCounter(0, 1, 0);
    }

    private Camera upsertScannedCamera(String sequenceId, String name, int order,
                                       KittiCalibParser.ParsedCamera calib) {
        validateName(name);
        Camera camera = cameraMapper.findByName(sequenceId, name);
        boolean create = camera == null;
        if (create) {
            camera = new Camera();
            camera.setSequenceId(sequenceId);
            camera.setName(name);
            camera.setSortOrder(order);
            camera.setSource("SCAN");
        }
        if (calib != null) {
            camera.setIntrinsics(toJson(calib.intrinsics()));
            camera.setExtrinsics(toJson(calib.extrinsics()));
            camera.setSource("KITTI");
        }
        if (create) {
            cameraMapper.insert(camera);
        } else {
            cameraMapper.updateById(camera);
        }
        return camera;
    }

    private Map<String, KittiCalibParser.ParsedCamera> parseCalibIfPresent(Path root) {
        Path calibFile = root.resolve("calib.txt");
        if (!Files.isRegularFile(calibFile)) {
            Path calibDir = root.resolve("calib");
            if (Files.isDirectory(calibDir)) {
                try (Stream<Path> files = Files.list(calibDir)) {
                    calibFile = files.filter(Files::isRegularFile)
                            .sorted(Comparator.comparing(Path::toString)).findFirst().orElse(null);
                } catch (IOException e) {
                    return Map.of();
                }
            }
        }
        if (calibFile == null || !Files.isRegularFile(calibFile)) {
            return Map.of();
        }
        try {
            String text = Files.readString(calibFile);
            Map<String, KittiCalibParser.ParsedCamera> result = new LinkedHashMap<>();
            for (KittiCalibParser.ParsedCamera camera : KittiCalibParser.parse(text)) {
                result.put(camera.name(), camera);
            }
            return result;
        } catch (Exception e) {
            return Map.of();
        }
    }

    private KittiCalibParser.ParsedCamera findParsed(Map<String, KittiCalibParser.ParsedCamera> parsed,
                                                     String name) {
        KittiCalibParser.ParsedCamera exact = parsed.get(name);
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<String, KittiCalibParser.ParsedCamera> entry : parsed.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private void enforceScanRoot(Path root) {
        if (!StringUtils.hasText(scanRoot)) {
            return;
        }
        try {
            Path allowed = Paths.get(scanRoot.trim()).toRealPath();
            if (!root.startsWith(allowed)) {
                throw BizException.forbidden("扫描目录必须位于 " + allowed);
            }
        } catch (IOException e) {
            throw new BizException("扫描根目录配置无效: " + scanRoot);
        }
    }

    private Camera requireCamera(String cameraId) {
        Camera camera = cameraMapper.selectById(cameraId);
        if (camera == null) {
            throw BizException.notFound("相机");
        }
        return camera;
    }

    private CameraImage requireImage(String imageId) {
        CameraImage image = imageMapper.selectById(imageId);
        if (image == null) {
            throw BizException.notFound("相机图片");
        }
        return image;
    }

    private String validateName(String name) {
        if (!StringUtils.hasText(name)) {
            throw new BizException("相机名称不能为空");
        }
        String trimmed = name.trim();
        if (!NAME_PATTERN.matcher(trimmed).matches()) {
            throw new BizException("相机名称仅支持字母、数字、下划线、点和短横线，最长 64 字符");
        }
        return trimmed;
    }

    private JsonNode validateMatrix(Object raw, int rows, int cols, String label) {
        JsonNode node = objectMapper.valueToTree(raw);
        if (node == null || !node.isArray() || node.size() != rows) {
            throw new BizException(label + "必须是 " + rows + "x" + cols + " 的二维数组");
        }
        for (JsonNode row : node) {
            if (!row.isArray() || row.size() != cols) {
                throw new BizException(label + "必须是 " + rows + "x" + cols + " 的二维数组");
            }
            for (JsonNode value : row) {
                if (!value.isNumber() || !Double.isFinite(value.asDouble())) {
                    throw new BizException(label + "包含非法数值");
                }
            }
        }
        return node;
    }

    private JsonNode validateNumbers(Object raw, String label) {
        JsonNode node = objectMapper.valueToTree(raw);
        if (node == null || !node.isArray()) {
            throw new BizException(label + "必须是数值数组");
        }
        for (JsonNode value : node) {
            if (!value.isNumber() || !Double.isFinite(value.asDouble())) {
                throw new BizException(label + "包含非法数值");
            }
        }
        return node;
    }

    private String toJson(double[][] matrix) {
        try {
            return objectMapper.writeValueAsString(matrix);
        } catch (Exception e) {
            throw new BizException("标定序列化失败");
        }
    }

    private CameraVo toVo(Camera camera) {
        return new CameraVo(camera.getId(), camera.getSequenceId(), camera.getName(),
                camera.getSortOrder(), camera.getSource(), node(camera.getIntrinsics()),
                node(camera.getExtrinsics()), node(camera.getDistortion()),
                camera.getImageWidth(), camera.getImageHeight(), calibrated(camera),
                imageMapper.countByCamera(camera.getId()), camera.getCreatedAt());
    }

    private CameraImageVo toImageVo(CameraImage image) {
        return new CameraImageVo(image.getId(), image.getFrameIndex(), image.getOriginalName(),
                image.getWidth(), image.getHeight(), image.getUpdatedAt());
    }

    private JsonNode node(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            throw new BizException("相机标定数据损坏");
        }
    }

    private boolean calibrated(Camera camera) {
        return StringUtils.hasText(camera.getIntrinsics()) && StringUtils.hasText(camera.getExtrinsics());
    }

    private boolean anyCalibrated(String sequenceId) {
        return cameraMapper.listBySequence(sequenceId).stream().anyMatch(this::calibrated);
    }

    private void deleteUploadedFile(CameraImage image) {
        if (image == null || !"UPLOAD".equals(image.getSource()) || image.getPath() == null) {
            return;
        }
        if (storage.isInsideRoot(image.getPath())) {
            storage.deleteQuietly(storage.resolveStored(image.getPath()));
        }
    }

    private boolean isImageFile(Path file) {
        return IMAGE_EXTENSIONS.contains(extension(file.getFileName().toString()));
    }

    private String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private Integer parseFrameIndex(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String stem = dot < 0 ? fileName : fileName.substring(0, dot);
        Matcher matcher = FRAME_PATTERN.matcher(stem);
        if (!matcher.find()) {
            return null;
        }
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer[] imageSize(Path path) {
        try {
            BufferedImage buffered = ImageIO.read(path.toFile());
            if (buffered != null) {
                return new Integer[]{buffered.getWidth(), buffered.getHeight()};
            }
        } catch (Exception ignored) {
        }
        return new Integer[]{null, null};
    }

    private String contentType(Path path, String originalName) {
        String ext = extension(originalName != null ? originalName : path.getFileName().toString());
        return switch (ext) {
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            case "bmp" -> "image/bmp";
            default -> "image/jpeg";
        };
    }

    private void addError(List<String> errors, String message) {
        if (errors.size() < MAX_ERRORS) {
            errors.add(message);
        }
    }
}
