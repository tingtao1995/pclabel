package com.pclabel.dataset;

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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SequenceController {
    private final SequenceService sequenceService;

    @GetMapping("/datasets/{datasetId}/sequences")
    public R<List<SequenceVo>> listByDataset(@PathVariable String datasetId) {
        return R.ok(sequenceService.listByDataset(datasetId));
    }

    @GetMapping("/projects/{projectId}/sequences")
    public R<List<SequenceVo>> listByProject(@PathVariable String projectId) {
        return R.ok(sequenceService.listByProject(projectId));
    }

    @PostMapping("/datasets/{datasetId}/sequences")
    public R<SequenceVo> create(@PathVariable String datasetId, @Valid @RequestBody SequenceRequest req) {
        return R.ok(sequenceService.create(datasetId, req));
    }

    @GetMapping("/sequences/{id}")
    public R<SequenceVo> get(@PathVariable String id) {
        return R.ok(sequenceService.get(id));
    }

    @PutMapping("/sequences/{id}")
    public R<SequenceVo> update(@PathVariable String id, @Valid @RequestBody SequenceRequest req) {
        return R.ok(sequenceService.update(id, req));
    }

    @DeleteMapping("/sequences/{id}")
    public R<Void> delete(@PathVariable String id) {
        sequenceService.delete(id);
        return R.ok();
    }
}
