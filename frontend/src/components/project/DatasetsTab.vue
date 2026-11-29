<template>
  <div>
    <div class="toolbar">
      <el-button v-if="manage" type="primary" :icon="Plus" @click="openDatasetDialog()">新建数据集</el-button>
      <div class="spacer" />
      <span class="muted">序列数据集支持多帧标注</span>
    </div>

    <el-empty v-if="!datasets.length" description="暂无数据集" />

    <el-card v-for="dataset in datasets" :key="dataset.id" shadow="never" class="dataset-card">
      <template #header>
        <div class="dataset-head">
          <div>
            <b>{{ dataset.name }}</b>
            <el-tag size="small" :type="dataset.type === 'SEQUENCE' ? 'warning' : 'info'" effect="plain" style="margin-left: 8px">
              {{ dataset.type === 'SEQUENCE' ? '序列' : '单帧' }}
            </el-tag>
          </div>
          <div class="muted">{{ dataset.fileCount }} 文件 / {{ dataset.sequenceCount }} 序列</div>
          <div class="spacer" />
          <el-button v-if="manage" size="small" @click="openDatasetDialog(dataset)">编辑</el-button>
          <el-button v-if="manage" size="small" type="danger" plain @click="removeDataset(dataset)">删除</el-button>
          <el-button v-if="manage && dataset.type === 'SEQUENCE'" size="small" :icon="FolderOpened"
            @click="openImport(dataset)">导入序列</el-button>
        </div>
        <div v-if="dataset.description" class="muted">{{ dataset.description }}</div>
      </template>

      <template v-if="dataset.type === 'SEQUENCE'">
        <div class="toolbar" style="margin-bottom: 8px">
          <span class="muted">{{ sequencesOf(dataset.id).length }} 个序列</span>
          <div class="spacer" />
          <el-button link size="small" :icon="isCollapsed(dataset.id) ? ArrowRight : ArrowDown"
            @click="toggleCollapse(dataset.id)">
            {{ isCollapsed(dataset.id) ? '展开' : '收起' }}
          </el-button>
        </div>
        <div v-show="!isCollapsed(dataset.id)">
          <el-table :data="pagedSequences(dataset.id)" size="small" empty-text="暂无序列" max-height="420">
            <el-table-column prop="name" label="序列" min-width="140" />
            <el-table-column prop="frameCount" label="帧数" width="80" />
            <el-table-column label="FPS" width="80">
              <template #default="{ row }">{{ row.fps ?? '-' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag v-if="row.taskStatus" size="small" effect="plain" :style="taskStatusStyle(row.taskStatus)">
                  {{ taskStatusLabel(row.taskStatus) }}
                </el-tag>
                <el-tag v-else size="small" effect="plain" :style="taskStatusStyle('PENDING')">待发布</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="340" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" :disabled="row.frameCount === 0" @click="openSequence(row)">查看</el-button>
                <el-button link type="primary" @click="openCameras(row)">相机</el-button>
                <el-button v-if="manage" link type="primary" :disabled="!!row.taskStatus" @click="openPublish(row)">发布</el-button>
                <el-button v-if="manage" link @click="openSequenceDialog(row)">编辑</el-button>
                <el-button v-if="manage" link type="danger" @click="removeSequence(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div v-if="sequencesOf(dataset.id).length > SEQ_PAGE_SIZE" class="seq-pager">
            <el-pagination
              small
              background
              layout="total, prev, pager, next"
              :total="sequencesOf(dataset.id).length"
              :page-size="SEQ_PAGE_SIZE"
              :current-page="seqPage(dataset.id)"
              @current-change="(p: number) => setSeqPage(dataset.id, p)" />
          </div>
        </div>
      </template>
      <template v-else>
        <div class="muted">单帧数据集：请在「文件」页进入标注。</div>
      </template>
    </el-card>

    <el-dialog v-model="datasetVisible" :title="datasetForm.id ? '编辑数据集' : '新建数据集'" width="460px">
      <el-form label-width="80px">
        <el-form-item label="名称" required>
          <el-input v-model="datasetForm.name" maxlength="80" />
        </el-form-item>
        <el-form-item label="类型">
          <el-radio-group v-model="datasetForm.type" :disabled="!!datasetForm.id">
            <el-radio value="SINGLE_FRAME">单帧</el-radio>
            <el-radio value="SEQUENCE">序列</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="datasetForm.description" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="datasetVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveDataset">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="sequenceVisible" title="编辑序列" width="460px">
      <el-form label-width="90px">
        <el-form-item label="名称" required>
          <el-input v-model="sequenceForm.name" maxlength="80" />
        </el-form-item>
        <el-form-item label="FPS">
          <el-input-number v-model="sequenceForm.fps" :min="0.1" :max="240" :precision="1" />
        </el-form-item>
        <el-form-item label="起始帧号">
          <el-input-number v-model="sequenceForm.startFrameIndex" :min="0" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="sequenceForm.description" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="sequenceVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveSequence">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="publishVisible" title="发布标注任务" width="480px">
      <el-form label-width="90px">
        <el-form-item label="序列">
          <span>{{ publishSequence?.name }}</span>
          <span class="muted" style="margin-left: 8px">{{ publishSequence?.frameCount ?? 0 }} 帧</span>
        </el-form-item>
        <el-form-item label="标注员" required>
          <el-select v-model="publishForm.assigneeId" filterable style="width: 100%" placeholder="选择标注员">
            <el-option v-for="m in annotators" :key="m.userId" :label="m.nickname || m.username" :value="m.userId" />
          </el-select>
        </el-form-item>
        <el-form-item label="审核员">
          <el-select v-model="publishForm.reviewerId" clearable filterable style="width: 100%"
            placeholder="不指定则跳过审核">
            <el-option v-for="m in reviewers" :key="m.userId" :label="m.nickname || m.username" :value="m.userId" />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-input-number v-model="publishForm.priority" :min="1" :max="10" />
        </el-form-item>
        <el-form-item label="截止时间">
          <el-date-picker v-model="publishForm.dueAt" type="date" value-format="YYYY-MM-DD 23:59:59"
            style="width: 100%" />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="publishForm.instruction" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <el-alert v-if="!publishForm.reviewerId" type="info" :closable="false" show-icon
        title="未指定审核人，标注员提交后任务将直接通过" />
      <template #footer>
        <el-button @click="publishVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="publishTask">发布</el-button>
      </template>
    </el-dialog>

    <ServerImportDialog v-model="importVisible" :dataset-id="importDatasetId || ''" :dataset-name="importDatasetName"
      @imported="onImported" />

    <CameraManageDialog v-model="cameraVisible" :sequence="cameraSequence" :manage="manage" @refresh="emit('refresh')" />
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, ArrowRight, FolderOpened, Plus } from '@element-plus/icons-vue'
import { datasetApi, sequenceApi, taskApi } from '@/api'
import { canManage } from '@/utils/permissions'
import { taskStatusLabel, taskStatusStyle } from '@/utils/format'
import ServerImportDialog from '@/components/project/ServerImportDialog.vue'
import CameraManageDialog from '@/components/project/CameraManageDialog.vue'
import type { Dataset, Member, Project, Sequence } from '@/types'

const props = defineProps<{
  project: Project | null
  datasets: Dataset[]
  sequences: Sequence[]
  members: Member[]
}>()
const emit = defineEmits<{ refresh: [] }>()
const router = useRouter()
const manage = computed(() => canManage(props.project))
const saving = ref(false)

const datasetVisible = ref(false)
const datasetForm = reactive<{ id?: string; name: string; type: string; description: string }>({
  name: '', type: 'SEQUENCE', description: ''
})
const sequenceVisible = ref(false)
const SEQ_PAGE_SIZE = 10
const expanded = reactive(new Set<string>())
const seqPages = reactive(new Map<string, number>())
const sequenceForm = reactive<{ id?: string; name: string; fps?: number; startFrameIndex?: number; description: string }>({
  name: '', fps: 10, startFrameIndex: 0, description: ''
})

const cameraVisible = ref(false)
const cameraSequence = ref<Sequence | null>(null)

const importVisible = ref(false)
const importDatasetId = ref<string>()
const importDatasetName = ref('')

const publishVisible = ref(false)
const publishSequence = ref<Sequence | null>(null)
const publishForm = reactive<{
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

function sequencesOf(datasetId: string) {
  return props.sequences
    .filter((s) => s.datasetId === datasetId)
    .slice()
    .sort((a, b) => a.name.localeCompare(b.name, 'zh-CN'))
}

function isCollapsed(datasetId: string) {
  return !expanded.has(datasetId)
}

function toggleCollapse(datasetId: string) {
  if (expanded.has(datasetId)) {
    expanded.delete(datasetId)
  } else {
    expanded.add(datasetId)
  }
}

function seqPage(datasetId: string) {
  return seqPages.get(datasetId) ?? 1
}

function setSeqPage(datasetId: string, page: number) {
  seqPages.set(datasetId, page)
}

function pagedSequences(datasetId: string) {
  const start = (seqPage(datasetId) - 1) * SEQ_PAGE_SIZE
  return sequencesOf(datasetId).slice(start, start + SEQ_PAGE_SIZE)
}

function openDatasetDialog(dataset?: Dataset) {
  datasetForm.id = dataset?.id
  datasetForm.name = dataset?.name || ''
  datasetForm.type = dataset?.type || 'SEQUENCE'
  datasetForm.description = dataset?.description || ''
  datasetVisible.value = true
}

async function saveDataset() {
  if (!datasetForm.name.trim()) {
    ElMessage.warning('请输入名称')
    return
  }
  saving.value = true
  try {
    if (datasetForm.id) {
      await datasetApi.update(datasetForm.id, {
        name: datasetForm.name.trim(), type: datasetForm.type, description: datasetForm.description
      })
    } else {
      await datasetApi.create(props.project!.id, {
        name: datasetForm.name.trim(), type: datasetForm.type, description: datasetForm.description
      })
    }
    ElMessage.success('已保存')
    datasetVisible.value = false
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}

async function removeDataset(dataset: Dataset) {
  await ElMessageBox.confirm(
    `确定删除数据集「${dataset.name}」吗？将同时删除其下所有序列、点云文件、标注、任务、相机图片等全部数据，且不可恢复。`,
    '删除数据集', { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
  )
  try {
    await datasetApi.remove(dataset.id)
    ElMessage.success('已删除')
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

function openSequenceDialog(sequence: Sequence) {
  sequenceForm.id = sequence.id
  sequenceForm.name = sequence.name
  sequenceForm.fps = sequence.fps ?? 10
  sequenceForm.startFrameIndex = sequence.startFrameIndex ?? 0
  sequenceForm.description = sequence.description || ''
  sequenceVisible.value = true
}

async function saveSequence() {
  if (!sequenceForm.name.trim()) {
    ElMessage.warning('请输入名称')
    return
  }
  saving.value = true
  try {
    const body = {
      name: sequenceForm.name.trim(),
      fps: sequenceForm.fps,
      startFrameIndex: sequenceForm.startFrameIndex,
      description: sequenceForm.description
    }
    if (!sequenceForm.id) return
    await sequenceApi.update(sequenceForm.id, body)
    ElMessage.success('已保存')
    sequenceVisible.value = false
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}

async function removeSequence(sequence: Sequence) {
  await ElMessageBox.confirm(
    `确定删除序列「${sequence.name}」吗？将同时删除其下所有帧文件、标注、任务、相机图片等全部数据，且不可恢复。`,
    '删除序列', { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
  )
  try {
    await sequenceApi.remove(sequence.id)
    ElMessage.success('已删除')
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

function openSequence(sequence: Sequence) {
  router.push({ path: `/workspace/sequence/${sequence.id}`, query: { view: '1' } })
}

function openCameras(sequence: Sequence) {
  cameraSequence.value = sequence
  cameraVisible.value = true
}

function openImport(dataset: Dataset) {
  importDatasetId.value = dataset.id
  importDatasetName.value = dataset.name
  importVisible.value = true
}

function openPublish(sequence: Sequence) {
  publishSequence.value = sequence
  publishForm.assigneeId = undefined
  publishForm.reviewerId = undefined
  publishForm.priority = 5
  publishForm.dueAt = undefined
  publishForm.instruction = ''
  publishVisible.value = true
}

async function publishTask() {
  if (!publishSequence.value) return
  if (!publishForm.assigneeId) {
    ElMessage.warning('请选择标注员')
    return
  }
  saving.value = true
  try {
    await taskApi.batchCreate({
      projectId: props.project!.id,
      sequenceId: publishSequence.value.id,
      assigneeId: publishForm.assigneeId,
      reviewerId: publishForm.reviewerId || undefined,
      priority: publishForm.priority,
      instruction: publishForm.instruction || undefined,
      dueAt: publishForm.dueAt
    })
    ElMessage.success(publishForm.reviewerId ? '任务已发布' : '任务已发布，提交后直接通过审核')
    publishVisible.value = false
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}

function onImported() {
  emit('refresh')
}
</script>

<style scoped>
.dataset-card {
  margin-bottom: 14px;
}

.dataset-head {
  display: flex;
  align-items: center;
  gap: 14px;
}

.seq-pager {
  margin-top: 8px;
  display: flex;
  justify-content: flex-end;
}
</style>
