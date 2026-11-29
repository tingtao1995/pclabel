package com.pclabel.init;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class CameraCalibrationInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        int migrated = jdbcTemplate.update("""
                INSERT INTO camera (sequence_id, name, sort_order, intrinsics, extrinsics, distortion,
                                    image_width, image_height, source)
                SELECT c.sequence_id, 'CAM0', 0, c.intrinsics, c.extrinsics, c.distortion,
                       c.image_width, c.image_height, 'LEGACY'
                FROM calibration c
                WHERE NOT EXISTS (SELECT 1 FROM camera k WHERE k.sequence_id = c.sequence_id)
                """);
        if (migrated > 0) {
            log.info("Migrated {} legacy calibration record(s) into camera table", migrated);
        }
    }
}
