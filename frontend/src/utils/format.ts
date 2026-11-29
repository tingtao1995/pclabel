export function formatBytes(size?: number | null): string {
  if (!size) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB', 'TB']
  let value = size
  let index = 0
  while (value >= 1024 && index < units.length - 1) {
    value /= 1024
    index++
  }
  return `${value.toFixed(index === 0 ? 0 : 1)} ${units[index]}`
}

export function formatTime(value?: string | null): string {
  if (!value) return '-'
  return value.replace('T', ' ').slice(0, 19)
}

export function fileStatusLabel(status?: string | null): string {
  return ({
    SOURCE: '待加载',
    UPLOADING: '上传中',
    PENDING: '待处理',
    PROCESSING: '处理中',
    READY: '就绪',
    FAILED: '失败'
  } as Record<string, string>)[status || ''] || status || '-'
}

export function fileStatusType(status?: string | null): 'success' | 'warning' | 'danger' | 'info' | 'primary' {
  if (status === 'READY') return 'success'
  if (status === 'SOURCE') return 'primary'
  if (status === 'FAILED') return 'danger'
  if (status === 'PROCESSING') return 'warning'
  if (status === 'UPLOADING') return 'primary'
  return 'info'
}

export function taskStatusLabel(status?: string | null): string {
  return ({
    CREATED: '待领取',
    IN_PROGRESS: '进行中',
    SUBMITTED: '待审核',
    APPROVED: '已通过',
    REJECTED: '已驳回'
  } as Record<string, string>)[status || ''] || status || '-'
}

export function taskStatusType(status?: string | null): 'success' | 'warning' | 'danger' | 'info' | 'primary' {
  if (status === 'APPROVED') return 'success'
  if (status === 'REJECTED') return 'danger'
  if (status === 'SUBMITTED') return 'warning'
  if (status === 'IN_PROGRESS') return 'primary'
  return 'info'
}

export function taskStatusStyle(status?: string | null): Record<string, string> {
  const palette: Record<string, [string, string, string]> = {
    PENDING: ['#909399', '#f4f4f5', '#d3d4d6'],
    CREATED: ['#409eff', '#ecf5ff', '#b3d8ff'],
    IN_PROGRESS: ['#13a8a8', '#e6fffb', '#87e8de'],
    SUBMITTED: ['#e6a23c', '#fdf6ec', '#f5dab1'],
    APPROVED: ['#67c23a', '#f0f9eb', '#c2e7b0'],
    REJECTED: ['#f56c6c', '#fef0f0', '#fab6b6']
  }
  const [text, bg, border] = palette[status || ''] || palette.PENDING
  return {
    '--el-tag-text-color': text,
    '--el-tag-bg-color': bg,
    '--el-tag-border-color': border,
    '--el-tag-hover-color': text
  }
}

export function taskEventLabel(type?: string | null): string {
  return ({
    PUBLISH: '任务发布',
    CLAIM: '任务领取',
    ANNOTATE: '任务标注',
    SUBMIT: '任务提交',
    REVIEW: '任务审核',
    UPDATE: '任务更新'
  } as Record<string, string>)[type || ''] || type || '-'
}

export function taskEventType(event: { type?: string | null; result?: string | null }):
  'success' | 'warning' | 'danger' | 'info' | 'primary' {
  if (event.type === 'REVIEW') return event.result === 'APPROVED' ? 'success' : 'danger'
  if (event.type === 'SUBMIT') return 'success'
  if (event.type === 'PUBLISH') return 'primary'
  if (event.type === 'CLAIM') return 'warning'
  return 'info'
}

export function parseBbox(value?: string | null): { min: number[]; max: number[] } | null {
  if (!value) return null
  try {
    return JSON.parse(value)
  } catch {
    return null
  }
}

export function colorOf(value?: string | null): string {
  return value && /^#[0-9a-f]{6}$/i.test(value) ? value : '#409eff'
}

export function shortId(value?: string | null): string {
  if (!value) return '-'
  return value.length > 12 ? `…${value.slice(-8)}` : value
}
