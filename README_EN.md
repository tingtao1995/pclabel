[简体中文](README.md) | **English**

# 🧊 PCLabel - Point Cloud 3D Annotation Platform

<div align="center">

**A local-first 3D annotation and collaboration platform for LiDAR point clouds**

[![Java](https://img.shields.io/badge/Java-17-ED8B00?style=flat&logo=openjdk&logoColor=white)](https://openjdk.org)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-6DB33F?style=flat&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Vue](https://img.shields.io/badge/Vue-3.x-4FC08D?style=flat&logo=vue.js&logoColor=white)](https://vuejs.org)
[![Three.js](https://img.shields.io/badge/Three.js-r170-000000?style=flat&logo=three.js&logoColor=white)](https://threejs.org)
[![SQLite](https://img.shields.io/badge/SQLite-WAL-003B57?style=flat&logo=sqlite&logoColor=white)](https://sqlite.org)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue?style=flat&logo=apache&logoColor=white)](LICENSE)

[Overview](#-overview) • [Features](#-features) • [Quick Start](#-quick-start) • [Screenshots](#-screenshots) • [Workflow](#-workflow) • [Deployment](#-deployment) • [Tech Stack](#-tech-stack) • [FAQ](#-faq) • [License](#-license)

**Use cases**: single-frame / sequence annotation, review, and result export for point clouds in autonomous driving, robotics, surveying, and mapping

</div>

---

## 📖 Overview

PCLabel is a complete 3D annotation platform for LiDAR point clouds, covering the full pipeline from **data import → annotation → review → export**. The backend is built with **Spring Boot 3 + SQLite** and the frontend with **Vue 3 + Three.js**. Point clouds, images, and export files are all stored in local folders — no MySQL / MinIO / Redis required — making it easy to deploy on a single machine or an intranet server.

### 🎯 Highlights

- **🚀 Ready out of the box**: one Java process + static frontend, a single-file SQLite database, and no extra middleware
- **🧠 Custom renderer**: a Three.js-based point cloud viewer that handles large scenes with preview downsampling and a point budget
- **🎯 Precise annotation**: 3D box drawing with auto-fitting, orthographic three-view editing, batch operations, undo/redo, and autosave
- **🧭 Fast inspection**: the annotation overview stacks the three views of every object vertically and lets you drag-correct them in place
- **👥 Closed-loop collaboration**: task assignment, submit-for-review, edit locks, and optimistic-lock versioning
- **📦 Standard outputs**: custom JSON and KITTI Object, with KITTI Tracking also supported by the backend

### 🛠️ Architecture

```
point_cloud_annotation/
├── frontend/              — Vue 3 + TypeScript + Vite + Pinia + Element Plus + Three.js
├── backend/               — Spring Boot 3.3 + Spring Security (JWT) + MyBatis-Plus + SQLite (WAL)
│   └── data/              — generated at runtime (SQLite database + local file storage)
└── docs/                  — feature guide and user documentation
```

```mermaid
flowchart LR
    subgraph Browser
        UI[Vue 3 SPA]
        THREE[Three.js rendering]
        UI --- THREE
    end

    subgraph Backend[Spring Boot single process]
        API[REST API / JWT]
        SVC[Business services]
        JOB[Async jobs]
        CONV[Format conversion]
        API --> SVC
        SVC --> JOB
        SVC --> CONV
    end

    subgraph Storage
        DB[(SQLite pclabel.db)]
        FS[(local storage/)]
    end

    UI -->|/api| API
    SVC --> DB
    SVC --> FS
    CONV --> FS
```

---

## ✨ Features

### 🏷️ Label schema

- ✅ Category tree with up to three levels, with sibling ordering, renaming, and enable/disable
- ✅ Attribute templates for leaf categories: text, number, boolean, and enum, with required flags, default values, numeric ranges, and enum options
- ✅ Geometry validation modes `OFF / WARN / BLOCK`, with per-category size constraints
- ✅ Import / export the label schema as JSON, and save or load reusable templates
- ✅ Lock the label schema while a task is in progress to prevent structural changes during annotation
- ✅ Categories referenced by annotations or tracks are never hard-deleted; they are disabled instead

### 📁 Data and sequences

- ✅ Two-level dataset / sequence management; frames are numbered automatically by the numeric segment in their filenames; the sequence list is collapsed by default, 10 per page, with pagination
- ✅ Batch import from server directories, following the directory conventions for point clouds, camera images, and calibration
- ✅ File status tracking: `SOURCE` (pending conversion) / `PROCESSING` / `READY` / `FAILED`
- ✅ Lazy conversion on first access plus async jobs; failed conversions can be retried
- ✅ Hierarchical downsampling produces a `preview` point cloud (target ~1.5 million points) while the original data is kept as `full`
- ✅ Supports `.pcd`, `.ply`, `.bin`, `.las`, `.xyz`, `.txt`; RGB / intensity / classification are optional

### 🎥 3D annotation workspace

- ✅ Point cloud rendering with perspective / orthographic cameras; the point budget defaults to 1.5 million and is configurable in settings
- ✅ A simplified survey-vehicle model at the coordinate origin indicates ego position and heading (`+X` is the front)
- ✅ Drag to create a box, or click to create a default `4.5 × 1.9 × 1.8 m` box
- ✅ Auto-fit after creation: searches for the best orientation in 5° steps and clips the part below the ground
- ✅ Translate / rotate / scale gizmos (`G / R / S`), in world or local space
- ✅ Top / side / rear orthographic views; double-click a view to fit the selected box, and double-click a direction handle to flip it 180°
- ✅ Context menu: copy / paste / delete, copy to adjacent frame, copy all to adjacent frame, rotate heading by ±90°
- ✅ Undo / redo (up to 80 steps) and autosave 1.8 s after the last change
- ✅ Camera view strip: projects annotated 3D boxes onto camera images using the calibration

### 🧭 Annotation overview

- ✅ One row per annotation, showing top, side, and rear views plus 2D dimensions
- ✅ Sorted by annotation ID (`trackId`) in ascending numeric order, with untagged annotations last; the sort is stable and does not modify the underlying array
- ✅ A sequence badge on the left of each row, numbered by the current display order
- ✅ The selected row can be dragged, scaled, and rotated in place (`Shift` snaps to 15°)
- ✅ The mouse wheel zooms only the selected row within `[0.6, 2]`; the three views of one annotation share a 1.5× framing

### 📷 Cameras and projection

- ✅ KITTI `calib.txt` import (`P0`–`P3`, `R0_rect`, `Tr_velo_to_cam`)
- ✅ Generic K / T calibration entry, with distortion parameters and calibration resolution recorded
- ✅ Upload camera images from the page or scan a server directory (only paths are registered; files are not copied)
- ✅ The temporal camera strip can be collapsed and resized; projected boxes highlight with the 3D selection

### 👥 Tasks and review

- ✅ Task creation: assign a sequence to an annotator and an optional reviewer, equivalent to the sequence "publish" action
- ✅ Sequence card "publish": create a whole-sequence task for a given annotator in one click, with an optional reviewer; when no reviewer is set, submission is approved immediately and review is skipped
- ✅ Status flow: `CREATED → IN_PROGRESS → SUBMITTED → APPROVED / REJECTED`
- ✅ Claim, submit, approve, or reject; the task timeline records publishing, claiming, annotating, submitting, reviewing, and editing
- ✅ Task actions within a project — "view / edit / history": view opens a read-only workspace; edit can reassign the annotator/reviewer and the deadline, and changing the annotator resets the task to pending
- ✅ The review entry opens a read-only workspace; after `APPROVED`, the server rejects annotation changes under that task
- ✅ "My tasks" supports status filters and a "only mine" view

### 🔒 Collaboration and versioning

- ✅ File / sequence-level edit locks that expire after 2 minutes by default, renewed by a 60-second heartbeat from the frontend
- ✅ When the edit lock is held, the workspace becomes read-only and shows the holder
- ✅ Annotation saves carry a version number and conflicts are rejected instead of overwritten
- ✅ Annotation change history is written to `annotation_history`

### 📤 Export and statistics

- ✅ Custom JSON: `files/*.json`, `sequences/*.json`, and `manifest.json`, in the `LIDAR_Z_UP` coordinate system
- ✅ KITTI Object: per-frame `labels/*.txt`, requiring sequence camera calibration
- ✅ KITTI Tracking: the backend supports `tracking/*.txt` (not yet exposed in the frontend UI)
- ✅ Export ranges: project / dataset / sequence; async jobs report progress and produce a downloadable ZIP
- ✅ Statistics page: total annotations, file and task status, category distribution, member workload, sequence progress, and daily submissions

---

## 🚀 Quick Start

### 📋 Requirements


| Software    | Version | Purpose                     |
| ----------- | ------- | --------------------------- |
| **JDK**     | 17+     | Run the backend             |
| **Maven**   | 3.8+    | Build / run the backend     |
| **Node.js** | 18+     | Build and run the frontend  |

> **Zero external dependencies**: the database is the built-in single-file SQLite database (WAL mode), so MySQL / Redis are not needed; files are stored directly in local directories.

### ⚙️ Environment variables

Backend configuration lives in `backend/src/main/resources/application.yml`; every setting can be overridden with an environment variable:


| Variable                   | Default             | Description                                                    |
| -------------------------- | ------------------- | -------------------------------------------------------------- |
| `SERVER_PORT`              | `1029`              | Backend port                                                   |
| `PCLABEL_DB`               | `./data/pclabel.db` | SQLite database file                                           |
| `PCLABEL_STORAGE`          | `./data/storage`    | Root directory for point clouds, images, and export files      |
| `PCLABEL_UPLOAD_TMP`       | `./data/upload-tmp` | Temporary upload directory                                     |
| `PCLABEL_CAMERA_SCAN_ROOT` | empty (unrestricted) | Whitelist root for camera image "scan directory"              |
| `PCLABEL_IMPORT_ROOTS`     | empty (unrestricted) | Whitelist root(s) for server-side data import; comma-separated |
| `JWT_SECRET`               | built-in dev secret | JWT signing secret; **must be changed in production**          |

> All paths are relative to the **backend process working directory**. When running `mvn spring-boot:run` inside `backend/`, data is stored under `backend/data/`.

CORS origins are configured via `pclabel.cors.allowed-origins` in `application.yml`, allowing by default:

```
http://localhost:5173,http://127.0.0.1:5173,http://192.168.2.15:5173
```

If you access the frontend dev server through another IP / domain, add that origin to the list. In production, prefer the same-origin Nginx reverse proxy described below, which avoids CORS entirely.

### 📥 Installation

The backend pulls its dependencies automatically via Maven on first run. Install the frontend dependencies:

```bash
cd frontend
npm install
```

### 🎯 Running

#### Option 1: Development mode

Start the backend and frontend separately; the frontend supports hot reload:

```bash
# Terminal 1: backend
cd backend
mvn spring-boot:run

# Terminal 2: frontend
cd frontend
npm run dev
```

- Frontend: `http://localhost:5173`
- Backend API: `http://localhost:1029/api`
- Swagger UI: `http://localhost:1029/swagger-ui.html`
- The frontend `/api` proxy is configured in `frontend/vite.config.ts` and currently points to `http://192.168.2.15:1029`; change it to match your deployment

#### Option 2: Production build

```bash
cd frontend
npm run build      # output goes to frontend/dist
```

`dist` contains plain static files. Serve it with Nginx (or similar) and reverse-proxy `/api` to the backend; the backend does not serve frontend assets itself.

### 🗄️ Database and storage

On first start, `schema.sql` creates the tables automatically (all `IF NOT EXISTS`) and creates the default administrator. SQLite runs in WAL mode, and the single file is easy to back up and migrate.

```
data/
├── pclabel.db                                   # SQLite database
├── upload-tmp/{uploadId}/{index}.part           # temporary upload files
└── storage/
    ├── exports/{jobId}/                         # exported ZIPs
    └── project/{projectId}/dataset/{datasetId}/
        ├── file/{fileId}/
        │   ├── raw/                             # original files
        │   ├── converted/                       # pclabel-bin-v1 + metadata
        │   └── thumb.jpg                        # thumbnail
        └── sequence/{sequenceId}/camera/{cameraId}/
            └── {frameIndex}_{filename}          # camera images uploaded from the UI
```

Images imported by scanning only register absolute paths and are not copied. Deleting a camera or image only removes files uploaded by the platform inside `storage`.

### 🔑 First login


| Username | Password   |
| -------- | ---------- |
| `admin`  | `admin123` |

> **Security notice**: the default account is only for initialization. After logging in, change the password immediately in "User management" in the sidebar, and set a non-default `JWT_SECRET`.

### 📂 Supported input formats

All point clouds, images, and calibrations are parsed by the backend into an internal format, so third-party tools need no pre-conversion.

#### Point cloud files

| Format          | Data mode / layout                                 | Required fields                    | Optional fields                                             |
| --------------- | -------------------------------------------------- | ---------------------------------- | ----------------------------------------------------------- |
| `.pcd`          | `ascii` / `binary` / `binary_compressed` (LZF)     | `x` `y` `z`                        | RGB, intensity, classification                              |
| `.ply`          | `ascii` / `binary_little_endian` / `binary_big_endian` | `x` `y` `z` in the `vertex` element | RGB, intensity, classification                          |
| `.bin`          | little-endian `float32` packed records             | `x` `y` `z`                        | `intensity` (16-byte records only)                          |
| `.las`          | uncompressed LAS 1.x, point formats 0–10           | standard LAS header                | RGB (point formats 2/3/5/7/8/10), intensity, classification |
| `.xyz` / `.txt` | ASCII text separated by spaces / tabs / commas / semicolons | `x` `y` `z`                | `intensity`, `class`, `r` `g` `b`                           |
| `.laz`          | —                                                  | —                                  | **Not supported**; decompress to LAS / PLY / PCD first      |

**Format-specific requirements**

- **`.pcd`**: the header must include `FIELDS` / `SIZE` / `TYPE` / `DATA`; missing `x/y/z` is an error. The point count prefers `POINTS`, falling back to `WIDTH × HEIGHT`. Color fields may be `rgb` / `rgba` / `color` (32-bit packed) or separate `r` / `g` / `b`; intensity fields may be `intensity` / `reflectance` / `i`; classification fields may be `class` / `label` / `classification` / `cls` / `semantic`. `binary_compressed` requires LZF compression.
- **`.ply`**: must contain `element vertex` and `x/y/z` properties; color fields may be `red/green/blue`, `r/g/b`, or `diffuse_red/...`. Floating-point colors `≤ 1.0` are normalized to 0–1 and multiplied by 255; `ushort` colors are scaled by `/257`. Intensity fields may be `intensity` / `scalar_intensity` / `reflectance`; classification fields may be `classification` / `class` / `label` / `scalar_class` / `scalar_label`. In binary layouts, elements before `vertex` must not contain list properties.
- **`.bin`**: KITTI-style little-endian float records; the file size must be a **multiple of 12 or 16 bytes**. 12-byte records are `x,y,z`; 16-byte records are `x,y,z,intensity`. RGB and classification are not supported.
- **`.las`**: only uncompressed LAS 1.x with point formats 0–10; coordinates are restored using the header `scale` / `offset`; when LAS 1.4 legacy point count is 0, the 64-bit point count is read. LASzip-compressed data is rejected immediately.
- **`.xyz` / `.txt`**: the layout is inferred from the column count of the **first valid data line**, and all following lines must match:
  - 3 columns → `x y z`
  - 4 columns → `x y z intensity`
  - 5 columns → `x y z intensity class`
  - 6+ columns → `x y z r g b`
  - If all three RGB values on the first line are `≤ 1.0`, they are normalized from 0–1. Lines starting with `#` or `//` are comments; too few fields is an error.

**General rules**

- Coordinates are kept **exactly as stored in the file's `x/y/z`, with no coordinate-system conversion**; the viewer and exports interpret them as **LiDAR with Z up** (`+X` is the front). Make sure your input point clouds are Z-up.
- `NaN` / `Inf` coordinates are skipped; a file with no valid points fails conversion (`FAILED`).
- The backend converts everything to the internal `pclabel-bin-v1` format and generates a `preview` level of about 1.5 million points while keeping the full original data as `full`.
- The upload whitelist is `pclabel.upload.allowed-formats = pcd,ply,bin,las,laz,xyz,txt`; although `.laz` is whitelisted, the converter does not support it and will still fail.

#### Input directories and file naming

Sequence import expects each sequence directory to contain the `pcd/`, `images/`, and `calib/` subdirectories (see [Step 3](#step-3--import-data)):

- **Frame number**: the **trailing numeric segment** of the filename without its extension (e.g. `000123.pcd`, `image_000123.png` → `123`). Point clouds are sorted by filename and mapped to consecutive frame indices `0..N-1`; camera images are aligned to point cloud frames using the same numeric segment.
- **Point clouds**: files under `pcd/` are collected by extension `pcd` / `ply` / `bin` / `las` / `laz` / `xyz`, and filename order determines frame order (directory import does not collect `.txt`; use the `.xyz` extension for text point clouds or upload them through the API).
- **Camera images**: each subdirectory of `images/<cameraName>/` is treated as a camera; camera names may contain only letters, digits, `_`, `.`, and `-`, up to 64 characters. Image formats are `png` / `jpg` / `jpeg` / `webp` / `bmp`. If images are placed directly under `images/`, they are treated as a single camera named `camera`. If an image filename has no numeric segment matching a point cloud frame, it is aligned by order only when the image count equals the frame count; otherwise the image is skipped.
- **Calibration**: for each camera, calibration files are looked up in this order and the first match wins — `calib/<cameraName>.txt` → `images/<cameraName>/calib.txt` → sequence-root `calib.txt`. KITTI calibration must contain `P0`–`P3` (or `P` / `P0` / `P_rect_0` / `P_rect_00` for a single camera); `R0_rect` is optional; extrinsics use `Tr_velo_to_cam` (12 numbers) or `Tr_velo_to_cam_rot` (9 numbers) + `Tr_velo_to_cam_trans` (3 numbers). Lines starting with `#` are ignored. Images are assumed to be **already undistorted**; distortion coefficients are stored but not used in projection.
- **FPS**: entered during import, defaulting to `10`; used only for sequence playback and export metadata, not for frame ordering.

---

## 📸 Screenshots

> The screenshots below are from a development environment with test sequences.

### 🗂️ Project overview

Statistics cards, project info, sequence progress, and recent tasks in one place.

<p align="center">
  <img src="docs/screenshots/project-overview.png" alt="Project overview" width="900">
</p>

### 📁 Datasets and label schema

Dataset / sequence management on the left (frame count, FPS, status, and read-only entry), and the three-level category tree, attribute templates, and geometry validation settings on the right.

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/datasets.png" alt="Datasets and sequences" width="100%"></td>
    <td width="50%"><img src="docs/screenshots/labels.png" alt="Label schema" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><em>Datasets and sequences</em></td>
    <td align="center"><em>Label schema</em></td>
  </tr>
</table>

### 📊 Project statistics

File status, task status, category distribution, and member workload.

<p align="center">
  <img src="docs/screenshots/statistics.png" alt="Project statistics" width="900">
</p>

### 🎥 3D annotation workspace

Main point cloud view + top/side/rear views + camera strip on the left + property panel on the right; the blue vehicle at the coordinate origin shows ego position and heading, with one annotation selected in this example.

<p align="center">
  <img src="docs/screenshots/workspace.png" alt="3D annotation workspace" width="900">
</p>

### 🧭 Annotation overview

Rows sorted by ascending annotation ID, each showing top / side / rear views; boxes can be dragged and adjusted directly in a row.

<p align="center">
  <img src="docs/screenshots/annotation-overview.png" alt="Annotation overview" width="900">
</p>

---

## 📖 Workflow

### Step 1 · Create a project and members

After logging in, create a project from the project list (the creator is the sole owner), open the project, and add members with roles: **annotator / reviewer**. System administrators have management rights over all projects.

### Step 2 · Configure the label schema

On the "Labels" page, build a three-level category tree and configure attribute templates and geometry constraints for leaf categories. Label schemas can be imported / exported between projects or saved as reusable templates.

### Step 3 · Import data

On the "Datasets" page, first create a **sequence-type** dataset, then click "Import sequence" on the dataset card and provide the absolute data directory path and FPS. If the chosen directory is itself a sequence directory, one sequence is imported; otherwise each subfolder is imported as a sequence. Directory convention (every sequence directory requires `pcd/`, `images/`, and `calib/`):

```
<sequence directory>/
├── pcd/                     # point clouds (required)
│   ├── 000000.pcd
│   └── 000001.pcd
├── images/                  # camera images (required)
│   ├── image_0/000000.jpg
│   └── image_1/000000.jpg
└── calib/                   # camera calibration (required)
    ├── image_0.txt
    └── image_1.txt
```

To batch import, put several sequences into one parent directory and select that parent; if any subfolder lacks the three directories, the whole batch is cancelled. The numeric segment in filenames is the frame number; frames are sorted by filename and mapped to consecutive indices. Import only registers paths; conversion happens lazily on first open.

### Step 4 · Annotate in 3D

Open the sequence workspace, drag or click on the point cloud to create boxes, then use the gizmos to adjust position, size, and heading, refining with the top / side / rear views. In sequence mode, use `← / →` to change frames and cross-frame copy to build tracks quickly.

### Step 5 · Inspect in the overview

Switch to "Annotation overview" at the bottom and inspect the three views of every object in the current frame, row by row. The selected row can be dragged to correct it, and the property panel on the right stays in sync.

### Step 6 · Tasks and review

The owner creates tasks and assigns frames or sequences; annotators claim, annotate, and submit; reviewers open the read-only workspace from the review entry, leave comments, and approve or reject. Annotations under approved tasks become read-only on the server.

### Step 7 · Export results

On the project "Export" page, choose the range and format (JSON / KITTI Object), create an async export job, and download the ZIP when it completes.

> Detailed behavior, constraints, and usage notes for each module are in **[docs/功能说明.md](docs/功能说明.md)** (Chinese).

---

## 📦 Deployment

### 🏭 Production build

```bash
# 1. Build the frontend
cd frontend
npm install
npm run build          # output: frontend/dist

# 2. Start the backend (package it first for production)
cd ../backend
mvn -DskipTests package
java -jar target/pclabel-backend.jar
```

Recommended environment variables before starting:

```bash
export JWT_SECRET='replace-with-a-long-random-string'
export PCLABEL_STORAGE='/data/pclabel/storage'
export PCLABEL_IMPORT_ROOTS='/data/pointclouds'
export PCLABEL_CAMERA_SCAN_ROOT='/data/pointclouds'
```

### 🌐 Nginx reverse proxy

Serve the frontend static files and the API from the same origin to avoid CORS configuration:

```nginx
server {
    listen 80;
    server_name your-domain.com;

    # Camera images and regular uploads are capped at 64MB (matches the backend multipart config)
    client_max_body_size 100m;

    root /path/to/point_cloud_annotation/frontend/dist;
    index index.html;

    location / {
        try_files $uri $uri/ /index.html;
    }

    location /api/ {
        proxy_pass http://127.0.0.1:1029;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_read_timeout 300s;
    }
}
```

> If you access the frontend dev server (`5173`) directly or use another domain, update `pclabel.cors.allowed-origins` accordingly.

### 🔐 Security and backups

- Change the default `admin` password and `JWT_SECRET`
- Restrict accessible server directories via `PCLABEL_IMPORT_ROOTS` / `PCLABEL_CAMERA_SCAN_ROOT`
- Back up the `PCLABEL_DB` database file and the `PCLABEL_STORAGE` directory (defaults: `backend/data/pclabel.db` and `backend/data/storage/`) to migrate the entire deployment; in WAL mode, stop the service before copying, or use `sqlite3 pclabel.db ".backup backup.db"`
- Edit locks are a single-node soft mutex, not a distributed lock; multi-instance deployments require shared storage and custom changes

---

## 🎨 Tech Stack

### Backend

- **Runtime**: Java 17
- **Framework**: Spring Boot 3.3.5, Spring Security 6
- **Auth**: JWT (access token + httpOnly refresh cookie), BCrypt
- **Persistence**: MyBatis-Plus 3.5.7
- **Database**: SQLite (WAL mode, sqlite-jdbc)
- **API docs**: springdoc-openapi / Swagger UI

### Frontend

- **Framework**: Vue 3 + TypeScript
- **Build**: Vite 6
- **State and routing**: Pinia, Vue Router 4
- **UI**: Element Plus
- **3D**: Three.js (custom viewer, no Potree / PDAL)
- **HTTP**: Axios

---

## ⌨️ Keyboard shortcuts


| Keys                        | Action                               |
| --------------------------- | ------------------------------------ |
| `Ctrl/Cmd + Z`              | Undo                                 |
| `Ctrl/Cmd + Shift + Z`      | Redo                                 |
| `Ctrl/Cmd + S`              | Save now                             |
| `Ctrl/Cmd + D`              | Duplicate the selected annotation    |
| `Ctrl/Cmd + C` / `V`        | Copy / paste (offset 0.8 m)          |
| `Delete` / `Backspace`      | Delete the selected annotation       |
| `←` / `→`                   | Previous / next frame (sequence mode)|
| `Ctrl/Cmd + Shift + ← / →`  | Copy the selected annotation to the previous / next frame |
| `Alt + Shift + ← / →`       | Copy all annotations to the previous / next frame |
| `Q` / `E`                   | Rotate heading 90° counterclockwise / clockwise |
| `G` / `R` / `S`             | Translate / rotate / scale gizmo     |
| `F`                         | Fit view                             |
| `Esc`                       | Cancel operation / clear selection   |
| `?`                         | Open the keyboard shortcut help      |

Shortcuts are disabled while typing in a text input.

---

## 🗺️ Pages and API


| Path                              | Description                                                    |
| --------------------------------- | -------------------------------------------------------------- |
| `/login`                          | Login                                                          |
| `/projects`                       | Project list                                                   |
| `/projects/:id`                   | Project details: datasets, labels, tasks, members, export, statistics |
| `/workspace/file/:fileId`         | Single-frame annotation workspace                              |
| `/workspace/sequence/:sequenceId` | Sequence annotation workspace (supports `?taskId=&review=1&view=1&frame=`) |
| `/tasks`                          | My tasks                                                       |
| `/review/:taskId`                 | Review entry (read-only workspace)                             |
| `/admin/users`                    | User management (system administrators only)                   |
| `/settings`                       | Local viewer preferences                                       |

All API responses share the structure `{ code, message, data, traceId }`, where `code = 0` means success. See Swagger UI for the full API and data model.

---

## 📝 FAQ

### Q: Frontend API requests fail after startup?

A: Make sure the backend is running on port `1029`, and check that the `/api` proxy target in `frontend/vite.config.ts` points to the correct backend address. If the browser calls the backend cross-origin directly, add the frontend origin to `pclabel.cors.allowed-origins`.

### Q: Imported data stays in `SOURCE`?

A: `SOURCE` means the file has not been converted yet. Opening the file for the first time triggers lazy conversion, after which it becomes `READY`; for `FAILED`, check the reason and retry. By default the backend converts at most 2 files concurrently, so large imports take time.

### Q: Is LAZ supported?

A: Compressed LAZ is not supported. Decompress to LAS / PLY / PCD before importing.

### Q: Why is the workspace read-only?

A: Common causes: the edit lock is held by another user, your project role lacks annotation permission, you entered through the review entry, or the task has already been approved. The workspace header shows the specific reason.

### Q: What if KITTI export fails?

A: KITTI export depends on camera calibration and outputs BOX-type annotations for `READY` files. Import a KITTI `calib.txt` in the sequence camera management or fill in generic K/T calibration, confirm it exists, and retry.

### Q: Does sorting in the annotation overview change the data?

A: No. The overview sorts by `trackId` numerically (untagged annotations last) for display only; the underlying annotation array order is unchanged.

### Q: How do I back up / migrate?

A: Back up `backend/data/pclabel.db` and `backend/data/storage/`. Raw data imported by scanning lives outside these directories and is not included.

### Q: Will simultaneous annotators conflict?

A: Only one user holding the edit lock can edit a given file / sequence at a time, and saves are additionally checked by version number. The lock is a soft mutex for single-machine or small-team use, not a distributed lock for multi-instance deployments.

---

## 📄 Notes

- The complete feature documentation is in **[docs/功能说明.md](docs/功能说明.md)** (Chinese)
- Point cloud rendering is a custom Three.js implementation without Potree / PDAL; large datasets rely on the preview level and point budget
- File storage uses local directories and does not support object storage; multi-instance deployments require custom storage and lock changes

---

## 📜 License

This project is released under the **Apache License 2.0**. See the [LICENSE](LICENSE) file for the full text.

```
Copyright 2026 tingtao1995

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```

> Commercial use, modification, and distribution are permitted, with a patent grant; you must retain the copyright and license notices and clearly mark any modifications. The project is provided "AS IS", without warranties of any kind.
