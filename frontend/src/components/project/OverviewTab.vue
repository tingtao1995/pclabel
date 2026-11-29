<template>
  <div>
    <div class="stats">
      <el-card shadow="never" class="stat">
        <div class="stat-value">{{ stats?.annotationTotals.total ?? 0 }}</div>
        <div class="muted">标注总数</div>
      </el-card>
      <el-card shadow="never" class="stat">
        <div class="stat-value">{{ stats?.annotationTotals.files ?? 0 }}</div>
        <div class="muted">已标注文件</div>
      </el-card>
      <el-card shadow="never" class="stat">
        <div class="stat-value">{{ stats?.annotationTotals.keyframes ?? 0 }}</div>
        <div class="muted">关键帧</div>
      </el-card>
      <el-card shadow="never" class="stat">
        <div class="stat-value">{{ stats?.fileStatus.find((s) => s.status === 'READY')?.count ?? 0 }}</div>
        <div class="muted">就绪文件</div>
      </el-card>
    </div>

    <div class="cols">
      <el-card shadow="never">
        <template #header><b>项目信息</b></template>
        <el-descriptions :column="1" size="small" border>
          <el-descriptions-item label="负责人">{{ project?.ownerName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="我的角色">{{ project ? projectRoleLabel(project.role) : '-' }}</el-descriptions-item>
          <el-descriptions-item label="成员数量">{{ project?.memberCount ?? 0 }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ formatTime(project?.createdAt) }}</el-descriptions-item>
        </el-descriptions>
        <div class="actions">
          <el-button size="small" @click="emit('navigate', 'datasets')">数据集</el-button>
          <el-button size="small" @click="emit('navigate', 'files')">文件</el-button>
          <el-button size="small" @click="emit('navigate', 'tasks')">任务</el-button>
          <el-button size="small" @click="emit('navigate', 'export')">导出</el-button>
        </div>
      </el-card>

      <el-card shadow="never">
        <template #header><b>序列概览</b></template>
        <el-table :data="stats?.sequences || []" size="small" max-height="260">
          <el-table-column prop="name" label="序列" min-width="120" />
          <el-table-column prop="fileCount" label="文件" width="70" />
          <el-table-column prop="annotatedFrames" label="已标注帧" width="90" />
          <el-table-column prop="keyframeCount" label="关键帧" width="80" />
        </el-table>
        <el-empty v-if="!stats?.sequences?.length" description="暂无序列" :image-size="60" />
      </el-card>
    </div>

    <el-card shadow="never" style="margin-top: 16px">
      <template #header><b>最近任务</b></template>
      <el-table :data="tasks.slice(0, 8)" size="small">
        <el-table-column label="任务" min-width="180">
          <template #default="{ row }">{{ row.fileName || row.sequenceName || `#${row.id}` }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="taskStatusType(row.status)">{{ taskStatusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="assigneeName" label="标注员" width="120" />
        <el-table-column label="更新时间" width="160">
          <template #default="{ row }">{{ formatTime(row.updatedAt) }}</template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { formatTime, taskStatusLabel, taskStatusType } from '@/utils/format'
import { projectRoleLabel } from '@/utils/permissions'
import type { Project, Statistics, Task } from '@/types'

const props = defineProps<{ project: Project | null; statistics: Statistics | null; tasks: Task[] }>()
const emit = defineEmits<{ navigate: [tab: string] }>()
const stats = computed(() => props.statistics)
</script>

<style scoped>
.stats {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(120px, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.stat-value {
  font-size: 26px;
  font-weight: 600;
  text-align: center;
}

.stat .muted {
  text-align: center;
}

.cols {
  display: grid;
  grid-template-columns: 360px 1fr;
  gap: 16px;
}

.actions {
  margin-top: 14px;
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

@media (max-width: 900px) {
  .cols {
    grid-template-columns: 1fr;
  }
}
</style>
