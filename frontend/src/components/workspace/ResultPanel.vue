<template>
  <div class="result-panel">
    <div class="panel-title">
      <span>元素列表</span>
      <span class="count">{{ annotations.length }}</span>
      <span class="spacer" />
      <button class="mini" title="清空当前帧标注" :disabled="readOnly || !annotations.length" @click="emit('clear')">
        <el-icon :size="13"><Delete /></el-icon>
      </button>
    </div>

    <div ref="listEl" class="result-list">
      <div
        v-for="item in annotations"
        :key="item.id"
        class="result-row"
        :class="{ active: item.id === selectedId }"
        :data-id="item.id"
        @click="emit('select', item.id)"
      >
        <span class="dot" :style="{ background: colorOf(labelOf(item.labelClassId)?.resolvedColor ?? labelOf(item.labelClassId)?.color ?? item.labelColor) }" />
        <span class="name" :class="{ off: hiddenIds.includes(item.id) }"
          :title="nameOf(item)">
          {{ nameOf(item) }}
        </span>
        <span class="id">#{{ shortId(item.id) }}</span>
        <button class="mini ghost" :title="hiddenIds.includes(item.id) ? '显示' : '隐藏'" @click.stop="emit('toggle', item.id)">
          <el-icon :size="13"><component :is="hiddenIds.includes(item.id) ? Hide : View" /></el-icon>
        </button>
        <button class="mini danger" title="删除" :disabled="readOnly" @click.stop="emit('delete', item.id)">
          <el-icon :size="13"><Delete /></el-icon>
        </button>
      </div>
      <div v-if="!annotations.length" class="empty">当前帧暂无标注</div>
    </div>

    <div v-if="$slots.default" class="result-lower">
      <slot />
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'
import { Delete, Hide, View } from '@element-plus/icons-vue'
import { colorOf } from '@/utils/format'
import type { Annotation, LabelClass } from '@/types'

const props = defineProps<{
  annotations: Annotation[]
  labels: LabelClass[]
  selectedId: string | null
  hiddenIds: string[]
  readOnly: boolean
}>()

const emit = defineEmits<{
  (e: 'select', id: string): void
  (e: 'toggle', id: string): void
  (e: 'delete', id: string): void
  (e: 'clear'): void
}>()

const listEl = ref<HTMLDivElement>()

function labelOf(id: string): LabelClass | undefined {
  return props.labels.find((l) => l.id === id)
}

function nameOf(item: Annotation): string {
  const label = labelOf(item.labelClassId)
  if (!label) return item.labelName || 'BOX'
  const names: string[] = []
  const seen = new Set<string>()
  let current: LabelClass | undefined = label
  while (current && !seen.has(current.id)) {
    seen.add(current.id)
    names.unshift(current.name)
    current = current.parentId ? labelOf(current.parentId) : undefined
  }
  return names.join('/')
}

function shortId(id: string): string {
  return id.length > 12 ? `…${id.slice(-8)}` : id
}

watch(() => props.selectedId, (id) => {
  if (id == null) return
  void nextTick(() => {
    const row = listEl.value?.querySelector<HTMLElement>(`[data-id="${id}"]`)
    row?.scrollIntoView({ block: 'nearest' })
  })
})
</script>

<style scoped>
.result-panel {
  flex: none;
  display: flex;
  flex-direction: column;
  background: var(--ws-panel);
}

.panel-title {
  height: 30px;
  flex: none;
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

.spacer {
  flex: 1;
}

.mini {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  padding: 0;
  border: 1px solid transparent;
  border-radius: 4px;
  background: transparent;
  color: var(--ws-muted);
  cursor: pointer;
}

.mini:hover:not(:disabled) {
  background: var(--ws-panel-2);
  border-color: var(--ws-border);
  color: var(--ws-text);
}

.mini.danger:hover:not(:disabled) {
  color: #f56c6c;
}

.mini:disabled {
  opacity: 0.35;
  cursor: not-allowed;
}

.result-list {
  flex: none;
  padding: 4px 6px;
}

.result-row {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 4px 6px;
  border-radius: 4px;
  font-size: 12px;
  color: var(--ws-text);
  cursor: pointer;
}

.result-row:hover {
  background: var(--ws-panel-2);
}

.result-row.active {
  background: rgba(47, 111, 237, 0.2);
  outline: 1px solid rgba(47, 111, 237, 0.6);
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

.name.off {
  color: #6b7482;
  text-decoration: line-through;
}

.id {
  flex: none;
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 11px;
  color: var(--ws-muted);
}

.empty {
  padding: 16px 8px;
  text-align: center;
  font-size: 12px;
  color: var(--ws-muted);
}

.result-lower {
  flex: none;
  border-top: 1px solid var(--ws-border);
}
</style>
