<template>
  <div class="tasks-root">
    <div class="toolbar">
      <el-select v-model="status" placeholder="全部状态" clearable style="width: 140px" @change="reload">
        <el-option v-for="s in statuses" :key="s.value" :label="s.label" :value="s.value" />
      </el-select>
      <el-checkbox v-model="mineOnly" @change="reload">只看我的</el-checkbox>
      <el-button :icon="Refresh" @click="reload">刷新</el-button>
      <div class="spacer" />
      <el-button v-if="manage" type="primary" :icon="Plus" @click="openCreate">新建任务</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" size="small" border>
      <el-table-column label="ID" width="110">
        <template #default="{ row }"><span class="mono">{{ shortId(row.id) }}</span></template>
      </el-table-column>
      <el-table-column label="任务范围" min-width="200">
        <template #default="{ row }">
          <template v-if="row.fileId">
            <div class="ellipsis">{{ row.fileName || `文件 #${row.fileId}` }}</div>
            <div class="muted">帧 #{{ row.frameIndex ?? '-' }}</div>
          </template>
          <template v-else-if="row.sequenceId">
            <div>{{ row.sequenceName || `序列 #${row.sequenceId}` }}</div>
            <div class="muted">帧 {{ row.frameStart ?? '-' }} ~ {{ row.frameEnd ?? '-' }}</div>
          </template>
          <span v-else class="muted">-</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag size="small" :type="taskStatusType(row.status)">{{ taskStatusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="assigneeName" label="标注员" width="120">
        <template #default="{ row }">{{ row.assigneeName || '-' }}</template>
      </el-table-column>
      <el-table-column prop="reviewerName" label="审核员" width="120">
        <template #default="{ row }">{{ row.reviewerName || '-' }}</template>
      </el-table-column>
      <el-table-column label="优先级" width="80">
        <template #default="{ row }">{{ row.priority ?? '-' }}</template>
      </el-table-column>
      <el-table-column label="截止" width="120">
        <template #default="{ row }">{{ (row.dueAt || '-').slice(0, 10) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" :disabled="!row.fileId && !row.sequenceId" @click="openView(row)">查看</el-button>
          <el-button v-if="manage" link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link @click="showRecords(row)">记录</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <el-pagination v-model:current-page="page" v-model:page-size="size" :total="total"
        layout="total, prev, pager, next" @current-change="load" />
    </div>

    <el-dialog v-model="createVisible" title="新建任务" width="560px">
      <el-form label-width="90px">
        <el-form-item label="序列" required>
          <el-select v-model="createForm.sequenceId" filterable style="width: 100%" placeholder="选择序列">
            <el-option v-for="s in sequences" :key="s.id" :value="s.id"
              :label="`${s.name} (${s.frameCount} 帧${s.datasetName ? ' / ' + s.datasetName : ''})`" />
          </el-select>
        </el-form-item>
        <el-form-item label="标注员" required>
          <el-select v-model="createForm.assigneeId" filterable style="width: 100%" placeholder="选择标注员">
            <el-option v-for="m in annotators" :key="m.userId" :label="m.nickname || m.username" :value="m.userId" />
          </el-select>
        </el-form-item>
        <el-form-item label="审核员">
          <el-select v-model="createForm.reviewerId" clearable filterable style="width: 100%"
            placeholder="不指定则跳过审核">
            <el-option v-for="m in reviewers" :key="m.userId" :label="m.nickname || m.username" :value="m.userId" />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-input-number v-model="createForm.priority" :min="1" :max="10" />
        </el-form-item>
        <el-form-item label="截止时间">
          <el-date-picker v-model="createForm.dueAt" type="date" value-format="YYYY-MM-DD 23:59:59" style="width: 100%" />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="createForm.instruction" type="textarea" :rows="3" />
        </el-form-item>
      </el-form>
      <el-alert v-if="!createForm.reviewerId" type="info" :closable="false" show-icon
        title="未指定审核人，标注员提交后任务将直接通过" />
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="createTasks">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="editVisible" title="编辑任务" width="560px">
      <el-form label-width="90px">
        <el-form-item label="任务范围">
          <span>{{ editTask?.sequenceName || editTask?.fileName || '-' }}</span>
          <span v-if="editTask?.sequenceId" class="muted" style="margin-left: 8px">
            帧 {{ editTask.frameStart ?? '-' }} ~ {{ editTask.frameEnd ?? '-' }}
          </span>
        </el-form-item>
        <el-form-item label="标注员" required>
          <el-select v-model="editForm.assigneeId" filterable style="width: 100%" placeholder="选择标注员">
            <el-option v-for="m in annotators" :key="m.userId" :label="m.nickname || m.username" :value="m.userId" />
          </el-select>
        </el-form-item>
        <el-form-item label="审核员">
          <el-select v-model="editForm.reviewerId" clearable filterable style="width: 100%"
            placeholder="不指定则跳过审核">
            <el-option v-for="m in reviewers" :key="m.userId" :label="m.nickname || m.username" :value="m.userId" />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-input-number v-model="editForm.priority" :min="1" :max="10" />
        </el-form-item>
        <el-form-item label="截止时间">
          <el-date-picker v-model="editForm.dueAt" type="date" value-format="YYYY-MM-DD 23:59:59" style="width: 100%" />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="editForm.instruction" type="textarea" :rows="3" />
        </el-form-item>
      </el-form>
      <el-alert v-if="assigneeChanged" type="warning" :closable="false" show-icon
        title="标注员已变更，保存后任务状态将重置为待领取" />
      <el-alert v-if="!editForm.reviewerId" type="info" :closable="false" show-icon
        title="未指定审核人，标注员提交后任务将直接通过" />
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveEdit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="recordsVisible" title="任务记录" width="560px">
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
import { computed, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import { taskApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { canManage } from '@/utils/permissions'
import { formatTime, shortId, taskEventLabel, taskEventType, taskStatusLabel, taskStatusType } from '@/utils/format'
import type { Member, Project, Sequence, Task, TaskEvent } from '@/types'

const props = defineProps<{
  project: Project | null
  members: Member[]
  datasets: unknown[]
  sequences: Sequence[]
  tasks: Task[]
}>()
const emit = defineEmits<{ refresh: [] }>()
const router = useRouter()
const auth = useAuthStore()
const manage = computed(() => canManage(props.project))
const loading = ref(false)
const saving = ref(false)
const rows = ref<Task[]>([...props.tasks])
watch(() => props.tasks, (value) => { rows.value = value })
const status = ref('')
const mineOnly = ref(false)
const page = ref(1)
const size = ref(20)
const total = ref(0)
const statuses = [
  { label: '待领取', value: 'CREATED' },
  { label: '进行中', value: 'IN_PROGRESS' },
  { label: '待审核', value: 'SUBMITTED' },
  { label: '已通过', value: 'APPROVED' },
  { label: '已驳回', value: 'REJECTED' }
]

const createVisible = ref(false)
const createForm = reactive<{
  sequenceId?: string
  assigneeId?: string
  reviewerId?: string
  priority: number
  dueAt?: string
  instruction: string
}>({ priority: 5, instruction: '' })
const annotators = computed(() =>
  props.members.filter((m) => ['OWNER', 'ADMIN', 'ANNOTATOR'].includes(m.projectRole))
)
const reviewers = computed(() =>
  props.members.filter((m) => ['OWNER', 'ADMIN', 'REVIEWER'].includes(m.projectRole))
)

const editVisible = ref(false)
const editTask = ref<Task | null>(null)
const editForm = reactive<{
  assigneeId?: string
  reviewerId?: string
  priority: number
  dueAt?: string
  instruction: string
}>({ priority: 5, instruction: '' })
const assigneeChanged = computed(() => !!editTask.value && editForm.assigneeId !== editTask.value.assigneeId)

const recordsVisible = ref(false)
const records = ref<TaskEvent[]>([])

async function load() {
  if (!props.project) return
  loading.value = true
  try {
    const res = await taskApi.list({
      projectId: props.project.id,
      status: status.value || undefined,
      assigneeId: mineOnly.value ? auth.user?.id : undefined,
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

function reload() {
  page.value = 1
  load()
}

function openView(task: Task) {
  if (task.fileId) {
    router.push({ path: `/workspace/file/${task.fileId}`, query: { taskId: task.id, view: '1' } })
  } else if (task.sequenceId) {
    const query: Record<string, string> = { taskId: task.id, view: '1' }
    if (task.frameStart != null) query.frame = String(task.frameStart)
    router.push({ path: `/workspace/sequence/${task.sequenceId}`, query })
  }
}

function openEdit(task: Task) {
  editTask.value = task
  editForm.assigneeId = task.assigneeId || undefined
  editForm.reviewerId = task.reviewerId || undefined
  editForm.priority = task.priority ?? 5
  editForm.dueAt = task.dueAt || undefined
  editForm.instruction = task.instruction || ''
  editVisible.value = true
}

async function saveEdit() {
  if (!editTask.value) return
  if (!editForm.assigneeId) {
    ElMessage.warning('请选择标注员')
    return
  }
  saving.value = true
  try {
    const reassigned = editForm.assigneeId !== editTask.value.assigneeId
    await taskApi.update(editTask.value.id, {
      assigneeId: editForm.assigneeId,
      reviewerId: editForm.reviewerId || '',
      priority: editForm.priority,
      dueAt: editForm.dueAt || '',
      instruction: editForm.instruction
    })
    ElMessage.success(reassigned ? '已保存，任务状态已重置为待领取' : '已保存')
    editVisible.value = false
    load()
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}

async function showRecords(task: Task) {
  try {
    records.value = await taskApi.timeline(task.id)
    recordsVisible.value = true
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

function openCreate() {
  createForm.sequenceId = undefined
  createForm.assigneeId = undefined
  createForm.reviewerId = undefined
  createForm.priority = 5
  createForm.dueAt = undefined
  createForm.instruction = ''
  createVisible.value = true
}

async function createTasks() {
  if (!createForm.sequenceId) {
    ElMessage.warning('请选择序列')
    return
  }
  if (!createForm.assigneeId) {
    ElMessage.warning('请选择标注员')
    return
  }
  saving.value = true
  try {
    const created = await taskApi.batchCreate({
      projectId: props.project!.id,
      sequenceId: createForm.sequenceId,
      assigneeId: createForm.assigneeId,
      reviewerId: createForm.reviewerId || undefined,
      priority: createForm.priority,
      dueAt: createForm.dueAt,
      instruction: createForm.instruction || undefined
    })
    ElMessage.success(`已创建 ${created.length} 个任务`)
    createVisible.value = false
    reload()
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}

watch(
  () => props.project?.id,
  (id) => {
    if (id) load()
  },
  { immediate: true }
)
</script>

<style scoped>
.tasks-root {
  height: 100%;
  display: flex;
  flex-direction: column;
}

.tasks-root > .toolbar {
  flex-shrink: 0;
}

.tasks-root :deep(.el-table) {
  flex: 1;
  min-height: 0;
}

.pager {
  flex-shrink: 0;
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}
</style>
