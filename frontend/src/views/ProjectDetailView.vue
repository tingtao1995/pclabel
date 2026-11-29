<template>
  <div class="page" v-loading="loading">
    <div class="toolbar">
      <el-button :icon="ArrowLeft" text @click="router.push('/projects')">项目列表</el-button>
      <h2 style="margin: 0">{{ project?.name }}</h2>
      <el-tag v-if="project?.role" size="small" effect="plain">{{ projectRoleLabel(project.role) }}</el-tag>
      <div class="spacer" />
      <el-button v-if="canManage" type="danger" plain :icon="Delete" @click="removeProject">删除项目</el-button>
      <el-button :icon="Refresh" @click="loadAll">刷新</el-button>
    </div>
    <p class="muted desc">{{ project?.description || '暂无描述' }}</p>

    <el-tabs v-model="tab" class="tabs">
      <el-tab-pane label="概览" name="overview">
        <OverviewTab :project="project" :statistics="statistics" :tasks="tasks" @navigate="tab = $event" />
      </el-tab-pane>
      <el-tab-pane label="数据集" name="datasets">
        <DatasetsTab :project="project" :datasets="datasets" :sequences="sequences" :members="members"
          @refresh="loadData" />
      </el-tab-pane>
      <el-tab-pane label="文件" name="files" class="files-pane">
        <FilesTab :project="project" :datasets="datasets" :sequences="sequences" @refresh="loadData" />
      </el-tab-pane>
      <el-tab-pane label="任务" name="tasks" class="tasks-pane">
        <TasksTab :project="project" :members="members" :datasets="datasets" :sequences="sequences"
          :tasks="tasks" @refresh="loadTasks" />
      </el-tab-pane>
      <el-tab-pane label="成员" name="members">
        <MembersTab :project="project" :members="members" @refresh="loadMeta" />
      </el-tab-pane>
      <el-tab-pane label="标签" name="labels" class="labels-pane">
        <LabelsTab :project="project" :labels="labels" @refresh="loadMeta" />
      </el-tab-pane>
      <el-tab-pane label="统计" name="statistics">
        <StatisticsTab :statistics="statistics" :labels="labels" />
      </el-tab-pane>
      <el-tab-pane label="导出" name="export">
        <ExportTab :project="project" :datasets="datasets" :sequences="sequences" />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, Delete, Refresh } from '@element-plus/icons-vue'
import { datasetApi, labelApi, projectApi, sequenceApi, statisticsApi, taskApi } from '@/api'
import { projectRoleLabel } from '@/utils/permissions'
import type { Dataset, LabelClass, Member, Project, Sequence, Statistics, Task } from '@/types'
import OverviewTab from '@/components/project/OverviewTab.vue'
import DatasetsTab from '@/components/project/DatasetsTab.vue'
import FilesTab from '@/components/project/FilesTab.vue'
import TasksTab from '@/components/project/TasksTab.vue'
import MembersTab from '@/components/project/MembersTab.vue'
import LabelsTab from '@/components/project/LabelsTab.vue'
import StatisticsTab from '@/components/project/StatisticsTab.vue'
import ExportTab from '@/components/project/ExportTab.vue'

const props = defineProps<{ id: string }>()
const router = useRouter()
const projectId = props.id
const tab = ref('overview')
const loading = ref(false)
const project = ref<Project | null>(null)
const datasets = ref<Dataset[]>([])
const sequences = ref<Sequence[]>([])
const labels = ref<LabelClass[]>([])
const members = ref<Member[]>([])
const tasks = ref<Task[]>([])
const statistics = ref<Statistics | null>(null)

const canManage = computed(() => project.value?.role === 'OWNER' || project.value?.role === 'ADMIN')

async function removeProject() {
  if (!project.value) return
  try {
    await ElMessageBox.confirm(
      `确定删除项目「${project.value.name}」吗？将同时删除其下所有数据集、点云文件、标注、任务、相机图片及导出文件，且不可恢复。`,
      '删除项目', { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await projectApi.remove(project.value.id)
    ElMessage.success('项目已删除')
    router.push('/projects')
  } catch (e: any) {
    ElMessage.error(e.message || '删除失败')
  }
}

async function loadMeta() {
  const [p, l, m, d, s] = await Promise.all([
    projectApi.get(projectId),
    labelApi.list(projectId),
    projectApi.members(projectId),
    datasetApi.list(projectId),
    sequenceApi.listByProject(projectId)
  ])
  project.value = p
  labels.value = l
  members.value = m
  datasets.value = d
  sequences.value = s
}

async function loadTasks() {
  try {
    const res = await taskApi.list({ projectId, page: 1, size: 100 })
    tasks.value = res.list
  } catch {
    tasks.value = []
  }
}

async function loadStatistics() {
  try {
    statistics.value = await statisticsApi.project(projectId)
  } catch {
    statistics.value = null
  }
}

async function loadData() {
  await Promise.all([loadMeta(), loadTasks()])
  loadStatistics()
}

async function loadAll() {
  loading.value = true
  try {
    await loadData()
  } catch (e: any) {
    ElMessage.error(e.message || '加载失败')
  } finally {
    loading.value = false
  }
}

onMounted(loadAll)
watch(() => props.id, () => location.reload())
</script>

<style scoped>
.page {
  height: calc(100vh - 56px);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.page > .toolbar {
  flex-shrink: 0;
}

.desc {
  margin-top: -6px;
  flex-shrink: 0;
}

.tabs {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  background: #fff;
  padding: 6px 18px 0;
  border-radius: 8px;
}

.tabs :deep(.el-tabs__header) {
  flex-shrink: 0;
}

.tabs :deep(.el-tabs__content) {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}

.tabs :deep(.el-tab-pane) {
  padding-bottom: 18px;
}

.tabs :deep(.tasks-pane),
.tabs :deep(.files-pane) {
  height: 100%;
  padding-bottom: 0;
}

.tabs :deep(.labels-pane) {
  height: 100%;
  padding-bottom: 0;
}
</style>
