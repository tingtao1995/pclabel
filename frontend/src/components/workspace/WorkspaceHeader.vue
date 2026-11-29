<template>
  <header class="ws-header">
    <div class="side left">
      <button class="icon-btn" title="返回" @click="emit('back')">
        <el-icon :size="17"><ArrowLeft /></el-icon>
      </button>
      <div class="titles">
        <span class="title">{{ title }}</span>
        <span v-if="subtitle" class="sub">{{ subtitle }}</span>
      </div>
      <el-tag v-if="isSequence" size="small" effect="dark" class="seq-tag">序列</el-tag>
      <el-tag v-if="task" size="small" :type="taskStatusType(task.status)">{{ taskStatusLabel(task.status) }}</el-tag>
      <el-tooltip v-if="task?.instruction" :content="task.instruction" placement="bottom" :teleported="false">
        <el-icon class="instruction"><Warning /></el-icon>
      </el-tooltip>
      <span class="save-state" :class="saveState" :title="`${saveText}${saveError ? '：' + saveError : ''}`">
        <i class="dot" />{{ saveText }}
      </span>
      <span class="lock-state" :class="{ held: lockHeld, off: readOnly }" :title="lockTitle">
        <el-icon :size="13"><component :is="lockHeld ? Lock : Unlock" /></el-icon>
        {{ lockHeld ? `编辑锁 · ${lockOwner || '本人'}` : readOnly ? '只读' : '未锁定' }}
      </span>
    </div>

    <div class="side right">
      <button class="icon-btn" title="设置" @click="emit('settings')">
        <el-icon :size="17"><Setting /></el-icon>
      </button>
      <button class="icon-btn" title="快捷键帮助 (?)" @click="emit('help')">
        <el-icon :size="17"><QuestionFilled /></el-icon>
      </button>
      <button class="icon-btn" title="全屏 (F)" @click="emit('fullscreen')">
        <el-icon :size="17"><FullScreen /></el-icon>
      </button>
      <span class="timer" :class="{ urgent: timerUrgent }">{{ timerLabel }}</span>
      <button class="h-btn" @click="emit('exit')">退出</button>
      <button v-if="canSubmit" class="h-btn primary" :disabled="readOnly" @click="emit('submit')">提交任务</button>
      <button v-if="reviewMode && task" class="h-btn warning" :disabled="!canReview" @click="emit('review')">审核标注</button>
    </div>
  </header>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { ArrowLeft, FullScreen, Lock, QuestionFilled, Setting, Unlock, Warning } from '@element-plus/icons-vue'
import { taskStatusLabel, taskStatusType } from '@/utils/format'
import type { Task } from '@/types'

const props = defineProps<{
  title: string
  subtitle?: string
  isSequence: boolean
  task?: Task | null
  saveState: 'saved' | 'pending' | 'saving' | 'error'
  saveText: string
  saveError?: string
  readOnly: boolean
  lockHeld: boolean
  lockOwner?: string
  timerLabel: string
  timerUrgent?: boolean
  canSubmit?: boolean
  reviewMode?: boolean
  canReview?: boolean
}>()

const emit = defineEmits<{
  (e: 'back'): void
  (e: 'exit'): void
  (e: 'submit'): void
  (e: 'review'): void
  (e: 'help'): void
  (e: 'fullscreen'): void
  (e: 'settings'): void
}>()

const lockTitle = computed(() => {
  if (props.lockHeld) return `编辑锁持有者：${props.lockOwner || '本人'}`
  return props.readOnly ? '当前为只读，无法编辑' : '未锁定'
})
</script>

<style scoped>
.ws-header {
  height: 46px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 0 12px;
  background: var(--ws-panel);
  border-bottom: 1px solid var(--ws-border);
  color: var(--ws-text);
}

.side {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 8px;
}

.side.right {
  justify-content: flex-end;
}

.icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border: 1px solid transparent;
  border-radius: 5px;
  background: transparent;
  color: var(--ws-text);
  cursor: pointer;
}

.icon-btn:hover {
  background: var(--ws-panel-2);
  border-color: var(--ws-border);
}

.titles {
  display: flex;
  flex-direction: column;
  min-width: 0;
  max-width: 260px;
  line-height: 1.25;
}

.title {
  font-size: 14px;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sub {
  font-size: 11px;
  color: var(--ws-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.seq-tag {
  --el-tag-bg-color: #23324a;
  --el-tag-border-color: #33486a;
  --el-tag-text-color: #9fc0f5;
}

.instruction {
  color: #e6a23c;
  cursor: help;
}

.save-state {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  color: var(--ws-muted);
  white-space: nowrap;
}

.save-state .dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--ws-muted);
}

.save-state.saved .dot {
  background: #67c23a;
}

.save-state.pending .dot,
.save-state.saving .dot {
  background: #e6a23c;
}

.save-state.error .dot {
  background: #f56c6c;
}

.lock-state {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--ws-muted);
  white-space: nowrap;
}

.lock-state.held {
  color: #67c23a;
}

.lock-state.off {
  color: #e6a23c;
}

.timer {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
  color: var(--ws-muted);
  white-space: nowrap;
}

.timer.urgent {
  color: #f56c6c;
}

.h-btn {
  padding: 5px 12px;
  border: 1px solid var(--ws-border);
  border-radius: 5px;
  background: var(--ws-panel-2);
  color: var(--ws-text);
  font-size: 12px;
  cursor: pointer;
  white-space: nowrap;
}

.h-btn:hover:not(:disabled) {
  border-color: var(--ws-accent);
}

.h-btn.primary {
  border-color: var(--ws-accent);
  background: var(--ws-accent);
  color: #fff;
}

.h-btn.warning {
  border-color: #b98230;
  background: #4a3517;
  color: #f0c273;
}

.h-btn:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}
</style>
