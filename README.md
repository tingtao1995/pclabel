**简体中文** | [English](README_EN.md)

# 🧊 PCLabel - 点云 3D 标注平台

<div align="center">

**面向激光雷达点云的本地化 3D 标注与协作平台**

[![Java](https://img.shields.io/badge/Java-17-ED8B00?style=flat&logo=openjdk&logoColor=white)](https://openjdk.org)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-6DB33F?style=flat&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Vue](https://img.shields.io/badge/Vue-3.x-4FC08D?style=flat&logo=vue.js&logoColor=white)](https://vuejs.org)
[![Three.js](https://img.shields.io/badge/Three.js-r170-000000?style=flat&logo=three.js&logoColor=white)](https://threejs.org)
[![SQLite](https://img.shields.io/badge/SQLite-WAL-003B57?style=flat&logo=sqlite&logoColor=white)](https://sqlite.org)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue?style=flat&logo=apache&logoColor=white)](LICENSE)

[概览](#-概览) • [功能](#-功能) • [快速开始](#-快速开始) • [界面预览](#-界面预览) • [使用流程](#-使用流程) • [部署](#-部署) • [技术栈](#-技术栈) • [FAQ](#-faq) • [许可证](#-许可证)

**适用场景**：自动驾驶、机器人、测绘等领域点云的单帧 / 序列标注、审核与成果导出

</div>

---

## 📖 概览

PCLabel 是一套完整的激光雷达点云 3D 标注平台，覆盖「数据导入 → 标注 → 审核 → 导出」全流程。后端使用 **Spring Boot 3 + SQLite**，前端使用 **Vue 3 + Three.js**，点云、图像与导出文件全部保存在本地文件夹中，不依赖 MySQL / MinIO / Redis，适合在单机或内网服务器上快速部署。

### 🎯 核心价值

- **🚀 开箱即用**：单个 Java 进程 + 静态前端，SQLite 单文件数据库，无需额外中间件
- **🧠 自研渲染**：基于 Three.js 的点云查看器，通过预览降采样与点数预算应对大规模场景
- **🎯 精确标注**：3D 框绘制与自动贴合、正交三视图、批量操作、撤销重做与自动保存
- **🧭 快速检视**：标注总览将每个目标的三视图纵向排列，可在总览中直接拖拽修正
- **👥 协作闭环**：任务分派、提交审核、编辑锁与乐观锁版本控制
- **📦 标准成果**：自定义 JSON、KITTI Object，后端同时支持 KITTI Tracking

### 🛠️ 架构

```
point_cloud_annotation/
├── frontend/              — Vue 3 + TypeScript + Vite + Pinia + Element Plus + Three.js
├── backend/               — Spring Boot 3.3 + Spring Security(JWT) + MyBatis-Plus + SQLite(WAL)
│   └── data/              — 运行时生成（SQLite 数据库 + 本地文件存储）
└── docs/                  — 功能说明与使用文档
```

```mermaid
flowchart LR
    subgraph 浏览器
        UI[Vue 3 单页应用]
        THREE[Three.js 点云渲染]
        UI --- THREE
    end

    subgraph 后端[Spring Boot 单进程]
        API[REST API / JWT]
        SVC[业务服务]
        JOB[异步任务]
        CONV[格式转换]
        API --> SVC
        SVC --> JOB
        SVC --> CONV
    end

    subgraph 存储
        DB[(SQLite pclabel.db)]
        FS[(本地 storage/)]
    end

    UI -->|/api| API
    SVC --> DB
    SVC --> FS
    CONV --> FS
```

---

## ✨ 功能

### 🏷️ 标签体系

- ✅ 最多三级类别树，支持同级排序、重命名与启用/禁用
- ✅ 叶子类别属性模板：文本、数字、布尔、枚举，支持必填、默认值、数值范围与枚举选项
- ✅ 几何校验模式 `OFF / WARN / BLOCK`，可按类别配置尺寸约束
- ✅ 标签体系 JSON 导入 / 导出，保存与加载常用模板
- ✅ 任务进行期间可锁定标签体系，避免标注过程中结构变更
- ✅ 已被标注或轨迹引用的类别不会被物理删除，而是标记为禁用

### 📁 数据与序列

- ✅ 数据集 / 序列两级管理，帧按文件名中的数字段自动排序编号；序列列表默认收起，每页 10 条并支持翻页
- ✅ 服务器目录批量导入，支持数据目录、相机图像与标定的目录约定
- ✅ 文件状态跟踪：`SOURCE`（待转换）/ `PROCESSING` / `READY` / `FAILED`
- ✅ 首次访问懒转换 + 异步任务，转换失败可重新处理
- ✅ 按层级降采样生成 `preview` 点云（目标约 150 万点），原始数据保留为 `full`
- ✅ 支持 `.pcd`、`.ply`、`.bin`、`.las`、`.xyz`、`.txt`；RGB / 强度 / 分类可选

### 🎥 三维标注工作台

- ✅ 点云渲染与透视 / 正交相机，点数预算默认 150 万，可在设置中调整
- ✅ 坐标原点显示采集车示意模型，用于指示自车位置与航向（+X 为车头）
- ✅ 拖拽创建标注框，单击创建默认 `4.5 × 1.9 × 1.8 m` 框
- ✅ 新建后自动贴合：以 5° 步长搜索最优朝向并裁剪地面以下部分
- ✅ 平移 / 旋转 / 缩放操纵器（`G / R / S`），支持世界与自身坐标系
- ✅ 俯 / 侧 / 后正交三视图，双击视图贴合选中框，方向手柄双击翻转 180°
- ✅ 右键菜单：复制 / 粘贴 / 删除、复制到相邻帧、全部复制到相邻帧、朝向 ±90°
- ✅ 撤销 / 重做（最多 80 步），修改后 1.8 秒防抖自动保存
- ✅ 相机视角条：将已标注 3D 框按标定投影到相机图像

### 🧭 标注总览

- ✅ 每个标注一行，展示俯视图、侧视图、后视图及二维尺寸
- ✅ 按标注 ID（`trackId`）数值升序排列，无 ID 的标注排最后；稳定排序且不修改底层数组
- ✅ 序号徽标位于行左侧，按当前显示顺序编号
- ✅ 选中行可直接拖拽移动、缩放与旋转（`Shift` 吸附 15°）
- ✅ 滚轮仅缩放当前选中行，范围 `[0.6, 2]`，同一标注三视图共享 1.5× 取景

### 📷 相机与投影

- ✅ KITTI `calib.txt` 导入（`P0`–`P3`、`R0_rect`、`Tr_velo_to_cam`）
- ✅ 通用 K / T 标定录入，支持畸变参数与标定分辨率记录
- ✅ 相机图像页面上传或扫描服务器目录（只登记路径，不复制文件）
- ✅ 时序相机条可折叠、可拖拽调宽，投影框随 3D 选中状态高亮

### 👥 任务与审核

- ✅ 任务创建：按序列分派给标注员与可选审核员，与序列「发布」操作一致
- ✅ 序列卡片「发布」：一键为指定标注员创建整段序列任务，可选审核员；未指定审核人时提交即直接通过，跳过审核
- ✅ 状态流转：`CREATED → IN_PROGRESS → SUBMITTED → APPROVED / REJECTED`
- ✅ 领取、提交、审核通过或驳回；任务记录时间线展示发布、领取、标注、提交、审核、修改全过程
- ✅ 项目内任务操作「查看 / 编辑 / 记录」：查看为只读工作台，编辑可改派标注员/审核员与截止时间，变更标注员即重置为待领取
- ✅ 审核入口打开只读工作台；`APPROVED` 后服务端拒绝该任务下的标注修改
- ✅ 「我的任务」支持按状态筛选与只看本人任务

### 🔒 协作与版本

- ✅ 文件 / 序列级编辑锁，默认 2 分钟过期，前端每 60 秒心跳续期
- ✅ 编辑锁被占用时工作台自动进入只读并提示持有人
- ✅ 标注保存携带版本号，冲突时拒绝覆盖
- ✅ 标注修改历史写入 `annotation_history`

### 📤 导出与统计

- ✅ 自定义 JSON：`files/*.json`、`sequences/*.json`、`manifest.json`，坐标系 `LIDAR_Z_UP`
- ✅ KITTI Object：按帧输出 `labels/*.txt`，依赖序列相机标定
- ✅ KITTI Tracking：后端支持 `tracking/*.txt`（当前前端界面未提供入口）
- ✅ 导出范围为项目 / 数据集 / 序列，异步任务轮询进度并下载 ZIP
- ✅ 统计页：标注总数、文件与任务状态、类别分布、成员工作量、序列进度、每日提交

---

## 🚀 快速开始

### 📋 环境要求


| 软件        | 版本 | 说明            |
| ----------- | ---- | --------------- |
| **JDK**     | 17+  | 运行后端        |
| **Maven**   | 3.8+ | 构建 / 启动后端 |
| **Node.js** | 18+  | 构建与运行前端  |

> **零外部依赖**：数据库为项目内置 SQLite 单文件（WAL 模式），无需安装 MySQL / Redis；文件存储直接使用本地目录。

### ⚙️ 环境变量

后端配置见 `backend/src/main/resources/application.yml`，均可通过环境变量覆盖：


| 变量                       | 默认值              | 说明                                       |
| -------------------------- | ------------------- | ------------------------------------------ |
| `SERVER_PORT`              | `1029`              | 后端端口                                   |
| `PCLABEL_DB`               | `./data/pclabel.db` | SQLite 数据库文件                          |
| `PCLABEL_STORAGE`          | `./data/storage`    | 点云、图像、导出文件存储根目录             |
| `PCLABEL_UPLOAD_TMP`       | `./data/upload-tmp` | 上传临时目录                               |
| `PCLABEL_CAMERA_SCAN_ROOT` | 空（不限制）        | 相机图片「扫描目录」白名单根路径           |
| `PCLABEL_IMPORT_ROOTS`     | 空（不限制）        | 服务器数据导入白名单根路径，多个用逗号分隔 |
| `JWT_SECRET`               | 内置开发密钥        | JWT 签名密钥，**生产必须修改**             |

> 路径均相对于**后端进程工作目录**。在 `backend/` 下执行 `mvn spring-boot:run` 时，数据位于 `backend/data/`。

跨域白名单在 `application.yml` 的 `pclabel.cors.allowed-origins` 中配置，默认允许：

```
http://localhost:5173,http://127.0.0.1:5173,http://192.168.2.15:5173
```

若通过其它 IP / 域名直接访问前端开发服务器，需要把对应来源加入该列表；生产环境建议使用下文 Nginx 同源反向代理，从而无需跨域。

### 📥 安装

后端首次运行由 Maven 自动拉取依赖，无需单独安装；前端安装依赖：

```bash
cd frontend
npm install
```

### 🎯 运行

#### 方式一：开发模式

前后端分别启动，前端支持热更新：

```bash
# 终端 1：后端
cd backend
mvn spring-boot:run

# 终端 2：前端
cd frontend
npm run dev
```

- 前端：`http://localhost:5173`
- 后端 API：`http://localhost:1029/api`
- Swagger UI：`http://localhost:1029/swagger-ui.html`
- 前端 `/api` 代理配置在 `frontend/vite.config.ts`，当前指向 `http://192.168.2.15:1029`，请按实际部署地址修改

#### 方式二：生产构建

```bash
cd frontend
npm run build      # 产物位于 frontend/dist
```

`dist` 为纯静态文件，交给 Nginx 等托管，并把 `/api` 反向代理到后端；后端本身不托管前端静态资源。

### 🗄️ 数据库与存储

首次启动自动执行 `schema.sql` 建表（全部 `IF NOT EXISTS`），并创建默认管理员。SQLite 使用 WAL 模式，单文件便于备份与迁移。

```
data/
├── pclabel.db                                   # SQLite 数据库
├── upload-tmp/{uploadId}/{index}.part           # 上传临时文件
└── storage/
    ├── exports/{jobId}/                         # 导出 ZIP
    └── project/{projectId}/dataset/{datasetId}/
        ├── file/{fileId}/
        │   ├── raw/                             # 原始文件
        │   ├── converted/                       # pclabel-bin-v1 + metadata
        │   └── thumb.jpg                        # 缩略图
        └── sequence/{sequenceId}/camera/{cameraId}/
            └── {frameIndex}_{文件名}             # 页面上传的相机图像
```

扫描方式导入的图像只登记绝对路径、不复制文件；删除相机或图像时只清理 `storage` 内由平台上传的文件。

### 🔑 首次登录


| 用户名  | 密码       |
| ------- | ---------- |
| `admin` | `admin123` |

> **安全提示**：默认账号仅用于初始化。登录后请立即在侧边栏「用户管理」中修改密码，并通过 `JWT_SECRET` 设置非默认密钥。

### 📂 支持的输入文件格式

所有点云、图像与标定均由后端解析为内部格式后使用，第三方工具无需预转换。

#### 点云文件

| 格式            | 数据模式 / 布局                                    | 必需字段                | 可选字段                                                    |
| --------------- | -------------------------------------------------- | ----------------------- | ----------------------------------------------------------- |
| `.pcd`          | `ascii` / `binary` / `binary_compressed`（LZF）    | `x` `y` `z`             | RGB、强度、分类                                             |
| `.ply`          | `ascii` / `binary_little_endian` / `binary_big_endian` | `vertex` 元素中的 `x` `y` `z` | RGB、强度、分类                                        |
| `.bin`          | 小端 `float32` 连续点记录                          | `x` `y` `z`             | `intensity`（仅 16 字节记录）                               |
| `.las`          | LAS 1.x 未压缩，点格式 0–10                        | 标准 LAS 头             | RGB（点格式 2/3/5/7/8/10）、强度、分类                      |
| `.xyz` / `.txt` | ASCII 文本，空格 / 制表符 / 逗号 / 分号分隔        | `x` `y` `z`             | `intensity`、`class`、`r` `g` `b`                           |
| `.laz`          | —                                                  | —                       | **不支持**，请先解压为 LAS / PLY / PCD                      |

**各格式的具体要求**

- **`.pcd`**：必须有 `FIELDS` / `SIZE` / `TYPE` / `DATA` 头；缺少 `x/y/z` 报错。点数字段优先 `POINTS`，缺省时用 `WIDTH × HEIGHT`。颜色字段名可为 `rgb` / `rgba` / `color`（32 位打包）或独立的 `r` / `g` / `b`；强度字段名可为 `intensity` / `reflectance` / `i`；分类字段名可为 `class` / `label` / `classification` / `cls` / `semantic`。`binary_compressed` 需要 LZF 压缩。
- **`.ply`**：必须有 `element vertex` 与 `x/y/z` 属性；颜色字段名可为 `red/green/blue`、`r/g/b`、`diffuse_red/...`。浮点颜色 `≤ 1.0` 时按 0–1 归一化乘以 255，`ushort` 颜色按 `/257` 缩放。强度字段名可为 `intensity` / `scalar_intensity` / `reflectance`；分类字段名可为 `classification` / `class` / `label` / `scalar_class` / `scalar_label`。二进制布局要求 `vertex` 之前的元素不含 list 属性。
- **`.bin`**：KITTI 风格小端浮点记录，文件大小必须是 **12 或 16 字节的整数倍**；12 字节为 `x,y,z`，16 字节为 `x,y,z,intensity`；不含 RGB 与分类。
- **`.las`**：仅支持未压缩 LAS 1.x，点格式 0–10；坐标按文件头中的 `scale` / `offset` 还原；LAS 1.4 的 legacy 点数为 0 时读取 64 位点数。检测到 LASzip 压缩数据会直接报错。
- **`.xyz` / `.txt`**：按**首行有效数据**的列数推断布局，后续行必须与首行一致：
  - 3 列 → `x y z`
  - 4 列 → `x y z intensity`
  - 5 列 → `x y z intensity class`
  - 6 列及以上 → `x y z r g b`
  - 首行 RGB 三值均 `≤ 1.0` 时按 0–1 归一化。`#` 与 `//` 开头的行为注释；字段数不足会报错。

**通用规则**

- 坐标按文件中的 `x/y/z` **原样保留，不做坐标系转换**；查看器与导出按 **LiDAR Z 轴向上**（`+X` 为车头）解释，请确保输入点云 Z 轴向上。
- `NaN` / `Inf` 坐标会被跳过；无有效点的文件转换失败（`FAILED`）。
- 后端统一转换为内部 `pclabel-bin-v1`，并生成约 150 万点的 `preview` 层级，原始完整数据保留为 `full`。
- 上传接口白名单 `pclabel.upload.allowed-formats = pcd,ply,bin,las,laz,xyz,txt`；`.laz` 虽在白名单中，但转换器不支持，仍会报错。

#### 输入目录与文件命名

序列导入要求每个序列目录包含 `pcd/`、`images/`、`calib/` 三个子目录（详见 [Step 3](#step-3--导入数据)）：

- **帧号**：取文件名去掉扩展名后**末尾的数字串**（如 `000123.pcd`、`image_000123.png` → `123`）。点云按文件名排序后映射为连续帧索引 `0..N-1`，相机图像用相同数字段对齐到点云帧。
- **点云**：`pcd/` 目录下按扩展名 `pcd` / `ply` / `bin` / `las` / `laz` / `xyz` 收集，文件名排序决定帧顺序（目录导入不收集 `.txt`，文本点云请使用 `.xyz` 后缀或走上传接口）。
- **相机图像**：`images/<相机名>/` 子目录各视为一个相机，相机名只允许字母、数字、`_`、`.`、`-`，最长 64 字符；图像格式支持 `png` / `jpg` / `jpeg` / `webp` / `bmp`。若图片直接放在 `images/` 下，则作为单个名为 `camera` 的相机。图像文件名若无与点云匹配的数字段，仅当图像数量等于点云帧数时按顺序对齐，否则该图像被跳过。
- **标定**：每个相机按以下顺序查找标定文件，命中即用——`calib/<相机名>.txt` → `images/<相机名>/calib.txt` → 序列根目录 `calib.txt`。KITTI 标定需包含 `P0`–`P3`（或单相机的 `P` / `P0` / `P_rect_0` / `P_rect_00`）；`R0_rect` 可选；外参使用 `Tr_velo_to_cam`（12 个数）或 `Tr_velo_to_cam_rot`（9 个数）+ `Tr_velo_to_cam_trans`（3 个数）。以 `#` 开头的行忽略。图像默认**已去畸变**，畸变系数仅保存不参与投影。
- **FPS**：导入时填写，缺省 `10`；仅用于序列播放与导出元数据，不影响帧排序。

---

## 📸 界面预览

> 以下截图来自开发环境，数据为测试序列。

### 🗂️ 项目概览

统计卡片、项目信息、序列进度与最近任务集中展示。

<p align="center">
  <img src="docs/screenshots/project-overview.png" alt="项目概览" width="900">
</p>

### 📁 数据集与标签体系

左侧为数据集 / 序列管理（帧数、FPS、状态与只读查看入口），右侧为三级类别树、属性模板与几何校验设置。

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/datasets.png" alt="数据集与序列" width="100%"></td>
    <td width="50%"><img src="docs/screenshots/labels.png" alt="标签体系" width="100%"></td>
  </tr>
  <tr>
    <td align="center"><em>数据集与序列</em></td>
    <td align="center"><em>标签体系</em></td>
  </tr>
</table>

### 📊 项目统计

文件状态、任务状态、类别分布与成员工作量。

<p align="center">
  <img src="docs/screenshots/statistics.png" alt="项目统计" width="900">
</p>

### 🎥 三维标注工作台

点云主视图 + 俯/侧/后三视图 + 左侧相机视角条 + 右侧属性面板；坐标原点处的蓝色小车表示采集车位置与航向，当前示例选中了一个标注。

<p align="center">
  <img src="docs/screenshots/workspace.png" alt="三维标注工作台" width="900">
</p>

### 🧭 标注总览

按标注 ID 升序逐行展示俯 / 侧 / 后三视图，可直接在行内拖拽调整标注框。

<p align="center">
  <img src="docs/screenshots/annotation-overview.png" alt="标注总览" width="900">
</p>

---

## 📖 使用流程

### Step 1 · 创建项目与成员

登录后在项目列表新建项目（创建者为唯一负责人），进入项目详情添加成员并指定角色：**标注员 / 审核员**。系统管理员对全部项目拥有管理权限。

### Step 2 · 配置标签体系

在「标签」页建立三级类别树，为叶子类别配置属性模板与几何约束。可在多个项目间导入 / 导出标签体系，或保存为模板复用。

### Step 3 · 导入数据

在「数据集」页先新建**序列类型**数据集，再在数据集卡片上点击「导入序列」，填写数据目录绝对路径与 FPS。所选目录本身是序列目录时导入单个序列；否则其每个子文件夹各导入为一个序列。目录约定（每个序列目录都必需 `pcd/`、`images/`、`calib/`）：

```
<序列目录>/
├── pcd/                     # 点云（必需）
│   ├── 000000.pcd
│   └── 000001.pcd
├── images/                  # 相机图像（必需）
│   ├── image_0/000000.jpg
│   └── image_1/000000.jpg
└── calib/                   # 相机标定（必需）
    ├── image_0.txt
    └── image_1.txt
```

多个序列放进同一个父目录后选择该父目录即可批量导入；任一子文件夹缺少上述三个目录时整批取消。文件名中的数字段即帧号；帧按文件名排序后映射为连续索引。导入只登记路径，首次打开时懒转换。

### Step 4 · 三维标注

打开序列工作台，在点云上拖拽或单击创建标注框，使用操纵器调整位置、尺寸与朝向；借助俯 / 侧 / 后三视图精修。序列模式下可用 `← / →` 翻帧，用跨帧复制快速生成轨迹。

### Step 5 · 总览检查

切换底部「标注总览」，逐行检查当前帧全部目标的三视图。选中行可直接拖拽修正，右侧属性面板同步联动。

### Step 6 · 任务与审核

负责人创建任务并分派帧或序列；标注员领取、标注并提交；审核员从审核入口进入只读工作台，填写意见后通过或驳回。已通过任务的标注在服务端变为只读。

### Step 7 · 导出成果

在项目「导出」页选择范围与格式（JSON / KITTI Object），创建异步导出任务，完成后下载 ZIP。

> 各模块的详细行为、约束与操作说明见 **[docs/功能说明.md](docs/功能说明.md)**。

---

## 📦 部署

### 🏭 生产构建

```bash
# 1. 构建前端
cd frontend
npm install
npm run build          # 产物：frontend/dist

# 2. 启动后端（生产可先打包）
cd ../backend
mvn -DskipTests package
java -jar target/pclabel-backend.jar
```

启动前建议设置：

```bash
export JWT_SECRET='请替换为足够长的随机字符串'
export PCLABEL_STORAGE='/data/pclabel/storage'
export PCLABEL_IMPORT_ROOTS='/data/pointclouds'
export PCLABEL_CAMERA_SCAN_ROOT='/data/pointclouds'
```

### 🌐 Nginx 反向代理

前端静态文件与 API 同源部署，避免跨域配置：

```nginx
server {
    listen 80;
    server_name your-domain.com;

    # 相机图片与普通上传上限为 64MB（与后端 multipart 配置一致）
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

> 若直接访问前端开发服务器（`5173`）或使用其它域名，需要同步调整 `pclabel.cors.allowed-origins`。

### 🔐 安全与备份

- 修改默认 `admin` 密码与 `JWT_SECRET`
- 通过 `PCLABEL_IMPORT_ROOTS` / `PCLABEL_CAMERA_SCAN_ROOT` 限制可访问的服务器目录
- 备份 `PCLABEL_DB` 数据库文件与 `PCLABEL_STORAGE` 存储目录（默认 `backend/data/pclabel.db` 与 `backend/data/storage/`）即可完整迁移；WAL 模式下建议停止服务后复制，或使用 `sqlite3 pclabel.db ".backup backup.db"`
- 编辑锁为单机软互斥，不是分布式锁；多实例部署需共享存储并自行改造

---

## 🎨 技术栈

### 后端

- **运行时**：Java 17
- **框架**：Spring Boot 3.3.5、Spring Security 6
- **认证**：JWT（access token + httpOnly refresh cookie）、BCrypt
- **持久层**：MyBatis-Plus 3.5.7
- **数据库**：SQLite（WAL 模式，sqlite-jdbc）
- **接口文档**：springdoc-openapi / Swagger UI

### 前端

- **框架**：Vue 3 + TypeScript
- **构建**：Vite 6
- **状态与路由**：Pinia、Vue Router 4
- **UI**：Element Plus
- **3D**：Three.js（自研查看器，无 Potree / PDAL）
- **HTTP**：Axios

---

## ⌨️ 快捷键


| 按键                         | 功能                         |
| ---------------------------- | ---------------------------- |
| `Ctrl/Cmd + Z`               | 撤销                         |
| `Ctrl/Cmd + Shift + Z`       | 重做                         |
| `Ctrl/Cmd + S`               | 立即保存                     |
| `Ctrl/Cmd + D`               | 复制选中标注                 |
| `Ctrl/Cmd + C` / `V`         | 复制 / 粘贴（偏移 0.8 m）    |
| `Delete` / `Backspace`       | 删除选中标注                 |
| `←` / `→`                  | 上一帧 / 下一帧（序列模式）  |
| `Ctrl/Cmd + Shift + ← / →` | 复制选中标注到上 / 下帧      |
| `Alt + Shift + ← / →`      | 复制全部标注到上 / 下帧      |
| `Q` / `E`                    | 朝向逆时针 / 顺时针旋转 90° |
| `G` / `R` / `S`              | 平移 / 旋转 / 缩放操纵器     |
| `F`                          | 适应视图                     |
| `Esc`                        | 取消操作 / 取消选中          |
| `?`                          | 打开快捷键帮助               |

在文本输入框中输入时快捷键不生效。

---

## 🗺️ 页面与接口


| 路径                              | 说明                                                    |
| --------------------------------- | ------------------------------------------------------- |
| `/login`                          | 登录                                                    |
| `/projects`                       | 项目列表                                                |
| `/projects/:id`                   | 项目详情：数据集、标签、任务、成员、导出、统计          |
| `/workspace/file/:fileId`         | 单帧标注工作台                                          |
| `/workspace/sequence/:sequenceId` | 序列标注工作台（支持`?taskId=&review=1&view=1&frame=`） |
| `/tasks`                          | 我的任务                                                |
| `/review/:taskId`                 | 审核入口（只读工作台）                                  |
| `/admin/users`                    | 用户管理（仅系统管理员）                                |
| `/settings`                       | 本地查看器偏好设置                                      |

接口统一响应结构：`{ code, message, data, traceId }`，`code = 0` 表示成功。完整接口与数据模型见 Swagger UI。

---

## 📝 FAQ

### Q：启动后前端请求接口失败？

A：确认后端已在 `1029` 端口运行；检查 `frontend/vite.config.ts` 中 `/api` 代理目标是否指向正确的后端地址。若浏览器直接跨域访问后端，还需把前端来源加入 `pclabel.cors.allowed-origins`。

### Q：导入的数据一直显示 `SOURCE`？

A：`SOURCE` 表示尚未转换。首次打开文件时会触发懒转换，转换完成后变为 `READY`；`FAILED` 可查看原因并重新处理。后台默认最多同时转换 2 个文件，大量导入后需要等待。

### Q：支持 LAZ 吗？

A：不支持压缩的 LAZ。请先解压为 LAS / PLY / PCD 再导入。

### Q：为什么工作台是只读的？

A：常见原因有：编辑锁被其他用户持有、当前项目角色没有标注权限、从审核入口进入、任务已审核通过。工作台顶部会显示具体原因。

### Q：KITTI 导出失败怎么办？

A：KITTI 导出依赖相机标定，并为 `READY` 文件输出 BOX 类型标注。请在序列相机管理中导入 KITTI `calib.txt` 或填写通用 K/T，确认标定存在后重试。

### Q：标注总览的排序会改变数据吗？

A：不会。总览按 `trackId` 数值升序显示（无 ID 排最后），底层标注数组顺序保持不变。

### Q：如何备份 / 迁移？

A：备份 `backend/data/pclabel.db` 与 `backend/data/storage/` 即可；扫描导入的原始数据位于外部目录，不在备份范围内。

### Q：多人同时标注会冲突吗？

A：同一文件 / 序列同时只允许一个持有编辑锁的用户编辑；保存时还有版本号校验。锁适合单机或小团队软互斥，不适合多实例分布式部署。

---

## 📄 说明

- 本项目的完整功能说明见 **[docs/功能说明.md](docs/功能说明.md)**
- 点云渲染为自研 Three.js 实现，未集成 Potree / PDAL；大数据量依赖预览层级与点数预算
- 文件存储为本地目录，不支持对象存储；如需多实例部署请自行改造存储与锁

---

## 📜 许可证

本项目采用 **Apache License 2.0** 开源许可证，完整条款见 [LICENSE](LICENSE) 文件。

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

> 允许商用、修改、分发，并提供专利授权；分发时需保留版权与许可声明，并以显著方式标明修改内容。本项目按「原样」提供，不附带任何明示或暗示的担保。
