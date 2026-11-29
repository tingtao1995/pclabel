<template>
  <div class="label-panel">
    <div class="panel-title">
      <span>拉框标签</span>
      <span class="count">{{ labels.length }}</span>
    </div>
    <div class="label-list">
      <div
        v-for="label in labels"
        :key="label.id"
        class="label-row"
        :class="{ active: label.id === activeLabelId, hidden: hiddenIds.includes(label.id) }"
        :title="hiddenIds.includes(label.id) ? '已隐藏，点击名称设为当前类别' : '点击设为当前类别'"
        @click="emit('update:activeLabelId', label.id)"
      >
        <input
          type="checkbox"
          :checked="!hiddenIds.includes(label.id)"
          @click.stop
          @change="emit('toggle', label.id)"
        />
        <span class="dot" :style="{ background: colorOf(label.color) }" />
        <span class="name">{{ label.name }}</span>
        <span v-if="label.id === activeLabelId" class="current">当前</span>
      </div>
      <div v-if="!labels.length" class="empty">暂无可用类别</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { colorOf } from '@/utils/format'
import type { LabelClass } from '@/types'

defineProps<{
  labels: LabelClass[]
  hiddenIds: string[]
  activeLabelId: string | null
}>()

const emit = defineEmits<{
  (e: 'update:activeLabelId', id: string): void
  (e: 'toggle', id: string): void
}>()
</script>

<style scoped>
.label-panel {
  flex: none;
  display: flex;
  flex-direction: column;
  border-bottom: 1px solid var(--ws-border);
  background: var(--ws-panel);
}

.panel-title {
  height: 30px;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 10px;
  font-size: 12px;
  font-weight: 600;
  color: var(--ws-text);
  border-bottom: 1px solid var(--ws-border);
}

.panel-title .count {
  color: var(--ws-muted);
  font-weight: 400;
}

.label-list {
  max-height: 200px;
  overflow-y: auto;
  padding: 4px 6px 6px;
}

.label-row {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 4px 6px;
  border-radius: 4px;
  font-size: 12px;
  color: var(--ws-text);
  cursor: pointer;
}

.label-row:hover {
  background: var(--ws-panel-2);
}

.label-row.active {
  background: rgba(47, 111, 237, 0.2);
  outline: 1px solid rgba(47, 111, 237, 0.6);
}

.label-row.hidden {
  color: #6b7482;
}

.label-row.hidden .dot {
  opacity: 0.3;
}

.label-row input {
  width: 13px;
  height: 13px;
  accent-color: var(--ws-accent);
  cursor: pointer;
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 2px;
  flex: none;
}

.name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.current {
  flex: none;
  padding: 0 5px;
  border-radius: 3px;
  background: var(--ws-accent);
  color: #fff;
  font-size: 10px;
}

.empty {
  padding: 14px 8px;
  text-align: center;
  font-size: 12px;
  color: var(--ws-muted);
}
</style>
