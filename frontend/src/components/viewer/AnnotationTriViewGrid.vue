<template>
  <div ref="gridEl" class="anno-grid">
    <div class="grid-head">
      <span>当前帧号：<b>{{ frameNo ?? '-' }}</b></span>
      <span class="head-sep" />
      <span>当前选择：<b>{{ selectedTitle }}</b></span>
      <span class="head-count">共 {{ annotations.length }} 个标注</span>
    </div>

    <div v-if="!annotations.length" class="grid-empty">当前帧没有标注</div>
    <div v-else class="grid-scroll">
      <div
        v-for="(a, i) in sortedAnnotations"
        :key="a.id"
        class="anno-row"
        :class="{ selected: a.id === selectedId }"
        :data-id="a.id"
        @click="emit('select', a.id)"
      >
        <div class="row-head">
          <span class="row-label">{{ labelName(a) }}</span>
          <span v-if="manualId(a)" class="row-id">ID {{ manualId(a) }}</span>
        </div>
        <div class="row-views">
          <div v-for="view in VIEWS" :key="view.key" class="view-tile">
            <div class="tile-head">
              <span class="tile-title">{{ view.title }}</span>
              <span class="tile-meta">{{ metaFor(a, view.key) }}</span>
            </div>
            <canvas
              :ref="(el) => setCanvas(el, a.id, view.key)"
              class="tile-canvas"
              :style="{ touchAction: a.id === selectedId ? 'none' : 'auto' }"
              @wheel="onTileWheel($event, a.id)"
              @pointerdown="onTilePointerDown($event, a, view.key)"
              @pointermove="onTilePointerMove($event, a, view.key)"
              @pointerup="onTilePointerUp($event)"
              @pointercancel="onTilePointerUp($event)"
              @pointerleave="onTilePointerLeave($event)"
            />
          </div>
        </div>
        <div class="row-index" :class="{ on: a.id === selectedId }">{{ i + 1 }}</div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Color, Euler, Matrix4 } from 'three'
import { fileApi } from '@/api'
import { parseCloud, type CloudBuffers } from '@/utils/cloud'
import type { Annotation, BoxData, CloudMeta, LabelClass } from '@/types'

type ColorMode = 'white' | 'ground' | 'intensity' | 'height' | 'rgb'

const props = defineProps<{
  annotations: Annotation[]
  labels: LabelClass[]
  selectedId: string | null
  frameNo: number | null
  meta: CloudMeta | null
  colorMode: ColorMode
  readOnly: boolean
  showArrow: boolean
  arrowColor: string
  arrowLength: number
  arrowWidth: number
  arrowPosition: 'center' | 'front'
}>()

const emit = defineEmits<{
  (e: 'select', id: string): void
  (e: 'change', id: string, data: BoxData): void
}>()

const VIEWS = [
  { key: 'top', title: '俯视图' },
  { key: 'side', title: '侧视图' },
  { key: 'rear', title: '后视图' }
] as const

type ViewKey = (typeof VIEWS)[number]['key']

const BOX_COLOR = '#ffcc00'

const MAX_SAMPLE_POINTS = 200000
const PALETTE_SIZE = 64
const ZOOM_MIN = 0.6
const ZOOM_MAX = 2
const EDGE_HIT_PX = 8
const CORNER_HIT_PX = 12
const DIR_HANDLE_OFFSET = 22
const DIR_HANDLE_HIT_PX = 14
const MIN_SIZE = 0.1

const gridEl = ref<HTMLElement | null>(null)
const zoomById = new Map<string, number>()
const draftData = ref<Record<string, BoxData>>({})

const cloud = ref<CloudBuffers | null>(null)
let pointColors: Uint8Array | null = null
let loadToken = 0
const cloudCache = new Map<string, CloudBuffers>()
let localBuffer = new Float32Array(0)
let indexBuffer = new Int32Array(0)
let overlayCanvas: HTMLCanvasElement | null = null
let overlayCtx: CanvasRenderingContext2D | null = null
let pointImage: ImageData | null = null

function makePalette(kind: 'height' | 'ground'): Uint8Array {
  const out = new Uint8Array(PALETTE_SIZE * 3)
  const color = new Color()
  for (let i = 0; i < PALETTE_SIZE; i++) {
    const t = i / (PALETTE_SIZE - 1)
    if (kind === 'height') color.setHSL(0.66 * (1 - t), 0.9, 0.55)
    else color.setHSL(0.6 - 0.53 * t, 0.85, 0.55)
    out[i * 3] = Math.round(color.r * 255)
    out[i * 3 + 1] = Math.round(color.g * 255)
    out[i * 3 + 2] = Math.round(color.b * 255)
  }
  return out
}

const HEIGHT_PALETTE = makePalette('height')
const GROUND_PALETTE = makePalette('ground')

function copyPalette(out: Uint8Array, offset: number, palette: Uint8Array, t: number) {
  const idx = Math.max(0, Math.min(PALETTE_SIZE - 1, Math.round(t * (PALETTE_SIZE - 1))))
  out[offset] = palette[idx * 3]
  out[offset + 1] = palette[idx * 3 + 1]
  out[offset + 2] = palette[idx * 3 + 2]
}

function buildPointColors() {
  pointColors = null
  const data = cloud.value
  const meta = props.meta
  if (!data || !meta) return
  const rgb = new Uint8Array(data.count * 3)
  const minZ = meta.bbox.min[2]
  const maxZ = meta.bbox.max[2]
  const zRange = Math.max(0.001, maxZ - minZ)
  const groundZ = minZ <= 0 && maxZ >= 0 ? 0 : minZ
  let iMin = 0
  let iMax = 1
  if (data.intensity) {
    iMin = Number.POSITIVE_INFINITY
    iMax = Number.NEGATIVE_INFINITY
    for (let i = 0; i < data.count; i++) {
      const v = data.intensity[i]
      if (v < iMin) iMin = v
      if (v > iMax) iMax = v
    }
    if (!Number.isFinite(iMin) || !Number.isFinite(iMax)) {
      iMin = 0
      iMax = 1
    }
  }
  const iRange = Math.max(0.0001, iMax - iMin)
  const mode = props.colorMode
  for (let i = 0; i < data.count; i++) {
    const o = i * 3
    if (mode === 'white') {
      rgb[o] = 219
      rgb[o + 1] = 224
      rgb[o + 2] = 235
    } else if (mode === 'rgb' && data.rgb) {
      rgb[o] = data.rgb[o]
      rgb[o + 1] = data.rgb[o + 1]
      rgb[o + 2] = data.rgb[o + 2]
    } else if (mode === 'intensity' && data.intensity) {
      copyPalette(rgb, o, HEIGHT_PALETTE, (data.intensity[i] - iMin) / iRange)
    } else if (mode === 'ground') {
      copyPalette(rgb, o, GROUND_PALETTE, (data.positions[o + 2] - groundZ) / 3)
    } else {
      copyPalette(rgb, o, HEIGHT_PALETTE, (data.positions[o + 2] - minZ) / zRange)
    }
  }
  pointColors = rgb
}

async function loadCloud(meta: CloudMeta | null) {
  const token = ++loadToken
  zoomById.clear()
  cloud.value = null
  pointColors = null
  if (!meta) {
    nextTick(drawAll)
    return
  }
  const cached = cloudCache.get(meta.fileId)
  if (cached) {
    cloud.value = cached
    buildPointColors()
    nextTick(drawAll)
    return
  }
  try {
    const levelName = meta.levels.find((l) => l.name === 'preview') ? 'preview' : (meta.levels[0]?.name || 'full')
    const buffer = await fileApi.points(meta.fileId, levelName)
    if (token !== loadToken) return
    const parsed = parseCloud(buffer, meta, levelName)
    if (cloudCache.size >= 8) {
      const oldest = cloudCache.keys().next().value
      if (oldest) cloudCache.delete(oldest)
    }
    cloudCache.set(meta.fileId, parsed)
    cloud.value = parsed
    buildPointColors()
  } catch {
    // keep drawing boxes when the cloud is unavailable
  }
  if (token === loadToken) nextTick(drawAll)
}

const labelMap = computed(() => new Map(props.labels.map((l) => [l.id, l])))

function labelName(a: Annotation): string {
  const label = labelMap.value.get(a.labelClassId)
  return a.labelDisplayPath || label?.displayPath || label?.name || '未知类别'
}

function manualId(a: Annotation): string {
  return typeof a.data?.trackId === 'string' ? a.data.trackId.trim() : ''
}

function idSortValue(a: Annotation): number | null {
  const id = manualId(a)
  if (!id) return null
  const value = Number(id)
  return Number.isFinite(value) ? value : null
}

const sortedAnnotations = computed(() => {
  return props.annotations
    .map((a, index) => ({ a, index, id: idSortValue(a) }))
    .sort((p, q) => {
      if (p.id == null && q.id == null) return p.index - q.index
      if (p.id == null) return 1
      if (q.id == null) return -1
      if (p.id !== q.id) return p.id - q.id
      return p.index - q.index
    })
    .map((item) => item.a)
})

const selected = computed(() => props.annotations.find((a) => a.id === props.selectedId) || null)
const selectedTitle = computed(() => {
  const a = selected.value
  if (!a) return '无'
  const id = manualId(a)
  return `${labelName(a)}${id ? ` · ID ${id}` : ''}`
})

function num(value: unknown, fallback = 0): number {
  const n = Number(value)
  return Number.isFinite(n) ? n : fallback
}

function effData(a: Annotation): BoxData {
  return draftData.value[a.id] ?? a.data
}

function sizeOf(a: Annotation): [number, number, number] {
  const size = effData(a)?.size
  return [num(size?.[0], 1), num(size?.[1], 1), num(size?.[2], 1)]
}

function vector(value: unknown, fallback: [number, number, number]): [number, number, number] {
  if (Array.isArray(value) && value.length >= 3) return [num(value[0]), num(value[1]), num(value[2])]
  return fallback
}

function rotationForData(data: BoxData | undefined): Float32Array | null {
  const roll = num(data?.roll)
  const pitch = num(data?.pitch)
  const yaw = num(data?.yaw)
  if (!roll && !pitch && !yaw) return null
  const matrix = new Matrix4().makeRotationFromEuler(new Euler(roll, pitch, yaw, 'ZYX'))
  const out = new Float32Array(16)
  out.set(matrix.elements)
  return out
}

function rotationElements(a: Annotation): Float32Array | null {
  return rotationForData(effData(a))
}

function cloneBoxData(data: BoxData): BoxData {
  return JSON.parse(JSON.stringify(data)) as BoxData
}

function fmtDim(value: unknown): string {
  const n = Number(value)
  return Number.isFinite(n) && n > 0 ? `${n.toFixed(1)}m` : '—'
}

function metaFor(a: Annotation, key: ViewKey): string {
  const size = effData(a)?.size
  if (key === 'top') return `宽${fmtDim(size?.[0])} 长${fmtDim(size?.[1])}`
  if (key === 'side') return `宽${fmtDim(size?.[0])} 高${fmtDim(size?.[2])}`
  return `长${fmtDim(size?.[1])} 高${fmtDim(size?.[2])}`
}

const tileRefs = new Map<string, HTMLCanvasElement>()

function setCanvas(el: unknown, id: string, key: string) {
  const cacheKey = `${id}:${key}`
  if (el instanceof HTMLCanvasElement) tileRefs.set(cacheKey, el)
  else tileRefs.delete(cacheKey)
}

function drawPoints(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  dpr: number,
  key: ViewKey,
  size: [number, number, number],
  pxPerWorld: number,
  sampleCount: number
) {
  if (!sampleCount || !pointColors || !cloud.value) return
  const bw = Math.round(w * dpr)
  const bh = Math.round(h * dpr)
  if (!pointImage || pointImage.width !== bw || pointImage.height !== bh) {
    pointImage = new ImageData(bw, bh)
  } else {
    pointImage.data.fill(0)
  }
  if (!overlayCanvas) {
    overlayCanvas = document.createElement('canvas')
    overlayCtx = overlayCanvas.getContext('2d')
  }
  if (!overlayCanvas || !overlayCtx) return
  if (overlayCanvas.width !== bw) overlayCanvas.width = bw
  if (overlayCanvas.height !== bh) overlayCanvas.height = bh

  const data = pointImage.data
  const colors = pointColors
  const local = localBuffer
  const index = indexBuffer
  const ppw = pxPerWorld * dpr
  const cx = bw / 2
  const cy = bh / 2
  const footprint = Math.max(1, Math.round(dpr))
  const topClip = (size[2] + 0.8) / 2
  const sideClip = size[1] * 0.6
  const rearClip = size[0] * 0.6

  for (let k = 0; k < sampleCount; k++) {
    const lx = local[k * 3]
    const ly = local[k * 3 + 1]
    const lz = local[k * 3 + 2]
    let u: number
    let v: number
    if (key === 'top') {
      if (Math.abs(lz) > topClip) continue
      u = -ly
      v = lx
    } else if (key === 'side') {
      if (Math.abs(ly) > sideClip) continue
      u = lx
      v = lz
    } else {
      if (Math.abs(lx) > rearClip) continue
      u = -ly
      v = lz
    }
    const px = Math.round(cx + u * ppw)
    const py = Math.round(cy - v * ppw)
    if (px < 0 || px >= bw || py < 0 || py >= bh) continue
    const si = index[k] * 3
    const r = colors[si]
    const g = colors[si + 1]
    const b = colors[si + 2]
    for (let oy = 0; oy < footprint; oy++) {
      const yy = py + oy
      if (yy >= bh) break
      const row = yy * bw
      for (let ox = 0; ox < footprint; ox++) {
        const xx = px + ox
        if (xx >= bw) break
        const o = (row + xx) * 4
        data[o] = r
        data[o + 1] = g
        data[o + 2] = b
        data[o + 3] = 255
      }
    }
  }

  overlayCtx.putImageData(pointImage, 0, 0)
  ctx.drawImage(overlayCanvas, 0, 0, w, h)
}

function drawOrientationArrow(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  key: ViewKey,
  size: [number, number, number],
  pxPerWorld: number
) {
  if (!props.showArrow) return
  const color = props.arrowColor || BOX_COLOR
  const cx = w / 2
  const cy = h / 2
  const origin = (props.arrowPosition === 'front' ? size[0] / 2 : 0) * pxPerWorld
  const length = Math.max(0.1, props.arrowLength) * pxPerWorld
  const lineWidth = Math.min(5, Math.max(1.4, props.arrowWidth * pxPerWorld))
  const head = Math.max(4, lineWidth * 2.6)
  ctx.strokeStyle = color
  ctx.fillStyle = color
  ctx.lineWidth = lineWidth
  ctx.lineCap = 'round'
  if (key === 'top') {
    // 局部 +X（朝向）在俯视图里指向屏幕上方
    const start = cy - origin
    const end = Math.max(4, start - length)
    if (start - end < 2) return
    ctx.beginPath()
    ctx.moveTo(cx, start)
    ctx.lineTo(cx, end + head * 0.6)
    ctx.stroke()
    ctx.beginPath()
    ctx.moveTo(cx, end)
    ctx.lineTo(cx - head * 0.6, end + head)
    ctx.lineTo(cx + head * 0.6, end + head)
    ctx.closePath()
    ctx.fill()
  } else if (key === 'side') {
    // 局部 +X（朝向）在侧视图里指向屏幕右方
    const start = cx + origin
    const end = Math.min(w - 4, start + length)
    if (end - start < 2) return
    ctx.beginPath()
    ctx.moveTo(start, cy)
    ctx.lineTo(end - head * 0.6, cy)
    ctx.stroke()
    ctx.beginPath()
    ctx.moveTo(end, cy)
    ctx.lineTo(end - head, cy - head * 0.6)
    ctx.lineTo(end - head, cy + head * 0.6)
    ctx.closePath()
    ctx.fill()
  } else {
    // 后视图沿朝向轴观察，箭头投影为一个点
    ctx.beginPath()
    ctx.arc(cx, cy, Math.max(2, head * 0.55), 0, Math.PI * 2)
    ctx.fill()
  }
}

function drawTile(
  canvas: HTMLCanvasElement,
  a: Annotation,
  key: ViewKey,
  size: [number, number, number],
  pxPerWorld: number,
  sampleCount: number
) {
  const w = canvas.clientWidth
  const h = canvas.clientHeight
  if (!w || !h) return
  const dpr = Math.min(window.devicePixelRatio || 1, 2)
  const bw = Math.round(w * dpr)
  const bh = Math.round(h * dpr)
  if (canvas.width !== bw || canvas.height !== bh) {
    canvas.width = bw
    canvas.height = bh
  }
  const ctx = canvas.getContext('2d')
  if (!ctx) return
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
  ctx.clearRect(0, 0, w, h)
  ctx.fillStyle = '#04070b'
  ctx.fillRect(0, 0, w, h)

  ctx.strokeStyle = 'rgba(255, 255, 255, 0.045)'
  ctx.lineWidth = 1
  const step = 24
  ctx.beginPath()
  for (let x = step; x < w; x += step) {
    ctx.moveTo(x + 0.5, 0)
    ctx.lineTo(x + 0.5, h)
  }
  for (let y = step; y < h; y += step) {
    ctx.moveTo(0, y + 0.5)
    ctx.lineTo(w, y + 0.5)
  }
  ctx.stroke()

  drawPoints(ctx, w, h, dpr, key, size, pxPerWorld, sampleCount)

  const horiz = key === 'top' ? size[1] : key === 'side' ? size[0] : size[1]
  const vert = key === 'top' ? size[0] : size[2]
  const rectW = horiz * pxPerWorld
  const rectH = vert * pxPerWorld
  const x0 = (w - rectW) / 2
  const y0 = (h - rectH) / 2

  ctx.strokeStyle = BOX_COLOR
  ctx.lineWidth = 1.4
  ctx.strokeRect(x0 + 0.5, y0 + 0.5, rectW, rectH)

  drawOrientationArrow(ctx, w, h, key, size, pxPerWorld)

  if (a.id !== props.selectedId || props.readOnly) return
  const corners: Array<[number, number]> = [
    [x0, y0],
    [x0 + rectW, y0],
    [x0 + rectW, y0 + rectH],
    [x0, y0 + rectH]
  ]
  const edges: Array<[number, number]> = [
    [x0 + rectW / 2, y0],
    [x0 + rectW, y0 + rectH / 2],
    [x0 + rectW / 2, y0 + rectH],
    [x0, y0 + rectH / 2]
  ]
  ctx.fillStyle = 'rgba(17,22,29,0.85)'
  ctx.strokeStyle = BOX_COLOR
  ctx.lineWidth = 1.2
  for (const [px, py] of corners) {
    ctx.fillRect(px - 4, py - 4, 8, 8)
    ctx.strokeRect(px - 3.5, py - 3.5, 8, 8)
  }
  ctx.fillStyle = BOX_COLOR
  ctx.globalAlpha = 0.7
  for (const [px, py] of edges) {
    ctx.fillRect(px - 3, py - 3, 6, 6)
  }
  ctx.globalAlpha = 1
  if (key === 'top') drawDirectionHandle(ctx, w, y0)
}

function directionHandleAt(w: number, y0: number) {
  return { x: w / 2, y: Math.max(12, y0 - DIR_HANDLE_OFFSET) }
}

function drawDirectionHandle(ctx: CanvasRenderingContext2D, w: number, y0: number) {
  const handle = directionHandleAt(w, y0)
  ctx.strokeStyle = BOX_COLOR
  ctx.lineWidth = 1
  ctx.setLineDash([3, 2])
  ctx.beginPath()
  ctx.moveTo(handle.x, y0)
  ctx.lineTo(handle.x, handle.y)
  ctx.stroke()
  ctx.setLineDash([])
  ctx.fillStyle = BOX_COLOR
  ctx.beginPath()
  ctx.arc(handle.x, handle.y, 4.5, 0, Math.PI * 2)
  ctx.fill()
}

function commonScaleFor(a: Annotation, w: number, h: number): number {
  const size = sizeOf(a)
  const zoom = zoomById.get(a.id) ?? 1
  // Same world-units-per-pixel ratio across the three views, matching the
  // 3D annotation panes so length/width/height stay comparable.
  return Math.max(
    (1.5 * size[1]) / w, (1.5 * size[0]) / h,
    (1.5 * size[0]) / w, (1.5 * size[2]) / h,
    (1.5 * size[1]) / w, (1.5 * size[2]) / h
  ) * zoom
}

function drawRow(a: Annotation, views: Map<ViewKey, HTMLCanvasElement>) {
  const size = sizeOf(a)
  const ref = views.get('top') || views.get('side') || views.get('rear')
  if (!ref) return
  const w = ref.clientWidth
  const h = ref.clientHeight
  if (!w || !h) return
  const pxPerWorld = 1 / Math.max(0.000001, commonScaleFor(a, w, h))

  const data = cloud.value
  const center = vector(effData(a)?.center, [0, 0, 0])
  const rot = rotationElements(a)
  let sampleCount = 0
  if (data) {
    const stride = data.count > MAX_SAMPLE_POINTS ? Math.ceil(data.count / MAX_SAMPLE_POINTS) : 1
    sampleCount = Math.ceil(data.count / stride)
    if (localBuffer.length < sampleCount * 3) localBuffer = new Float32Array(sampleCount * 3)
    if (indexBuffer.length < sampleCount) indexBuffer = new Int32Array(sampleCount)
    const local = localBuffer
    let k = 0
    for (let i = 0; i < data.count; i += stride) {
      const dx = data.positions[i * 3] - center[0]
      const dy = data.positions[i * 3 + 1] - center[1]
      const dz = data.positions[i * 3 + 2] - center[2]
      if (rot) {
        local[k * 3] = rot[0] * dx + rot[1] * dy + rot[2] * dz
        local[k * 3 + 1] = rot[4] * dx + rot[5] * dy + rot[6] * dz
        local[k * 3 + 2] = rot[8] * dx + rot[9] * dy + rot[10] * dz
      } else {
        local[k * 3] = dx
        local[k * 3 + 1] = dy
        local[k * 3 + 2] = dz
      }
      indexBuffer[k] = i
      k++
    }
    sampleCount = k
  }

  for (const view of VIEWS) {
    const canvas = views.get(view.key)
    if (canvas) drawTile(canvas, a, view.key, size, pxPerWorld, sampleCount)
  }
}

function drawAll() {
  const byId = new Map(props.annotations.map((a) => [a.id, a]))
  const grouped = new Map<string, Map<ViewKey, HTMLCanvasElement>>()
  for (const [key, canvas] of tileRefs) {
    if (!canvas.isConnected) {
      tileRefs.delete(key)
      continue
    }
    const sep = key.lastIndexOf(':')
    const id = key.slice(0, sep)
    const viewKey = key.slice(sep + 1) as ViewKey
    if (!byId.has(id)) continue
    let group = grouped.get(id)
    if (!group) {
      group = new Map()
      grouped.set(id, group)
    }
    group.set(viewKey, canvas)
  }
  for (const [id, views] of grouped) {
    const annotation = byId.get(id)
    if (annotation) drawRow(annotation, views)
  }
}

watch(
  () => props.annotations,
  () => nextTick(drawAll),
  { deep: true, immediate: true }
)

watch(
  () => props.selectedId,
  (id) => {
    if (id) zoomById.delete(id)
    nextTick(drawAll)
  }
)

watch(() => props.meta?.fileId, () => loadCloud(props.meta), { immediate: true })

watch(
  () => props.colorMode,
  () => {
    buildPointColors()
    nextTick(drawAll)
  }
)

watch(
  () => [props.showArrow, props.arrowColor, props.arrowLength, props.arrowWidth, props.arrowPosition],
  () => nextTick(drawAll)
)

function onTileWheel(event: WheelEvent, id: string) {
  if (id !== props.selectedId) return
  event.preventDefault()
  event.stopPropagation()
  const current = zoomById.get(id) ?? 1
  const factor = event.deltaY > 0 ? 1.12 : 0.89
  const next = Math.min(ZOOM_MAX, Math.max(ZOOM_MIN, current * factor))
  if (Math.abs(next - current) < 0.0001) return
  zoomById.set(id, next)
  nextTick(drawAll)
}

type AxisHandle = { axis: 0 | 1 | 2; sign: 1 | -1 }
type DragMode = 'move' | 'resize' | 'rotate'

interface GridDragState {
  id: string
  key: ViewKey
  pointerId: number
  mode: DragMode
  axes: AxisHandle[]
  startData: BoxData
  startX: number
  startY: number
  startAngle: number
  ppw: number
  moved: boolean
}

let gridDrag: GridDragState | null = null

function tileFrame(a: Annotation, key: ViewKey, w: number, h: number) {
  const size = sizeOf(a)
  const ppw = 1 / Math.max(0.000001, commonScaleFor(a, w, h))
  const horiz = key === 'top' ? size[1] : key === 'side' ? size[0] : size[1]
  const vert = key === 'top' ? size[0] : size[2]
  const rectW = horiz * ppw
  const rectH = vert * ppw
  return {
    x0: (w - rectW) / 2,
    x1: (w + rectW) / 2,
    y0: (h - rectH) / 2,
    y1: (h + rectH) / 2,
    rectW,
    rectH,
    ppw
  }
}

function edgeHandles(key: ViewKey): { left: AxisHandle; right: AxisHandle; top: AxisHandle; bottom: AxisHandle } {
  if (key === 'top') {
    return {
      left: { axis: 1, sign: 1 },
      right: { axis: 1, sign: -1 },
      top: { axis: 0, sign: 1 },
      bottom: { axis: 0, sign: -1 }
    }
  }
  if (key === 'side') {
    return {
      left: { axis: 0, sign: -1 },
      right: { axis: 0, sign: 1 },
      top: { axis: 2, sign: 1 },
      bottom: { axis: 2, sign: -1 }
    }
  }
  return {
    left: { axis: 1, sign: 1 },
    right: { axis: 1, sign: -1 },
    top: { axis: 2, sign: 1 },
    bottom: { axis: 2, sign: -1 }
  }
}

function tileHit(
  a: Annotation,
  key: ViewKey,
  x: number,
  y: number,
  w: number,
  h: number
): { mode: DragMode; axes: AxisHandle[]; cursor: string } | null {
  const f = tileFrame(a, key, w, h)
  if (f.rectW <= 2 || f.rectH <= 2) return null
  if (key === 'top') {
    const handle = directionHandleAt(w, f.y0)
    if (Math.hypot(x - handle.x, y - handle.y) <= DIR_HANDLE_HIT_PX) {
      return { mode: 'rotate', axes: [], cursor: 'grab' }
    }
  }
  const edges = edgeHandles(key)
  const nearLeft = Math.abs(x - f.x0) <= CORNER_HIT_PX
  const nearRight = Math.abs(x - f.x1) <= CORNER_HIT_PX
  const nearTop = Math.abs(y - f.y0) <= CORNER_HIT_PX
  const nearBottom = Math.abs(y - f.y1) <= CORNER_HIT_PX
  if ((nearLeft || nearRight) && (nearTop || nearBottom)) {
    const vertical = nearLeft ? edges.left : edges.right
    const horizontal = nearTop ? edges.top : edges.bottom
    const cursor = (nearLeft && nearTop) || (nearRight && nearBottom) ? 'nwse-resize' : 'nesw-resize'
    return { mode: 'resize', axes: [vertical, horizontal], cursor }
  }
  const inX = x >= f.x0 - EDGE_HIT_PX && x <= f.x1 + EDGE_HIT_PX
  const inY = y >= f.y0 - EDGE_HIT_PX && y <= f.y1 + EDGE_HIT_PX
  const candidates = [
    { d: Math.abs(y - f.y0), okay: inX, handle: edges.top, cursor: 'ns-resize' },
    { d: Math.abs(y - f.y1), okay: inX, handle: edges.bottom, cursor: 'ns-resize' },
    { d: Math.abs(x - f.x0), okay: inY, handle: edges.left, cursor: 'ew-resize' },
    { d: Math.abs(x - f.x1), okay: inY, handle: edges.right, cursor: 'ew-resize' }
  ]
    .filter((c) => c.okay)
    .sort((p, q) => p.d - q.d)
  if (candidates.length && candidates[0].d <= EDGE_HIT_PX) {
    return { mode: 'resize', axes: [candidates[0].handle], cursor: candidates[0].cursor }
  }
  if (x >= f.x0 && x <= f.x1 && y >= f.y0 && y <= f.y1) {
    return { mode: 'move', axes: [], cursor: 'move' }
  }
  return null
}

// Screen delta (CSS px, y down) -> box-local delta, matching the projection
// used by drawPoints: top u=-ly,v=lx; side u=lx,v=lz; rear u=-ly,v=lz.
function viewLocalDelta(key: ViewKey, dx: number, dy: number, ppw: number): [number, number, number] {
  if (key === 'top') return [-dy / ppw, -dx / ppw, 0]
  if (key === 'side') return [dx / ppw, 0, -dy / ppw]
  return [0, -dx / ppw, -dy / ppw]
}

function localDeltaToWorld(rot: Float32Array | null, local: [number, number, number]): [number, number, number] {
  if (!rot) return local
  return [
    rot[0] * local[0] + rot[4] * local[1] + rot[8] * local[2],
    rot[1] * local[0] + rot[5] * local[1] + rot[9] * local[2],
    rot[2] * local[0] + rot[6] * local[1] + rot[10] * local[2]
  ]
}

function redrawRow(id: string) {
  const a = props.annotations.find((x) => x.id === id)
  if (!a) return
  const views = new Map<ViewKey, HTMLCanvasElement>()
  for (const view of VIEWS) {
    const canvas = tileRefs.get(`${id}:${view.key}`)
    if (canvas && canvas.isConnected) views.set(view.key, canvas)
  }
  drawRow(a, views)
}

function applyDragDelta(dx: number, dy: number) {
  const drag = gridDrag
  if (!drag) return
  drag.moved = true
  const start = drag.startData
  const startSize = vector(start.size, [1, 1, 1])
  const startCenter = vector(start.center, [0, 0, 0])
  const rot = rotationForData(start)
  const local = viewLocalDelta(drag.key, dx, dy, drag.ppw)
  const next = cloneBoxData(start)
  if (drag.mode === 'move') {
    const world = localDeltaToWorld(rot, local)
    next.center = [startCenter[0] + world[0], startCenter[1] + world[1], startCenter[2] + world[2]]
  } else {
    const size: [number, number, number] = [startSize[0], startSize[1], startSize[2]]
    const center: [number, number, number] = [startCenter[0], startCenter[1], startCenter[2]]
    for (const handle of drag.axes) {
      const nextAxis = Math.max(MIN_SIZE, startSize[handle.axis] + handle.sign * local[handle.axis])
      const applied = nextAxis - startSize[handle.axis]
      size[handle.axis] = nextAxis
      const shift: [number, number, number] = [0, 0, 0]
      shift[handle.axis] = (handle.sign * applied) / 2
      const world = localDeltaToWorld(rot, shift)
      center[0] += world[0]
      center[1] += world[1]
      center[2] += world[2]
    }
    next.size = size
    next.center = center
  }
  draftData.value[drag.id] = next
  nextTick(() => redrawRow(drag.id))
}

// Mirrors the 3D top-pane direction handle: dragging around the box center
// adds the swept angle to yaw, Shift snaps to 15°.
function applyDragRotate(angle: number, snap: boolean) {
  const drag = gridDrag
  if (!drag) return
  let delta = angle - drag.startAngle
  while (delta > Math.PI) delta -= Math.PI * 2
  while (delta < -Math.PI) delta += Math.PI * 2
  if (Math.abs(delta) < 1e-4) return
  drag.moved = true
  let yaw = (Number(drag.startData.yaw) || 0) + delta
  if (snap) {
    const step = Math.PI / 12
    yaw = Math.round(yaw / step) * step
  }
  const next = cloneBoxData(drag.startData)
  next.yaw = yaw
  draftData.value[drag.id] = next
  nextTick(() => redrawRow(drag.id))
}

function onTilePointerDown(event: PointerEvent, a: Annotation, key: ViewKey) {
  if (props.readOnly || event.button !== 0) return
  if (a.id !== props.selectedId) return
  const canvas = event.currentTarget as HTMLCanvasElement
  const rect = canvas.getBoundingClientRect()
  const x = event.clientX - rect.left
  const y = event.clientY - rect.top
  const hit = tileHit(a, key, x, y, rect.width, rect.height)
  if (!hit) return
  event.preventDefault()
  event.stopPropagation()
  const frame = tileFrame(a, key, rect.width, rect.height)
  canvas.setPointerCapture(event.pointerId)
  canvas.style.cursor = hit.cursor
  const startData = cloneBoxData(effData(a))
  draftData.value[a.id] = startData
  gridDrag = {
    id: a.id,
    key,
    pointerId: event.pointerId,
    mode: hit.mode,
    axes: hit.axes,
    startData,
    startX: x,
    startY: y,
    startAngle: Math.atan2(-(y - rect.height / 2), x - rect.width / 2),
    ppw: frame.ppw,
    moved: false
  }
}

function onTilePointerMove(event: PointerEvent, a: Annotation, key: ViewKey) {
  const canvas = event.currentTarget as HTMLCanvasElement
  if (gridDrag) {
    if (event.pointerId !== gridDrag.pointerId) return
    const rect = canvas.getBoundingClientRect()
    if (gridDrag.mode === 'rotate') {
      const angle = Math.atan2(
        -(event.clientY - rect.top - rect.height / 2),
        event.clientX - rect.left - rect.width / 2
      )
      applyDragRotate(angle, event.shiftKey)
    } else {
      applyDragDelta(event.clientX - rect.left - gridDrag.startX, event.clientY - rect.top - gridDrag.startY)
    }
    return
  }
  if (props.readOnly || a.id !== props.selectedId) return
  const rect = canvas.getBoundingClientRect()
  const hit = tileHit(a, key, event.clientX - rect.left, event.clientY - rect.top, rect.width, rect.height)
  canvas.style.cursor = hit ? hit.cursor : ''
}

function onTilePointerUp(event: PointerEvent) {
  const drag = gridDrag
  if (!drag || event.pointerId !== drag.pointerId) return
  gridDrag = null
  const canvas = event.currentTarget as HTMLCanvasElement
  try {
    canvas.releasePointerCapture(drag.pointerId)
  } catch {
    // pointer capture may already be released
  }
  canvas.style.cursor = ''
  const draft = draftData.value[drag.id]
  delete draftData.value[drag.id]
  if (drag.moved && draft) emit('change', drag.id, cloneBoxData(draft))
  nextTick(drawAll)
}

function onTilePointerLeave(event: PointerEvent) {
  if (gridDrag) return
  ;(event.currentTarget as HTMLCanvasElement).style.cursor = ''
}

let resizeObserver: ResizeObserver | null = null

onMounted(() => {
  resizeObserver = new ResizeObserver(() => nextTick(drawAll))
  if (gridEl.value) resizeObserver.observe(gridEl.value)
  nextTick(drawAll)
})

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  resizeObserver = null
  gridDrag = null
  draftData.value = {}
  tileRefs.clear()
})
</script>

<style scoped>
.anno-grid {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  background: #05070a;
}

.grid-head {
  flex: none;
  display: flex;
  align-items: center;
  gap: 12px;
  height: 34px;
  padding: 0 14px;
  background: var(--ws-panel);
  border-bottom: 1px solid var(--ws-border);
  color: var(--ws-muted);
  font-size: 12px;
  white-space: nowrap;
}

.grid-head b {
  color: var(--ws-text);
  font-weight: 600;
}

.head-sep {
  width: 1px;
  height: 12px;
  background: var(--ws-border);
}

.head-count {
  margin-left: auto;
}

.grid-empty {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ws-muted);
  font-size: 13px;
}

.grid-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 10px 14px 14px;
  scrollbar-width: thin;
  scrollbar-color: var(--ws-border) transparent;
}

.grid-scroll::-webkit-scrollbar {
  width: 8px;
  height: 8px;
}

.grid-scroll::-webkit-scrollbar-track {
  background: transparent;
}

.grid-scroll::-webkit-scrollbar-thumb {
  border: 2px solid transparent;
  border-radius: 4px;
  background: var(--ws-border);
  background-clip: padding-box;
}

.grid-scroll::-webkit-scrollbar-thumb:hover {
  background: #3b4a5f;
  background-clip: padding-box;
}

.anno-row {
  position: relative;
  margin-bottom: 10px;
  padding: 4px 4px 4px 20px;
  border: 1px solid transparent;
  border-radius: 6px;
  cursor: pointer;
}

.anno-row:last-child {
  margin-bottom: 0;
}

.anno-row.selected {
  border-color: var(--ws-accent);
  background: rgba(47, 111, 237, 0.08);
  box-shadow: 0 0 0 1px rgba(47, 111, 237, 0.35) inset;
}

.row-head {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 20px;
  padding: 0 4px;
  color: var(--ws-text);
  font-size: 12px;
  white-space: nowrap;
  overflow: hidden;
}

.row-label {
  overflow: hidden;
  text-overflow: ellipsis;
}

.row-id {
  flex: none;
  padding: 0 6px;
  border-radius: 3px;
  background: rgba(255, 204, 0, 0.14);
  color: #ffd45c;
  font-size: 11px;
  line-height: 16px;
}

.row-views {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  height: 190px;
}

.view-tile {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  border: 1px solid var(--ws-border);
  border-radius: 4px;
  overflow: hidden;
  background: #04070b;
}

.anno-row.selected .view-tile {
  border-color: rgba(47, 111, 237, 0.7);
}

.tile-head {
  flex: none;
  display: flex;
  align-items: baseline;
  gap: 8px;
  padding: 4px 8px;
  background: rgba(20, 25, 33, 0.9);
  border-bottom: 1px solid var(--ws-border);
  font-size: 11px;
  white-space: nowrap;
  overflow: hidden;
}

.tile-title {
  flex: none;
  color: var(--ws-text);
  font-weight: 600;
}

.tile-meta {
  color: var(--ws-muted);
  overflow: hidden;
  text-overflow: ellipsis;
}

.tile-canvas {
  flex: 1;
  display: block;
  width: 100%;
  min-height: 0;
}

.row-index {
  position: absolute;
  left: 2px;
  top: 50%;
  transform: translateY(-50%);
  min-width: 16px;
  padding: 2px 0;
  border-radius: 3px;
  background: rgba(255, 255, 255, 0.05);
  color: var(--ws-muted);
  font-size: 10px;
  text-align: center;
}

.row-index.on {
  background: var(--ws-accent);
  color: #fff;
}
</style>
