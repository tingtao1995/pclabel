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
public class DatasetController {
    private final DatasetService datasetService;

    @GetMapping("/projects/{projectId}/datasets")
    public R<List<DatasetVo>> list(@PathVariable String projectId) {
        return R.ok(datasetService.list(projectId));
    }

    @PostMapping("/projects/{projectId}/datasets")
    public R<DatasetVo> create(@PathVariable String projectId, @Valid @RequestBody DatasetRequest req) {
        return R.ok(datasetService.create(projectId, req));
    }

    @GetMapping("/datasets/{id}")
    public R<Dataset> get(@PathVariable String id) {
        return R.ok(datasetService.get(id));
    }

    @PutMapping("/datasets/{id}")
    public R<DatasetVo> update(@PathVariable String id, @Valid @RequestBody DatasetRequest req) {
        return R.ok(datasetService.update(id, req));
    }

    @DeleteMapping("/datasets/{id}")
    public R<Void> delete(@PathVariable String id) {
        datasetService.delete(id);
        return R.ok();
    }
}
