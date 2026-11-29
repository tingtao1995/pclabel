import { computed } from 'vue'
import type { Project } from '@/types'

export function roleOf(project: Project | null | undefined): string {
  return project?.role || ''
}

export function canManage(project: Project | null | undefined): boolean {
  return roleOf(project) === 'ADMIN' || roleOf(project) === 'OWNER'
}

export function canAnnotate(project: Project | null | undefined): boolean {
  return ['ADMIN', 'OWNER', 'ANNOTATOR'].includes(roleOf(project))
}

export function canReview(project: Project | null | undefined, reviewerId?: string | null, userId?: string | null): boolean {
  return canManage(project) || (!!reviewerId && reviewerId === userId)
}

export function projectRoleLabel(role?: string | null): string {
  return ({ OWNER: '负责人', ANNOTATOR: '标注员', REVIEWER: '审核员', ADMIN: '管理员' } as Record<string, string>)[role || ''] || role || '-'
}
