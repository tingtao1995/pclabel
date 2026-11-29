package com.pclabel.export;

import com.pclabel.common.R;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/exports")
@RequiredArgsConstructor
public class ExportController {
    private final ExportService exportService;
    private final ExportWorker exportWorker;

    @PostMapping
    public R<ExportJobVo> create(@Valid @RequestBody ExportRequest req) {
        ExportStart start = exportService.start(req);
        exportWorker.process(start.job().getId(), start.spec());
        return R.ok(ExportJobVo.from(start.job()));
    }

    @GetMapping("/{jobId}")
    public R<ExportJobVo> get(@PathVariable String jobId) {
        return R.ok(exportService.get(jobId));
    }

    @GetMapping("/{jobId}/download")
    public ResponseEntity<Resource> download(@PathVariable String jobId) {
        Resource resource = exportService.download(jobId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(exportService.downloadName(jobId), StandardCharsets.UTF_8)
                                .build().toString())
                .body(resource);
    }
}
