-- PCLabel schema (SQLite). Timestamps are stored as UTC 'yyyy-MM-dd HH:mm:ss' TEXT.
CREATE TABLE IF NOT EXISTS sys_user (
  id            TEXT PRIMARY KEY NOT NULL,
  username      TEXT NOT NULL UNIQUE,
  password_hash TEXT NOT NULL,
  nickname      TEXT,
  email         TEXT,
  system_role   TEXT NOT NULL DEFAULT 'USER',
  enabled       INTEGER NOT NULL DEFAULT 1,
  created_at    TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at    TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS project (
  id          TEXT PRIMARY KEY NOT NULL,
  name        TEXT NOT NULL,
  description TEXT,
  owner_id TEXT NOT NULL,
  status      INTEGER NOT NULL DEFAULT 1,
  deleted     INTEGER NOT NULL DEFAULT 0,
  created_at  TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at  TEXT NOT NULL DEFAULT (datetime('now'))
);
CREATE INDEX IF NOT EXISTS idx_project_owner ON project(owner_id);

CREATE TABLE IF NOT EXISTS project_member (
  project_id   TEXT NOT NULL,
  user_id      TEXT NOT NULL,
  project_role TEXT NOT NULL,
  created_at   TEXT NOT NULL DEFAULT (datetime('now')),
  PRIMARY KEY (project_id, user_id)
);
CREATE INDEX IF NOT EXISTS idx_member_user ON project_member(user_id);

CREATE TABLE IF NOT EXISTS dataset (
  id          TEXT PRIMARY KEY NOT NULL,
  project_id  TEXT NOT NULL,
  name        TEXT NOT NULL,
  type        TEXT NOT NULL DEFAULT 'SINGLE_FRAME',
  description TEXT,
  deleted     INTEGER NOT NULL DEFAULT 0,
  created_at  TEXT NOT NULL DEFAULT (datetime('now'))
);
CREATE INDEX IF NOT EXISTS idx_dataset_project ON dataset(project_id);

CREATE TABLE IF NOT EXISTS sequence (
  id TEXT PRIMARY KEY NOT NULL,
  dataset_id        TEXT NOT NULL,
  name              TEXT NOT NULL,
  frame_count       INTEGER NOT NULL DEFAULT 0,
  fps               REAL,
  start_frame_index INTEGER NOT NULL DEFAULT 0,
  has_image         INTEGER NOT NULL DEFAULT 0,
  has_calibration   INTEGER NOT NULL DEFAULT 0,
  description       TEXT,
  created_at        TEXT NOT NULL DEFAULT (datetime('now')),
  UNIQUE (dataset_id, name)
);

CREATE TABLE IF NOT EXISTS point_cloud_file (
  id                 TEXT PRIMARY KEY NOT NULL,
  project_id TEXT NOT NULL,
  dataset_id TEXT NOT NULL,
  name               TEXT NOT NULL,
  original_name      TEXT NOT NULL,
  format             TEXT NOT NULL,
  sequence_id        TEXT,
  frame_index        INTEGER,
  size_bytes         INTEGER NOT NULL DEFAULT 0,
  md5                TEXT NOT NULL DEFAULT '',
  point_count        INTEGER,
  has_rgb            INTEGER NOT NULL DEFAULT 0,
  has_intensity      INTEGER NOT NULL DEFAULT 0,
  has_classification INTEGER NOT NULL DEFAULT 0,
  bbox               TEXT,
  raw_path           TEXT NOT NULL DEFAULT '',
  potree_path        TEXT,
  thumbnail_path     TEXT,
  status             TEXT NOT NULL DEFAULT 'UPLOADING',
  error_msg          TEXT,
  uploaded_by        TEXT NOT NULL,
  deleted            INTEGER NOT NULL DEFAULT 0,
  created_at         TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at         TEXT NOT NULL DEFAULT (datetime('now'))
);
CREATE INDEX IF NOT EXISTS idx_file_dataset ON point_cloud_file(dataset_id);
CREATE INDEX IF NOT EXISTS idx_file_status ON point_cloud_file(status);
CREATE INDEX IF NOT EXISTS idx_file_md5 ON point_cloud_file(md5);
CREATE INDEX IF NOT EXISTS idx_file_sequence ON point_cloud_file(sequence_id, frame_index);
CREATE UNIQUE INDEX IF NOT EXISTS uk_file_seq_frame ON point_cloud_file(sequence_id, frame_index)
  WHERE sequence_id IS NOT NULL AND deleted = 0;

CREATE TABLE IF NOT EXISTS label_scheme (
  id                           TEXT PRIMARY KEY NOT NULL,
  project_id                   TEXT NOT NULL UNIQUE,
  name                         TEXT NOT NULL DEFAULT '默认标注体系',
  version                      INTEGER NOT NULL DEFAULT 1,
  level1_name                  TEXT NOT NULL DEFAULT '一级类别',
  level2_name                  TEXT NOT NULL DEFAULT '二级类别',
  level3_name                  TEXT NOT NULL DEFAULT '三级类别',
  leaf_only                    INTEGER NOT NULL DEFAULT 1,
  require_full_depth           INTEGER NOT NULL DEFAULT 1,
  allow_early_leaf             INTEGER NOT NULL DEFAULT 0,
  unknown_enabled              INTEGER NOT NULL DEFAULT 1,
  unknown_node_id              TEXT,
  geometry_check               TEXT NOT NULL DEFAULT 'WARN',
  max_nodes                    INTEGER NOT NULL DEFAULT 2000,
  lock_scheme_when_task_active INTEGER NOT NULL DEFAULT 0,
  default_attributes_required  INTEGER NOT NULL DEFAULT 1,
  updated_by                   TEXT,
  created_at                   TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at                   TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS label_class (
  id                TEXT PRIMARY KEY NOT NULL,
  project_id        TEXT NOT NULL,
  parent_id         TEXT,
  level             INTEGER NOT NULL DEFAULT 1,
  code              TEXT NOT NULL,
  name              TEXT NOT NULL,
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
);

CREATE TABLE IF NOT EXISTS object_track (
  id             TEXT PRIMARY KEY NOT NULL,
  project_id TEXT NOT NULL,
  sequence_id TEXT NOT NULL,
  label_class_id TEXT NOT NULL,
  start_frame    INTEGER NOT NULL,
  end_frame      INTEGER NOT NULL,
  status         TEXT NOT NULL DEFAULT 'ACTIVE',
  source         TEXT NOT NULL DEFAULT 'MANUAL',
  attributes     TEXT,
  label_path     TEXT,
  label_display_path TEXT,
  scheme_version INTEGER,
  created_by     TEXT NOT NULL,
  deleted        INTEGER NOT NULL DEFAULT 0,
  created_at     TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at     TEXT NOT NULL DEFAULT (datetime('now'))
);
CREATE INDEX IF NOT EXISTS idx_track_sequence ON object_track(sequence_id);
CREATE INDEX IF NOT EXISTS idx_track_class ON object_track(label_class_id);

CREATE TABLE IF NOT EXISTS annotation_task (
  id           TEXT PRIMARY KEY NOT NULL,
  project_id   TEXT NOT NULL,
  file_id      TEXT,
  sequence_id  TEXT,
  frame_start  INTEGER,
  frame_end    INTEGER,
  assignee_id  TEXT,
  reviewer_id  TEXT,
  status       TEXT NOT NULL DEFAULT 'CREATED',
  priority     INTEGER NOT NULL DEFAULT 0,
  instruction  TEXT,
  due_at       TEXT,
  submitted_at TEXT,
  reviewed_at  TEXT,
  created_by   TEXT NOT NULL,
  created_at   TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at   TEXT NOT NULL DEFAULT (datetime('now'))
);
CREATE INDEX IF NOT EXISTS idx_task_assignee_status ON annotation_task(assignee_id, status);
CREATE INDEX IF NOT EXISTS idx_task_file ON annotation_task(file_id);
CREATE INDEX IF NOT EXISTS idx_task_sequence ON annotation_task(sequence_id);
CREATE INDEX IF NOT EXISTS idx_task_project ON annotation_task(project_id);

CREATE TABLE IF NOT EXISTS annotation (
  id             TEXT PRIMARY KEY NOT NULL,
  project_id TEXT NOT NULL,
  task_id TEXT,
  file_id TEXT NOT NULL,
  sequence_id TEXT,
  frame_index    INTEGER,
  type           TEXT NOT NULL,
  label_class_id TEXT NOT NULL,
  track_id       TEXT,
  is_keyframe    INTEGER NOT NULL DEFAULT 0,
  data           TEXT NOT NULL,
  mask           BLOB,
  source         TEXT NOT NULL DEFAULT 'MANUAL',
  confidence     REAL,
  label_path     TEXT,
  label_display_path TEXT,
  scheme_version INTEGER,
  version        INTEGER NOT NULL DEFAULT 0,
  created_by     TEXT NOT NULL,
  updated_by     TEXT NOT NULL,
  deleted        INTEGER NOT NULL DEFAULT 0,
  created_at     TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at     TEXT NOT NULL DEFAULT (datetime('now'))
);
CREATE INDEX IF NOT EXISTS idx_annotation_file ON annotation(file_id);
CREATE INDEX IF NOT EXISTS idx_annotation_task ON annotation(task_id);
CREATE INDEX IF NOT EXISTS idx_annotation_track_file ON annotation(track_id, file_id);
CREATE INDEX IF NOT EXISTS idx_annotation_seq_frame ON annotation(sequence_id, frame_index);

CREATE TABLE IF NOT EXISTS review_record (
  id          TEXT PRIMARY KEY NOT NULL,
  task_id     TEXT NOT NULL,
  reviewer_id TEXT NOT NULL,
  result      TEXT NOT NULL,
  comment     TEXT,
  detail      TEXT,
  created_at  TEXT NOT NULL DEFAULT (datetime('now'))
);
CREATE INDEX IF NOT EXISTS idx_review_task ON review_record(task_id);

CREATE TABLE IF NOT EXISTS annotation_history (
  id            TEXT PRIMARY KEY NOT NULL,
  annotation_id TEXT NOT NULL,
  action        TEXT NOT NULL,
  snapshot      TEXT NOT NULL,
  operator_id   TEXT NOT NULL,
  created_at    TEXT NOT NULL DEFAULT (datetime('now'))
);
CREATE INDEX IF NOT EXISTS idx_history_annotation ON annotation_history(annotation_id);

CREATE TABLE IF NOT EXISTS async_job (
  id          TEXT PRIMARY KEY NOT NULL,
  type        TEXT NOT NULL,
  biz_type    TEXT NOT NULL,
  biz_id      TEXT NOT NULL,
  status      TEXT NOT NULL DEFAULT 'PENDING',
  progress    INTEGER NOT NULL DEFAULT 0,
  message     TEXT,
  result_path TEXT,
  created_by  TEXT NOT NULL,
  created_at  TEXT NOT NULL DEFAULT (datetime('now')),
  finished_at TEXT
);
CREATE INDEX IF NOT EXISTS idx_job_biz ON async_job(biz_type, biz_id);

CREATE TABLE IF NOT EXISTS sys_audit_log (
  id          TEXT PRIMARY KEY NOT NULL,
  user_id     TEXT,
  action      TEXT NOT NULL,
  target_type TEXT,
  target_id   TEXT,
  detail      TEXT,
  ip          TEXT,
  created_at  TEXT NOT NULL DEFAULT (datetime('now'))
);
CREATE INDEX IF NOT EXISTS idx_audit_user_time ON sys_audit_log(user_id, created_at);

CREATE TABLE IF NOT EXISTS image_file (
  id          TEXT PRIMARY KEY NOT NULL,
  dataset_id  TEXT NOT NULL,
  sequence_id TEXT,
  frame_index INTEGER,
  name        TEXT NOT NULL,
  path        TEXT NOT NULL,
  width       INTEGER,
  height      INTEGER,
  created_at  TEXT NOT NULL DEFAULT (datetime('now'))
);
CREATE INDEX IF NOT EXISTS idx_image_seq ON image_file(dataset_id, sequence_id, frame_index);

CREATE TABLE IF NOT EXISTS calibration (
  id           TEXT PRIMARY KEY NOT NULL,
  dataset_id TEXT NOT NULL,
  sequence_id TEXT NOT NULL,
  intrinsics   TEXT NOT NULL,
  extrinsics   TEXT NOT NULL,
  distortion   TEXT,
  image_width  INTEGER,
  image_height INTEGER,
  created_at   TEXT NOT NULL DEFAULT (datetime('now')),
  UNIQUE (sequence_id)
);

CREATE TABLE IF NOT EXISTS edit_lock (
  resource_type TEXT NOT NULL,
  resource_id   TEXT NOT NULL,
  user_id TEXT NOT NULL,
  expire_at     TEXT NOT NULL,
  updated_at    TEXT NOT NULL DEFAULT (datetime('now')),
  PRIMARY KEY (resource_type, resource_id)
);

CREATE TABLE IF NOT EXISTS camera (
  id           TEXT PRIMARY KEY NOT NULL,
  sequence_id TEXT NOT NULL,
  name         TEXT NOT NULL,
  sort_order   INTEGER NOT NULL DEFAULT 0,
  intrinsics   TEXT,
  extrinsics   TEXT,
  distortion   TEXT,
  image_width  INTEGER,
  image_height INTEGER,
  source       TEXT NOT NULL DEFAULT 'MANUAL',
  created_at   TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at   TEXT NOT NULL DEFAULT (datetime('now')),
  UNIQUE (sequence_id, name)
);
CREATE INDEX IF NOT EXISTS idx_camera_sequence ON camera(sequence_id);

CREATE TABLE IF NOT EXISTS camera_image (
  id            TEXT PRIMARY KEY NOT NULL,
  camera_id     TEXT NOT NULL,
  sequence_id TEXT NOT NULL,
  frame_index   INTEGER NOT NULL,
  path          TEXT NOT NULL,
  original_name TEXT,
  width         INTEGER,
  height        INTEGER,
  size_bytes    INTEGER NOT NULL DEFAULT 0,
  source        TEXT NOT NULL DEFAULT 'UPLOAD',
  created_at    TEXT NOT NULL DEFAULT (datetime('now')),
  updated_at    TEXT NOT NULL DEFAULT (datetime('now')),
  UNIQUE (camera_id, frame_index)
);
CREATE INDEX IF NOT EXISTS idx_camera_image_seq_frame ON camera_image(sequence_id, frame_index);
