<template>
  <div class="camera-dock" :class="{ open, dragging }" :style="{ width: open ? panelWidth + 'px' : '0px' }">
    <div class="cam-clip">
      <div class="cam-body" :style="{ width: panelWidth + 'px' }">
        <div class="panel-title">
          <span>相机视图</span>
          <span class="count">{{ views.length }}</span>
        </div>
        <div class="cam-list">
          <div v-for="view in views" :key="view.cameraId" class="cam-card">
            <div class="cam-head">
              <span class="cam-name" :title="view.name">{{ view.name }}</span>
              <span class="calib" :class="{ ok: view.calibrated }">{{ view.calibrated ? '标定' : '未标定' }}</span>
            </div>
            <div class="shot" :style="{ width: thumbSize(view).width + 'px', height: thumbSize(view).height + 'px' }">
              <img
                v-if="view.image && urls[view.image.id]"
                :src="urls[view.image.id]"
                :alt="view.name"
                draggable="false"
                @load="onImageLoad(view, $event)"
              />
              <div v-else-if="!view.image" class="placeholder">本帧无图像</div>
              <div v-else-if="failedIds[view.image.id]" class="placeholder">加载失败</div>
              <div v-else class="placeholder">加载中…</div>
              <svg
                v-if="view.image && urls[view.image.id] && view.calibrated"
                class="overlay"
                :viewBox="`0 0 ${thumbSize(view).imgW} ${thumbSize(view).imgH}`"
                preserveAspectRatio="none"
              >
                <rect :width="thumbSize(view).imgW" :height="thumbSize(view).imgH" fill="transparent" />
                <line
                  v-for="(edge, i) in edgesOf(view)"
                  :key="i"
                  :x1="edge.a[0]"
                  :y1="edge.a[1]"
                  :x2="edge.b[0]"
                  :y2="edge.b[1]"
                  :stroke="edge.color"
                  :stroke-width="edge.selected ? 2.6 : 1.3"
                  vector-effect="non-scaling-stroke"
                  pointer-events="none"
                />
              </svg>
            </div>
          </div>
          <div v-if="!views.length" class="empty">{{ hasCameras ? '本帧无相机图像' : '当前序列无相机' }}</div>
        </div>
      </div>
    </div>

    <div class="cam-splitter" :class="{ open }" @pointerdown="startResize">
      <button
        class="cam-toggle"
        :class="{ open }"
        type="button"
        :title="open ? '收起相机图' : '展开相机图'"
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
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { cameraApi } from '@/api'
import { colorOf } from '@/utils/format'
import { projectBox, type Point2 } from '@/utils/projection'
import type { Annotation, CameraFrameView, LabelClass } from '@/types'

const props = defineProps<{
  views: CameraFrameView[]
  annotations: Annotation[]
  labels: LabelClass[]
  selectedId: string | null
  hasCameras?: boolean
}>()

const MIN_W = 180
const MAX_W = 720
const DEFAULT_W = 300
const CACHE_LIMIT = 48

const open = ref(false)
const panelWidth = ref(DEFAULT_W)
const dragging = ref(false)

const urls = reactive<Record<string, string>>({})
const sizes = reactive<Record<string, { width: number; height: number }>>({})
const loadingIds = reactive<Record<string, boolean>>({})
const failedIds = reactive<Record<string, boolean>>({})
const cache = new Map<string, string>()

const viewKey = computed(() => props.views
  .map((v) => `${v.cameraId}:${v.image?.id ?? ''}:${v.image?.updatedAt ?? ''}`)
  .join('|'))

watch(viewKey, () => { if (open.value) void ensureImages() })
watch(open, (value) => { if (value) void ensureImages() })

async function ensureImages() {
  for (const view of props.views) {
    const image = view.image
    if (!image || loadingIds[image.id]) continue
    const signature = image.updatedAt || ''
    if (cache.get(image.id) === signature && urls[image.id]) continue
    loadingIds[image.id] = true
    failedIds[image.id] = false
    try {
      const blob = await cameraApi.imageBlob(image.id)
      if (urls[image.id]) URL.revokeObjectURL(urls[image.id])
      urls[image.id] = URL.createObjectURL(blob)
      remember(image.id, signature)
    } catch {
      failedIds[image.id] = true
    } finally {
      delete loadingIds[image.id]
    }
  }
}

function remember(id: string, signature: string) {
  cache.delete(id)
  cache.set(id, signature)
  while (cache.size > CACHE_LIMIT) {
    const oldest = cache.keys().next().value as string | undefined
    if (oldest == null) break
    cache.delete(oldest)
    const url = urls[oldest]
    if (url) {
      URL.revokeObjectURL(url)
      delete urls[oldest]
    }
  }
}

function onImageLoad(view: CameraFrameView, event: Event) {
  const image = view.image
  const img = event.target as HTMLImageElement | null
  if (!image || !img || !img.naturalWidth || !img.naturalHeight) return
  sizes[image.id] = { width: img.naturalWidth, height: img.naturalHeight }
}

function baseSize(view: CameraFrameView): [number, number] {
  const image = view.image
  if (image) {
    const measured = sizes[image.id]
    if (measured) return [measured.width, measured.height]
    if (image.width && image.height) return [image.width, image.height]
  }
  if (view.imageWidth && view.imageHeight) return [view.imageWidth, view.imageHeight]
  return [16, 9]
}

function fit(view: CameraFrameView, maxW: number, maxH: number) {
  const [imgW, imgH] = baseSize(view)
  const scale = Math.min(maxW / imgW, maxH / imgH)
  return {
    width: Math.max(1, Math.round(imgW * scale)),
    height: Math.max(1, Math.round(imgH * scale)),
    imgW,
    imgH
  }
}

function thumbSize(view: CameraFrameView) {
  const avail = Math.max(120, panelWidth.value - 28)
  return fit(view, avail, Math.max(80, Math.round(avail * 0.75)))
}

function clampWidth(value: number): number {
  const max = Math.min(MAX_W, Math.max(MIN_W, window.innerWidth * 0.6))
  return Math.round(Math.min(max, Math.max(MIN_W, value)))
}

function startResize(event: PointerEvent) {
  if (!open.value || event.button !== 0) return
  event.preventDefault()
  const startX = event.clientX
  const startWidth = panelWidth.value
  dragging.value = true
  const previousSelect = document.body.style.userSelect
  document.body.style.userSelect = 'none'
  const move = (e: PointerEvent) => {
    panelWidth.value = clampWidth(startWidth + (e.clientX - startX))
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

interface DrawnBox {
  id: string
  color: string
  selected: boolean
  edges: Array<{ a: Point2; b: Point2 }>
}

function boxesOf(view: CameraFrameView): DrawnBox[] {
  if (!view.calibrated) return []
  const result: DrawnBox[] = []
  for (const annotation of props.annotations) {
    const projected = projectBox(annotation.data, view)
    if (!projected || !projected.visible) continue
    const label = props.labels.find((l) => l.id === annotation.labelClassId)
    result.push({
      id: annotation.id,
      color: colorOf(label?.resolvedColor ?? label?.color ?? annotation.labelColor),
      selected: annotation.id === props.selectedId,
      edges: projected.edges
    })
  }
  return result
}

function edgesOf(view: CameraFrameView) {
  return boxesOf(view).flatMap((box) => box.edges.map((edge) => ({ ...edge, color: box.color, selected: box.selected })))
}

onBeforeUnmount(() => {
  for (const url of Object.values(urls)) URL.revokeObjectURL(url)
  cache.clear()
})
</script>

<style scoped>
.camera-dock {
  position: relative;
  flex: none;
  height: 100%;
  background: var(--ws-panel);
  transition: width 0.22s ease;
}

.camera-dock.open {
  box-shadow: 4px 0 18px rgba(0, 0, 0, 0.4);
}

.camera-dock.dragging {
  transition: none;
}

.cam-clip {
  position: absolute;
  inset: 0;
  overflow: hidden;
}

.cam-body {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  display: flex;
  flex-direction: column;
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

.cam-list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 8px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  scrollbar-width: thin;
  scrollbar-color: var(--ws-border) transparent;
}

.cam-list::-webkit-scrollbar {
  width: 8px;
  height: 8px;
}

.cam-list::-webkit-scrollbar-track {
  background: transparent;
}

.cam-list::-webkit-scrollbar-thumb {
  border: 2px solid transparent;
  border-radius: 4px;
  background: var(--ws-border);
  background-clip: padding-box;
}

.cam-list::-webkit-scrollbar-thumb:hover {
  background: #3b4a5f;
  background-clip: padding-box;
}

.cam-card {
  padding: 5px;
  border: 1px solid var(--ws-border);
  border-radius: 5px;
  background: var(--ws-panel-2);
}

.cam-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 4px;
  margin-bottom: 4px;
  font-size: 11px;
}

.cam-name {
  color: var(--ws-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.calib {
  flex: none;
  padding: 0 4px;
  border-radius: 3px;
  background: #3a3f47;
  color: #c0c6cf;
  font-size: 10px;
}

.calib.ok {
  background: #23452c;
  color: #8bd69c;
}

.shot {
  position: relative;
  overflow: hidden;
  margin: 0 auto;
  background: #0b0f14;
  border-radius: 3px;
}

.shot img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: fill;
  user-select: none;
  pointer-events: none;
}

.overlay {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}

.placeholder {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  color: var(--ws-muted);
}

.empty {
  padding: 18px 8px;
  text-align: center;
  font-size: 12px;
  color: var(--ws-muted);
}

.cam-splitter {
  position: absolute;
  top: 0;
  bottom: 0;
  right: -6px;
  width: 12px;
  z-index: 2;
  cursor: default;
  touch-action: none;
}

.cam-splitter.open {
  cursor: col-resize;
}

.cam-splitter::before {
  content: '';
  position: absolute;
  left: 50%;
  top: 0;
  bottom: 0;
  width: 1px;
  background: var(--ws-border);
}

.cam-splitter.open:hover::before {
  background: var(--ws-accent);
}

.cam-toggle {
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

.cam-toggle svg {
  display: block;
  transition: transform 0.18s ease;
}

.cam-toggle.open svg {
  transform: rotate(180deg);
}

.cam-splitter:not(.open) .cam-toggle {
  left: calc(50% + 8px);
  border-color: #2f6fed;
  color: #9cc0ff;
}

.cam-toggle:hover {
  border-color: #2f6fed;
  background: linear-gradient(90deg, rgba(38, 54, 78, 0.98), rgba(22, 31, 44, 0.98));
  color: #dce8ff;
  box-shadow: 0 2px 12px rgba(47, 111, 237, 0.4);
}

.cam-toggle:active {
  transform: translate(-50%, -50%) scale(0.94);
}
</style>
