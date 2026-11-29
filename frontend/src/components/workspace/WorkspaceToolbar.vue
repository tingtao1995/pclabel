<template>
  <div class="ws-toolbar">
    <div class="group">
      <button
        v-for="action in actions"
        :key="action.key"
        class="tb-btn"
        :class="{ danger: action.danger }"
        :disabled="action.disabled"
        :title="action.title"
        @click="action.run"
      >
        <el-icon :size="17"><component :is="action.icon" /></el-icon>
        <span>{{ action.label }}</span>
      </button>
    </div>

    <div class="spacer" />

    <div class="mode-switch">
      <button :class="{ active: mode === 'edit' }" @click="emit('update:mode', 'edit')">标注模式</button>
      <button :class="{ active: mode === 'view' }" @click="emit('update:mode', 'view')">查看模式</button>
    </div>

    <div class="spacer" />

    <div class="group">
      <button class="tb-btn" title="快捷键帮助" @click="emit('help')">
        <el-icon :size="17"><QuestionFilled /></el-icon>
        <span>帮助</span>
      </button>
      <button class="tb-btn" title="全屏 (F)" @click="emit('fullscreen')">
        <el-icon :size="17"><FullScreen /></el-icon>
        <span>全屏</span>
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import {
  Brush, CopyDocument, Delete, Finished, FullScreen, QuestionFilled, RefreshLeft, RefreshRight
} from '@element-plus/icons-vue'

const props = defineProps<{
  mode: 'edit' | 'view'
  readOnly: boolean
  canUndo: boolean
  canRedo: boolean
  hasSelection: boolean
}>()

const emit = defineEmits<{
  (e: 'undo'): void
  (e: 'redo'): void
  (e: 'duplicate'): void
  (e: 'delete'): void
  (e: 'clear'): void
  (e: 'save'): void
  (e: 'update:mode', value: 'edit' | 'view'): void
  (e: 'help'): void
  (e: 'fullscreen'): void
}>()

const actions = computed(() => [
  { key: 'undo', label: '撤销', title: '撤销 (Ctrl+Z)', icon: RefreshLeft, disabled: props.readOnly || !props.canUndo, run: () => emit('undo') },
  { key: 'redo', label: '重做', title: '重做 (Ctrl+Shift+Z)', icon: RefreshRight, disabled: props.readOnly || !props.canRedo, run: () => emit('redo') },
  { key: 'copy', label: '复制', title: '复制选中框 (Ctrl+D)', icon: CopyDocument, disabled: props.readOnly || !props.hasSelection, run: () => emit('duplicate') },
  { key: 'delete', label: '删除', title: '删除选中框 (Delete)', icon: Delete, danger: true, disabled: props.readOnly || !props.hasSelection, run: () => emit('delete') },
  { key: 'clear', label: '清空', title: '清空当前帧全部标注', icon: Brush, danger: true, disabled: props.readOnly, run: () => emit('clear') },
  { key: 'save', label: '保存', title: '保存 (Ctrl+S)', icon: Finished, disabled: props.readOnly, run: () => emit('save') }
])
</script>

<style scoped>
.ws-toolbar {
  height: 56px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0 12px;
  background: var(--ws-panel);
  border-bottom: 1px solid var(--ws-border);
}

.group {
  display: flex;
  align-items: center;
  gap: 2px;
}

.spacer {
  flex: 1;
}

.tb-btn {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 3px;
  min-width: 50px;
  height: 46px;
  padding: 0 8px;
  border: 1px solid transparent;
  border-radius: 5px;
  background: transparent;
  color: var(--ws-text);
  font-size: 11px;
  cursor: pointer;
}

.tb-btn:hover:not(:disabled) {
  background: var(--ws-panel-2);
  border-color: var(--ws-border);
}

.tb-btn.danger:not(:disabled) {
  color: #f08a8a;
}

.tb-btn:disabled {
  color: #55606f;
  cursor: not-allowed;
}

.mode-switch {
  display: flex;
  padding: 3px;
  border: 1px solid var(--ws-border);
  border-radius: 6px;
  background: var(--ws-bg);
}

.mode-switch button {
  padding: 5px 16px;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--ws-muted);
  font-size: 12px;
  cursor: pointer;
}

.mode-switch button.active {
  background: var(--ws-accent);
  color: #fff;
}
</style>
