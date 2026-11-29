<template>
  <div class="prop-dock" :class="{ open, dragging }" :style="{ width: open ? panelWidth + 'px' : '0px' }">
    <div class="prop-clip">
      <div class="prop-body" :style="{ width: panelWidth + 'px' }">
        <slot />
      </div>
    </div>

    <div class="prop-splitter" :class="{ open }" @pointerdown="startResize">
      <button
        class="prop-toggle"
        :class="{ open }"
        type="button"
        :title="open ? '收起属性栏' : '展开属性栏'"
        @pointerdown.stop
        @click.stop="open = !open"
      >
        <svg viewBox="0 0 8 12" width="8" height="12" aria-hidden="true">
          <path
            d="M2 1.5 6.5 6 2 10.5"
            fill="none"
            stroke="currentColor"
            stroke-width="1.6"
            stroke-linecap="round"
            stroke-linejoin="round"
          />
        </svg>
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'

const MIN_W = 220
const MAX_W = 460

const open = defineModel<boolean>('open', { default: false })
const panelWidth = ref(MAX_W)
const dragging = ref(false)

function clampWidth(value: number): number {
  const max = Math.min(MAX_W, Math.max(MIN_W, window.innerWidth * 0.6))
  return Math.round(Math.min(max, Math.max(MIN_W, value)))
}

watch(open, (value) => {
  if (value) panelWidth.value = clampWidth(MAX_W)
})

function startResize(event: PointerEvent) {
  if (!open.value || event.button !== 0) return
  event.preventDefault()
  const startX = event.clientX
  const startWidth = panelWidth.value
  dragging.value = true
  const previousSelect = document.body.style.userSelect
  document.body.style.userSelect = 'none'
  const move = (e: PointerEvent) => {
    panelWidth.value = clampWidth(startWidth + (startX - e.clientX))
  }
  const stop = () => {
    dragging.value = false
    document.body.style.userSelect = previousSelect
    window.removeEventListener('pointermove', move)
    window.removeEventListener('pointerup', stop)
    window.removeEventListener('pointercancel', stop)
  }
  window.addEventListener('pointermove', move)
  window.addEventListener('pointerup', stop)
  window.addEventListener('pointercancel', stop)
}
</script>

<style scoped>
.prop-dock {
  position: relative;
  flex: none;
  height: 100%;
  background: var(--ws-panel);
  transition: width 0.22s ease;
}

.prop-dock.dragging {
  transition: none;
}

.prop-clip {
  position: absolute;
  inset: 0;
  overflow: hidden;
}

.prop-body {
  position: absolute;
  right: 0;
  top: 0;
  bottom: 0;
  display: flex;
  flex-direction: column;
  min-height: 0;
  background: var(--ws-panel);
  border-left: 1px solid var(--ws-border);
}

.prop-dock.open {
  box-shadow: -4px 0 18px rgba(0, 0, 0, 0.4);
}

.prop-splitter {
  position: absolute;
  top: 0;
  bottom: 0;
  left: -6px;
  width: 12px;
  z-index: 2;
  cursor: default;
  touch-action: none;
}

.prop-splitter.open {
  cursor: col-resize;
}

.prop-splitter::before {
  content: '';
  position: absolute;
  left: 50%;
  top: 0;
  bottom: 0;
  width: 1px;
  background: var(--ws-border);
}

.prop-splitter.open:hover::before {
  background: var(--ws-accent);
}

.prop-toggle {
  position: absolute;
  left: 50%;
  top: 50%;
  transform: translate(-50%, -50%);
  display: flex;
  align-items: center;
  justify-content: center;
  width: 16px;
  height: 44px;
  padding: 0;
  border: 1px solid #33415a;
  border-radius: 999px;
  background: linear-gradient(90deg, rgba(30, 40, 55, 0.96), rgba(16, 22, 31, 0.96));
  box-shadow: 0 2px 6px rgba(0, 0, 0, 0.45);
  color: #8fa3bf;
  cursor: pointer;
  transition: border-color 0.15s, color 0.15s, background 0.15s, box-shadow 0.15s;
}

.prop-toggle svg {
  display: block;
  transition: transform 0.18s ease;
  transform: rotate(180deg);
}

.prop-toggle.open svg {
  transform: rotate(0deg);
}

.prop-splitter:not(.open) .prop-toggle {
  left: calc(50% - 14px);
  border-color: #2f6fed;
  color: #9cc0ff;
}

.prop-toggle:hover {
  border-color: #2f6fed;
  background: linear-gradient(180deg, rgba(38, 54, 78, 0.98), rgba(22, 31, 44, 0.98));
  color: #dce8ff;
  box-shadow: 0 2px 12px rgba(47, 111, 237, 0.4);
}

.prop-toggle:active {
  transform: translate(-50%, -50%) scale(0.94);
}
</style>
