<template>
  <div ref="host" class="viewer-host" @contextmenu.prevent>
    <div v-if="loading" class="overlay">
      <el-icon class="spin" :size="26"><Loading /></el-icon>
      <span>加载点云中...</span>
    </div>
    <div v-if="error" class="overlay error">{{ error }}</div>
    <div class="hint" :style="{ bottom: orthoHeightPx + 8 + 'px' }">
      <span>{{ toolHint }}</span>
    </div>
    <svg ref="orthoSvg" class="ortho-svg" />
    <div
      v-if="orthoEnabled"
      class="ortho-splitter"
      :class="{ collapsed: orthoCollapsed }"
      :style="{ bottom: orthoHeightPx + 'px' }"
      @pointerdown="onSplitterDown"
      @pointermove="onSplitterMove"
      @pointerup="onSplitterUp"
      @pointercancel="onSplitterUp"
    >
      <button
        class="ortho-expand"
        :class="{ open: !orthoCollapsed }"
        :title="orthoCollapsed ? '展开三视图' : '收起三视图'"
        @pointerdown.stop
        @click.stop="toggleOrtho"
      >
        <svg viewBox="0 0 12 8" width="12" height="8" aria-hidden="true">
          <path
            d="M1.5 6.2 6 1.7l4.5 4.5"
            fill="none"
            stroke="currentColor"
            stroke-width="1.6"
            stroke-linecap="round"
            stroke-linejoin="round"
          />
        </svg>
      </button>
    </div>
    <div
      v-if="orthoEnabled && !orthoCollapsed"
      class="ortho-overlay"
      :style="{ height: orthoHeightPx + 'px' }"
    >
      <div v-for="(text, i) in orthoTexts" :key="i" class="ortho-head">
        <span class="ortho-title">{{ text }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as THREE from 'three'
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js'
import { TransformControls } from 'three/examples/jsm/controls/TransformControls.js'
import { Loading } from '@element-plus/icons-vue'
import { fileApi } from '@/api'
import { parseCloud, type CloudBuffers } from '@/utils/cloud'
import type { Annotation, BoxData, CloudMeta, LabelClass } from '@/types'

type Tool = 'select' | 'create' | 'rotate' | 'scale'
type ColorMode = 'white' | 'ground' | 'intensity' | 'height' | 'rgb'
type MainProjection = 'perspective' | 'ortho'
type LabelStyle = 'rounded' | 'square' | 'solid' | 'plain'

interface BoxArrow {
  group: THREE.Group
  shaft: THREE.Mesh
  head: THREE.Mesh
  material: THREE.MeshBasicMaterial
}

interface BoxEntry {
  id: string
  group: THREE.Group
  line: THREE.LineSegments
  face: THREE.Mesh
  pick: THREE.Mesh
  arrow: BoxArrow
  label: THREE.Sprite | null
  labelText: string
  labelColor: string
  data: BoxData
  labelClassId: string
}

interface DragState {
  mode: 'move' | 'rotate' | 'scale' | 'draw'
  boxId?: string
  startX: number
  startY: number
  moved: boolean
  startData?: BoxData
  startWorld?: THREE.Vector3
  planeZ?: number
  startSize?: [number, number, number]
  startYaw?: number
  previewGroup?: THREE.Group
}

interface OrthoAxisHandle {
  axis: 0 | 1 | 2
  sign: 1 | -1
  unit: THREE.Vector3
}

interface OrthoZone {
  kind: 'edge' | 'corner' | 'move' | 'direction'
  axes: OrthoAxisHandle[]
  cursor: string
}

interface OrthoDragState {
  boxId: string
  index: number
  pointerId: number
  mode: 'move' | 'resize' | 'rotate'
  axes: OrthoAxisHandle[]
  startData: BoxData
  startWorld: THREE.Vector3
  plane: THREE.Plane
  center: THREE.Vector3
  right: THREE.Vector3
  up: THREE.Vector3
  startAngle: number
  moved: boolean
  cursor: string
}

interface OverlayView {
  frame: SVGRectElement
  corners: SVGRectElement[]
  edges: SVGRectElement[]
  move: SVGCircleElement
  dirLine: SVGLineElement
  dirHandle: SVGCircleElement
}

const props = withDefaults(defineProps<{
  meta: CloudMeta | null
  annotations: Annotation[]
  labels: LabelClass[]
  selectedId?: string | null
  tool?: Tool
  readOnly?: boolean
  colorMode?: ColorMode
  pointSize?: number
  pointBudget?: number
  renderDistance?: number
  showLabels?: boolean
  labelScale?: number
  labelColor?: string | null
  labelStyle?: LabelStyle
  showGrid?: boolean
  orthoEnabled?: boolean
  showCloud?: boolean
  lodEnabled?: boolean
  hideUnderground?: boolean
  groundHeight?: number | null
  triViewFollowColor?: boolean
  mainProjection?: MainProjection
  zoomSpeed?: number
  maxFlipAngle?: number
  rotateSpeed?: number
  showArrow?: boolean
  arrowColor?: string
  arrowLength?: number
  arrowWidth?: number
  arrowPosition?: 'center' | 'front'
  hiddenLabelIds?: string[]
  hiddenAnnotationIds?: string[]
  gizmoMode?: 'translate' | 'rotate' | 'scale' | null
  gizmoSpace?: 'local' | 'world'
  dragBoxes?: boolean
}>(), {
  selectedId: null,
  tool: 'select',
  readOnly: false,
  colorMode: 'height',
  pointSize: 1,
  pointBudget: 1500000,
  renderDistance: 0,
  showLabels: false,
  labelScale: 1.5,
  labelColor: null,
  labelStyle: 'rounded',
  showGrid: true,
  orthoEnabled: true,
  showCloud: true,
  lodEnabled: true,
  hideUnderground: false,
  groundHeight: null,
  triViewFollowColor: true,
  mainProjection: 'perspective',
  zoomSpeed: 1,
  maxFlipAngle: 120,
  rotateSpeed: 1,
  showArrow: true,
  arrowColor: '#ffcc00',
  arrowLength: 1.5,
  arrowWidth: 0.06,
  arrowPosition: 'center',
  hiddenLabelIds: () => [],
  hiddenAnnotationIds: () => [],
  gizmoMode: null,
  gizmoSpace: 'local',
  dragBoxes: true
})

const emit = defineEmits<{
  select: [id: string | null]
  create: [data: BoxData]
  change: [id: string, data: BoxData]
  loaded: [info: { count: number; displayed: number }]
  error: [message: string]
  menu: [id: string | null, x: number, y: number]
}>()

const host = ref<HTMLDivElement>()
const orthoSvg = ref<SVGSVGElement>()
const loading = ref(false)
const error = ref('')

let renderer: THREE.WebGLRenderer | null = null
let scene: THREE.Scene | null = null
let camera: THREE.PerspectiveCamera | THREE.OrthographicCamera | null = null
let controls: OrbitControls | null = null
let raycaster: THREE.Raycaster | null = null
let annotationGroup: THREE.Group | null = null
let grid: THREE.GridHelper | null = null
let pointObject: THREE.Points | null = null
let pointMaterial: THREE.PointsMaterial | null = null
let orthoPointMaterial: THREE.PointsMaterial | null = null
const renderDistanceUniforms = new Map<THREE.PointsMaterial, THREE.IUniform>()
let axisScene: THREE.Scene | null = null
let axisCamera: THREE.OrthographicCamera | null = null
const AXIS_GIZMO_SIZE = 130
const AXIS_GIZMO_MARGIN = 12
let cloud: CloudBuffers | null = null
let bbox: { min: [number, number, number]; max: [number, number, number] } | null = null
let groundZ = 0
let sceneExtent = 30
let animationId = 0
let resizeObserver: ResizeObserver | null = null
let loadedOnce = false
let loadToken = 0
let drag: DragState | null = null
let rightDownAt: { x: number; y: number } | null = null

const orthoCollapsed = ref(false)
const orthoHeight = ref(180)
let lastOrthoHeight = 180
const hostSize = ref({ width: 0, height: 0 })
const MIN_ORTHO_HEIGHT = 90
const orthoHeightPx = computed(() => {
  if (!props.orthoEnabled || orthoCollapsed.value) return 0
  const height = hostSize.value.height || 600
  return Math.min(orthoHeight.value, Math.round(height * 0.7))
})
const orthoTexts = computed(() => {
  const ann = props.annotations.find((a) => a.id === props.selectedId)
  const size = ann ? vector(ann.data.size, [0, 0, 0]) : [0, 0, 0]
  const fmt = (n: number) => (n > 0 ? `${n.toFixed(1)}m` : '—')
  return [
    `俯视图  宽${fmt(size[0])} 长${fmt(size[1])}`,
    `侧视图  宽${fmt(size[0])} 高${fmt(size[2])}`,
    `后视图  长${fmt(size[1])} 高${fmt(size[2])}`
  ]
})

let orthoCameras: THREE.OrthographicCamera[] = []
let transformControls: TransformControls | null = null
let gizmoHelper: THREE.Object3D | null = null
let gizmoBusy = false
let gizmoCooldown = 0
let gizmoStart: { entryId: string; size: [number, number, number] } | null = null
let footprint: THREE.LineLoop | null = null
let orthoZoom = 1
let orthoDrag: OrthoDragState | null = null
let overlayViews: OverlayView[] = []
const ORTHO_EDGE_PX = 8
const ORTHO_CORNER_PX = 12
const ORTHO_DIR_PX = 14
const ORTHO_DIR_OFFSET = 22
const ORTHO_COLOR = '#ffcc00'

const boxEntries = new Map<string, BoxEntry>()
const sharedBoxGeometry = new THREE.BoxGeometry(1, 1, 1)
const sharedEdgesGeometry = new THREE.EdgesGeometry(sharedBoxGeometry)
const sharedArrowShaft = new THREE.CylinderGeometry(1, 1, 1, 10)
sharedArrowShaft.rotateZ(-Math.PI / 2)
const sharedArrowHead = new THREE.ConeGeometry(1, 1, 14)
sharedArrowHead.rotateZ(-Math.PI / 2)
const pointer = new THREE.Vector2()
const colorPalette = ['#f56c6c', '#e6a23c', '#67c23a', '#409eff', '#9b59b6', '#16a085', '#f39c12', '#2c3e50']

const toolHint = computed(() => {
  if (props.readOnly) return '只读模式：可旋转视角、点击查看标注'
  if (props.tool === 'create') return '画框模式：在地面拖拽绘制包围盒，单击创建默认尺寸'
  if (props.tool === 'rotate') return '旋转模式：拖拽选中的框调整朝向（按住 Shift 吸附 15°）'
  if (props.tool === 'scale') return '缩放模式：横向拖拽调整长宽，纵向拖拽调整高度'
  return '选择模式：拖拽移动框；三视图内拖拽移动、拉伸/缩小、旋转，双击自动贴合点云'
})

function labelOf(id: string): LabelClass | undefined {
  return props.labels.find((l) => l.id === id)
}

function labelColor(id: string): string {
  const label = labelOf(id)
  if (label?.resolvedColor) return label.resolvedColor
  if (label?.color) return label.color
  const index = props.labels.findIndex((l) => l.id === id)
  const key = index >= 0 ? index : [...id].reduce((h, c) => h + c.charCodeAt(0), 0)
  return colorPalette[key % colorPalette.length]
}

function labelName(id: string): string {
  const label = labelOf(id)
  if (!label) return `#${id}`
  return label.name
}

function spriteText(annotation: Annotation): string {
  return labelName(annotation.labelClassId)
}

function spriteColor(annotation: Annotation): string {
  return props.labelColor || labelColor(annotation.labelClassId)
}

function vector(value: unknown, fallback: [number, number, number] = [0, 0, 0]): [number, number, number] {
  if (Array.isArray(value) && value.length >= 3) {
    return [Number(value[0]) || 0, Number(value[1]) || 0, Number(value[2]) || 0]
  }
  return fallback
}

function cloneBox(data: BoxData): BoxData {
  return JSON.parse(JSON.stringify(data))
}

function init() {
  if (!host.value) return
  const width = host.value.clientWidth || 800
  const height = host.value.clientHeight || 500
  scene = new THREE.Scene()
  scene.background = null

  camera = new THREE.PerspectiveCamera(60, width / height, 0.05, 8000)
  camera.up.set(0, 0, 1)
  camera.position.set(20, -20, 15)

  renderer = new THREE.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' })
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2))
  renderer.setSize(width, height)
  hostSize.value = { width, height }
  renderer.outputColorSpace = THREE.SRGBColorSpace
  renderer.autoClear = false
  renderer.setClearColor(0x05070a, 1)
  renderer.localClippingEnabled = true
  renderer.setScissorTest(false)
  host.value.appendChild(renderer.domElement)

  orthoCameras = [
    new THREE.OrthographicCamera(-10, 10, 10, -10, 0.1, 10000),
    new THREE.OrthographicCamera(-10, 10, 10, -10, 0.1, 10000),
    new THREE.OrthographicCamera(-10, 10, 10, -10, 0.1, 10000)
  ]

  controls = new OrbitControls(camera, renderer.domElement)
  controls.enableDamping = true
  controls.dampingFactor = 0.08
  controls.zoomSpeed = props.zoomSpeed
  controls.rotateSpeed = props.rotateSpeed
  controls.maxPolarAngle = THREE.MathUtils.degToRad(props.maxFlipAngle)
  // Keep the camera off the exact pole so top-down azimuth still has a stable up.
  controls.minPolarAngle = 0.001
  controls.screenSpacePanning = true
  controls.maxDistance = 5000
  controls.minDistance = 0.5
  controls.mouseButtons = {
    LEFT: THREE.MOUSE.ROTATE,
    MIDDLE: THREE.MOUSE.DOLLY,
    RIGHT: THREE.MOUSE.PAN
  }

  transformControls = new TransformControls(camera, renderer.domElement)
  transformControls.setSpace(props.gizmoSpace)
  transformControls.setSize(0.9)
  const baseGetPointer = (transformControls as any)._getPointer.bind(transformControls)
  // The main view renders into a scissored viewport above the ortho strip;
  // remap pointer NDC to that viewport so the gizmo is pickable where drawn.
  ;(transformControls as any)._getPointer = (event: PointerEvent) => {
    const ptr = baseGetPointer(event) as { x: number; y: number; button: number }
    const height = renderer!.domElement.clientHeight
    const mainHeight = height - orthoHeightCss(height)
    if (mainHeight > 0 && mainHeight < height) {
      const k = height / mainHeight
      ptr.y = k * ptr.y + 1 - k
    }
    return ptr
  }
  transformControls.addEventListener('dragging-changed', (event: any) => {
    gizmoBusy = !!event.value
    if (!event.value) gizmoCooldown = performance.now() + 120
    if (controls) controls.enabled = !event.value
  })
  transformControls.addEventListener('mouseDown', () => {
    const entry = selectedEntry()
    if (entry) gizmoStart = { entryId: entry.id, size: vector(entry.data.size, [1, 1, 1]) }
  })
  transformControls.addEventListener('objectChange', () => {
    const entry = selectedEntry()
    const start = gizmoStart
    if (!entry || !start || start.entryId !== entry.id) return
    const group = entry.group
    entry.data.center = [group.position.x, group.position.y, group.position.z]
    entry.data.yaw = group.rotation.z
    entry.data.pitch = group.rotation.y
    entry.data.roll = group.rotation.x
    entry.data.size = [
      Math.max(0.05, start.size[0] * Math.abs(group.scale.x)),
      Math.max(0.05, start.size[1] * Math.abs(group.scale.y)),
      Math.max(0.05, start.size[2] * Math.abs(group.scale.z))
    ]
    updateFootprint()
  })
  transformControls.addEventListener('mouseUp', () => {
    const entry = selectedEntry()
    if (entry && gizmoStart && gizmoStart.entryId === entry.id) {
      entry.group.scale.set(1, 1, 1)
      applyTransform(entry)
      emit('change', entry.id, cloneBox(entry.data))
    }
    gizmoStart = null
    gizmoBusy = false
  })
  gizmoHelper = transformControls.getHelper()
  gizmoHelper.visible = false
  scene.add(gizmoHelper)

  footprint = new THREE.LineLoop(
    new THREE.BufferGeometry().setFromPoints([
      new THREE.Vector3(-0.5, -0.5, 0),
      new THREE.Vector3(-0.5, 0.5, 0),
      new THREE.Vector3(0.5, 0.5, 0),
      new THREE.Vector3(0.5, -0.5, 0)
    ]),
    new THREE.LineBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.9 })
  )
  footprint.visible = false
  scene.add(footprint)

  grid = new THREE.GridHelper(60, 30, 0x3a4149, 0x252a30)
  grid.rotation.x = Math.PI / 2
  grid.visible = props.showGrid
  scene.add(grid)

  annotationGroup = new THREE.Group()
  scene.add(annotationGroup)

  raycaster = new THREE.Raycaster()
  raycaster.params.Points.threshold = 0.5

  const el = renderer.domElement
  el.addEventListener('pointerdown', onPointerDown)
  el.addEventListener('pointermove', onPointerMove)
  el.addEventListener('pointerup', onPointerUp)
  el.addEventListener('pointerleave', onPointerLeave)
  el.addEventListener('dblclick', onDoubleClick)
  el.addEventListener('webglcontextlost', onContextLost)
  host.value.addEventListener('pointerdown', onAxisGizmoPointerDown, true)
  host.value.addEventListener('wheel', onWheel, { capture: true, passive: false })
  // Intercept pointer events on the ortho strip before OrbitControls and
  // TransformControls (registered on the canvas) can react to them.
  host.value.addEventListener('pointerdown', onOrthoPointerCapture, true)
  host.value.addEventListener('pointermove', onOrthoPointerCapture, true)
  host.value.addEventListener('pointerup', onOrthoPointerCapture, true)
  host.value.addEventListener('pointercancel', onOrthoPointerCapture, true)
  initOverlay()

  resizeObserver = new ResizeObserver(resize)
  resizeObserver.observe(host.value)
  updateGizmo()
  animate()
}

function resize() {
  if (!host.value || !renderer) return
  const width = host.value.clientWidth
  const height = host.value.clientHeight
  if (!width || !height) return
  renderer.setSize(width, height)
  hostSize.value = { width, height }
}

function orthoHeightCss(height: number): number {
  if (!props.orthoEnabled || orthoCollapsed.value) return 0
  return Math.min(orthoHeight.value, Math.round(height * 0.7))
}

function toggleOrtho() {
  if (orthoCollapsed.value) {
    orthoCollapsed.value = false
    if (orthoHeight.value < MIN_ORTHO_HEIGHT) orthoHeight.value = lastOrthoHeight
  } else {
    lastOrthoHeight = orthoHeight.value
    orthoCollapsed.value = true
  }
}

function onSplitterDown(event: PointerEvent) {
  if (event.button !== 0 || orthoCollapsed.value) return
  ;(event.currentTarget as HTMLElement).setPointerCapture(event.pointerId)
  event.preventDefault()
}

function onSplitterMove(event: PointerEvent) {
  if (orthoCollapsed.value || !host.value || !hostSize.value.height) return
  if (!(event.buttons & 1)) return
  const height = hostSize.value.height
  const next = height - (event.clientY - host.value.getBoundingClientRect().top)
  orthoCollapsed.value = false
  orthoHeight.value = Math.min(Math.max(next, MIN_ORTHO_HEIGHT), Math.round(height * 0.7))
}

function onSplitterUp(event: PointerEvent) {
  ;(event.currentTarget as HTMLElement).releasePointerCapture?.(event.pointerId)
}

function orthoCenter(): THREE.Vector3 {
  const entry = selectedEntry()
  if (entry) return entry.group.position.clone()
  if (controls) return controls.target.clone()
  if (bbox) {
    return new THREE.Vector3(
      (bbox.min[0] + bbox.max[0]) / 2,
      (bbox.min[1] + bbox.max[1]) / 2,
      (bbox.min[2] + bbox.max[2]) / 2
    )
  }
  return new THREE.Vector3()
}

// SUSTechPOINTS-style box-local ortho cameras: each view is attached to the
// selected box's local frame, framed at 1.5x its dimensions and clipped to a
// thin slab through the box, so the three views show the selected object.
function updateOrthoCameras(width: number, orthoHeight: number) {
  if (!orthoCameras.length || orthoHeight <= 0) return
  const paneWidth = width / 3
  const aspect = paneWidth / Math.max(1, orthoHeight)
  const entry = selectedEntry()
  if (!entry || isHidden(entry)) {
    const center = orthoCenter()
    const halfBase = Math.max(5, sceneExtent * 0.35) * orthoZoom
    const halfW = halfBase * aspect
    for (const cam of orthoCameras) {
      cam.left = -halfW
      cam.right = halfW
      cam.top = halfBase
      cam.bottom = -halfBase
      cam.near = 0.1
      cam.far = 10000
      cam.updateProjectionMatrix()
    }
    const [top, side, rear] = orthoCameras
    top.up.set(0, 1, 0)
    top.position.set(center.x, center.y, center.z + 1000)
    top.lookAt(center)
    // 侧视图：从 -Y 方向观察 +Y
    side.up.set(0, 0, 1)
    side.position.set(center.x, center.y - 1000, center.z)
    side.lookAt(center)
    // 后视图：从 -X 方向观察 +X
    rear.up.set(0, 0, 1)
    rear.position.set(center.x - 1000, center.y, center.z)
    rear.lookAt(center)
    return
  }
  const size = vector(entry.data.size, [1, 1, 1])
  const quat = new THREE.Quaternion().setFromEuler(
    new THREE.Euler(Number(entry.data.roll) || 0, Number(entry.data.pitch) || 0, Number(entry.data.yaw) || 0, 'ZYX')
  )
  const center = entry.group.position
  const zoom = orthoZoom
  const specs = [
    {
      w: size[1] * 1.5 * zoom,
      h: size[0] * 1.5 * zoom,
      clip: size[2] + 0.8,
      offset: new THREE.Vector3(0, 0, 1),
      up: new THREE.Vector3(1, 0, 0)
    },
    // 侧视图：从 -Y 方向观察 +Y，水平为 宽(x)，垂直为 高(z)
    {
      w: size[0] * 1.5 * zoom,
      h: size[2] * 1.5 * zoom,
      clip: size[1] * 1.2,
      offset: new THREE.Vector3(0, -1, 0),
      up: new THREE.Vector3(0, 0, 1)
    },
    // 后视图：从 -X 方向观察 +X，水平为 长(y)，垂直为 高(z)
    {
      w: size[1] * 1.5 * zoom,
      h: size[2] * 1.5 * zoom,
      clip: size[0] * 1.2,
      offset: new THREE.Vector3(-1, 0, 0),
      up: new THREE.Vector3(0, 0, 1)
    }
  ]
  // Share one world-units-per-pixel ratio across the three views so the
  // length/width/height of a box are directly comparable between views.
  const commonScale = specs.reduce(
    (scale, spec) => Math.max(scale, spec.w / paneWidth, spec.h / orthoHeight),
    0
  )
  const commonW = commonScale * paneWidth
  const commonH = commonScale * orthoHeight
  specs.forEach((spec, i) => {
    const clip = Math.max(0.2, spec.clip)
    const cam = orthoCameras[i]
    cam.left = -commonW / 2
    cam.right = commonW / 2
    cam.top = commonH / 2
    cam.bottom = -commonH / 2
    cam.near = 0
    cam.far = clip + 0.02
    const offset = spec.offset.clone().applyQuaternion(quat).multiplyScalar(clip / 2)
    cam.position.copy(center).add(offset)
    cam.up.copy(spec.up.applyQuaternion(quat)).normalize()
    cam.lookAt(center)
    cam.updateProjectionMatrix()
    cam.updateMatrixWorld()
  })
}

function makeAxisLabelSprite(text: string, color: string): THREE.Sprite {
  const canvas = document.createElement('canvas')
  canvas.width = 96
  canvas.height = 96
  const ctx = canvas.getContext('2d')!
  ctx.font = 'bold 64px "Segoe UI", sans-serif'
  ctx.textAlign = 'center'
  ctx.textBaseline = 'middle'
  ctx.fillStyle = color
  ctx.fillText(text, 48, 52)
  const texture = new THREE.CanvasTexture(canvas)
  texture.anisotropy = 4
  const sprite = new THREE.Sprite(new THREE.SpriteMaterial({
    map: texture,
    transparent: true,
    depthTest: false,
    depthWrite: false
  }))
  sprite.scale.set(0.42, 0.42, 1)
  return sprite
}

function ensureAxisGizmo() {
  if (axisScene) return
  axisScene = new THREE.Scene()
  axisCamera = new THREE.OrthographicCamera(-1.5, 1.5, 1.5, -1.5, 0.1, 20)
  const axes: Array<[THREE.Vector3, number, string, string, 'x' | 'y' | 'z']> = [
    [new THREE.Vector3(1, 0, 0), 0xff6b6b, 'X', '#ff8a8a', 'x'],
    [new THREE.Vector3(0, 1, 0), 0x7ee787, 'Y', '#9bf0a2', 'y'],
    [new THREE.Vector3(0, 0, 1), 0x6ea8ff, 'Z', '#9cc0ff', 'z']
  ]
  for (const [dir, color, text, cssColor, axis] of axes) {
    const group = new THREE.Group()
    group.userData.axis = axis
    const material = new THREE.MeshBasicMaterial({ color })
    const shaftLength = 0.82
    const shaft = new THREE.Mesh(new THREE.CylinderGeometry(0.065, 0.065, shaftLength, 16), material)
    shaft.position.y = shaftLength / 2
    const head = new THREE.Mesh(new THREE.ConeGeometry(0.16, 0.38, 20), material)
    head.position.y = shaftLength + 0.19
    const hit = new THREE.Mesh(
      new THREE.CylinderGeometry(0.3, 0.3, 1.4, 8),
      new THREE.MeshBasicMaterial({ transparent: true, opacity: 0, depthWrite: false })
    )
    hit.position.y = 0.7
    group.add(shaft, head, hit)
    group.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), dir)
    axisScene.add(group)
    const label = makeAxisLabelSprite(text, cssColor)
    label.scale.set(0.5, 0.5, 1)
    label.position.copy(dir).multiplyScalar(1.38)
    label.userData.axis = axis
    axisScene.add(label)
  }
  const origin = new THREE.Mesh(
    new THREE.SphereGeometry(0.1, 16, 16),
    new THREE.MeshBasicMaterial({ color: 0xdfe6ef })
  )
  axisScene.add(origin)
}

function axisPresetFromEvent(event: PointerEvent): 'top' | 'front' | 'side' | null {
  if (!renderer || !axisScene || !axisCamera) return null
  const rect = renderer.domElement.getBoundingClientRect()
  const size = AXIS_GIZMO_SIZE
  const left = rect.width - size - AXIS_GIZMO_MARGIN
  const top = AXIS_GIZMO_MARGIN
  const px = event.clientX - rect.left
  const py = event.clientY - rect.top
  if (px < left || px > left + size || py < top || py > top + size) return null
  const ndc = new THREE.Vector2(
    ((px - left) / size) * 2 - 1,
    -(((py - top) / size) * 2 - 1)
  )
  axisCamera.updateMatrixWorld()
  axisScene.updateMatrixWorld()
  const raycaster = new THREE.Raycaster()
  raycaster.setFromCamera(ndc, axisCamera)
  const hits = raycaster.intersectObjects(axisScene.children, true)
  for (const hit of hits) {
    let obj: THREE.Object3D | null = hit.object
    while (obj && !obj.userData.axis) obj = obj.parent
    const axis = obj?.userData.axis
    if (axis === 'x') return 'front'
    if (axis === 'y') return 'side'
    if (axis === 'z') return 'top'
  }
  return null
}

function onAxisGizmoPointerDown(event: PointerEvent) {
  const preset = axisPresetFromEvent(event)
  if (!preset) return
  event.preventDefault()
  event.stopPropagation()
  setViewPreset(preset)
}

function renderAxisGizmo(width: number, height: number) {
  if (!renderer || !camera) return
  ensureAxisGizmo()
  if (!axisScene || !axisCamera) return
  axisCamera.quaternion.copy(camera.quaternion)
  axisCamera.position.set(0, 0, 1).applyQuaternion(camera.quaternion).multiplyScalar(5)
  axisCamera.updateMatrixWorld()
  const size = AXIS_GIZMO_SIZE
  const x = width - size - AXIS_GIZMO_MARGIN
  const y = height - size - AXIS_GIZMO_MARGIN
  renderer.setScissorTest(true)
  renderer.setViewport(x, y, size, size)
  renderer.setScissor(x, y, size, size)
  renderer.autoClear = false
  renderer.clearDepth()
  renderer.render(axisScene, axisCamera)
  renderer.autoClear = true
}

function renderFrame() {
  if (!renderer || !scene || !camera) return
  const width = renderer.domElement.clientWidth
  const height = renderer.domElement.clientHeight
  if (!width || !height) return
  const orthoHeight = orthoHeightCss(height)
  const mainHeight = height - orthoHeight
  const aspect = width / Math.max(1, mainHeight)
  if (camera instanceof THREE.PerspectiveCamera) {
    if (Math.abs(camera.aspect - aspect) > 1e-4) {
      camera.aspect = aspect
      camera.updateProjectionMatrix()
    }
  } else {
    const halfH = (camera.top - camera.bottom) / 2
    const halfW = halfH * aspect
    if (Math.abs(camera.left + halfW) > 1e-4 || Math.abs(camera.right - halfW) > 1e-4) {
      camera.left = -halfW
      camera.right = halfW
      camera.updateProjectionMatrix()
    }
  }

  renderer.setScissorTest(false)
  renderer.setViewport(0, 0, width, height)
  renderer.clear()

  renderer.setScissorTest(true)
  renderer.setViewport(0, orthoHeight, width, mainHeight)
  renderer.setScissor(0, orthoHeight, width, mainHeight)
  renderer.render(scene, camera)
  renderAxisGizmo(width, height)

  if (orthoHeight > 0) {
    // Freeze the ortho framing during a drag so the scene doesn't re-fit under the pointer.
    if (!orthoDrag) updateOrthoCameras(width, orthoHeight)
    const paneWidth = width / 3
    // Labels are sized for the main camera and the gizmo is picked through it;
    // both would render hugely in the ortho viewports, so hide them there.
    const restoreGizmo = !!gizmoHelper?.visible
    if (restoreGizmo) gizmoHelper!.visible = false
    const hiddenLabels: THREE.Sprite[] = []
    for (const entry of boxEntries.values()) {
      if (entry.label?.visible) {
        entry.label.visible = false
        hiddenLabels.push(entry.label)
      }
    }
    // With a selection, the ortho views show only that object.
    const orthoSelected = selectedEntry()
    const hiddenOthers: THREE.Object3D[] = []
    if (orthoSelected && !isHidden(orthoSelected)) {
      for (const entry of boxEntries.values()) {
        if (entry !== orthoSelected && entry.group.visible) {
          entry.group.visible = false
          hiddenOthers.push(entry.group)
        }
      }
    }
    // Tri-view can show a neutral color instead of following the main view.
    const swappedMaterial = !props.triViewFollowColor && pointObject && pointMaterial
    if (swappedMaterial) {
      if (!orthoPointMaterial) {
        orthoPointMaterial = new THREE.PointsMaterial({ size: props.pointSize, sizeAttenuation: true, color: 0xb8c4d4 })
        attachRenderDistance(orthoPointMaterial)
        applyClipping(orthoPointMaterial)
      }
      orthoPointMaterial.size = props.pointSize
      pointObject!.material = orthoPointMaterial!
    }
    for (let i = 0; i < orthoCameras.length; i++) {
      renderer.setViewport(i * paneWidth, 0, paneWidth, orthoHeight)
      renderer.setScissor(i * paneWidth, 0, paneWidth, orthoHeight)
      renderer.render(scene, orthoCameras[i])
    }
    if (swappedMaterial) pointObject!.material = pointMaterial!
    if (restoreGizmo) gizmoHelper!.visible = true
    for (const label of hiddenLabels) label.visible = true
    for (const obj of hiddenOthers) obj.visible = true
  }
  renderer.setScissorTest(false)
}

function animate() {
  animationId = requestAnimationFrame(animate)
  controls?.update()
  updateLabelScales()
  renderFrame()
  updateOrthoOverlay()
}

const LABEL_ASPECT = 4
const LABEL_BASE_HEIGHT_PX = 24

function updateLabelScales() {
  if (!camera || !renderer) return
  const cssHeight = renderer.domElement.clientHeight
  if (!cssHeight) return
  const mainHeight = Math.max(1, cssHeight - orthoHeightCss(cssHeight))
  const heightPx = LABEL_BASE_HEIGHT_PX * props.labelScale
  const forward = new THREE.Vector3()
  const worldPos = new THREE.Vector3()

  const labels: THREE.Sprite[] = []
  for (const entry of boxEntries.values()) {
    if (entry.label?.visible) labels.push(entry.label)
  }
  if (!labels.length) return

  if (camera instanceof THREE.PerspectiveCamera) {
    camera.getWorldDirection(forward)
    const tanHalfFov = Math.tan(THREE.MathUtils.degToRad(camera.fov / 2))
    for (const label of labels) {
      label.getWorldPosition(worldPos)
      const depth = Math.max(1e-3, worldPos.sub(camera.position).dot(forward))
      const worldHeight = (heightPx * 2 * depth * tanHalfFov) / mainHeight
      label.scale.set(worldHeight * LABEL_ASPECT, worldHeight, 1)
    }
  } else {
    const worldPerPixel = (camera.top - camera.bottom) / camera.zoom / mainHeight
    const worldHeight = heightPx * worldPerPixel
    for (const label of labels) {
      label.scale.set(worldHeight * LABEL_ASPECT, worldHeight, 1)
    }
  }
}

function onContextLost(event: Event) {
  event.preventDefault()
  error.value = 'WebGL 上下文丢失，请刷新页面'
}

async function loadCloud(meta: CloudMeta | null) {
  if (!meta || !scene) return
  loading.value = true
  error.value = ''
  const token = ++loadToken
  try {
    const level = meta.levels.find((l) => l.name === 'preview') ? 'preview' : (meta.levels[0]?.name || 'full')
    const buffer = await fileApi.points(meta.fileId, level)
    if (token !== loadToken) return
    const parsed = parseCloud(buffer, meta, level)
    cloud = parsed
    bbox = meta.bbox
    setGround()
    const first = !loadedOnce
    if (pointObject) {
      scene.remove(pointObject)
      pointObject.geometry.dispose()
      if (pointMaterial) renderDistanceUniforms.delete(pointMaterial)
      pointMaterial?.dispose()
      pointObject = null
      pointMaterial = null
    }
    const geometry = new THREE.BufferGeometry()
    geometry.setAttribute('position', new THREE.BufferAttribute(parsed.positions, 3))
    applyColors(geometry)
    applyDrawRange(geometry)
    geometry.computeBoundingSphere()
    pointMaterial = new THREE.PointsMaterial({
      size: props.pointSize,
      sizeAttenuation: true,
      vertexColors: true
    })
    attachRenderDistance(pointMaterial)
    pointObject = new THREE.Points(geometry, pointMaterial)
    pointObject.frustumCulled = false
    pointObject.visible = props.showCloud
    scene.add(pointObject)
    updateClipping()
    if (first) {
      loadedOnce = true
      fitAll()
    }
    emit('loaded', { count: meta.pointCount, displayed: parsed.count })
  } catch (e: any) {
    error.value = e.message || '点云加载失败'
    emit('error', error.value)
  } finally {
    if (token === loadToken) loading.value = false
  }
}

function setGround() {
  if (!bbox) return
  groundZ = typeof props.groundHeight === 'number'
    ? props.groundHeight
    : bbox.min[2] <= 0 && bbox.max[2] >= 0 ? 0 : bbox.min[2]
  updateClipping()
  if (!grid) return
  const extentX = bbox.max[0] - bbox.min[0]
  const extentY = bbox.max[1] - bbox.min[1]
  sceneExtent = Math.max(10, Math.min(1000, Math.max(extentX, extentY)))
  // Grid is centred on the point-cloud origin so (0,0) sits at the middle of
  // the ground plane, but is still large enough to cover the whole cloud.
  const reach = Math.max(
    extentX / 2,
    extentY / 2,
    Math.abs(bbox.min[0]),
    Math.abs(bbox.max[0]),
    Math.abs(bbox.min[1]),
    Math.abs(bbox.max[1])
  )
  const size = Math.max(20, Math.min(4000, Math.ceil((reach * 2) / 10) * 10))
  scene?.remove(grid)
  grid.geometry.dispose()
  ;(grid.material as THREE.Material).dispose()
  grid = new THREE.GridHelper(size, Math.max(10, Math.min(400, Math.round(size / 5))), 0x3a4149, 0x252a30)
  grid.rotation.x = Math.PI / 2
  grid.visible = props.showGrid
  grid.position.set(0, 0, groundZ)
  scene?.add(grid)
}

function applyClipping(material: THREE.PointsMaterial) {
  if (props.hideUnderground) {
    const plane = new THREE.Plane(new THREE.Vector3(0, 0, 1), -groundZ)
    material.clippingPlanes = [plane]
  } else {
    material.clippingPlanes = []
  }
  material.needsUpdate = true
}

function updateClipping() {
  if (pointMaterial) applyClipping(pointMaterial)
  if (orthoPointMaterial) applyClipping(orthoPointMaterial)
}

function applyDrawRange(geometry?: THREE.BufferGeometry) {
  const target = geometry ?? pointObject?.geometry
  if (!target || !cloud) return
  const limit = props.lodEnabled ? Math.min(cloud.count, props.pointBudget) : cloud.count
  target.setDrawRange(0, limit)
}

function attachRenderDistance(material: THREE.PointsMaterial) {
  material.onBeforeCompile = (shader) => {
    shader.uniforms.uRenderDistance = { value: Math.max(0, props.renderDistance) }
    shader.vertexShader = `varying float vFlatDistance;\n${shader.vertexShader.replace(
      '#include <begin_vertex>',
      '#include <begin_vertex>\nvFlatDistance = length( position.xy );'
    )}`
    shader.fragmentShader = `uniform float uRenderDistance;\nvarying float vFlatDistance;\n${shader.fragmentShader.replace(
      '#include <clipping_planes_fragment>',
      '#include <clipping_planes_fragment>\nif ( uRenderDistance > 0.0 && vFlatDistance > uRenderDistance ) discard;'
    )}`
    renderDistanceUniforms.set(material, shader.uniforms.uRenderDistance)
  }
}

function colorForHeight(t: number): [number, number, number] {
  const color = new THREE.Color().setHSL(0.66 * (1 - t), 0.9, 0.55)
  return [color.r, color.g, color.b]
}

function colorForGround(t: number): [number, number, number] {
  const color = new THREE.Color().setHSL(0.6 - 0.53 * t, 0.85, 0.55)
  return [color.r, color.g, color.b]
}

function applyColors(geometry: THREE.BufferGeometry) {
  if (!cloud) return
  const count = cloud.count
  const colors = new Float32Array(count * 3)
  const mode = props.colorMode
  const hasRgb = !!cloud.rgb
  const hasIntensity = !!cloud.intensity
  let minZ = -1
  let maxZ = 1
  if (bbox) {
    minZ = bbox.min[2]
    maxZ = bbox.max[2]
  }
  const zRange = Math.max(0.001, maxZ - minZ)
  let iMin = 0
  let iMax = 1
  if (hasIntensity) {
    iMin = Number.POSITIVE_INFINITY
    iMax = Number.NEGATIVE_INFINITY
    for (let i = 0; i < count; i++) {
      const v = cloud.intensity![i]
      if (v < iMin) iMin = v
      if (v > iMax) iMax = v
    }
  }
  const iRange = Math.max(0.0001, iMax - iMin)
  for (let i = 0; i < count; i++) {
    const useRgb = hasRgb && mode === 'rgb'
    const useIntensity = hasIntensity && !useRgb && mode === 'intensity'
    if (mode === 'white') {
      colors[i * 3] = 0.86
      colors[i * 3 + 1] = 0.88
      colors[i * 3 + 2] = 0.92
    } else if (mode === 'ground') {
      const z = cloud.positions[i * 3 + 2]
      const t = Math.min(1, Math.max(0, (z - groundZ) / 3))
      const [r, g, b] = colorForGround(t)
      colors[i * 3] = r
      colors[i * 3 + 1] = g
      colors[i * 3 + 2] = b
    } else if (useRgb) {
      colors[i * 3] = cloud.rgb![i * 3] / 255
      colors[i * 3 + 1] = cloud.rgb![i * 3 + 1] / 255
      colors[i * 3 + 2] = cloud.rgb![i * 3 + 2] / 255
    } else if (useIntensity) {
      const [r, g, b] = colorForHeight((cloud.intensity![i] - iMin) / iRange)
      colors[i * 3] = r
      colors[i * 3 + 1] = g
      colors[i * 3 + 2] = b
    } else {
      const z = cloud.positions[i * 3 + 2]
      const [r, g, b] = colorForHeight((z - minZ) / zRange)
      colors[i * 3] = r
      colors[i * 3 + 1] = g
      colors[i * 3 + 2] = b
    }
  }
  geometry.setAttribute('color', new THREE.BufferAttribute(colors, 3))
}

function refreshColors() {
  if (!pointObject) return
  const geometry = pointObject.geometry
  geometry.deleteAttribute('color')
  applyColors(geometry)
  const attr = geometry.getAttribute('color') as THREE.BufferAttribute
  attr.needsUpdate = true
}

function makeLabelSprite(text: string, color: string): THREE.Sprite {
  const canvas = document.createElement('canvas')
  canvas.width = 384
  canvas.height = 96
  const ctx = canvas.getContext('2d')!
  const style = props.labelStyle
  const left = 4
  const top = 10
  const width = canvas.width - 8
  const height = canvas.height - 20
  ctx.clearRect(0, 0, canvas.width, canvas.height)
  ctx.font = 'bold 42px -apple-system, "PingFang SC", "Microsoft YaHei", sans-serif'
  ctx.textAlign = 'center'
  ctx.textBaseline = 'middle'
  const tx = canvas.width / 2
  const ty = canvas.height / 2 + 2
  if (style === 'plain') {
    ctx.lineWidth = 10
    ctx.lineJoin = 'round'
    ctx.strokeStyle = 'rgba(12, 15, 18, 0.92)'
    ctx.strokeText(text, tx, ty, canvas.width - 40)
    ctx.fillStyle = '#ffffff'
    ctx.fillText(text, tx, ty, canvas.width - 40)
  } else {
    ctx.beginPath()
    if (style === 'square') {
      ctx.rect(left, top, width, height)
    } else {
      ctx.roundRect(left, top, width, height, 14)
    }
    if (style === 'solid') {
      ctx.fillStyle = color
      ctx.fill()
    } else {
      ctx.fillStyle = 'rgba(12, 15, 18, 0.78)'
      ctx.fill()
      ctx.strokeStyle = color
      ctx.lineWidth = 4
      ctx.stroke()
    }
    ctx.fillStyle = '#ffffff'
    ctx.fillText(text, tx, ty, canvas.width - 40)
  }
  const texture = new THREE.CanvasTexture(canvas)
  texture.colorSpace = THREE.SRGBColorSpace
  const material = new THREE.SpriteMaterial({ map: texture, transparent: true, depthTest: false })
  const sprite = new THREE.Sprite(material)
  sprite.renderOrder = 999
  sprite.scale.set(8, 2, 1)
  return sprite
}

function disposeLabel(label: THREE.Sprite) {
  const material = label.material as THREE.SpriteMaterial
  material.map?.dispose()
  material.dispose()
}

function rebuildLabels() {
  for (const [id, entry] of boxEntries) {
    const annotation = props.annotations.find((a) => a.id === id)
    if (!annotation || !entry.label) continue
    const text = spriteText(annotation)
    const color = spriteColor(annotation)
    entry.group.remove(entry.label)
    disposeLabel(entry.label)
    entry.label = makeLabelSprite(text, color)
    entry.label.visible = props.showLabels
    entry.label.position.set(0, 0, vector(entry.data.size, [1, 1, 1])[2] / 2 + 0.9)
    entry.group.add(entry.label)
    entry.labelText = text
    entry.labelColor = color
  }
}

function createBoxEntry(annotation: Annotation): BoxEntry {
  const group = new THREE.Group()
  const color = new THREE.Color(labelColor(annotation.labelClassId))
  const lineMaterial = new THREE.LineBasicMaterial({ color, transparent: true, opacity: 0.95 })
  const line = new THREE.LineSegments(sharedEdgesGeometry, lineMaterial)
  const faceMaterial = new THREE.MeshBasicMaterial({
    color,
    transparent: true,
    opacity: 0.07,
    depthWrite: false,
    side: THREE.DoubleSide
  })
  const face = new THREE.Mesh(sharedBoxGeometry, faceMaterial)
  const pick = new THREE.Mesh(sharedBoxGeometry, new THREE.MeshBasicMaterial({
    transparent: true,
    opacity: 0,
    colorWrite: false,
    depthWrite: false
  }))
  pick.userData.boxId = annotation.id
  const arrowMaterial = new THREE.MeshBasicMaterial({ color, depthWrite: false, depthTest: false })
  const arrowShaft = new THREE.Mesh(sharedArrowShaft, arrowMaterial)
  const arrowHead = new THREE.Mesh(sharedArrowHead, arrowMaterial)
  arrowShaft.renderOrder = 5
  arrowHead.renderOrder = 5
  const arrowGroup = new THREE.Group()
  arrowGroup.add(arrowShaft, arrowHead)
  group.add(line, face, pick, arrowGroup)
  const text = spriteText(annotation)
  const tint = spriteColor(annotation)
  const sprite = makeLabelSprite(text, tint)
  sprite.visible = props.showLabels
  group.add(sprite)
  annotationGroup?.add(group)
  return {
    id: annotation.id,
    group,
    line,
    face,
    pick,
    arrow: { group: arrowGroup, shaft: arrowShaft, head: arrowHead, material: arrowMaterial },
    label: sprite,
    labelText: text,
    labelColor: tint,
    data: cloneBox(annotation.data),
    labelClassId: annotation.labelClassId
  }
}

function disposeArrow(arrow: BoxArrow) {
  arrow.material.dispose()
}

function applyArrow(entry: BoxEntry) {
  const arrow = entry.arrow
  arrow.group.visible = props.showArrow
  if (!props.showArrow) return
  arrow.material.color.set(props.arrowColor)
  const length = Math.max(0.05, props.arrowLength)
  const width = Math.max(0.002, props.arrowWidth)
  const headLength = Math.min(length * 0.4, Math.max(0.1, width * 6))
  const shaftLength = Math.max(0.001, length - headLength)
  arrow.shaft.scale.set(shaftLength, width, width)
  arrow.shaft.position.set(shaftLength / 2, 0, 0)
  arrow.head.scale.set(headLength, width * 2.4, width * 2.4)
  arrow.head.position.set(shaftLength + headLength / 2, 0, 0)
  const halfX = (vector(entry.data.size, [1, 1, 1])[0] || 0) / 2
  arrow.group.position.set(props.arrowPosition === 'front' ? halfX : 0, 0, 0)
}

function applyTransform(entry: BoxEntry) {
  const data = entry.data
  const center = vector(data.center)
  const size = vector(data.size, [1, 1, 1])
  entry.group.position.set(center[0], center[1], center[2])
  entry.group.rotation.set(Number(data.roll) || 0, Number(data.pitch) || 0, Number(data.yaw) || 0, 'ZYX')
  entry.line.scale.set(size[0], size[1], size[2])
  entry.face.scale.set(size[0], size[1], size[2])
  entry.pick.scale.set(size[0], size[1], size[2])
  if (entry.label) entry.label.position.set(0, 0, size[2] / 2 + 0.9)
}

function selectedEntry(): BoxEntry | undefined {
  return props.selectedId != null ? boxEntries.get(props.selectedId) : undefined
}

function isHidden(entry: BoxEntry): boolean {
  return props.hiddenLabelIds.includes(entry.labelClassId) || props.hiddenAnnotationIds.includes(entry.id)
}

function updateVisibility() {
  for (const entry of boxEntries.values()) {
    entry.group.visible = !isHidden(entry)
  }
  updateGizmo()
}

function updateGizmo() {
  if (!transformControls) return
  const entry = selectedEntry()
  if (!entry || props.readOnly || !props.gizmoMode || isHidden(entry)) {
    transformControls.detach()
    if (gizmoHelper) gizmoHelper.visible = false
    return
  }
  transformControls.setMode(props.gizmoMode)
  transformControls.attach(entry.group)
  if (gizmoHelper) gizmoHelper.visible = true
}

function updateFootprint() {
  if (!footprint) return
  const entry = selectedEntry()
  if (!entry || entry.group.visible === false) {
    footprint.visible = false
    return
  }
  const center = vector(entry.data.center)
  const size = vector(entry.data.size, [1, 1, 1])
  const yaw = Number(entry.data.yaw) || 0
  const hx = Math.max(0.05, size[0] / 2)
  const hy = Math.max(0.05, size[1] / 2)
  const cos = Math.cos(yaw)
  const sin = Math.sin(yaw)
  const corners: Array<[number, number]> = [[-hx, -hy], [hx, -hy], [hx, hy], [-hx, hy]]
  const attr = footprint.geometry.getAttribute('position') as THREE.BufferAttribute
  corners.forEach(([x, y], i) => {
    attr.setXYZ(i, center[0] + x * cos - y * sin, center[1] + x * sin + y * cos, center[2] - size[2] / 2 + 0.02)
  })
  attr.needsUpdate = true
  footprint.geometry.computeBoundingSphere()
  footprint.visible = true
}

function applyStyle(entry: BoxEntry) {
  const selected = entry.id === props.selectedId
  const color = new THREE.Color(selected ? 0xffcc00 : labelColor(entry.labelClassId))
  ;(entry.line.material as THREE.LineBasicMaterial).color.copy(color)
  ;(entry.line.material as THREE.LineBasicMaterial).opacity = selected ? 1 : 0.85
  ;(entry.face.material as THREE.MeshBasicMaterial).color.copy(color)
  ;(entry.face.material as THREE.MeshBasicMaterial).opacity = selected ? 0.2 : 0.06
  applyArrow(entry)
  if (entry.label) entry.label.visible = props.showLabels
}

function syncBoxes() {
  if (!annotationGroup) return
  const seen = new Set<string>()
  for (const annotation of props.annotations) {
    seen.add(annotation.id)
    let entry = boxEntries.get(annotation.id)
    if (!entry) {
      entry = createBoxEntry(annotation)
      boxEntries.set(annotation.id, entry)
    }
    entry.data = cloneBox(annotation.data)
    entry.labelClassId = annotation.labelClassId
    const gizmoEditing = gizmoStart != null && gizmoStart.entryId === annotation.id
    if (drag?.boxId !== annotation.id && !gizmoEditing) applyTransform(entry)
    const text = spriteText(annotation)
    const color = spriteColor(annotation)
    if (entry.label && (entry.labelText !== text || entry.labelColor !== color)) {
      entry.group.remove(entry.label)
      disposeLabel(entry.label)
      entry.label = makeLabelSprite(text, color)
      entry.label.position.set(0, 0, vector(entry.data.size, [1, 1, 1])[2] / 2 + 0.9)
      entry.group.add(entry.label)
      entry.labelText = text
      entry.labelColor = color
    }
    applyStyle(entry)
  }
  for (const [id, entry] of boxEntries) {
    if (!seen.has(id)) {
      annotationGroup.remove(entry.group)
      ;(entry.line.material as THREE.Material).dispose()
      ;(entry.face.material as THREE.Material).dispose()
      ;(entry.pick.material as THREE.Material).dispose()
      disposeArrow(entry.arrow)
      if (entry.label) disposeLabel(entry.label)
      boxEntries.delete(id)
    }
  }
  updateVisibility()
  updateFootprint()
  updateGizmo()
}

function fitAll() {
  if (!bbox || !camera || !controls) return
  const min = new THREE.Vector3(...bbox.min)
  const max = new THREE.Vector3(...bbox.max)
  const extent = Math.max(max.x - min.x, max.y - min.y, max.z - min.z, 5)
  const distance = Math.max(12, extent * 1.15)
  // Keep the point-cloud origin (0,0) at the centre of the main viewport;
  // only zoom out far enough to show the cloud around it.
  const center = new THREE.Vector3(0, 0, groundZ)
  controls.target.copy(center)
  camera.position.set(center.x + distance * 0.75, center.y - distance * 0.75, center.z + distance * 0.55)
  camera.up.set(0, 0, 1)
  syncControlsUp()
  controls.update()
}

function focusSelected() {
  const entry = props.selectedId ? boxEntries.get(props.selectedId) : undefined
  if (!entry || !camera || !controls) return
  const center = entry.group.position.clone()
  const direction = camera.position.clone().sub(controls.target).normalize()
  const distance = Math.max(6, vector(entry.data.size, [1, 1, 1])[0] * 3)
  controls.target.copy(center)
  camera.position.copy(center.clone().add(direction.multiplyScalar(distance)))
  controls.update()
}

function syncControlsUp() {
  if (!controls || !camera) return
  const quat = new THREE.Quaternion().setFromUnitVectors(camera.up, new THREE.Vector3(0, 1, 0))
    ; (controls as any)._quat.copy(quat)
    ; (controls as any)._quatInverse.copy(quat).invert()
}

function setViewPreset(preset: 'top' | 'front' | 'side' | 'perspective') {
  if (!camera || !controls) return
  const target = controls.target.clone()
  const distance = Math.max(12, sceneExtent * 1.2)
  if (preset === 'top') {
    camera.up.set(0, 0, 1)
    camera.position.set(target.x, target.y, target.z + distance)
  } else if (preset === 'front') {
    camera.up.set(0, 0, 1)
    camera.position.set(target.x + distance, target.y, target.z)
  } else if (preset === 'side') {
    camera.up.set(0, 0, 1)
    camera.position.set(target.x, target.y + distance, target.z)
  } else {
    camera.up.set(0, 0, 1)
    camera.position.set(target.x + distance * 0.7, target.y - distance * 0.7, target.z + distance * 0.5)
  }
  syncControlsUp()
  controls.update()
}

function switchMainCamera(mode: MainProjection) {
  if (!renderer || !controls || !camera) return
  const isOrtho = camera instanceof THREE.OrthographicCamera
  if ((mode === 'ortho') === isOrtho) return

  const position = camera.position.clone()
  const up = camera.up.clone()
  const target = controls.target.clone()
  const width = renderer.domElement.clientWidth
  const height = renderer.domElement.clientHeight
  const mainHeight = Math.max(1, height - orthoHeightCss(height))
  const aspect = width / mainHeight
  const distance = Math.max(0.5, position.distanceTo(target))

  let next: THREE.PerspectiveCamera | THREE.OrthographicCamera
  if (mode === 'ortho') {
    const halfH = distance * Math.tan(THREE.MathUtils.degToRad(30))
    next = new THREE.OrthographicCamera(-halfH * aspect, halfH * aspect, halfH, -halfH, 0.05, 8000)
  } else {
    next = new THREE.PerspectiveCamera(60, aspect, 0.05, 8000)
  }
  next.position.copy(position)
  next.up.copy(up)
  next.lookAt(target)
  next.updateProjectionMatrix()

  camera = next
  controls.object = next
  if (transformControls) transformControls.camera = next
  controls.update()
}

function canvasPoint(event: { clientX: number; clientY: number }) {
  const el = renderer!.domElement
  const rect = el.getBoundingClientRect()
  return {
    px: event.clientX - rect.left,
    py: event.clientY - rect.top,
    width: el.clientWidth,
    height: el.clientHeight
  }
}

function ndc(event: PointerEvent) {
  if (!renderer) return
  const { px, py, width, height } = canvasPoint(event)
  const mainHeight = Math.max(1, height - orthoHeightCss(height))
  pointer.x = (Math.min(px, width - 0.5) / Math.max(1, width)) * 2 - 1
  pointer.y = -(Math.min(py, mainHeight - 0.5) / mainHeight) * 2 + 1
}

function orthoHit(event: { clientX: number; clientY: number }): { index: number; ndc: THREE.Vector2 } | null {
  if (!renderer || !props.orthoEnabled) return null
  const { px, py, width, height } = canvasPoint(event)
  const orthoHeight = orthoHeightCss(height)
  if (orthoHeight <= 0 || py < height - orthoHeight) return null
  const paneWidth = width / 3
  const index = Math.max(0, Math.min(2, Math.floor(px / paneWidth)))
  return {
    index,
    ndc: new THREE.Vector2(
      ((px - index * paneWidth) / paneWidth) * 2 - 1,
      -((py - (height - orthoHeight)) / orthoHeight) * 2 + 1
    )
  }
}

function cameraRight(cam: THREE.Camera): THREE.Vector3 {
  return new THREE.Vector3().setFromMatrixColumn(cam.matrixWorld, 0).normalize()
}

function cameraUp(cam: THREE.Camera): THREE.Vector3 {
  return new THREE.Vector3().setFromMatrixColumn(cam.matrixWorld, 1).normalize()
}

function projectOrtho(cam: THREE.Camera, index: number, world: THREE.Vector3, width: number, height: number) {
  const p = world.clone().project(cam)
  const orthoHeight = orthoHeightCss(height)
  const paneWidth = width / 3
  return {
    x: index * paneWidth + ((p.x + 1) / 2) * paneWidth,
    y: height - orthoHeight + (1 - (p.y + 1) / 2) * orthoHeight
  }
}

function boxCorners(entry: BoxEntry): THREE.Vector3[] {
  const size = vector(entry.data.size, [1, 1, 1])
  const corners: THREE.Vector3[] = []
  for (const sx of [-1, 1]) {
    for (const sy of [-1, 1]) {
      for (const sz of [-1, 1]) {
        corners.push(
          new THREE.Vector3((sx * size[0]) / 2, (sy * size[1]) / 2, (sz * size[2]) / 2)
            .applyQuaternion(entry.group.quaternion)
            .add(entry.group.position)
        )
      }
    }
  }
  return corners
}

function orthoRectOf(entry: BoxEntry, index: number) {
  if (!renderer) return null
  const width = renderer.domElement.clientWidth
  const height = renderer.domElement.clientHeight
  const cam = orthoCameras[index]
  let left = Infinity
  let right = -Infinity
  let top = Infinity
  let bottom = -Infinity
  for (const corner of boxCorners(entry)) {
    const p = projectOrtho(cam, index, corner, width, height)
    left = Math.min(left, p.x)
    right = Math.max(right, p.x)
    top = Math.min(top, p.y)
    bottom = Math.max(bottom, p.y)
  }
  return { left, right, top, bottom }
}

function dominantAxis(entry: BoxEntry, dir: THREE.Vector3): { axis: 0 | 1 | 2; unit: THREE.Vector3 } {
  const axes = [
    new THREE.Vector3(1, 0, 0).applyQuaternion(entry.group.quaternion),
    new THREE.Vector3(0, 1, 0).applyQuaternion(entry.group.quaternion),
    new THREE.Vector3(0, 0, 1).applyQuaternion(entry.group.quaternion)
  ]
  let axis: 0 | 1 | 2 = 0
  let best = -1
  axes.forEach((a, i) => {
    const d = Math.abs(a.dot(dir))
    if (d > best) {
      best = d
      axis = i as 0 | 1 | 2
    }
  })
  return { axis, unit: axes[axis].normalize() }
}

function orthoClampedRect(entry: BoxEntry, index: number, width: number, height: number) {
  const raw = orthoRectOf(entry, index)
  if (!raw) return null
  const orthoHeight = orthoHeightCss(height)
  const paneWidth = width / 3
  const x0 = index * paneWidth
  const x1 = (index + 1) * paneWidth
  const y0 = height - orthoHeight
  return {
    left: Math.max(raw.left, x0),
    right: Math.min(raw.right, x1),
    top: Math.max(raw.top, y0),
    bottom: Math.min(raw.bottom, height),
    raw
  }
}

function axisHandleAt(
  entry: BoxEntry,
  cam: THREE.Camera,
  index: number,
  dirScreen: THREE.Vector3,
  px: number,
  py: number
): OrthoAxisHandle {
  const { axis, unit } = dominantAxis(entry, dirScreen)
  const size = vector(entry.data.size, [1, 1, 1])
  const half = size[axis] / 2
  const center = entry.group.position
  const width = renderer!.domElement.clientWidth
  const height = renderer!.domElement.clientHeight
  const plus = projectOrtho(cam, index, center.clone().addScaledVector(unit, half), width, height)
  const minus = projectOrtho(cam, index, center.clone().addScaledVector(unit, -half), width, height)
  const dp = (plus.x - px) ** 2 + (plus.y - py) ** 2
  const dm = (minus.x - px) ** 2 + (minus.y - py) ** 2
  return { axis, sign: dp <= dm ? 1 : -1, unit }
}

function orthoZoneAt(ortho: { index: number; ndc: THREE.Vector2 }, entry: BoxEntry, px: number, py: number): OrthoZone | null {
  if (!renderer) return null
  const width = renderer.domElement.clientWidth
  const height = renderer.domElement.clientHeight
  const rect = orthoClampedRect(entry, ortho.index, width, height)
  if (!rect) return null
  const cam = orthoCameras[ortho.index]
  const right = cameraRight(cam)
  const up = cameraUp(cam)
  const cx = (rect.left + rect.right) / 2
  if (ortho.index === 0) {
    const segTop = height - orthoHeightCss(height)
    const dirX = cx
    const dirY = Math.max(segTop + 12, rect.top - ORTHO_DIR_OFFSET)
    if (Math.hypot(px - dirX, py - dirY) <= ORTHO_DIR_PX) {
      return { kind: 'direction', axes: [], cursor: 'grab' }
    }
  }
  if (rect.right - rect.left <= 2 || rect.bottom - rect.top <= 2) return null
  const corners = [
    { x: rect.left, y: rect.top, cursor: 'nwse-resize' },
    { x: rect.right, y: rect.top, cursor: 'nesw-resize' },
    { x: rect.right, y: rect.bottom, cursor: 'nwse-resize' },
    { x: rect.left, y: rect.bottom, cursor: 'nesw-resize' }
  ]
  for (const corner of corners) {
    if (Math.abs(px - corner.x) <= ORTHO_CORNER_PX && Math.abs(py - corner.y) <= ORTHO_CORNER_PX) {
      return {
        kind: 'corner',
        axes: [axisHandleAt(entry, cam, ortho.index, right, px, py), axisHandleAt(entry, cam, ortho.index, up, px, py)],
        cursor: corner.cursor
      }
    }
  }
  const inX = px >= rect.left - ORTHO_EDGE_PX && px <= rect.right + ORTHO_EDGE_PX
  const inY = py >= rect.top - ORTHO_EDGE_PX && py <= rect.bottom + ORTHO_EDGE_PX
  if (inX && inY) {
    const candidates = [
      { vertical: true, d: Math.abs(py - rect.top), okay: inX },
      { vertical: true, d: Math.abs(py - rect.bottom), okay: inX },
      { vertical: false, d: Math.abs(px - rect.left), okay: inY },
      { vertical: false, d: Math.abs(px - rect.right), okay: inY }
    ].filter((c) => c.okay).sort((a, b) => a.d - b.d)
    if (candidates.length && candidates[0].d <= ORTHO_EDGE_PX) {
      const vertical = candidates[0].vertical
      return {
        kind: 'edge',
        axes: [axisHandleAt(entry, cam, ortho.index, vertical ? up : right, px, py)],
        cursor: vertical ? 'ns-resize' : 'ew-resize'
      }
    }
  }
  if (px >= rect.left && px <= rect.right && py >= rect.top && py <= rect.bottom) {
    return { kind: 'move', axes: [], cursor: 'move' }
  }
  return null
}

function orthoViewPlane(index: number, center: THREE.Vector3): THREE.Plane {
  const cam = orthoCameras[index]
  const normal = new THREE.Vector3()
  cam.getWorldDirection(normal)
  return new THREE.Plane().setFromNormalAndCoplanarPoint(normal, center)
}

function orthoWorld(ortho: { index: number; ndc: THREE.Vector2 }, plane: THREE.Plane): THREE.Vector3 | null {
  if (!raycaster) return null
  raycaster.setFromCamera(ortho.ndc, orthoCameras[ortho.index])
  return raycaster.ray.intersectPlane(plane, new THREE.Vector3())
}

function angleInView(world: THREE.Vector3, center: THREE.Vector3, right: THREE.Vector3, up: THREE.Vector3) {
  const v = world.clone().sub(center)
  return Math.atan2(v.dot(up), v.dot(right))
}

function startOrthoDrag(
  event: PointerEvent,
  ortho: { index: number; ndc: THREE.Vector2 },
  entry: BoxEntry,
  zone: OrthoZone
) {
  if (!renderer) return
  const cam = orthoCameras[ortho.index]
  const center = entry.group.position.clone()
  const plane = orthoViewPlane(ortho.index, center)
  const startWorld = orthoWorld(ortho, plane)
  if (!startWorld) return
  const right = cameraRight(cam)
  const up = cameraUp(cam)
  const mode: OrthoDragState['mode'] =
    zone.kind === 'move' ? 'move' : zone.kind === 'direction' ? 'rotate' : 'resize'
  orthoDrag = {
    boxId: entry.id,
    index: ortho.index,
    pointerId: event.pointerId,
    mode,
    axes: zone.axes,
    startData: cloneBox(entry.data),
    startWorld,
    plane,
    center,
    right,
    up,
    startAngle: mode === 'rotate' ? angleInView(startWorld, center, right, up) : 0,
    moved: false,
    cursor: zone.cursor
  }
  renderer.domElement.style.cursor = zone.cursor
  renderer.domElement.setPointerCapture(event.pointerId)
}

function updateOrthoDrag(event: PointerEvent) {
  const state = orthoDrag
  if (!state || !renderer) return
  const entry = boxEntries.get(state.boxId)
  if (!entry) return
  const { px, py, width, height } = canvasPoint(event)
  const orthoHeight = orthoHeightCss(height)
  const paneWidth = width / 3
  const ndcValue = new THREE.Vector2(
    ((px - state.index * paneWidth) / Math.max(1, paneWidth)) * 2 - 1,
    -((py - (height - orthoHeight)) / Math.max(1, orthoHeight)) * 2 + 1
  )
  const point = orthoWorld({ index: state.index, ndc: ndcValue }, state.plane)
  if (!point) return
  const startCenter = vector(state.startData.center)
  const startSize = vector(state.startData.size, [1, 1, 1])

  if (state.mode === 'move') {
    const delta = point.clone().sub(state.startWorld)
    if (delta.lengthSq() > 1e-8) state.moved = true
    entry.data.center = [startCenter[0] + delta.x, startCenter[1] + delta.y, startCenter[2] + delta.z]
  } else if (state.mode === 'rotate') {
    let angle = angleInView(point, state.center, state.right, state.up)
    let delta = angle - state.startAngle
    while (delta > Math.PI) delta -= Math.PI * 2
    while (delta < -Math.PI) delta += Math.PI * 2
    if (Math.abs(delta) > 1e-4) state.moved = true
    let yaw = (Number(state.startData.yaw) || 0) + delta
    if (event.shiftKey) {
      const step = Math.PI / 12
      yaw = Math.round(yaw / step) * step
    }
    entry.data.yaw = yaw
  } else {
    const delta = point.clone().sub(state.startWorld)
    if (delta.lengthSq() > 1e-8) state.moved = true
    const size: [number, number, number] = [startSize[0], startSize[1], startSize[2]]
    const center = new THREE.Vector3(startCenter[0], startCenter[1], startCenter[2])
    for (const handle of state.axes) {
      const next = Math.max(0.1, startSize[handle.axis] + handle.sign * delta.dot(handle.unit))
      const applied = next - startSize[handle.axis]
      size[handle.axis] = next
      center.addScaledVector(handle.unit, (handle.sign * applied) / 2)
    }
    entry.data.size = size
    entry.data.center = [center.x, center.y, center.z]
  }
  applyTransform(entry)
  updateFootprint()
}

function finishOrthoDrag() {
  const state = orthoDrag
  orthoDrag = null
  if (!state) return
  if (renderer) {
    try {
      renderer.domElement.releasePointerCapture(state.pointerId)
    } catch {
      // pointer capture may already be released
    }
    renderer.domElement.style.cursor = 'default'
  }
  const entry = boxEntries.get(state.boxId)
  if (!entry) return
  if (state.moved) emit('change', entry.id, cloneBox(entry.data))
  else applyTransform(entry)
}

function orthoCursor(ortho: { index: number; ndc: THREE.Vector2 }, px: number, py: number): string {
  const selected = selectedEntry()
  if (selected && !props.readOnly && !isHidden(selected)) {
    const zone = orthoZoneAt(ortho, selected, px, py)
    if (zone) return zone.cursor
  }
  const hit = pickBox(orthoCameras[ortho.index], ortho.ndc)
  return hit ? 'pointer' : 'default'
}

const SVG_NS = 'http://www.w3.org/2000/svg'

function svgEl<K extends keyof SVGElementTagNameMap>(tag: K): SVGElementTagNameMap[K] {
  return document.createElementNS(SVG_NS, tag)
}

function initOverlay() {
  const svg = orthoSvg.value
  if (!svg) return
  overlayViews = []
  while (svg.firstChild) svg.removeChild(svg.firstChild)
  for (let i = 0; i < 3; i++) {
    const frame = svgEl('rect')
    frame.setAttribute('fill', 'none')
    frame.setAttribute('stroke', ORTHO_COLOR)
    frame.setAttribute('stroke-width', '1.2')
    frame.setAttribute('stroke-dasharray', '5 3')
    frame.setAttribute('opacity', '0.85')
    const corners = Array.from({ length: 4 }, () => {
      const h = svgEl('rect')
      h.setAttribute('width', '8')
      h.setAttribute('height', '8')
      h.setAttribute('rx', '1')
      h.setAttribute('fill', 'rgba(17,22,29,0.85)')
      h.setAttribute('stroke', ORTHO_COLOR)
      h.setAttribute('stroke-width', '1.2')
      return h
    })
    const edges = Array.from({ length: 4 }, () => {
      const h = svgEl('rect')
      h.setAttribute('width', '6')
      h.setAttribute('height', '6')
      h.setAttribute('rx', '1')
      h.setAttribute('fill', ORTHO_COLOR)
      h.setAttribute('opacity', '0.7')
      return h
    })
    const move = svgEl('circle')
    move.setAttribute('r', '5')
    move.setAttribute('fill', 'rgba(255,204,0,0.18)')
    move.setAttribute('stroke', ORTHO_COLOR)
    move.setAttribute('stroke-width', '1.2')
    const dirLine = svgEl('line')
    dirLine.setAttribute('stroke', ORTHO_COLOR)
    dirLine.setAttribute('stroke-width', '1')
    dirLine.setAttribute('stroke-dasharray', '3 2')
    const dirHandle = svgEl('circle')
    dirHandle.setAttribute('r', '4.5')
    dirHandle.setAttribute('fill', ORTHO_COLOR)
    for (const el of [frame, ...corners, ...edges, move, dirLine, dirHandle]) svg.appendChild(el)
    overlayViews.push({ frame, corners, edges, move, dirLine, dirHandle })
  }
  svg.style.display = 'none'
}

function hideOverlayView(view: OverlayView) {
  view.frame.style.display = 'none'
  for (const el of [...view.corners, ...view.edges, view.move, view.dirLine, view.dirHandle]) {
    el.style.display = 'none'
  }
}

function updateOrthoOverlay() {
  const svg = orthoSvg.value
  if (!svg || !renderer) return
  const width = renderer.domElement.clientWidth
  const height = renderer.domElement.clientHeight
  const orthoHeight = orthoHeightCss(height)
  if (orthoHeight <= 0 || overlayViews.length !== 3 || !width || !height) {
    svg.style.display = 'none'
    return
  }
  svg.style.display = ''
  svg.setAttribute('width', String(width))
  svg.setAttribute('height', String(height))
  svg.setAttribute('viewBox', `0 0 ${width} ${height}`)
  const entry = selectedEntry()
  const show = !!entry && !isHidden(entry)
  const editable = show && !props.readOnly
  for (let i = 0; i < 3; i++) {
    const view = overlayViews[i]
    if (!show || !entry) {
      hideOverlayView(view)
      continue
    }
    const rect = orthoClampedRect(entry, i, width, height)
    if (!rect) {
      hideOverlayView(view)
      continue
    }
    const x = rect.left
    const y = rect.top
    const w = Math.max(1, rect.right - rect.left)
    const h = Math.max(1, rect.bottom - rect.top)
    view.frame.setAttribute('x', String(x))
    view.frame.setAttribute('y', String(y))
    view.frame.setAttribute('width', String(w))
    view.frame.setAttribute('height', String(h))
    view.frame.style.display = ''
    const cornerPos: Array<[number, number]> = [
      [x, y],
      [x + w, y],
      [x + w, y + h],
      [x, y + h]
    ]
    cornerPos.forEach(([cx, cy], k) => {
      const el = view.corners[k]
      el.setAttribute('x', String(cx - 4))
      el.setAttribute('y', String(cy - 4))
      el.style.display = editable ? '' : 'none'
    })
    const edgePos: Array<[number, number]> = [
      [x + w / 2, y],
      [x + w, y + h / 2],
      [x + w / 2, y + h],
      [x, y + h / 2]
    ]
    edgePos.forEach(([cx, cy], k) => {
      const el = view.edges[k]
      el.setAttribute('x', String(cx - 3))
      el.setAttribute('y', String(cy - 3))
      el.style.display = editable ? '' : 'none'
    })
    view.move.setAttribute('cx', String(x + w / 2))
    view.move.setAttribute('cy', String(y + h / 2))
    view.move.style.display = editable ? '' : 'none'
    if (i === 0 && editable) {
      const dirX = x + w / 2
      const dirY = Math.max(height - orthoHeight + 12, y - ORTHO_DIR_OFFSET)
      view.dirLine.setAttribute('x1', String(dirX))
      view.dirLine.setAttribute('y1', String(y))
      view.dirLine.setAttribute('x2', String(dirX))
      view.dirLine.setAttribute('y2', String(dirY))
      view.dirHandle.setAttribute('cx', String(dirX))
      view.dirHandle.setAttribute('cy', String(dirY))
      view.dirLine.style.display = ''
      view.dirHandle.style.display = ''
    } else {
      view.dirLine.style.display = 'none'
      view.dirHandle.style.display = 'none'
    }
  }
}

function localPointExtents(entry: BoxEntry, margin = 2.2) {
  if (!cloud || !cloud.count) return null
  const size = vector(entry.data.size, [1, 1, 1])
  const inv = new THREE.Quaternion()
    .setFromEuler(
      new THREE.Euler(Number(entry.data.roll) || 0, Number(entry.data.pitch) || 0, Number(entry.data.yaw) || 0, 'ZYX')
    )
    .invert()
  const c = entry.group.position
  const halfX = (size[0] * margin) / 2 + 0.3
  const halfY = (size[1] * margin) / 2 + 0.3
  const halfZ = (size[2] * margin) / 2 + 0.3
  const min: [number, number, number] = [Infinity, Infinity, Infinity]
  const max: [number, number, number] = [-Infinity, -Infinity, -Infinity]
  const pos = cloud.positions
  const v = new THREE.Vector3()
  let count = 0
  for (let i = 0; i < cloud.count; i++) {
    v.set(pos[i * 3] - c.x, pos[i * 3 + 1] - c.y, pos[i * 3 + 2] - c.z).applyQuaternion(inv)
    if (Math.abs(v.x) > halfX || Math.abs(v.y) > halfY || Math.abs(v.z) > halfZ) continue
    count++
    if (v.x < min[0]) min[0] = v.x
    if (v.y < min[1]) min[1] = v.y
    if (v.z < min[2]) min[2] = v.z
    if (v.x > max[0]) max[0] = v.x
    if (v.y > max[1]) max[1] = v.y
    if (v.z > max[2]) max[2] = v.z
  }
  if (count < 5) return null
  return { min, max, count }
}

// Fit the box to its points along the given local axes (SUSTechPOINTS auto-shrink).
function fitBoxAxes(entry: BoxEntry, axes: number[]): boolean {
  const ext = localPointExtents(entry)
  if (!ext) return false
  const size = vector(entry.data.size, [1, 1, 1]) as [number, number, number]
  const center = new THREE.Vector3(...vector(entry.data.center))
  const quat = entry.group.quaternion
  const changed = new Set<number>()
  for (const axis of axes) {
    const lo = ext.min[axis]
    const hi = ext.max[axis]
    if (!Number.isFinite(lo) || hi - lo < 0.05) continue
    size[axis] = Math.max(0.1, hi - lo)
    const mid = (lo + hi) / 2
    const unit = new THREE.Vector3(axis === 0 ? 1 : 0, axis === 1 ? 1 : 0, axis === 2 ? 1 : 0).applyQuaternion(quat)
    center.addScaledVector(unit, mid)
    changed.add(axis)
  }
  if (!changed.size) return false
  entry.data.size = size
  entry.data.center = [center.x, center.y, center.z]
  applyTransform(entry)
  updateFootprint()
  return true
}

// Labeling aid borrowed from SUSTechPOINTS' auto_rotate_xyz: snap a freshly
// created box tightly onto the nearby points and align its yaw to the
// minimum-area footprint of those points.
function autoFitNewBox(data: BoxData): BoxData {
  if (!cloud || cloud.count < 16) return data
  const c = new THREE.Vector3(...vector(data.center))
  const size = vector(data.size, [1, 1, 1])
  const limX = Math.max(2.4, size[0] * 0.9)
  const limY = Math.max(2.4, size[1] * 0.9)
  const zLow = c.z - size[2] / 2 - 0.8
  const zHigh = c.z + size[2] * 1.5
  const xs: number[] = []
  const ys: number[] = []
  const zs: number[] = []
  const pos = cloud.positions
  for (let i = 0; i < cloud.count; i++) {
    const x = pos[i * 3] - c.x
    const y = pos[i * 3 + 1] - c.y
    const z = pos[i * 3 + 2]
    if (x < -limX || x > limX || y < -limY || y > limY) continue
    if (z < zLow || z > zHigh) continue
    xs.push(x)
    ys.push(y)
    zs.push(z)
  }
  if (xs.length < 8) return data
  let zMin = Infinity
  let zMax = -Infinity
  for (const z of zs) {
    if (z < zMin) zMin = z
    if (z > zMax) zMax = z
  }
  const floor = zMin + 0.15
  let bestAngle = 0
  let bestArea = Infinity
  let bestMinX = 0
  let bestMaxX = 0
  let bestMinY = 0
  let bestMaxY = 0
  for (let deg = 0; deg < 180; deg += 5) {
    const a = (deg * Math.PI) / 180
    const cos = Math.cos(a)
    const sin = Math.sin(a)
    let minx = Infinity
    let maxx = -Infinity
    let miny = Infinity
    let maxy = -Infinity
    let n = 0
    for (let j = 0; j < xs.length; j++) {
      if (zs[j] < floor) continue
      const rx = cos * xs[j] + sin * ys[j]
      const ry = -sin * xs[j] + cos * ys[j]
      if (rx < minx) minx = rx
      if (rx > maxx) maxx = rx
      if (ry < miny) miny = ry
      if (ry > maxy) maxy = ry
      n++
    }
    if (n < 5) continue
    const area = (maxx - minx) * (maxy - miny)
    if (area < bestArea) {
      bestArea = area
      bestAngle = a
      bestMinX = minx
      bestMaxX = maxx
      bestMinY = miny
      bestMaxY = maxy
    }
  }
  if (!Number.isFinite(bestArea)) return data
  const span = Math.max(8, Math.max(size[0], size[1]) * 2.5)
  const cos = Math.cos(bestAngle)
  const sin = Math.sin(bestAngle)
  const mx = (bestMinX + bestMaxX) / 2
  const my = (bestMinY + bestMaxY) / 2
  return {
    ...data,
    center: [c.x + mx * cos - my * sin, c.y + mx * sin + my * cos, (zMin + zMax) / 2],
    size: [
      Math.min(span, Math.max(0.3, bestMaxX - bestMinX)),
      Math.min(span, Math.max(0.3, bestMaxY - bestMinY)),
      Math.min(8, Math.max(0.3, zMax - zMin))
    ],
    yaw: bestAngle
  }
}

function onDoubleClick(event: MouseEvent) {
  if (!renderer || props.readOnly) return
  const ortho = orthoHit(event)
  if (!ortho) return
  const entry = selectedEntry()
  if (!entry || isHidden(entry)) return
  const { px, py } = canvasPoint(event)
  const zone = orthoZoneAt(ortho, entry, px, py)
  if (!zone) return
  event.preventDefault()
  if (zone.kind === 'direction') {
    entry.data.yaw = (Number(entry.data.yaw) || 0) + Math.PI
    applyTransform(entry)
    updateFootprint()
    emit('change', entry.id, cloneBox(entry.data))
    return
  }
  const cam = orthoCameras[ortho.index]
  const axes =
    zone.kind === 'move'
      ? [dominantAxis(entry, cameraRight(cam)).axis, dominantAxis(entry, cameraUp(cam)).axis]
      : zone.axes.map((a) => a.axis)
  if (fitBoxAxes(entry, [...new Set(axes)])) emit('change', entry.id, cloneBox(entry.data))
}

function pickBox(useCamera?: THREE.Camera, ndcValue?: THREE.Vector2): BoxEntry | null {
  if (!raycaster || !annotationGroup) return null
  const cam = useCamera || camera
  if (!cam) return null
  raycaster.setFromCamera(ndcValue || pointer, cam)
  const picks: THREE.Object3D[] = []
  for (const entry of boxEntries.values()) if (entry.group.visible) picks.push(entry.pick)
  const hits = raycaster.intersectObjects(picks, false)
  if (!hits.length) return null
  const id = hits[0].object.userData.boxId as string
  return boxEntries.get(id) || null
}

function groundPoint(): THREE.Vector3 | null {
  if (!raycaster || !camera) return null
  raycaster.setFromCamera(pointer, camera)
  const plane = new THREE.Plane(new THREE.Vector3(0, 0, 1), -groundZ)
  const point = new THREE.Vector3()
  return raycaster.ray.intersectPlane(plane, point)
}

function makePreview(): THREE.Group {
  const material = new THREE.LineBasicMaterial({ color: 0x00e5ff, transparent: true, opacity: 0.9 })
  const line = new THREE.LineSegments(sharedEdgesGeometry, material)
  const group = new THREE.Group()
  group.add(line)
  group.renderOrder = 10
  return group
}

function updatePreview(group: THREE.Group, center: [number, number, number], size: [number, number, number], yaw = 0) {
  group.position.set(center[0], center[1], center[2])
  group.rotation.set(0, 0, yaw, 'ZYX')
  ;(group.children[0] as THREE.LineSegments).scale.set(size[0], size[1], size[2])
}

function onOrthoPointerCapture(event: PointerEvent) {
  if (!renderer || event.target !== renderer.domElement) return
  if (event.type === 'pointerdown') {
    if (!orthoHit(event)) return
    // Consume the event before OrbitControls/TransformControls see it, so
    // mouse actions in the ortho strip never move the main camera or gizmo.
    event.stopPropagation()
    if (event.button === 0) onPointerDown(event)
    else event.preventDefault()
    return
  }
  if (event.type === 'pointermove') {
    if (!orthoDrag && (!orthoHit(event) || drag || gizmoBusy || transformControls?.axis)) return
    event.stopPropagation()
    onPointerMove(event)
    return
  }
  if (event.type === 'pointerup' || event.type === 'pointercancel') {
    if (!orthoDrag && (!orthoHit(event) || drag)) return
    event.stopPropagation()
    if (event.type === 'pointercancel') {
      finishOrthoDrag()
    } else {
      onPointerUp(event)
    }
  }
}

function onWheel(event: WheelEvent) {
  if (!renderer || !props.orthoEnabled) return
  if (event.target !== renderer.domElement) return
  if (!orthoHit(event)) return
  event.preventDefault()
  event.stopPropagation()
  const speed = Math.max(0.2, props.zoomSpeed)
  const factor = event.deltaY > 0 ? 1 + 0.12 * speed : 1 - 0.11 * speed
  orthoZoom = Math.min(2, Math.max(0.6, orthoZoom * factor))
}

function onPointerDown(event: PointerEvent) {
  if (event.button === 2) {
    rightDownAt = { x: event.clientX, y: event.clientY }
    return
  }
  if (event.button !== 0 || !renderer) return
  if (gizmoBusy || transformControls?.axis) return
  if (performance.now() < gizmoCooldown) return

  const ortho = orthoHit(event)
  if (ortho) {
    const { px, py } = canvasPoint(event)
    const selected = selectedEntry()
    if (selected && !props.readOnly && !isHidden(selected)) {
      const zone = orthoZoneAt(ortho, selected, px, py)
      if (zone) {
        startOrthoDrag(event, ortho, selected, zone)
        event.preventDefault()
        return
      }
    }
    const hit = pickBox(orthoCameras[ortho.index], ortho.ndc)
    if (hit) emit('select', hit.id)
    if (hit && !props.readOnly) {
      const rect = orthoClampedRect(hit, ortho.index, renderer.domElement.clientWidth, renderer.domElement.clientHeight)
      if (rect && px >= rect.left && px <= rect.right && py >= rect.top && py <= rect.bottom) {
        startOrthoDrag(event, ortho, hit, { kind: 'move', axes: [], cursor: 'move' })
      }
    }
    event.preventDefault()
    return
  }

  ndc(event)
  const hit = pickBox()

  if (props.tool === 'create' && !props.readOnly) {
    const point = groundPoint()
    if (!point) return
    const preview = makePreview()
    scene?.add(preview)
    drag = {
      mode: 'draw',
      startX: event.clientX,
      startY: event.clientY,
      moved: false,
      startWorld: point.clone(),
      planeZ: groundZ,
      previewGroup: preview
    }
    updatePreview(preview, [point.x, point.y, groundZ + 0.8], [0.6, 0.6, 1.6])
    if (controls) controls.enabled = false
    renderer.domElement.setPointerCapture(event.pointerId)
    event.preventDefault()
    return
  }

  if (hit) {
    const canDrag =
      !props.readOnly &&
      !props.gizmoMode &&
      (props.tool === 'rotate' || props.tool === 'scale' || (props.tool === 'select' && props.dragBoxes))
    emit('select', hit.id)
    if (canDrag) {
      const startData = cloneBox(hit.data)
      const state: DragState = {
        mode: props.tool === 'select' ? 'move' : props.tool,
        boxId: hit.id,
        startX: event.clientX,
        startY: event.clientY,
        moved: false,
        startData,
        startSize: vector(startData.size, [1, 1, 1]),
        startYaw: Number(startData.yaw) || 0
      }
      if (props.tool === 'select') {
        const point = groundPoint()
        if (point) state.startWorld = point.clone()
        state.planeZ = hit.group.position.z
      }
      drag = state
      if (controls) controls.enabled = false
      renderer.domElement.style.cursor = 'grabbing'
      renderer.domElement.setPointerCapture(event.pointerId)
      event.preventDefault()
    }
  }
}

function onPointerMove(event: PointerEvent) {
  if (!renderer) return
  if (orthoDrag) {
    updateOrthoDrag(event)
    event.preventDefault()
    return
  }
  if (gizmoBusy || transformControls?.axis) return

  const ortho = orthoHit(event)
  if (ortho) {
    const { px, py } = canvasPoint(event)
    renderer.domElement.style.cursor = orthoCursor(ortho, px, py)
    return
  }

  ndc(event)
  const state = drag
  if (!state) {
    const hit = props.readOnly ? null : pickBox()
    const draggable = hit && props.tool === 'select' && props.dragBoxes && !props.gizmoMode && !props.readOnly
    renderer.domElement.style.cursor = draggable
      ? 'grab'
      : hit
        ? 'pointer'
        : props.tool === 'create' && !props.readOnly
          ? 'crosshair'
          : 'default'
    return
  }
  const dx = event.clientX - state.startX
  const dy = event.clientY - state.startY
  if (Math.abs(dx) + Math.abs(dy) > 3) state.moved = true

  if (state.mode === 'draw' && state.startWorld && state.previewGroup) {
    const point = groundPoint()
    if (!point) return
    const start = state.startWorld
    const minX = Math.min(start.x, point.x)
    const maxX = Math.max(start.x, point.x)
    const minY = Math.min(start.y, point.y)
    const maxY = Math.max(start.y, point.y)
    const width = Math.max(0.5, maxX - minX)
    const depth = Math.max(0.5, maxY - minY)
    const center: [number, number, number] = [(minX + maxX) / 2, (minY + maxY) / 2, groundZ + 0.8]
    updatePreview(state.previewGroup, center, [width, depth, 1.6], 0)
    event.preventDefault()
    return
  }

  const entry = state.boxId ? boxEntries.get(state.boxId) : undefined
  if (!entry || !state.startData) return

  if (state.mode === 'move' && state.startWorld && state.planeZ != null) {
    const point = groundPoint()
    if (!point) return
    const startCenter = vector(state.startData.center)
    let deltaX = point.x - state.startWorld.x
    let deltaY = point.y - state.startWorld.y
    if (event.shiftKey) {
      if (Math.abs(deltaX) > Math.abs(deltaY)) deltaY = 0
      else deltaX = 0
    }
    entry.data.center = [startCenter[0] + deltaX, startCenter[1] + deltaY, startCenter[2]]
    entry.group.position.set(entry.data.center[0], entry.data.center[1], entry.data.center[2])
    if (entry.label) entry.label.position.set(0, 0, vector(entry.data.size, [1, 1, 1])[2] / 2 + 0.9)
  } else if (state.mode === 'rotate') {
    let yaw = (state.startYaw || 0) + dx * 0.01
    if (event.shiftKey) {
      const step = Math.PI / 12
      yaw = Math.round(yaw / step) * step
    }
    entry.data.yaw = yaw
    entry.group.rotation.z = yaw
  } else if (state.mode === 'scale' && state.startSize) {
    const factorXY = Math.max(0.15, 1 + dx * 0.008)
    const factorZ = Math.max(0.15, 1 - dy * 0.008)
    const size: [number, number, number] = [
      Math.max(0.1, state.startSize[0] * factorXY),
      Math.max(0.1, state.startSize[1] * factorXY),
      Math.max(0.1, state.startSize[2] * factorZ)
    ]
    entry.data.size = size
    entry.line.scale.set(...size)
    entry.face.scale.set(...size)
    entry.pick.scale.set(...size)
    if (entry.label) entry.label.position.set(0, 0, size[2] / 2 + 0.9)
  }
  event.preventDefault()
}

function onPointerUp(event: PointerEvent) {
  if (!renderer) return
  if (event.button === 2) {
    const start = rightDownAt
    rightDownAt = null
    if (!start) return
    if (Math.hypot(event.clientX - start.x, event.clientY - start.y) > 5) return
    if (orthoHit(event)) return
    ndc(event)
    const hit = pickBox()
    if (hit) emit('select', hit.id)
    emit('menu', hit ? hit.id : null, event.clientX, event.clientY)
    return
  }
  if (orthoDrag) {
    finishOrthoDrag()
    return
  }
  if (gizmoBusy) return
  if (performance.now() < gizmoCooldown) return
  if (!drag && orthoHit(event)) return
  ndc(event)
  const state = drag
  drag = null
  if (controls) controls.enabled = true
  renderer.domElement.releasePointerCapture?.(event.pointerId)
  renderer.domElement.style.cursor = props.readOnly
    ? 'default'
    : pickBox()
      ? props.tool === 'select' && props.dragBoxes && !props.gizmoMode
        ? 'grab'
        : 'pointer'
      : 'default'

  if (!state) {
    if (!props.readOnly) {
      const hit = pickBox()
      if (hit) emit('select', hit.id)
    }
    return
  }

  if (state.mode === 'draw') {
    if (state.previewGroup) {
      scene?.remove(state.previewGroup)
      const line = state.previewGroup.children[0] as THREE.LineSegments
      ;(line.material as THREE.Material).dispose()
    }
    const point = state.startWorld
    if (!point) return
    let data: BoxData
    if (state.moved) {
      const end = groundPoint() || point
      const minX = Math.min(point.x, end.x)
      const maxX = Math.max(point.x, end.x)
      const minY = Math.min(point.y, end.y)
      const maxY = Math.max(point.y, end.y)
      const width = Math.max(0.5, maxX - minX)
      const depth = Math.max(0.5, maxY - minY)
      data = {
        center: [(minX + maxX) / 2, (minY + maxY) / 2, groundZ + 0.8],
        size: [width, depth, 1.6],
        yaw: 0,
        pitch: 0,
        roll: 0,
        coordinateSystem: 'LIDAR_Z_UP',
        attributes: {}
      }
    } else {
      data = {
        center: [point.x, point.y, groundZ + 0.9],
        size: [4.5, 1.9, 1.8],
        yaw: 0,
        pitch: 0,
        roll: 0,
        coordinateSystem: 'LIDAR_Z_UP',
        attributes: {}
      }
    }
    emit('create', autoFitNewBox(data))
    return
  }

  const entry = state.boxId ? boxEntries.get(state.boxId) : undefined
  if (entry && state.moved) emit('change', entry.id, cloneBox(entry.data))
}

function onPointerLeave() {
  if (orthoDrag) finishOrthoDrag()
  if (drag) onPointerUp(new PointerEvent('pointerup'))
}

watch(() => props.meta, (meta) => loadCloud(meta))
watch(() => props.annotations, syncBoxes, { deep: true })
watch(() => props.labels, syncBoxes, { deep: true })
watch(() => props.selectedId, () => {
  orthoZoom = 1
  for (const entry of boxEntries.values()) applyStyle(entry)
  updateFootprint()
  updateGizmo()
})
watch(() => props.hiddenLabelIds, () => {
  updateVisibility()
  updateFootprint()
}, { deep: true })
watch(() => props.hiddenAnnotationIds, () => {
  updateVisibility()
  updateFootprint()
}, { deep: true })
watch(() => props.gizmoMode, updateGizmo)
watch(() => props.gizmoSpace, (value) => {
  transformControls?.setSpace(value)
})
watch(() => props.readOnly, updateGizmo)
watch(() => props.showGrid, (value) => {
  if (grid) grid.visible = value
})
watch(() => props.showLabels, () => {
  for (const entry of boxEntries.values()) if (entry.label) entry.label.visible = props.showLabels
})
watch(() => [props.labelStyle, props.labelColor], rebuildLabels)
watch(() => props.labelScale, updateLabelScales)
watch(() => [props.showArrow, props.arrowColor, props.arrowLength, props.arrowWidth, props.arrowPosition], () => {
  for (const entry of boxEntries.values()) applyStyle(entry)
})
watch(() => props.colorMode, refreshColors)
watch(() => props.pointSize, (size) => {
  if (pointMaterial) pointMaterial.size = size
  if (orthoPointMaterial) orthoPointMaterial.size = size
})
watch(() => props.pointBudget, () => applyDrawRange())
watch(() => props.lodEnabled, () => applyDrawRange())
watch(() => props.showCloud, (value) => {
  if (pointObject) pointObject.visible = value
})
watch(() => props.hideUnderground, updateClipping)
watch(() => props.groundHeight, () => {
  setGround()
  if (props.colorMode === 'ground') refreshColors()
  if (props.hideUnderground) updateClipping()
})
watch(() => props.zoomSpeed, (value) => {
  if (controls) controls.zoomSpeed = value
})
watch(() => props.maxFlipAngle, (value) => {
  if (!controls) return
  controls.maxPolarAngle = THREE.MathUtils.degToRad(value)
})
watch(() => props.rotateSpeed, (value) => {
  if (controls) controls.rotateSpeed = value
})
watch(() => props.renderDistance, (value) => {
  const distance = Math.max(0, value)
  for (const uniform of renderDistanceUniforms.values()) uniform.value = distance
})
watch(() => props.mainProjection, switchMainCamera)
watch(() => props.tool, () => {
  if (renderer) renderer.domElement.style.cursor = props.tool === 'create' ? 'crosshair' : 'default'
})

onMounted(() => {
  init()
  if (props.mainProjection === 'ortho') switchMainCamera('ortho')
  syncBoxes()
  loadCloud(props.meta)
})

onBeforeUnmount(() => {
  loadToken++
  cancelAnimationFrame(animationId)
  resizeObserver?.disconnect()
  host.value?.removeEventListener('wheel', onWheel, { capture: true })
  if (transformControls) {
    transformControls.detach()
    transformControls.dispose()
    transformControls = null
  }
  if (footprint) {
    footprint.geometry.dispose()
    ;(footprint.material as THREE.Material).dispose()
    footprint = null
  }
  if (renderer) {
    const el = renderer.domElement
    el.removeEventListener('pointerdown', onPointerDown)
    el.removeEventListener('pointermove', onPointerMove)
    el.removeEventListener('pointerup', onPointerUp)
    el.removeEventListener('pointerleave', onPointerLeave)
    el.removeEventListener('dblclick', onDoubleClick)
    el.removeEventListener('webglcontextlost', onContextLost)
    host.value?.removeEventListener('pointerdown', onAxisGizmoPointerDown, true)
    renderer.dispose()
    el.remove()
  }
  for (const entry of boxEntries.values()) {
    ;(entry.line.material as THREE.Material).dispose()
    ;(entry.face.material as THREE.Material).dispose()
    ;(entry.pick.material as THREE.Material).dispose()
    disposeArrow(entry.arrow)
    if (entry.label) disposeLabel(entry.label)
  }
  boxEntries.clear()
  if (axisScene) {
    axisScene.traverse((obj: any) => {
      obj.geometry?.dispose()
      if (obj.material) {
        obj.material.map?.dispose()
        obj.material.dispose()
      }
    })
    axisScene = null
    axisCamera = null
  }
  if (pointMaterial) renderDistanceUniforms.delete(pointMaterial)
  if (orthoPointMaterial) renderDistanceUniforms.delete(orthoPointMaterial)
  pointMaterial?.dispose()
  orthoPointMaterial?.dispose()
  sharedBoxGeometry.dispose()
  sharedEdgesGeometry.dispose()
  sharedArrowShaft.dispose()
  sharedArrowHead.dispose()
})

function standardBoxData(): BoxData {
  const target = controls ? controls.target.clone() : new THREE.Vector3()
  const size: [number, number, number] = [4.5, 1.9, 1.8]
  return {
    center: [target.x, target.y, groundZ + size[2] / 2],
    size,
    yaw: 0,
    pitch: 0,
    roll: 0,
    coordinateSystem: 'LIDAR_Z_UP',
    attributes: {}
  }
}

defineExpose({ focusSelected, setViewPreset, fitAll, standardBoxData })
</script>

<style scoped>
.viewer-host {
  position: relative;
  width: 100%;
  height: 100%;
  overflow: hidden;
  background: #05070a;
  touch-action: none;
}

.overlay {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  background: rgba(10, 12, 15, 0.7);
  color: #d0d5dc;
  z-index: 5;
  pointer-events: none;
}

.overlay.error {
  color: #f56c6c;
}

.spin {
  animation: spin 1.2s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.hint {
  position: absolute;
  left: 12px;
  bottom: 10px;
  color: rgba(220, 225, 232, 0.55);
  font-size: 12px;
  pointer-events: none;
  z-index: 4;
}

.ortho-svg {
  position: absolute;
  inset: 0;
  pointer-events: none;
  z-index: 4;
}

.ortho-splitter {
  position: absolute;
  left: 0;
  right: 0;
  height: 10px;
  z-index: 6;
  cursor: row-resize;
  pointer-events: auto;
  touch-action: none;
}

.ortho-splitter.collapsed {
  cursor: default;
}

.ortho-splitter::before {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  top: 50%;
  height: 1px;
  background: #2a3342;
}

.ortho-splitter:not(.collapsed):hover::before {
  background: #2f6fed;
}

.ortho-overlay {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  display: flex;
  flex-direction: row;
  border-top: 1px solid #2a3342;
  box-sizing: border-box;
  overflow: hidden;
  pointer-events: none;
  z-index: 3;
}

.ortho-head {
  flex: 1 1 0;
  min-width: 0;
  display: flex;
  align-items: flex-start;
  padding: 6px 8px;
  border-left: 1px solid rgba(42, 51, 66, 0.75);
}

.ortho-head:first-child {
  border-left: none;
}

.ortho-title {
  font-size: 11px;
  line-height: 1.4;
  color: rgba(214, 220, 230, 0.85);
  text-shadow: 0 1px 2px rgba(0, 0, 0, 0.9);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ortho-expand {
  position: absolute;
  left: 50%;
  top: 50%;
  transform: translate(-50%, -50%);
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: auto;
  width: 44px;
  height: 16px;
  padding: 0;
  border: 1px solid #33415a;
  border-radius: 999px;
  background: linear-gradient(180deg, rgba(30, 40, 55, 0.96), rgba(16, 22, 31, 0.96));
  box-shadow: 0 2px 6px rgba(0, 0, 0, 0.45);
  color: #8fa3bf;
  cursor: pointer;
  transition: border-color 0.15s, color 0.15s, background 0.15s, box-shadow 0.15s;
}

.ortho-expand svg {
  display: block;
  transition: transform 0.18s ease;
}

.ortho-expand.open svg {
  transform: rotate(180deg);
}

.ortho-splitter.collapsed .ortho-expand {
  border-color: #2f6fed;
  color: #9cc0ff;
}

.ortho-expand:hover {
  border-color: #2f6fed;
  background: linear-gradient(180deg, rgba(38, 54, 78, 0.98), rgba(22, 31, 44, 0.98));
  color: #dce8ff;
  box-shadow: 0 2px 12px rgba(47, 111, 237, 0.4);
}

.ortho-expand:active {
  transform: translate(-50%, -50%) scale(0.94);
}
</style>
