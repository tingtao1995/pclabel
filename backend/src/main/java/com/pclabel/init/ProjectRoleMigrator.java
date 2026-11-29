package com.pclabel.init;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class ProjectRoleMigrator implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int demoted = jdbc.update("""
                UPDATE project_member SET project_role = 'ANNOTATOR'
                WHERE project_role NOT IN ('ANNOTATOR', 'REVIEWER')
                  AND NOT EXISTS (
                    SELECT 1 FROM project p
                    WHERE p.id = project_member.project_id AND p.owner_id = project_member.user_id
                  )
                """);
        if (demoted > 0) {
            log.info("Normalized {} project member role(s) to ANNOTATOR", demoted);
        }
    }
}
