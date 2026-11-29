package com.pclabel.project;

import com.pclabel.common.PageResult;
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
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {
    private final ProjectService projectService;

    @GetMapping
    public R<PageResult<ProjectVo>> list(@RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @RequestParam(required = false) String keyword) {
        return R.ok(projectService.list(page, size, keyword));
    }

    @PostMapping
    public R<ProjectVo> create(@Valid @RequestBody ProjectRequest req) {
        return R.ok(projectService.create(req));
    }

    @GetMapping("/{id}")
    public R<ProjectVo> get(@PathVariable String id) {
        return R.ok(projectService.get(id));
    }

    @PutMapping("/{id}")
    public R<ProjectVo> update(@PathVariable String id, @Valid @RequestBody ProjectRequest req) {
        return R.ok(projectService.update(id, req));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        projectService.delete(id);
        return R.ok();
    }

    @GetMapping("/{id}/members")
    public R<List<MemberVo>> members(@PathVariable String id) {
        return R.ok(projectService.members(id));
    }

    @PostMapping("/{id}/members")
    public R<MemberVo> addMember(@PathVariable String id, @Valid @RequestBody MemberRequest req) {
        return R.ok(projectService.addMember(id, req));
    }

    @DeleteMapping("/{id}/members/{userId}")
    public R<Void> removeMember(@PathVariable String id, @PathVariable String userId) {
        projectService.removeMember(id, userId);
        return R.ok();
    }
}
