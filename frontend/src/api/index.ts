import { http, downloadFile } from './http'
import type {
  Annotation, AsyncJob, Calibration, Camera, CameraFrameView, CameraImageMeta, CameraScanResult,
  CloudMeta, Dataset, ExportJob, FrameRange, FrameVo,
  LabelClass, LabelNodeInput, LockInfo, LoginResponse, Member, PageResult, PointCloudFile, Project, ReviewRecord,
  Sequence, SequenceAnnotations, ServerImportBatchResult, Statistics, Task, TaskEvent, User
} from '@/types'

export const authApi = {
  login: (username: string, password: string) => http.post<LoginResponse>('/auth/login', { username, password }),
  refresh: () => http.post<LoginResponse>('/auth/refresh'),
  logout: () => http.post<void>('/auth/logout'),
  me: () => http.get<User>('/auth/me')
}

export const userApi = {
  list: (page = 1, size = 20, keyword = '') =>
    http.get<PageResult<User>>('/users', { params: { page, size, keyword } }),
  options: () => http.get<User[]>('/users/options'),
  create: (body: { username: string; password: string; nickname?: string; email?: string; systemRole?: string }) =>
    http.post<User>('/users', body),
  update: (id: string, body: Partial<{ nickname: string; email: string; systemRole: string; enabled: boolean; password: string }>) =>
    http.put<User>(`/users/${id}`, body),
  disable: (id: string) => http.delete<void>(`/users/${id}`)
}

export const projectApi = {
  list: (page = 1, size = 50, keyword = '') =>
    http.get<PageResult<Project>>('/projects', { params: { page, size, keyword } }),
  create: (body: { name: string; description?: string }) => http.post<Project>('/projects', body),
  get: (id: string) => http.get<Project>(`/projects/${id}`),
  update: (id: string, body: { name: string; description?: string }) => http.put<Project>(`/projects/${id}`, body),
  remove: (id: string) => http.delete<void>(`/projects/${id}`),
  members: (id: string) => http.get<Member[]>(`/projects/${id}/members`),
  addMember: (id: string, body: { userId: string; projectRole: string }) =>
    http.post<Member>(`/projects/${id}/members`, body),
  removeMember: (id: string, userId: string) => http.delete<void>(`/projects/${id}/members/${userId}`)
}

export const labelApi = {
  list: (projectId: string, annotatableOnly = false) =>
    http.get<LabelClass[]>('/labels', { params: { projectId, annotatableOnly } }),
  tree: (projectId: string, includeDisabled = true) =>
    http.get<LabelClass[]>(`/projects/${projectId}/labels/tree`, { params: { includeDisabled } }),
  get: (projectId: string, labelId: string) =>
    http.get<LabelClass>(`/projects/${projectId}/labels/${labelId}`),
  create: (projectId: string, body: LabelNodeInput) =>
    http.post<LabelClass>(`/projects/${projectId}/labels`, body),
  update: (projectId: string, labelId: string, body: LabelNodeInput) =>
    http.put<LabelClass>(`/projects/${projectId}/labels/${labelId}`, body),
  remove: (projectId: string, labelId: string) =>
    http.delete<void>(`/projects/${projectId}/labels/${labelId}`),
  reorder: (projectId: string, body: { parentId?: string | null; orderedIds: string[] }) =>
    http.post<void>(`/projects/${projectId}/labels/reorder`, body),
  exportTree: (projectId: string) =>
    http.get<Record<string, unknown>>(`/projects/${projectId}/labels/export`),
  importTree: (projectId: string, body: { mode: string; nodes: unknown[] }) =>
    http.post<{ mode: string; dryRun: boolean; actions: string[] }>(`/projects/${projectId}/labels/import`, body)
}

export const datasetApi = {
  list: (projectId: string) => http.get<Dataset[]>(`/projects/${projectId}/datasets`),
  create: (projectId: string, body: { name: string; type?: string; description?: string }) =>
    http.post<Dataset>(`/projects/${projectId}/datasets`, body),
  update: (id: string, body: { name: string; type?: string; description?: string }) =>
    http.put<Dataset>(`/datasets/${id}`, body),
  remove: (id: string) => http.delete<void>(`/datasets/${id}`),
  importServer: (id: string, body: { path: string; fps?: number }) =>
    http.post<ServerImportBatchResult>(`/datasets/${id}/imports/server`, body)
}

export const sequenceApi = {
  listByDataset: (datasetId: string) => http.get<Sequence[]>(`/datasets/${datasetId}/sequences`),
  listByProject: (projectId: string) => http.get<Sequence[]>(`/projects/${projectId}/sequences`),
  create: (datasetId: string, body: { name: string; fps?: number; startFrameIndex?: number; description?: string }) =>
    http.post<Sequence>(`/datasets/${datasetId}/sequences`, body),
  get: (id: string) => http.get<Sequence>(`/sequences/${id}`),
  update: (id: string, body: { name: string; fps?: number; startFrameIndex?: number; description?: string }) =>
    http.put<Sequence>(`/sequences/${id}`, body),
  remove: (id: string) => http.delete<void>(`/sequences/${id}`),
  frames: (id: string) => http.get<FrameVo[]>(`/sequences/${id}/frames`),
  frameRange: (id: string) => http.get<FrameRange>(`/sequences/${id}/frame-range`),
  annotations: (id: string, frameStart?: number, frameEnd?: number) =>
    http.get<SequenceAnnotations>(`/sequences/${id}/annotations`, { params: { frameStart, frameEnd } }),
  calibration: {
    get: (sequenceId: string) => http.get<Calibration | null>(`/sequences/${sequenceId}/calibration`),
    save: (sequenceId: string, body: {
      intrinsics: number[][]
      extrinsics: number[][]
      distortion?: number[] | null
      imageWidth?: number
      imageHeight?: number
    }) => http.put<Calibration>(`/sequences/${sequenceId}/calibration`, body),
    remove: (sequenceId: string) => http.delete<void>(`/sequences/${sequenceId}/calibration`)
  }
}

export const cameraApi = {
  list: (sequenceId: string) => http.get<Camera[]>(`/sequences/${sequenceId}/cameras`),
  create: (sequenceId: string, body: { name: string; sortOrder?: number }) =>
    http.post<Camera>(`/sequences/${sequenceId}/cameras`, body),
  update: (cameraId: string, body: {
    name?: string
    sortOrder?: number
    intrinsics?: number[][]
    extrinsics?: number[][]
    distortion?: number[] | null
    imageWidth?: number
    imageHeight?: number
  }) => http.put<Camera>(`/cameras/${cameraId}`, body),
  remove: (cameraId: string) => http.delete<void>(`/cameras/${cameraId}`),
  importKitti: (sequenceId: string, calibText: string) =>
    http.post<Camera[]>(`/sequences/${sequenceId}/cameras/kitti`, { calibText }),
  scan: (sequenceId: string, body: { directory: string; cameraName?: string; overwrite?: boolean }) =>
    http.post<CameraScanResult>(`/sequences/${sequenceId}/cameras/scan`, body),
  uploadImage: (cameraId: string, file: File, frameIndex?: number | null, overwrite = false,
                onProgress?: (loaded: number) => void) => {
    const form = new FormData()
    form.append('file', file, file.name)
    return http.post<CameraImageMeta>(`/cameras/${cameraId}/images`, form, {
      params: { frameIndex: frameIndex ?? undefined, overwrite },
      headers: { 'Content-Type': 'multipart/form-data' },
      onUploadProgress: (e) => onProgress?.(e.loaded)
    })
  },
  removeImage: (imageId: string) => http.delete<void>(`/camera-images/${imageId}`),
  frameViews: (sequenceId: string, frameIndex: number) =>
    http.get<CameraFrameView[]>(`/sequences/${sequenceId}/camera-views`, { params: { frameIndex } }),
  imageBlob: (imageId: string) =>
    http.get<Blob>(`/camera-images/${imageId}/content`, { responseType: 'blob' })
}

export const fileApi = {
  list: (params: {
    projectId?: string
    datasetId?: string
    sequenceId?: string
    status?: string
    keyword?: string
    page?: number
    size?: number
  }) => http.get<PageResult<PointCloudFile>>('/files', { params }),
  get: (id: string) => http.get<PointCloudFile>(`/files/${id}`),
  remove: (id: string) => http.delete<void>(`/files/${id}`),
  meta: (id: string) => http.get<CloudMeta>(`/files/${id}/meta`),
  points: (id: string, level = 'preview') =>
    http.get<ArrayBuffer>(`/files/${id}/points`, { params: { level }, responseType: 'arraybuffer' }),
  neighbors: (id: string, count = 1) =>
    http.get<PointCloudFile[]>(`/files/${id}/neighbors`, { params: { count } }),
  job: (id: string) => http.get<AsyncJob>(`/files/${id}/job`),
  reprocess: (id: string) => http.post<AsyncJob>(`/files/${id}/reprocess`),
  download: (id: string, filename: string) => downloadFile(`/files/${id}/download`, filename)
}

export interface BatchChange {
  op: 'create' | 'update' | 'delete'
  fileId?: string | null
  id?: string | null
  version?: number | null
  taskId?: string | null
  type?: string
  labelClassId?: string | null
  trackId?: string | null
  isKeyframe?: boolean
  data?: Record<string, unknown> | null
  source?: string
  confidence?: number | null
}

export const annotationApi = {
  listByFile: (fileId: string) => http.get<Annotation[]>(`/files/${fileId}/annotations`),
  create: (fileId: string, body: {
    taskId?: string | null
    type?: string
    labelClassId: string
    trackId?: string | null
    isKeyframe?: boolean
    data: Record<string, unknown>
    source?: string
    confidence?: number | null
  }) => http.post<Annotation>(`/files/${fileId}/annotations`, body),
  update: (id: string, body: {
    version: number
    data?: Record<string, unknown>
    isKeyframe?: boolean
    labelClassId?: string
    confidence?: number | null
  }) => http.put<Annotation>(`/annotations/${id}`, body),
  remove: (id: string, version: number) => http.delete<void>(`/annotations/${id}`, { params: { version } }),
  batchSave: (fileId: string, changes: BatchChange[]) =>
    http.put<{ saved: Annotation[]; deleted: string[] }>(`/files/${fileId}/annotations/batch`, { changes }),
  batchSaveSequence: (sequenceId: string, changes: BatchChange[]) =>
    http.put<{ saved: Annotation[]; deleted: string[] }>(`/sequences/${sequenceId}/annotations/batch`, { changes }),
  history: (fileId: string) => http.get<Array<Record<string, unknown>>>(`/files/${fileId}/history`)
}

export const lockApi = {
  acquireFile: (fileId: string) => http.post<LockInfo>(`/files/${fileId}/lock`),
  releaseFile: (fileId: string) => http.delete<void>(`/files/${fileId}/lock`),
  currentFile: (fileId: string) => http.get<LockInfo | null>(`/files/${fileId}/lock`),
  acquireSequence: (sequenceId: string) => http.post<LockInfo>(`/sequences/${sequenceId}/lock`),
  releaseSequence: (sequenceId: string) => http.delete<void>(`/sequences/${sequenceId}/lock`),
  currentSequence: (sequenceId: string) => http.get<LockInfo | null>(`/sequences/${sequenceId}/lock`)
}

export const taskApi = {
  list: (params: {
    projectId?: string
    status?: string
    assigneeId?: string
    reviewerId?: string
    page?: number
    size?: number
  }) => http.get<PageResult<Task>>('/tasks', { params }),
  batchCreate: (body: {
    projectId: string
    fileIds?: string[]
    sequenceId?: string
    frameStart?: number
    frameEnd?: number
    assigneeId?: string
    reviewerId?: string
    priority?: number
    instruction?: string
    dueAt?: string
  }) => http.post<Task[]>('/tasks/batch', body),
  get: (id: string) => http.get<Task>(`/tasks/${id}`),
  update: (id: string, body: {
    assigneeId?: string
    reviewerId?: string
    priority?: number
    instruction?: string
    dueAt?: string
  }) => http.put<Task>(`/tasks/${id}`, body),
  claim: (id: string) => http.post<Task>(`/tasks/${id}/claim`),
  submit: (id: string) => http.post<Task>(`/tasks/${id}/submit`),
  review: (id: string, body: { result: string; comment?: string; detail?: Record<string, unknown> }) =>
    http.post<Task>(`/tasks/${id}/review`, body),
  records: (id: string) => http.get<ReviewRecord[]>(`/tasks/${id}/records`),
  timeline: (id: string) => http.get<TaskEvent[]>(`/tasks/${id}/timeline`)
}

export const statisticsApi = {
  project: (projectId: string) => http.get<Statistics>(`/projects/${projectId}/statistics`)
}

export const exportApi = {
  start: (body: { projectId: string; scope: string; targetId: string; format: string }) =>
    http.post<AsyncJob>('/exports', body),
  get: (id: string) => http.get<ExportJob>(`/exports/${id}`),
  download: (id: string) => downloadFile(`/exports/${id}/download`, `export-${id}.zip`)
}
