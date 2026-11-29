package com.pclabel.camera;

import com.pclabel.common.R;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CameraController {
    private final CameraService cameraService;

    @GetMapping("/sequences/{sequenceId}/cameras")
    public R<List<CameraVo>> list(@PathVariable String sequenceId) {
        return R.ok(cameraService.list(sequenceId));
    }

    @PostMapping("/sequences/{sequenceId}/cameras")
    public R<CameraVo> create(@PathVariable String sequenceId, @RequestBody CameraCreateRequest req) {
        return R.ok(cameraService.create(sequenceId, req));
    }

    @PutMapping("/cameras/{cameraId}")
    public R<CameraVo> update(@PathVariable String cameraId, @RequestBody CameraUpdateRequest req) {
        return R.ok(cameraService.update(cameraId, req));
    }

    @DeleteMapping("/cameras/{cameraId}")
    public R<Void> delete(@PathVariable String cameraId) {
        cameraService.delete(cameraId);
        return R.ok();
    }

    @PostMapping("/sequences/{sequenceId}/cameras/kitti")
    public R<List<CameraVo>> importKitti(@PathVariable String sequenceId, @RequestBody KittiImportRequest req) {
        return R.ok(cameraService.importKitti(sequenceId, req));
    }

    @PostMapping("/sequences/{sequenceId}/cameras/scan")
    public R<ScanResult> scan(@PathVariable String sequenceId, @RequestBody ScanRequest req) {
        return R.ok(cameraService.scan(sequenceId, req));
    }

    @PostMapping(value = "/cameras/{cameraId}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<CameraImageVo> upload(@PathVariable String cameraId,
                                   @RequestPart("file") MultipartFile file,
                                   @RequestParam(required = false) Integer frameIndex,
                                   @RequestParam(defaultValue = "false") boolean overwrite) {
        return R.ok(cameraService.uploadImage(cameraId, file, frameIndex, overwrite));
    }

    @DeleteMapping("/camera-images/{imageId}")
    public R<Void> deleteImage(@PathVariable String imageId) {
        cameraService.deleteImage(imageId);
        return R.ok();
    }

    @GetMapping("/sequences/{sequenceId}/camera-views")
    public R<List<CameraFrameViewVo>> frameViews(@PathVariable String sequenceId,
                                                 @RequestParam Integer frameIndex) {
        return R.ok(List.of(cameraService.frameViews(sequenceId, frameIndex)));
    }

    @GetMapping("/camera-images/{imageId}/content")
    public ResponseEntity<Resource> content(@PathVariable String imageId) {
        CameraService.ImageContent content = cameraService.content(imageId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.contentType()))
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=300")
                .body(new FileSystemResource(content.path()));
    }
}
