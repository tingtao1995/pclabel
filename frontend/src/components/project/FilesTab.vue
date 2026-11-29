<template>
  <div class="files-root">
    <div class="toolbar">
      <el-select v-model="datasetId" placeholder="全部数据集" clearable style="width: 180px" @change="reload">
        <el-option v-for="d in datasets" :key="d.id" :label="d.name" :value="d.id" />
      </el-select>
      <el-select v-model="status" placeholder="全部状态" clearable style="width: 140px" @change="reload">
        <el-option label="待加载" value="SOURCE" />
        <el-option label="处理中" value="PROCESSING" />
        <el-option label="就绪" value="READY" />
        <el-option label="失败" value="FAILED" />
      </el-select>
      <el-input v-model="keyword" placeholder="文件名搜索" clearable style="width: 200px" @keyup.enter="reload">
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
      <el-button :icon="Refresh" @click="reload">刷新</el-button>
      <div class="spacer" />
    </div>

    <el-table v-loading="loading" :data="files" size="small" border>
      <el-table-column label="预览" width="90">
        <template #default="{ row }">
          <el-image v-if="row.thumbnailUrl" :src="row.thumbnailUrl" :preview-src-list="[row.thumbnailUrl]"
            preview-teleported fit="cover" style="width: 64px; height: 40px; border-radius: 4px" />
          <div v-else class="thumb-empty"><el-icon><Picture /></el-icon></div>
        </template>
      </el-table-column>
      <el-table-column label="文件名" min-width="200">
        <template #default="{ row }">
          <div class="ellipsis">{{ row.originalName || row.name }}</div>
          <div class="muted mono">{{ row.format }}</div>
        </template>
      </el-table-column>
      <el-table-column label="数据集" width="140">
        <template #default="{ row }">{{ datasetName(row.datasetId) }}</template>
      </el-table-column>
      <el-table-column label="序列/帧" width="150">
        <template #default="{ row }">
          <template v-if="row.sequenceId">
            {{ sequenceName(row.sequenceId) }}
            <el-tag size="small" effect="plain">#{{ row.frameIndex }}</el-tag>
          </template>
          <span v-else class="muted">-</span>
        </template>
      </el-table-column>
      <el-table-column label="点数" width="100">
        <template #default="{ row }">{{ row.pointCount?.toLocaleString() ?? '-' }}</template>
      </el-table-column>
      <el-table-column label="大小" width="90">
        <template #default="{ row }">{{ formatBytes(row.sizeBytes) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tooltip :disabled="!row.errorMsg" :content="row.errorMsg || ''">
            <el-tag size="small" :type="fileStatusType(row.status)">{{ fileStatusLabel(row.status) }}</el-tag>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="250" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" :disabled="!['READY', 'SOURCE'].includes(row.status)"
            @click="openWorkspace(row)">查看</el-button>
          <el-button link @click="download(row)">下载</el-button>
          <el-button v-if="manage" link :disabled="row.status !== 'FAILED'" @click="reprocess(row)">重处理</el-button>
          <el-button v-if="manage" link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <el-pagination v-model:current-page="page" v-model:page-size="size" :total="total"
        :page-sizes="[20, 50, 100]" layout="total, sizes, prev, pager, next" @size-change="load"
        @current-change="load" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Picture, Refresh, Search } from '@element-plus/icons-vue'
import { fileApi } from '@/api'
import { canManage } from '@/utils/permissions'
import { fileStatusLabel, fileStatusType, formatBytes } from '@/utils/format'
import type { Dataset, PointCloudFile, Project, Sequence } from '@/types'

const props = defineProps<{
  project: Project | null
  datasets: Dataset[]
  sequences: Sequence[]
}>()
const emit = defineEmits<{ refresh: [] }>()
const router = useRouter()
const manage = computed(() => canManage(props.project))

const files = ref<PointCloudFile[]>([])
const loading = ref(false)
const page = ref(1)
const size = ref(20)
const total = ref(0)
const datasetId = ref<string>()
const status = ref('')
const keyword = ref('')
let timer: number | undefined

function datasetName(id: string) {
  return props.datasets.find((d) => d.id === id)?.name || `#${id}`
}

function sequenceName(id: string) {
  return props.sequences.find((s) => s.id === id)?.name || `#${id}`
}

async function load() {
  if (!props.project) return
  loading.value = true
  try {
    const res = await fileApi.list({
      projectId: props.project.id,
      datasetId: datasetId.value,
      status: status.value || undefined,
      keyword: keyword.value.trim() || undefined,
      page: page.value,
      size: size.value
    })
    files.value = res.list
    total.value = res.total
    schedulePoll()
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

function schedulePoll() {
  if (timer) window.clearTimeout(timer)
  const processing = files.value.some((f) => ['PENDING', 'PROCESSING', 'UPLOADING'].includes(f.status))
  if (processing) {
    timer = window.setTimeout(load, 2500)
  }
}

function openWorkspace(file: PointCloudFile) {
  if (file.sequenceId) {
    router.push({
      path: `/workspace/sequence/${file.sequenceId}`,
      query: { frame: String(file.frameIndex ?? 0), view: '1' }
    })
  } else {
    router.push({ path: `/workspace/file/${file.id}`, query: { view: '1' } })
  }
}

async function download(file: PointCloudFile) {
  try {
    await fileApi.download(file.id, file.originalName || file.name)
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

async function reprocess(file: PointCloudFile) {
  try {
    await fileApi.reprocess(file.id)
    ElMessage.success('已提交重新处理')
    load()
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

async function remove(file: PointCloudFile) {
  await ElMessageBox.confirm(`确定删除文件「${file.originalName || file.name}」及其标注吗？`, '提示', { type: 'warning' })
  try {
    await fileApi.remove(file.id)
    ElMessage.success('已删除')
    load()
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

watch(
  () => props.project?.id,
  (id) => {
    if (id) load()
  },
  { immediate: true }
)
onUnmounted(() => {
  if (timer) window.clearTimeout(timer)
})
</script>

<style scoped>
.files-root {
  height: 100%;
  display: flex;
  flex-direction: column;
}

.files-root > .toolbar {
  flex-shrink: 0;
}

.files-root :deep(.el-table) {
  flex: 1;
  min-height: 0;
}

.pager {
  flex-shrink: 0;
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}

.thumb-empty {
  width: 64px;
  height: 40px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f5f7fa;
  border-radius: 4px;
  color: #c0c4cc;
}
</style>
