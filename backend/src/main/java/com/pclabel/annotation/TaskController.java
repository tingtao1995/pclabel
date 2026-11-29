package com.pclabel.annotation;

import com.pclabel.common.PageResult;
import com.pclabel.common.R;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
public class TaskController {
    private final TaskService taskService;

    @GetMapping
    public R<PageResult<TaskVo>> list(@RequestParam(required = false) String projectId,
                                      @RequestParam(required = false) String status,
                                      @RequestParam(required = false) String assigneeId,
                                      @RequestParam(required = false) String reviewerId,
                                      @RequestParam(defaultValue = "1") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return R.ok(taskService.list(projectId, status, assigneeId, reviewerId, page, size));
    }

    @PostMapping("/batch")
    public R<List<TaskVo>> batchCreate(@Valid @RequestBody TaskBatchRequest req) {
        return R.ok(taskService.batchCreate(req));
    }

    @GetMapping("/{id}")
    public R<TaskVo> get(@PathVariable String id) {
        return R.ok(taskService.get(id));
    }

    @PutMapping("/{id}")
    public R<TaskVo> update(@PathVariable String id, @Valid @RequestBody TaskUpdateRequest req) {
        return R.ok(taskService.update(id, req));
    }

    @PostMapping("/{id}/claim")
    public R<TaskVo> claim(@PathVariable String id) {
        return R.ok(taskService.claim(id));
    }

    @PostMapping("/{id}/submit")
    public R<TaskVo> submit(@PathVariable String id) {
        return R.ok(taskService.submit(id));
    }

    @PostMapping("/{id}/review")
    public R<TaskVo> review(@PathVariable String id, @Valid @RequestBody ReviewRequest req) {
        return R.ok(taskService.review(id, req));
    }

    @GetMapping("/{id}/records")
    public R<List<ReviewRecord>> records(@PathVariable String id) {
        return R.ok(taskService.records(id));
    }

    @GetMapping("/{id}/timeline")
    public R<List<TaskEventVo>> timeline(@PathVariable String id) {
        return R.ok(taskService.timeline(id));
    }
}
