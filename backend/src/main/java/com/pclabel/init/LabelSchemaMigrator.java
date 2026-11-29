package com.pclabel.init;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class LabelSchemaMigrator implements ApplicationRunner {
    private static final String DEFAULT_LEVEL1_NAME = "默认类别";
    private static final String DEFAULT_LEVEL1_CODE = "default_group";
    private static final String DEFAULT_LEVEL2_NAME = "默认二级";
    private static final String DEFAULT_LEVEL2_CODE = "default_subgroup";

    private final JdbcTemplate jdbc;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean migrated = migrateLabelClass();
        ensureLabelColumns();
        normalizeAnnotatableFlags();
        ensureSnapshotColumns("annotation");
        ensureSnapshotColumns("object_track");
        ensureSchemes();
        backfillSnapshots();
        createIndexes();
        if (migrated) {
            log.info("Migrated legacy flat label_class into a three-level tree");
        }
    }

    private boolean migrateLabelClass() {
        if (columnExists("label_class", "parent_id")) {
            if (tableExists("label_class_legacy")) {
                jdbc.execute("DROP TABLE label_class_legacy");
            }
            return false;
        }
        if (!tableExists("label_class")) {
            return false;
        }
        jdbc.execute("ALTER TABLE label_class RENAME TO label_class_legacy");
        jdbc.execute("""
                CREATE TABLE label_class (
                  id                TEXT PRIMARY KEY NOT NULL,
                  project_id        TEXT NOT NULL,
                  parent_id         TEXT,
                  level             INTEGER NOT NULL DEFAULT 1,
                  code              TEXT NOT NULL,
                  name              TEXT NOT NULL,
                  english_name      TEXT,
                  path              TEXT NOT NULL,
                  display_path      TEXT NOT NULL,
                  color             TEXT,
                  inherit_color     INTEGER NOT NULL DEFAULT 1,
                  icon              TEXT,
                  shape_type        TEXT NOT NULL DEFAULT 'BOX',
                  allow_annotate    INTEGER NOT NULL DEFAULT 1,
                  attribute_schema  TEXT,
                  geometry_schema   TEXT,
                  export_name       TEXT,
                  hotkey            TEXT,
                  description       TEXT,
                  sort_order        INTEGER NOT NULL DEFAULT 0,
                  enabled           INTEGER NOT NULL DEFAULT 1,
                  created_at        TEXT NOT NULL DEFAULT (datetime('now')),
                  updated_at        TEXT NOT NULL DEFAULT (datetime('now'))
                )
                """);

        List<String> projectIds = jdbc.queryForList(
                "SELECT DISTINCT project_id FROM label_class_legacy", String.class);
        for (String projectId : projectIds) {
            String level1Id = newId();
            String level1Path = "/" + DEFAULT_LEVEL1_CODE;
            jdbc.update("""
                            INSERT INTO label_class (id, project_id, parent_id, level, code, name, path,
                                display_path, inherit_color, shape_type, allow_annotate, sort_order, enabled)
                            VALUES (?, ?, NULL, 1, ?, ?, ?, ?, 1, 'BOX', 0, 0, 1)
                            """,
                    level1Id, projectId, DEFAULT_LEVEL1_CODE, DEFAULT_LEVEL1_NAME, level1Path,
                    DEFAULT_LEVEL1_NAME);

            String level2Id = newId();
            String level2Path = level1Path + "/" + DEFAULT_LEVEL2_CODE;
            String level2Display = DEFAULT_LEVEL1_NAME + "/" + DEFAULT_LEVEL2_NAME;
            jdbc.update("""
                            INSERT INTO label_class (id, project_id, parent_id, level, code, name, path,
                                display_path, inherit_color, shape_type, allow_annotate, sort_order, enabled)
                            VALUES (?, ?, ?, 2, ?, ?, ?, ?, 1, 'BOX', 0, 0, 1)
                            """,
                    level2Id, projectId, level1Id, DEFAULT_LEVEL2_CODE, DEFAULT_LEVEL2_NAME,
                    level2Path, level2Display);

            List<Map<String, Object>> legacy = jdbc.queryForList("""
                    SELECT id, name, color, shape_type, attribute_schema, sort_order, enabled
                    FROM label_class_legacy WHERE project_id = ? ORDER BY sort_order, name
                    """, projectId);
            Set<String> usedCodes = new HashSet<>();
            usedCodes.add(DEFAULT_LEVEL1_CODE);
            usedCodes.add(DEFAULT_LEVEL2_CODE);
            for (Map<String, Object> row : legacy) {
                String id = String.valueOf(row.get("id"));
                String name = String.valueOf(row.get("name"));
                String code = uniqueCode(name, id, usedCodes);
                String color = row.get("color") == null ? "#FF0000" : String.valueOf(row.get("color"));
                String shapeType = row.get("shape_type") == null ? "BOX" : String.valueOf(row.get("shape_type"));
                String attributeSchema = row.get("attribute_schema") == null ? null
                        : String.valueOf(row.get("attribute_schema"));
                int sortOrder = row.get("sort_order") == null ? 0 : ((Number) row.get("sort_order")).intValue();
                int enabled = row.get("enabled") == null ? 1 : ((Number) row.get("enabled")).intValue();
                jdbc.update("""
                                INSERT INTO label_class (id, project_id, parent_id, level, code, name, path,
                                    display_path, color, inherit_color, shape_type, allow_annotate,
                                    attribute_schema, sort_order, enabled)
                                VALUES (?, ?, ?, 3, ?, ?, ?, ?, ?, 0, ?, 1, ?, ?, ?)
                                """,
                        id, projectId, level2Id, code, name, level2Path + "/" + code,
                        level2Display + "/" + name, color, shapeType, attributeSchema, sortOrder, enabled);
            }
        }
        jdbc.execute("DROP TABLE label_class_legacy");
        return true;
    }

    private void ensureLabelColumns() {
        if (tableExists("label_class")) {
            addColumnIfMissing("label_class", "english_name", "TEXT");
        }
    }

    private void normalizeAnnotatableFlags() {
        if (tableExists("label_class")) {
            jdbc.update("""
                    UPDATE label_class SET allow_annotate = 0
                    WHERE EXISTS (SELECT 1 FROM label_class c WHERE c.parent_id = label_class.id)
                    """);
        }
    }

    private void ensureSnapshotColumns(String table) {
        if (!tableExists(table)) {
            return;
        }
        addColumnIfMissing(table, "label_path", "TEXT");
        addColumnIfMissing(table, "label_display_path", "TEXT");
        addColumnIfMissing(table, "scheme_version", "INTEGER");
    }

    private void addColumnIfMissing(String table, String column, String type) {
        if (!columnExists(table, column)) {
            jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
        }
    }

    private void ensureSchemes() {
        List<String> projectIds = jdbc.queryForList("SELECT id FROM project", String.class);
        for (String projectId : projectIds) {
            jdbc.update("""
                    INSERT OR IGNORE INTO label_scheme (id, project_id, name, version,
                        level1_name, level2_name, level3_name, leaf_only, require_full_depth,
                        allow_early_leaf, unknown_enabled, geometry_check, max_nodes,
                        lock_scheme_when_task_active, default_attributes_required)
                    VALUES (?, ?, '默认标注体系', 1, '一级类别', '二级类别', '三级类别', 1, 0, 1, 1, 'WARN', 2000, 0, 1)
                    """, newId(), projectId);
            jdbc.update("""
                    UPDATE label_scheme SET unknown_node_id = (
                      SELECT l.id FROM label_class l
                      WHERE l.project_id = label_scheme.project_id
                        AND (l.code = 'unknown' OR l.name IN ('Unknown', '未知目标', '未知'))
                      ORDER BY l.level DESC LIMIT 1
                    ) WHERE project_id = ? AND unknown_node_id IS NULL
                    """, projectId);
        }
        jdbc.update("""
                UPDATE label_scheme SET leaf_only = 1, require_full_depth = 0, allow_early_leaf = 1
                """);
    }

    private void backfillSnapshots() {
        for (String table : List.of("annotation", "object_track")) {
            if (!tableExists(table)) {
                continue;
            }
            jdbc.update("""
                    UPDATE %s SET
                      label_path = COALESCE(label_path, (SELECT l.path FROM label_class l WHERE l.id = %s.label_class_id)),
                      label_display_path = COALESCE(label_display_path,
                          (SELECT l.display_path FROM label_class l WHERE l.id = %s.label_class_id)),
                      scheme_version = COALESCE(scheme_version,
                          (SELECT s.version FROM label_scheme s WHERE s.project_id = %s.project_id))
                    WHERE label_path IS NULL OR label_display_path IS NULL OR scheme_version IS NULL
                    """.formatted(table, table, table, table));
        }
    }

    private void createIndexes() {
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_label_project ON label_class(project_id)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_label_parent ON label_class(parent_id)");
        jdbc.execute("CREATE UNIQUE INDEX IF NOT EXISTS uk_label_project_code ON label_class(project_id, code)");
        jdbc.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS uk_label_parent_name
                ON label_class(project_id, COALESCE(parent_id, ''), name)
                """);
        jdbc.execute("""
                CREATE INDEX IF NOT EXISTS idx_label_hotkey
                ON label_class(project_id, hotkey) WHERE hotkey IS NOT NULL
                """);
    }

    private String uniqueCode(String name, String id, Set<String> used) {
        String base = name == null ? "" : name.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_+|_+$", "");
        if (base.isEmpty()) {
            String digest = id == null ? "" : id.replaceAll("[^a-zA-Z0-9]", "").toLowerCase(Locale.ROOT);
            base = "lbl_" + (digest.length() > 8 ? digest.substring(0, 8) : digest.isBlank() ? newId() : digest);
        }
        if (!Character.isLetter(base.charAt(0))) {
            base = "n_" + base;
        }
        if (base.length() > 48) {
            base = base.substring(0, 48);
        }
        String candidate = base;
        int suffix = 1;
        while (!used.add(candidate)) {
            suffix++;
            candidate = base + "_" + suffix;
        }
        return candidate;
    }

    private boolean tableExists(String table) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = ?", Integer.class, table);
        return count != null && count > 0;
    }

    private boolean columnExists(String table, String column) {
        if (!tableExists(table)) {
            return false;
        }
        List<Map<String, Object>> columns = jdbc.queryForList("PRAGMA table_info(" + table + ")");
        return columns.stream().anyMatch(row -> column.equals(row.get("name")));
    }

    private String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
