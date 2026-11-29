<template>
  <div>
    <el-empty v-if="!stats" description="暂无统计数据" />
    <template v-else>
      <div class="cards">
        <el-card shadow="never" class="card">
          <div class="value">{{ stats.annotationTotals.total }}</div>
          <div class="muted">标注总数</div>
        </el-card>
        <el-card shadow="never" class="card">
          <div class="value">{{ stats.annotationTotals.keyframes }}</div>
          <div class="muted">关键帧</div>
        </el-card>
        <el-card shadow="never" class="card">
          <div class="value">{{ stats.fileStatus.reduce((a, b) => a + Number(b.count), 0) }}</div>
          <div class="muted">文件总数</div>
        </el-card>
      </div>

      <div class="grid">
        <el-card shadow="never">
          <template #header><b>文件状态</b></template>
          <div v-for="item in stats.fileStatus" :key="item.status" class="bar-row">
            <span class="bar-label">{{ fileStatusLabel(item.status) }}</span>
            <el-progress :percentage="percent(item.count, issueTotal)" :stroke-width="10" />
            <span class="bar-value">{{ item.count }}</span>
          </div>
          <el-empty v-if="!stats.fileStatus.length" description="暂无数据" :image-size="60" />
        </el-card>

        <el-card shadow="never">
          <template #header><b>任务状态</b></template>
          <div v-for="item in stats.taskStatus" :key="item.status" class="bar-row">
            <span class="bar-label">{{ taskStatusLabel(item.status) }}</span>
            <el-progress :percentage="percent(item.count, taskTotal)" :stroke-width="10"
              :color="taskColor(item.status)" />
            <span class="bar-value">{{ item.count }}</span>
          </div>
          <el-empty v-if="!stats.taskStatus.length" description="暂无数据" :image-size="60" />
        </el-card>
      </div>

      <div class="grid">
        <el-card shadow="never">
          <template #header><b>类别分布</b></template>
          <div v-for="item in stats.labelCounts" :key="item.labelClassId" class="bar-row">
            <span class="bar-label">{{ labelName(item) }}</span>
            <el-progress :percentage="percent(item.count, labelTotal)" :stroke-width="10"
              :color="colorOf(item.color)" />
            <span class="bar-value">{{ item.count }}</span>
          </div>
          <el-empty v-if="!stats.labelCounts.length" description="暂无数据" :image-size="60" />
        </el-card>

        <el-card shadow="never">
          <template #header><b>成员工作量</b></template>
          <el-table :data="stats.memberWorkload" size="small" max-height="300">
            <el-table-column label="成员" min-width="120">
              <template #default="{ row }">{{ row.nickname || row.username }}</template>
            </el-table-column>
            <el-table-column prop="annotations" label="标注数" width="90" />
            <el-table-column prop="files" label="文件数" width="80" />
          </el-table>
        </el-card>
      </div>

      <el-card shadow="never" style="margin-top: 16px">
        <template #header><b>序列统计</b></template>
        <el-table :data="stats.sequences" size="small" border max-height="420">
          <el-table-column prop="name" label="序列" min-width="140" />
          <el-table-column prop="frameCount" label="总帧数" width="90" />
          <el-table-column prop="fileCount" label="文件数" width="90" />
          <el-table-column prop="annotatedFrames" label="已标注帧" width="100" />
          <el-table-column prop="keyframeCount" label="关键帧" width="90" />
          <el-table-column label="标注进度" min-width="160">
            <template #default="{ row }">
              <el-progress :percentage="percent(row.annotatedFrames, row.fileCount || 1)" :stroke-width="10" />
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!stats.sequences.length" description="暂无序列" :image-size="60" />
      </el-card>

      <el-card shadow="never" style="margin-top: 16px">
        <template #header><b>每日提交</b></template>
        <el-table :data="stats.dailySubmissions" size="small" max-height="240">
          <el-table-column prop="day" label="日期" width="140" />
          <el-table-column prop="count" label="提交任务数" width="120" />
        </el-table>
        <el-empty v-if="!stats.dailySubmissions.length" description="暂无提交" :image-size="60" />
      </el-card>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { colorOf, fileStatusLabel, taskStatusLabel } from '@/utils/format'
import type { LabelClass, Statistics } from '@/types'

const props = defineProps<{ statistics: Statistics | null; labels: LabelClass[] }>()
const stats = computed(() => props.statistics)
const issueTotal = computed(() => Math.max(1, (stats.value?.fileStatus || []).reduce((a, b) => a + Number(b.count), 0)))
const taskTotal = computed(() => Math.max(1, (stats.value?.taskStatus || []).reduce((a, b) => a + Number(b.count), 0)))
const labelTotal = computed(() => Math.max(1, (stats.value?.labelCounts || []).reduce((a, b) => a + Number(b.count), 0)))
const labelById = computed(() => new Map(props.labels.map((l) => [l.id, l])))

function labelName(item: { labelClassId: string; label: string }): string {
  const names: string[] = []
  const seen = new Set<string>()
  let current = labelById.value.get(item.labelClassId)
  while (current && !seen.has(current.id)) {
    seen.add(current.id)
    names.unshift(current.name)
    current = current.parentId ? labelById.value.get(current.parentId) : undefined
  }
  return names.length ? names.join('/') : item.label
}

function percent(value: number, total: number) {
  return Math.min(100, Math.round((Number(value) / Math.max(1, total)) * 100))
}

function taskColor(status: string) {
  if (status === 'APPROVED') return '#67c23a'
  if (status === 'REJECTED') return '#f56c6c'
  if (status === 'SUBMITTED') return '#e6a23c'
  if (status === 'IN_PROGRESS') return '#409eff'
  return '#909399'
}
</script>

<style scoped>
.cards {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(130px, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.value {
  font-size: 26px;
  font-weight: 600;
  text-align: center;
}

.card .muted {
  text-align: center;
}

.grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  margin-bottom: 16px;
}

.bar-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.bar-label {
  width: 90px;
  font-size: 13px;
  flex-shrink: 0;
}

.bar-value {
  width: 48px;
  text-align: right;
  font-size: 13px;
  flex-shrink: 0;
}

.bar-row :deep(.el-progress) {
  flex: 1;
}

@media (max-width: 900px) {
  .grid {
    grid-template-columns: 1fr;
  }
}
</style>
