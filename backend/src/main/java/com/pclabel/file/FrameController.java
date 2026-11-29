package com.pclabel.file;

import com.pclabel.common.R;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/sequences")
@RequiredArgsConstructor
public class FrameController {
    private final FileService fileService;

    @GetMapping("/{sequenceId}/frames")
    public R<List<FrameVo>> frames(@PathVariable String sequenceId,
                                   @RequestParam(required = false) Integer start,
                                   @RequestParam(required = false) Integer end) {
        return R.ok(fileService.frames(sequenceId, start, end));
    }

    @GetMapping("/{sequenceId}/frame-range")
    public R<FrameRange> frameRange(@PathVariable String sequenceId) {
        return R.ok(fileService.frameRange(sequenceId));
    }
}
