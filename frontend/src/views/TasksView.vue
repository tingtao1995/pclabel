<template>
  <div class="page">
    <div class="toolbar">
      <h2 style="margin: 0">我的任务</h2>
      <div class="filters">
        <el-select v-model="status" placeholder="全部状态" clearable size="small" style="width: 130px" @change="reload">
          <el-option v-for="s in statuses" :key="s.value" :label="s.label" :value="s.value" />
        </el-select>
        <el-select v-model="roleFilter" size="small" style="width: 130px" @change="reload">
          <el-option label="全部相关任务" value="" />
          <el-option label="我标注的" value="assignee" />
          <el-option label="我审核的" value="reviewer" />
        </el-select>
        <el-button size="small" :icon="Refresh" @click="reload">刷新</el-button>
      </div>
    </div>

    <el-card shadow="never">
      <el-table :data="rows" v-loading="loading" size="small" border>
        <el-table-column label="ID" width="110">
          <template #default="{ row }">{{ shortId(row.id) }}</template>
        </el-table-column>
        <el-table-column label="项目" min-width="130">
          <template #default="{ row }">{{ projectName(row.projectId) }}</template>
        </el-table-column>
        <el-table-column label="对象" min-width="190">
          <template #default="{ row }">
            <span v-if="row.sequenceId">序列 {{ row.sequenceName || `#${row.sequenceId}` }}
              <span class="muted">(帧 {{ row.frameStart ?? '-' }} ~ {{ row.frameEnd ?? '-' }})</span>
            </span>
            <span v-else>{{ row.fileName || `文件 #${row.fileId}` }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="taskStatusType(row.status)">{{ taskStatusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="assigneeName" label="标注员" width="100" />
        <el-table-column prop="reviewerName" label="审核员" width="100" />
        <el-table-column label="优先级" width="85">
          <template #default="{ row }">
            <span :class="{ danger: row.priority >= 2 }">{{ row.priority ?? 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column label="截止" width="150">
          <template #default="{ row }">{{ formatTime(row.dueAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <el-button v-if="canReviewTask(row)" link type="warning" @click="goReview(row)">审核</el-button>
            <el-button v-else-if="canOpen(row)" link type="primary" @click="openTask(row)">标注</el-button>
            <el-button v-else-if="canClaim(row)" link type="warning" @click="claim(row)">领取</el-button>
            <el-button v-else-if="canViewTask(row)" link type="primary" :disabled="!row.fileId && !row.sequenceId"
              @click="openTask(row, true)">查看</el-button>
            <el-button link @click="showRecords(row)">记录</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && !rows.length" description="暂无任务" :image-size="70" />
      <div class="pager">
        <el-pagination background layout="total, sizes, prev, pager, next" :total="total" :page-size="size"
          :current-page="page" :page-sizes="[10, 20, 50]" @current-change="onPage" @size-change="onSize" />
      </div>
    </el-card>

    <el-dialog v-model="recordsVisible" title="任务记录" width="620px">
      <el-timeline v-if="records.length">
        <el-timeline-item v-for="(e, index) in records" :key="`${e.type}-${index}`" :timestamp="formatTime(e.createdAt)"
          :type="taskEventType(e)">
          <div>
            <b>{{ taskEventLabel(e.type) }}</b>
            <span v-if="e.userName" class="muted"> · {{ e.userName }}</span>
          </div>
          <div v-if="e.detail" class="muted">{{ e.detail }}</div>
        </el-timeline-item>
      </el-timeline>
      <el-empty v-else description="暂无任务记录" :image-size="60" />
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { projectApi, taskApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { formatTime, shortId, taskEventLabel, taskEventType, taskStatusLabel, taskStatusType } from '@/utils/format'
import type { Project, Task, TaskEvent } from '@/types'

const router = useRouter()
const auth = useAuthStore()

const statuses = [
  { value: 'CREATED', label: '待领取' },
  { value: 'IN_PROGRESS', label: '进行中' },
  { value: 'SUBMITTED', label: '待审核' },
  { value: 'APPROVED', label: '已通过' },
  { value: 'REJECTED', label: '已驳回' }
]

const rows = ref<Task[]>([])
const projects = ref<Project[]>([])
const loading = ref(false)
const total = ref(0)
const page = ref(1)
const size = ref(10)
const status = ref('')
const roleFilter = ref('')
const recordsVisible = ref(false)
const records = ref<TaskEvent[]>([])

function projectName(id: string): string {
  return projects.value.find((p) => p.id === id)?.name || `#${id}`
}

async function loadProjects() {
  try {
    const res = await projectApi.list(1, 200)
    projects.value = res.list
  } catch {
    // projects are optional context only
  }
}

async function reload() {
  loading.value = true
  try {
    const res = await taskApi.list({
      status: status.value || undefined,
      assigneeId: roleFilter.value === 'assignee' ? auth.user?.id : undefined,
      reviewerId: roleFilter.value === 'reviewer' ? auth.user?.id : undefined,
      page: page.value,
      size: size.value
    })
    rows.value = res.list
    total.value = res.total
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

function onPage(value: number) {
  page.value = value
  reload()
}

function onSize(value: number) {
  size.value = value
  page.value = 1
  reload()
}

function isAssignee(row: Task): boolean {
  return !!row.assigneeId && row.assigneeId === auth.user?.id
}

function isReviewerOf(row: Task): boolean {
  return !!row.reviewerId && row.reviewerId === auth.user?.id
}

function canClaim(row: Task): boolean {
  if (isReviewerOf(row)) return false
  if (row.assigneeId && !isAssignee(row)) return false
  return row.status === 'CREATED'
}

function canOpen(row: Task): boolean {
  return isAssignee(row) && ['IN_PROGRESS', 'REJECTED'].includes(row.status)
}

function canReviewTask(row: Task): boolean {
  return row.status === 'SUBMITTED' && isReviewerOf(row)
}

function canViewTask(row: Task): boolean {
  if (isReviewerOf(row)) return row.status !== 'SUBMITTED'
  return isAssignee(row) && ['SUBMITTED', 'APPROVED'].includes(row.status)
}

async function claim(row: Task) {
  try {
    await taskApi.claim(row.id)
    ElMessage.success('任务已领取')
    reload()
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

function openTask(row: Task, readOnly = false) {
  const query: Record<string, string> = { taskId: String(row.id) }
  if (readOnly) query.view = '1'
  if (row.sequenceId) {
    if (row.frameStart != null) query.frame = String(row.frameStart)
    router.push({ path: `/workspace/sequence/${row.sequenceId}`, query })
  } else if (row.fileId) {
    router.push({ path: `/workspace/file/${row.fileId}`, query })
  } else {
    ElMessage.warning('任务未关联点云文件或序列')
  }
}

function goReview(row: Task) {
  router.push(`/review/${row.id}`)
}

async function showRecords(row: Task) {
  try {
    records.value = await taskApi.timeline(row.id)
    recordsVisible.value = true
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

onMounted(async () => {
  await loadProjects()
  await reload()
})
</script>

<style scoped>
.page {
  height: 100%;
  display: flex;
  flex-direction: column;
  padding-bottom: 0;
}

.page > .toolbar {
  flex-shrink: 0;
}

.page > .el-card {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.page > .el-card :deep(.el-card__body) {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.page :deep(.el-table) {
  flex: 1;
  min-height: 0;
}

.filters {
  display: flex;
  gap: 8px;
  align-items: center;
}

.pager {
  flex-shrink: 0;
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}

.danger {
  color: #f56c6c;
  font-weight: 600;
}
</style>
