package com.pclabel.project;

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
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class LabelController {
    private final LabelService labelService;
    private final LabelSchemeService schemeService;

    @GetMapping("/labels")
    public R<List<LabelClass>> byProject(@RequestParam String projectId,
                                         @RequestParam(defaultValue = "false") boolean annotatableOnly) {
        return R.ok(labelService.list(projectId, annotatableOnly));
    }

    @GetMapping("/projects/{projectId}/labels")
    public R<List<LabelClass>> list(@PathVariable String projectId,
                                    @RequestParam(defaultValue = "false") boolean annotatableOnly) {
        return R.ok(labelService.list(projectId, annotatableOnly));
    }

    @GetMapping("/projects/{projectId}/labels/tree")
    public R<List<LabelClass>> tree(@PathVariable String projectId,
                                    @RequestParam(defaultValue = "true") boolean includeDisabled) {
        return R.ok(labelService.tree(projectId, includeDisabled));
    }

    @GetMapping("/projects/{projectId}/labels/{labelId}")
    public R<LabelClass> get(@PathVariable String projectId, @PathVariable String labelId) {
        return R.ok(labelService.get(projectId, labelId));
    }

    @PostMapping("/projects/{projectId}/labels")
    public R<LabelClass> create(@PathVariable String projectId, @Valid @RequestBody LabelNodeRequest req) {
        return R.ok(labelService.create(projectId, req));
    }

    @PutMapping("/projects/{projectId}/labels/{labelId}")
    public R<LabelClass> update(@PathVariable String projectId, @PathVariable String labelId,
                                @Valid @RequestBody LabelNodeRequest req) {
        return R.ok(labelService.update(projectId, labelId, req));
    }

    @DeleteMapping("/projects/{projectId}/labels/{labelId}")
    public R<Void> delete(@PathVariable String projectId, @PathVariable String labelId) {
        labelService.delete(projectId, labelId);
        return R.ok();
    }

    @PostMapping("/projects/{projectId}/labels/reorder")
    public R<Void> reorder(@PathVariable String projectId, @RequestBody LabelReorderRequest req) {
        labelService.reorder(projectId, req);
        return R.ok();
    }

    @GetMapping("/projects/{projectId}/labels/export")
    public R<Map<String, Object>> exportTree(@PathVariable String projectId) {
        return R.ok(labelService.exportTree(projectId));
    }

    @PostMapping("/projects/{projectId}/labels/import")
    public R<Map<String, Object>> importTree(@PathVariable String projectId,
                                             @RequestBody LabelTreeImportRequest req) {
        return R.ok(labelService.importTree(projectId, req));
    }

    @GetMapping("/projects/{projectId}/label-scheme")
    public R<LabelScheme> getScheme(@PathVariable String projectId) {
        return R.ok(schemeService.get(projectId));
    }

    @PutMapping("/projects/{projectId}/label-scheme")
    public R<LabelScheme> updateScheme(@PathVariable String projectId,
                                       @RequestBody LabelSchemeRequest req) {
        return R.ok(schemeService.update(projectId, req));
    }
}
