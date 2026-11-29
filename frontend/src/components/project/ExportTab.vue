<template>
  <div>
    <el-alert v-if="!manage" type="warning" :closable="false" show-icon
      title="仅项目负责人或管理员可以创建导出任务" style="margin-bottom: 14px" />

    <el-card shadow="never" style="max-width: 720px">
      <el-form label-width="100px" :disabled="!manage">
        <el-form-item label="导出范围">
          <el-radio-group v-model="form.scope" @change="onScopeChange">
            <el-radio value="PROJECT">整个项目</el-radio>
            <el-radio value="DATASET">数据集</el-radio>
            <el-radio value="SEQUENCE">序列</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.scope === 'DATASET'" label="数据集">
          <el-select v-model="form.datasetId" style="width: 100%">
            <el-option v-for="d in datasets" :key="d.id" :label="d.name" :value="d.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.scope === 'SEQUENCE'" label="序列">
          <el-select v-model="form.sequenceId" filterable style="width: 100%">
            <el-option v-for="s in sequences" :key="s.id" :label="`${s.name} (${s.frameCount} 帧)`" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="导出格式">
          <el-radio-group v-model="form.format">
            <el-radio value="JSON">自定义 JSON</el-radio>
            <el-radio value="KITTI_OBJECT">KITTI Object</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item>
          <el-alert type="info" :closable="false" show-icon
            :title="formatHint" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Download" :loading="starting" @click="startExport">创建导出任务</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card v-if="jobs.length" shadow="never" style="margin-top: 16px">
      <template #header><b>导出任务</b></template>
      <el-table :data="jobs" size="small" border max-height="420">
        <el-table-column label="ID" width="110">
          <template #default="{ row }">{{ shortId(row.id) }}</template>
        </el-table-column>
        <el-table-column prop="format" label="格式" width="130" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="进度" width="150">
          <template #default="{ row }">
            <el-progress :percentage="row.progress ?? (row.status === 'SUCCESS' ? 100 : 0)" :stroke-width="8"
              :status="row.status === 'FAILED' ? 'exception' : row.status === 'SUCCESS' ? 'success' : ''" />
          </template>
        </el-table-column>
        <el-table-column label="信息" min-width="200">
          <template #default="{ row }">
            <span :class="{ danger: row.status === 'FAILED' }">{{ row.message || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button v-if="row.status === 'SUCCESS'" link type="primary" @click="download(row)">下载</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import { exportApi } from '@/api'
import { canManage } from '@/utils/permissions'
import { shortId } from '@/utils/format'
import type { AsyncJob, Dataset, Project, Sequence } from '@/types'

interface JobRow extends AsyncJob {
  format: string
}

const props = defineProps<{ project: Project | null; datasets: Dataset[]; sequences: Sequence[] }>()
const manage = computed(() => canManage(props.project))
const starting = ref(false)
const jobs = ref<JobRow[]>([])
const form = reactive({
  scope: 'PROJECT',
  datasetId: undefined as string | undefined,
  sequenceId: undefined as string | undefined,
  format: 'JSON'
})

const formatHint = computed(() => {
  if (form.format === 'KITTI_OBJECT') return 'KITTI Object 按帧输出 label_2 txt，需要所在序列已配置标定信息'
  return '自定义 JSON 包含项目/序列/文件标注信息'
})

function onScopeChange() {
  if (form.scope === 'DATASET' && !form.datasetId) form.datasetId = props.datasets[0]?.id
  if (form.scope === 'SEQUENCE' && !form.sequenceId) form.sequenceId = props.sequences[0]?.id
}

function targetId(): string | undefined {
  if (form.scope === 'PROJECT') return props.project?.id
  if (form.scope === 'DATASET') return form.datasetId
  return form.sequenceId
}

async function startExport() {
  if (!props.project) return
  const target = targetId()
  if (!target) {
    ElMessage.warning(form.scope === 'DATASET' ? '请选择数据集' : '请选择序列')
    return
  }
  starting.value = true
  try {
    const job = await exportApi.start({
      projectId: props.project.id,
      scope: form.scope,
      targetId: target,
      format: form.format
    })
    const row: JobRow = { ...job, format: form.format }
    jobs.value.unshift(row)
    ElMessage.success('导出任务已创建')
    poll(row)
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    starting.value = false
  }
}

async function poll(row: JobRow) {
  for (let i = 0; i < 240; i++) {
    await new Promise((r) => setTimeout(r, 1000))
    try {
      const job = await exportApi.get(row.id)
      Object.assign(row, job)
      if (job.status === 'SUCCESS' || job.status === 'FAILED') return
    } catch {
      return
    }
  }
}

function statusType(status: string): 'success' | 'warning' | 'danger' | 'info' | 'primary' {
  if (status === 'SUCCESS') return 'success'
  if (status === 'FAILED') return 'danger'
  if (status === 'RUNNING') return 'primary'
  return 'info'
}

async function download(row: JobRow) {
  try {
    await exportApi.download(row.id)
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}
</script>

<style scoped>
.danger {
  color: #f56c6c;
}
</style>
