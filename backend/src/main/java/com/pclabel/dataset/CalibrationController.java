package com.pclabel.dataset;

import com.pclabel.common.R;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sequences/{sequenceId}/calibration")
@RequiredArgsConstructor
public class CalibrationController {
    private final CalibrationService calibrationService;

    @GetMapping
    public R<CalibrationVo> get(@PathVariable String sequenceId) {
        return R.ok(calibrationService.get(sequenceId));
    }

    @PutMapping
    public R<CalibrationVo> save(@PathVariable String sequenceId, @RequestBody CalibrationRequest req) {
        return R.ok(calibrationService.save(sequenceId, req));
    }

    @DeleteMapping
    public R<Void> delete(@PathVariable String sequenceId) {
        calibrationService.delete(sequenceId);
        return R.ok();
    }
}
