package com.pclabel.file;

import com.pclabel.common.PageResult;
import com.pclabel.common.R;
import com.pclabel.job.AsyncJob;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/files")
@RequiredArgsConstructor
public class FileController {
    private final FileService fileService;

    @GetMapping
    public R<PageResult<FileVo>> list(@RequestParam(required = false) String projectId,
                                      @RequestParam(required = false) String datasetId,
                                      @RequestParam(required = false) String sequenceId,
                                      @RequestParam(required = false) String status,
                                      @RequestParam(required = false) String keyword,
                                      @RequestParam(defaultValue = "1") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return R.ok(fileService.list(projectId, datasetId, sequenceId, status, keyword, page, size));
    }

    @GetMapping("/{id}")
    public R<FileVo> get(@PathVariable String id) {
        return R.ok(fileService.get(id));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        fileService.delete(id);
        return R.ok();
    }

    @GetMapping("/{id}/meta")
    public R<Map<String, Object>> meta(@PathVariable String id) {
        return R.ok(fileService.meta(id));
    }

    @GetMapping("/{id}/points")
    public ResponseEntity<Resource> points(@PathVariable String id,
                                           @RequestParam(defaultValue = "preview") String level) {
        Resource resource = fileService.points(id, level);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=3600")
                .body(resource);
    }

    @GetMapping("/{id}/thumbnail")
    public ResponseEntity<Resource> thumbnail(@PathVariable String id) {
        Resource resource = fileService.thumbnail(id);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=300")
                .body(resource);
    }

    @PostMapping(value = "/{id}/thumbnail", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<Void> uploadThumbnail(@PathVariable String id, @RequestPart("file") MultipartFile part) {
        fileService.uploadThumbnail(id, part);
        return R.ok();
    }

    @GetMapping("/{id}/download-url")
    public R<Map<String, Object>> downloadUrl(@PathVariable String id) {
        return R.ok(fileService.downloadUrl(id));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable String id) {
        FileVo file = fileService.get(id);
        Resource resource = fileService.download(id);
        String name = file.originalName() == null ? file.name() : file.originalName();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build().toString())
                .body(resource);
    }

    @GetMapping("/{id}/job")
    public R<AsyncJob> job(@PathVariable String id) {
        return R.ok(fileService.job(id));
    }

    @PostMapping("/{id}/reprocess")
    public R<AsyncJob> reprocess(@PathVariable String id) {
        return R.ok(fileService.reprocess(id));
    }

    @GetMapping("/{id}/neighbors")
    public R<List<FileVo>> neighbors(@PathVariable String id,
                                     @RequestParam(defaultValue = "1") int count) {
        return R.ok(fileService.neighbors(id, count));
    }
}
