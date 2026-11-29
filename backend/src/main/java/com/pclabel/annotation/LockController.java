package com.pclabel.annotation;

import com.pclabel.common.R;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class LockController {
    private final LockService lockService;

    @PostMapping("/files/{fileId}/lock")
    public R<LockVo> acquireFile(@PathVariable String fileId) {
        return R.ok(lockService.acquireFile(fileId));
    }

    @DeleteMapping("/files/{fileId}/lock")
    public R<Void> releaseFile(@PathVariable String fileId) {
        lockService.releaseFile(fileId);
        return R.ok();
    }

    @GetMapping("/files/{fileId}/lock")
    public R<LockVo> currentFile(@PathVariable String fileId) {
        return R.ok(lockService.currentFile(fileId));
    }

    @PostMapping("/sequences/{sequenceId}/lock")
    public R<LockVo> acquireSequence(@PathVariable String sequenceId) {
        return R.ok(lockService.acquireSequence(sequenceId));
    }

    @DeleteMapping("/sequences/{sequenceId}/lock")
    public R<Void> releaseSequence(@PathVariable String sequenceId) {
        lockService.releaseSequence(sequenceId);
        return R.ok();
    }

    @GetMapping("/sequences/{sequenceId}/lock")
    public R<LockVo> currentSequence(@PathVariable String sequenceId) {
        return R.ok(lockService.currentSequence(sequenceId));
    }
}
