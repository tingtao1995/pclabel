export interface User {
  id: string
  username: string
  nickname?: string | null
  email?: string | null
  systemRole: string
  enabled?: boolean
  createdAt?: string
}

export interface LoginResponse {
  accessToken: string
  user: User
}

export interface Project {
  id: string
  name: string
  description?: string | null
  ownerId: string
  ownerName?: string | null
  status?: number
  createdAt?: string
  updatedAt?: string
  role?: string | null
  memberCount?: number
}

export interface Member {
  userId: string
  username: string
  nickname?: string | null
  systemRole?: string
  projectRole: string
  createdAt?: string
}

export interface LabelAttributeField {
  title?: string
  type?: string
  values?: Array<string | number>
  options?: Array<string | number>
  required?: boolean
  default?: unknown
  min?: number
  max?: number
  maxLength?: number
  [key: string]: unknown
}

export interface LabelClass {
  id: string
  projectId: string
  parentId?: string | null
  level?: number | null
  code?: string | null
  name: string
  englishName?: string | null
  path?: string | null
  displayPath?: string | null
  color?: string | null
  inheritColor?: boolean
  icon?: string | null
  shapeType?: string | null
  allowAnnotate?: boolean | null
  attributeSchema?: string | null
  geometrySchema?: string | null
  exportName?: string | null
  hotkey?: string | null
  description?: string | null
  sortOrder?: number | null
  enabled?: boolean
  annotatable?: boolean
  effectiveEnabled?: boolean
  resolvedColor?: string | null
  resolvedAttributeSchema?: Record<string, LabelAttributeField>
  children?: LabelClass[] | null
}

export interface LabelNodeInput {
  parentId?: string | null
  code?: string | null
  name: string
  englishName?: string | null
  color?: string | null
  inheritColor?: boolean
  icon?: string | null
  shapeType?: string | null
  allowAnnotate?: boolean | null
  attributeSchema?: string | null
  geometrySchema?: string | null
  exportName?: string | null
  hotkey?: string | null
  description?: string | null
  sortOrder?: number | null
  enabled?: boolean
}

export interface Dataset {
  id: string
  projectId: string
  name: string
  type: string
  description?: string | null
  createdAt?: string
  fileCount: number
  sequenceCount: number
}

export interface Sequence {
  id: string
  datasetId: string
  projectId: string
  datasetName?: string
  name: string
  frameCount: number
  fps?: number | null
  startFrameIndex?: number | null
  hasImage?: boolean
  hasCalibration?: boolean
  taskStatus?: string | null
  description?: string | null
  createdAt?: string
}

export interface PointCloudFile {
  id: string
  projectId: string
  datasetId: string
  name: string
  originalName?: string | null
  format?: string
  sequenceId?: string | null
  frameIndex?: number | null
  sizeBytes?: number
  pointCount?: number
  hasRgb?: boolean
  hasIntensity?: boolean
  hasClassification?: boolean
  bbox?: string | null
  status: string
  errorMsg?: string | null
  thumbnailUrl?: string | null
  createdAt?: string
  updatedAt?: string
}

export interface FrameVo {
  fileId: string
  frameIndex: number
  name: string
  status: string
  pointCount?: number | null
  thumbnailUrl?: string | null
  bbox?: string | null
  annotationCount?: number | null
  keyframeCount?: number | null
  trackCount?: number | null
}

export interface FrameRange {
  minFrame?: number | null
  maxFrame?: number | null
  total: number
}

export interface BoxData {
  center: [number, number, number]
  size: [number, number, number]
  yaw: number
  pitch?: number
  roll?: number
  coordinateSystem?: string
  trackId?: string
  attributes?: Record<string, unknown>
  [key: string]: unknown
}

export interface Annotation {
  id: string
  projectId: string
  taskId?: string | null
  fileId: string
  sequenceId?: string | null
  frameIndex?: number | null
  type: string
  labelClassId: string
  trackId?: string | null
  isKeyframe?: boolean
  data: BoxData
  source?: string
  confidence?: number | null
  labelPath?: string | null
  labelDisplayPath?: string | null
  schemeVersion?: number | null
  version: number
  createdBy?: string
  updatedBy?: string
  createdAt?: string
  updatedAt?: string
  // client-side only
  labelName?: string
  labelColor?: string
}

export interface SequenceAnnotations {
  annotations: Annotation[]
}

export interface Task {
  id: string
  projectId: string
  fileId?: string | null
  fileName?: string | null
  frameIndex?: number | null
  sequenceId?: string | null
  sequenceName?: string | null
  frameStart?: number | null
  frameEnd?: number | null
  assigneeId?: string | null
  assigneeName?: string | null
  reviewerId?: string | null
  reviewerName?: string | null
  status: string
  priority?: number | null
  instruction?: string | null
  dueAt?: string | null
  submittedAt?: string | null
  reviewedAt?: string | null
  createdBy?: string
  createdAt?: string
  updatedAt?: string
}

export interface ReviewRecord {
  id: string
  taskId: string
  reviewerId: string
  result: string
  comment?: string | null
  detail?: string | null
  createdAt?: string
}

export interface TaskEvent {
  type: string
  userName?: string | null
  detail?: string | null
  result?: string | null
  createdAt?: string
}

export interface AsyncJob {
  id: string
  status: string
  progress?: number | null
  message?: string | null
  resultPath?: string | null
  downloadUrl?: string | null
  createdBy?: string
  createdAt?: string
  finishedAt?: string | null
}

export interface ExportJob {
  id: string
  status: string
  progress?: number | null
  message?: string | null
  resultPath?: string | null
  downloadUrl?: string | null
  createdAt?: string
  finishedAt?: string | null
}

export interface LockInfo {
  resourceType: string
  resourceId: string
  userId: string
  username?: string | null
  expireAt?: string
}

export interface Calibration {
  id: string
  datasetId: string
  sequenceId: string
  intrinsics: number[][]
  extrinsics: number[][]
  distortion?: number[] | null
  imageWidth?: number | null
  imageHeight?: number | null
  createdAt?: string
}

export interface Camera {
  id: string
  sequenceId: string
  name: string
  sortOrder: number
  source: string
  intrinsics?: number[][] | null
  extrinsics?: number[][] | null
  distortion?: number[] | null
  imageWidth?: number | null
  imageHeight?: number | null
  calibrated: boolean
  imageCount: number
  createdAt?: string
}

export interface CameraImageMeta {
  id: string
  frameIndex: number
  originalName?: string | null
  width?: number | null
  height?: number | null
  updatedAt?: string
}

export interface CameraFrameView {
  cameraId: string
  name: string
  calibrated: boolean
  intrinsics?: number[][] | null
  extrinsics?: number[][] | null
  distortion?: number[] | null
  imageWidth?: number | null
  imageHeight?: number | null
  image?: CameraImageMeta | null
}

export interface CameraScanResult {
  cameras: string[]
  imported: number
  updated: number
  skipped: number
  errors: string[]
}

export interface CloudLevel {
  name: string
  stride: number
  pointCount: number
  file: string
}

export interface CloudMeta {
  format: string
  pointCount: number
  bbox: { min: [number, number, number]; max: [number, number, number] }
  attributes: {
    rgb: boolean
    intensity: boolean
    classification: boolean
    intensityMin?: number | null
    intensityMax?: number | null
  }
  levels: CloudLevel[]
  fileId: string
  name: string
  sequenceId?: string | null
  frameIndex?: number | null
  thumbnailUrl?: string | null
  baseUrl: string
}

export interface ImportedSequence {
  sequenceId: string
  sequenceName: string
  frameCount: number
  cameraCount: number
  imageCount: number
  skippedImages: number
  warnings: string[]
}

export interface ServerImportBatchResult {
  datasetId: string
  datasetName: string
  sequences: ImportedSequence[]
}

export interface PageResult<T> {
  total: number
  list: T[]
}

export interface Statistics {
  projectId: string
  fileStatus: Array<{ status: string; count: number }>
  taskStatus: Array<{ status: string; count: number }>
  labelCounts: Array<{ labelClassId: string; label: string; color?: string; count: number }>
  annotationTotals: {
    total: number
    keyframes: number
    files: number
    tracks: number
  }
  trackStats: { total: number; avgLength: number }
  dailySubmissions: Array<{ day: string; count: number }>
  memberWorkload: Array<{ userId: string; username: string; nickname?: string; annotations: number; files: number }>
  sequences: Array<{
    sequenceId: string
    name: string
    frameCount: number
    fileCount: number
    annotatedFrames: number
    keyframeCount: number
    trackCount: number
  }>
  generatedAt: string
}
