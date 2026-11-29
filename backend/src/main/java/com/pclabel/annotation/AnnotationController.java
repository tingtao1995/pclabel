package com.pclabel.annotation;

import com.pclabel.common.R;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AnnotationController {
    private final AnnotationService annotationService;

    @GetMapping("/files/{fileId}/annotations")
    public R<List<AnnotationVo>> listByFile(@PathVariable String fileId) {
        return R.ok(annotationService.listByFile(fileId));
    }

    @PostMapping("/files/{fileId}/annotations")
    public R<AnnotationVo> create(@PathVariable String fileId, @Valid @RequestBody AnnotationRequest req) {
        return R.ok(annotationService.create(fileId, req));
    }

    @PutMapping("/annotations/{id}")
    public R<AnnotationVo> update(@PathVariable String id, @Valid @RequestBody AnnotationUpdateRequest req) {
        return R.ok(annotationService.update(id, req));
    }

    @DeleteMapping("/annotations/{id}")
    public R<Void> delete(@PathVariable String id, @RequestParam Integer version) {
        annotationService.delete(id, version);
        return R.ok();
    }

    @PutMapping("/files/{fileId}/annotations/batch")
    public R<BatchSaveResult> batchSave(@PathVariable String fileId,
                                        @Valid @RequestBody BatchAnnotationRequest req) {
        return R.ok(annotationService.batchSave(fileId, req));
    }

    @PutMapping("/sequences/{sequenceId}/annotations/batch")
    public R<BatchSaveResult> batchSaveSequence(@PathVariable String sequenceId,
                                                @Valid @RequestBody BatchAnnotationRequest req) {
        return R.ok(annotationService.batchSave(null, req));
    }

    @GetMapping("/files/{fileId}/history")
    public R<List<AnnotationHistory>> history(@PathVariable String fileId) {
        return R.ok(annotationService.history(fileId));
    }

    @GetMapping("/sequences/{sequenceId}/annotations")
    public R<SequenceAnnotationsVo> sequenceAnnotations(@PathVariable String sequenceId,
                                                        @RequestParam(required = false) Integer frameStart,
                                                        @RequestParam(required = false) Integer frameEnd) {
        return R.ok(annotationService.sequenceAnnotations(sequenceId, frameStart, frameEnd));
    }
}
