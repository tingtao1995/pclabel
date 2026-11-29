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
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class TrackController {
    private final TrackService trackService;

    @GetMapping("/sequences/{sequenceId}/tracks")
    public R<List<TrackVo>> list(@PathVariable String sequenceId) {
        return R.ok(trackService.list(sequenceId));
    }

    @PostMapping("/sequences/{sequenceId}/tracks")
    public R<TrackVo> create(@PathVariable String sequenceId, @Valid @RequestBody TrackRequest req) {
        return R.ok(trackService.create(sequenceId, req));
    }

    @GetMapping("/tracks/{id}")
    public R<TrackVo> get(@PathVariable String id) {
        return R.ok(trackService.get(id));
    }

    @PutMapping("/tracks/{id}")
    public R<TrackVo> update(@PathVariable String id, @Valid @RequestBody TrackUpdateRequest req) {
        return R.ok(trackService.update(id, req));
    }

    @DeleteMapping("/tracks/{id}")
    public R<Void> delete(@PathVariable String id) {
        trackService.delete(id);
        return R.ok();
    }

    @PutMapping("/tracks/{id}/frames")
    public R<List<AnnotationVo>> writeFrames(@PathVariable String id, @Valid @RequestBody TrackFramesRequest req) {
        return R.ok(trackService.writeFrames(id, req));
    }

    @PostMapping("/tracks/{id}/propagate")
    public R<List<AnnotationVo>> propagate(@PathVariable String id, @RequestBody PropagateRequest req) {
        return R.ok(trackService.propagate(id, req));
    }

    @PostMapping("/tracks/{id}/interpolate")
    public R<List<AnnotationVo>> interpolate(@PathVariable String id, @Valid @RequestBody InterpolateRequest req) {
        return R.ok(trackService.interpolate(id, req));
    }

    @GetMapping("/tracks/{id}/validate")
    public R<Map<String, Object>> validate(@PathVariable String id,
                                           @RequestParam(required = false) Double maxJump) {
        return R.ok(trackService.validate(id, maxJump));
    }
}
