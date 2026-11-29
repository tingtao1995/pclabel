<template>
  <div class="frame-timeline">
    <div class="nav">
      <div class="view-mode">
        <button
          type="button"
          :class="{ active: viewMode === 'normal' }"
          title="三维标注：主视图 + 选中标注三视图"
          @click="emit('update:view-mode', 'normal')"
        >三维标注</button>
        <button
          type="button"
          :class="{ active: viewMode === 'grid' }"
          title="标注总览：当前帧全部标注的三视图排列"
          @click="emit('update:view-mode', 'grid')"
        >标注总览</button>
      </div>
      <div class="nav-center">
        <button class="fm-btn" title="第一帧" :disabled="!canNav || position <= 0" @click="go(0)">
          <el-icon :size="14"><DArrowLeft /></el-icon>
        </button>
        <button class="fm-btn" title="上一帧 (←)" :disabled="!canNav || position <= 0" @click="go(position - 1)">
          <el-icon :size="14"><ArrowLeft /></el-icon>
        </button>
        <button class="fm-btn play" :title="playing ? '暂停' : '播放'" :disabled="!canNav || frames.length < 2" @click="emit('toggle-play')">
          <el-icon :size="15"><component :is="playing ? VideoPause : VideoPlay" /></el-icon>
        </button>
        <button class="fm-btn" title="下一帧 (→)" :disabled="!canNav || position >= frames.length - 1" @click="go(position + 1)">
          <el-icon :size="14"><ArrowRight /></el-icon>
        </button>
        <button class="fm-btn" title="最后一帧" :disabled="!canNav || position >= frames.length - 1" @click="go(frames.length - 1)">
          <el-icon :size="14"><DArrowRight /></el-icon>
        </button>
        <span class="pos">{{ shownPosition }} / {{ frames.length || 1 }}</span>
        <div class="jump">
          <input
            v-model="jumpText"
            class="jump-input"
            type="text"
            inputmode="numeric"
            placeholder="帧号"
            :disabled="!canNav"
            @keydown.enter="jumpTo"
          />
          <button class="jump-btn" :disabled="!canNav" title="跳转到指定帧" @click="jumpTo">跳转</button>
        </div>
      </div>
    </div>

    <div ref="listEl" class="frame-list">
      <button
        v-for="(frame, index) in frames"
        :key="frame.fileId"
        class="frame-btn"
        :class="{ active: index === position, key: !!frame.keyframeCount }"
        :title="frameTitle(frame)"
        @click="emit('goto', frame.frameIndex)"
      >{{ index + 1 }}</button>
      <span v-if="!frames.length" class="empty">单文件模式 · 1 / 1</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import {
  ArrowLeft, ArrowRight, DArrowLeft, DArrowRight, VideoPause, VideoPlay
} from '@element-plus/icons-vue'
import type { FrameVo } from '@/types'

const props = defineProps<{
  frames: FrameVo[]
  position: number
  playing: boolean
  isSequence: boolean
  viewMode: 'normal' | 'grid'
}>()

const emit = defineEmits<{
  (e: 'goto', frameIndex: number): void
  (e: 'toggle-play'): void
  (e: 'update:view-mode', value: 'normal' | 'grid'): void
}>()

const listEl = ref<HTMLDivElement>()
const jumpText = ref('')
const canNav = computed(() => props.isSequence && props.frames.length > 0)
const shownPosition = computed(() => Math.max(0, props.position) + 1)

function go(index: number) {
  const frame = props.frames[index]
  if (!frame || index === props.position) return
  emit('goto', frame.frameIndex)
}

function jumpTo() {
  const value = Number(jumpText.value.trim())
  if (!Number.isFinite(value)) return
  const index = Math.round(value) - 1
  if (index < 0 || index >= props.frames.length) {
    jumpText.value = ''
    return
  }
  jumpText.value = ''
  go(index)
}

function frameTitle(frame: FrameVo): string {
  const parts = [`frame ${frame.frameIndex}`]
  if (frame.keyframeCount) parts.push(`关键帧 ${frame.keyframeCount}`)
  if (frame.status !== 'READY') parts.push(frame.status)
  return parts.join(' · ')
}

watch(() => props.position, () => {
  void nextTick(() => {
    const btn = listEl.value?.querySelector<HTMLElement>('.frame-btn.active')
    btn?.scrollIntoView({ inline: 'center', block: 'nearest' })
  })
}, { immediate: true })
</script>

<style scoped>
.frame-timeline {
  height: 74px;
  flex: none;
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 7px 10px;
  background: var(--ws-panel);
  border-top: 1px solid var(--ws-border);
}

.nav {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
}

.view-mode {
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  display: flex;
  padding: 2px;
  border: 1px solid var(--ws-border);
  border-radius: 5px;
  background: var(--ws-bg);
}

.view-mode button {
  padding: 2px 10px;
  border: none;
  border-radius: 3px;
  background: transparent;
  color: var(--ws-muted);
  font-size: 11px;
  line-height: 18px;
  cursor: pointer;
  white-space: nowrap;
}

.view-mode button:hover:not(.active) {
  color: var(--ws-text);
}

.view-mode button.active {
  background: var(--ws-accent);
  color: #fff;
}

.nav-center {
  display: flex;
  align-items: center;
  gap: 4px;
}

.jump {
  display: flex;
  align-items: stretch;
  margin-left: 8px;
  height: 24px;
}

.jump-input {
  width: 56px;
  height: 24px;
  padding: 0 6px;
  border: 1px solid var(--ws-border);
  border-right: none;
  border-radius: 4px 0 0 4px;
  background: var(--ws-panel-2);
  color: var(--ws-text);
  font-size: 11px;
  outline: none;
}

.jump-input::placeholder {
  color: var(--ws-muted);
}

.jump-input:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.jump:focus-within .jump-input,
.jump:focus-within .jump-btn {
  border-color: var(--ws-accent);
}

.jump-btn {
  height: 24px;
  padding: 0 10px;
  border: 1px solid var(--ws-border);
  border-left: 1px solid var(--ws-border);
  border-radius: 0 4px 4px 0;
  background: var(--ws-panel-2);
  color: var(--ws-text);
  font-size: 11px;
  cursor: pointer;
  outline: none;
}

.jump-btn:hover:not(:disabled) {
  border-color: var(--ws-accent);
  color: #fff;
}

.jump-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.fm-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 24px;
  border: 1px solid var(--ws-border);
  border-radius: 4px;
  background: var(--ws-panel-2);
  color: var(--ws-text);
  cursor: pointer;
}

.fm-btn:hover:not(:disabled) {
  border-color: var(--ws-accent);
}

.fm-btn.play {
  color: #9fc0f5;
}

.fm-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.pos {
  margin-left: 8px;
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
  color: var(--ws-muted);
}

.frame-list {
  flex: 1;
  min-height: 0;
  display: flex;
  align-items: center;
  gap: 4px;
  overflow-x: auto;
  overflow-y: hidden;
  padding-bottom: 2px;
  scrollbar-width: thin;
  scrollbar-color: var(--ws-border) transparent;
}

.frame-list::-webkit-scrollbar {
  height: 8px;
}

.frame-list::-webkit-scrollbar-track {
  background: transparent;
}

.frame-list::-webkit-scrollbar-thumb {
  border: 2px solid transparent;
  border-radius: 4px;
  background: var(--ws-border);
  background-clip: padding-box;
}

.frame-list::-webkit-scrollbar-thumb:hover {
  background: #3b4a5f;
  background-clip: padding-box;
}

.frame-btn {
  flex: none;
  min-width: 34px;
  height: 24px;
  padding: 0 8px;
  border: 1px solid var(--ws-border);
  border-radius: 4px;
  background: var(--ws-panel-2);
  color: var(--ws-muted);
  font-size: 11px;
  cursor: pointer;
}

.frame-btn:hover {
  border-color: var(--ws-accent);
  color: var(--ws-text);
}

.frame-btn.key {
  color: #e6c07a;
}

.frame-btn.active {
  border-color: var(--ws-accent);
  background: var(--ws-accent);
  color: #fff;
}

.empty {
  font-size: 12px;
  color: var(--ws-muted);
}
</style>
