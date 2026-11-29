package com.pclabel.dataset;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pclabel.audit.AuditService;
import com.pclabel.common.BizException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class CalibrationService {
    private final CalibrationMapper mapper;
    private final SequenceService sequenceService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public CalibrationVo get(String sequenceId) {
        sequenceService.requireSequence(sequenceId);
        Calibration calibration = find(sequenceId);
        return calibration == null ? null : toVo(calibration);
    }

    public Calibration findBySequence(String sequenceId) {
        return mapper.selectOne(new LambdaQueryWrapper<Calibration>()
                .eq(Calibration::getSequenceId, sequenceId)
                .last("LIMIT 1"));
    }

    public CalibrationVo save(String sequenceId, CalibrationRequest req) {
        SequenceContext ctx = sequenceService.requireSequenceManager(sequenceId);
        if (req.intrinsics() == null || req.extrinsics() == null) {
            throw new BizException("内参与外参不能为空");
        }
        JsonNode intrinsics = objectMapper.valueToTree(req.intrinsics());
        JsonNode extrinsics = objectMapper.valueToTree(req.extrinsics());
        validateMatrix(intrinsics, 3, 3, "内参");
        validateMatrix(extrinsics, 4, 4, "外参");
        JsonNode distortion = req.distortion() == null ? null : objectMapper.valueToTree(req.distortion());

        Calibration calibration = find(sequenceId);
        boolean create = calibration == null;
        if (create) {
            calibration = new Calibration();
            calibration.setDatasetId(ctx.dataset().getId());
            calibration.setSequenceId(sequenceId);
        }
        calibration.setIntrinsics(intrinsics.toString());
        calibration.setExtrinsics(extrinsics.toString());
        calibration.setDistortion(distortion == null ? null : distortion.toString());
        calibration.setImageWidth(req.imageWidth());
        calibration.setImageHeight(req.imageHeight());
        if (create) {
            mapper.insert(calibration);
        } else {
            mapper.updateById(calibration);
        }
        sequenceService.markHasCalibration(sequenceId, true);
        auditService.log(create ? "CREATE" : "UPDATE", "CALIBRATION", calibration.getId(),
                Map.of("sequenceId", sequenceId));
        return toVo(calibration);
    }

    public void delete(String sequenceId) {
        sequenceService.requireSequenceManager(sequenceId);
        Calibration calibration = find(sequenceId);
        if (calibration != null) {
            mapper.deleteById(calibration.getId());
        }
        sequenceService.markHasCalibration(sequenceId, false);
        auditService.log("DELETE", "CALIBRATION", sequenceId, null);
    }

    public static double[][] matrix(JsonNode node, int rows, int cols) {
        double[][] result = new double[rows][cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                result[r][c] = node.get(r).get(c).asDouble();
            }
        }
        return result;
    }

    private void validateMatrix(JsonNode node, int rows, int cols, String name) {
        if (!node.isArray() || node.size() != rows) {
            throw new BizException(name + "必须是 " + rows + "x" + cols + " 的二维数组");
        }
        for (JsonNode row : node) {
            if (!row.isArray() || row.size() != cols) {
                throw new BizException(name + "必须是 " + rows + "x" + cols + " 的二维数组");
            }
            for (JsonNode value : row) {
                if (!value.isNumber() || !Double.isFinite(value.asDouble())) {
                    throw new BizException(name + "包含非法数值");
                }
            }
        }
    }

    private Calibration find(String sequenceId) {
        return mapper.selectOne(new LambdaQueryWrapper<Calibration>()
                .eq(Calibration::getSequenceId, sequenceId)
                .last("LIMIT 1"));
    }

    private CalibrationVo toVo(Calibration calibration) {
        try {
            return new CalibrationVo(calibration.getId(), calibration.getDatasetId(),
                    calibration.getSequenceId(),
                    objectMapper.readTree(calibration.getIntrinsics()),
                    objectMapper.readTree(calibration.getExtrinsics()),
                    calibration.getDistortion() == null ? null : objectMapper.readTree(calibration.getDistortion()),
                    calibration.getImageWidth(), calibration.getImageHeight(), calibration.getCreatedAt());
        } catch (Exception e) {
            throw new BizException("标定数据损坏");
        }
    }
}
