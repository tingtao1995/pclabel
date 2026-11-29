import { defineStore } from 'pinia'
import { ref, watch } from 'vue'

const KEY = 'pclabel_viewer_settings'

const COLOR_MODES: ColorMode[] = ['white', 'ground', 'intensity', 'height', 'rgb']

export type ColorMode = 'white' | 'ground' | 'intensity' | 'height' | 'rgb'
export type LabelStyle = 'rounded' | 'square' | 'solid' | 'plain'
export type MainProjection = 'perspective' | 'ortho'
export type ArrowPosition = 'center' | 'front'

const LABEL_STYLES: LabelStyle[] = ['rounded', 'square', 'solid', 'plain']

function load(): Record<string, any> {
  try {
    return JSON.parse(localStorage.getItem(KEY) || '{}')
  } catch {
    return {}
  }
}

function migrateColorMode(value: unknown): ColorMode {
  if (value === 'single' || value === 'auto' || value === 'class') return 'white'
  if (COLOR_MODES.includes(value as ColorMode)) return value as ColorMode
  return 'white'
}

function migrateLabelStyle(saved: Record<string, any>): LabelStyle {
  return LABEL_STYLES.includes(saved.labelStyle) ? saved.labelStyle : 'rounded'
}

export const useSettingsStore = defineStore('settings', () => {
  const saved = load()
  const colorMode = ref<ColorMode>(migrateColorMode(saved.colorMode))
  const pointSize = ref<number>(saved.pointSize ?? 1)
  const savedDistance = Number(saved.renderDistance)
  const renderDistance = ref<number>(Number.isFinite(savedDistance) ? Math.min(10000, Math.max(0, savedDistance)) : 0)
  const pointBudget = ref<number>(saved.pointBudget ?? 1500000)
  const showLabels = ref<boolean>(false)
  const savedLabelScale = Number(saved.labelScale)
  const labelScale = ref<number>(
    Number.isFinite(savedLabelScale) && savedLabelScale !== 1
      ? Math.min(5, Math.max(0.5, savedLabelScale))
      : 1.5
  )
  const labelColor = ref<string | null>(typeof saved.labelColor === 'string' && /^#[0-9a-f]{6}$/i.test(saved.labelColor) ? saved.labelColor : null)
  const labelStyle = ref<LabelStyle>(migrateLabelStyle(saved))
  const showCameraStrip = ref<boolean>(saved.showCameraStrip ?? true)
  const showOrtho = ref<boolean>(saved.showOrtho ?? true)
  const showProperty = ref<boolean>(saved.showProperty ?? true)
  const showGrid = ref<boolean>(saved.showGrid ?? true)
  const showCloud = ref<boolean>(saved.showCloud ?? true)
  const lodEnabled = ref<boolean>(saved.lodEnabled ?? true)
  const hideUnderground = ref<boolean>(saved.hideUnderground ?? false)
  const groundHeight = ref<number | null>(typeof saved.groundHeight === 'number' ? saved.groundHeight : null)
  const triViewFollowColor = ref<boolean>(saved.triViewFollowColor ?? true)
  const mainProjection = ref<MainProjection>(saved.mainProjection === 'ortho' ? 'ortho' : 'perspective')
  const zoomSpeed = ref<number>(saved.zoomSpeed ?? 1)
  const savedFlip = Number(saved.maxFlipAngle)
  const maxFlipAngle = ref<number>(Number.isFinite(savedFlip) ? Math.min(120, Math.max(90, savedFlip)) : 120)
  const savedRotate = Number(saved.rotateSpeed)
  const rotateSpeed = ref<number>(Number.isFinite(savedRotate) ? Math.min(1, Math.max(0.5, savedRotate)) : 1)
  const showArrow = ref<boolean>(saved.showArrow ?? true)
  const arrowColor = ref<string>(/^#[0-9a-f]{6}$/i.test(saved.arrowColor) ? saved.arrowColor : '#ffcc00')
  const savedArrowLength = Number(saved.arrowLength)
  const arrowLength = ref<number>(Number.isFinite(savedArrowLength) ? Math.min(5, Math.max(0.2, savedArrowLength)) : 1.5)
  const savedArrowWidth = Number(saved.arrowWidth)
  const arrowWidth = ref<number>(Number.isFinite(savedArrowWidth) ? Math.min(0.3, Math.max(0.01, savedArrowWidth)) : 0.06)
  const arrowPosition = ref<ArrowPosition>(saved.arrowPosition === 'front' ? 'front' : 'center')

  watch(
    [
      colorMode, pointSize, renderDistance, pointBudget, showLabels,
      labelScale, labelColor, labelStyle,
      showCameraStrip, showOrtho, showProperty, showGrid, showCloud, lodEnabled, hideUnderground,
      groundHeight, triViewFollowColor, mainProjection, zoomSpeed, maxFlipAngle, rotateSpeed,
      showArrow, arrowColor, arrowLength, arrowWidth, arrowPosition
    ],
    () => {
      localStorage.setItem(KEY, JSON.stringify({
        colorMode: colorMode.value,
        pointSize: pointSize.value,
        renderDistance: renderDistance.value,
        pointBudget: pointBudget.value,
        showLabels: showLabels.value,
        labelScale: labelScale.value,
        labelColor: labelColor.value,
        labelStyle: labelStyle.value,
        showCameraStrip: showCameraStrip.value,
        showOrtho: showOrtho.value,
        showProperty: showProperty.value,
        showGrid: showGrid.value,
        showCloud: showCloud.value,
        lodEnabled: lodEnabled.value,
        hideUnderground: hideUnderground.value,
        groundHeight: groundHeight.value,
        triViewFollowColor: triViewFollowColor.value,
        mainProjection: mainProjection.value,
        zoomSpeed: zoomSpeed.value,
        maxFlipAngle: maxFlipAngle.value,
        rotateSpeed: rotateSpeed.value,
        showArrow: showArrow.value,
        arrowColor: arrowColor.value,
        arrowLength: arrowLength.value,
        arrowWidth: arrowWidth.value,
        arrowPosition: arrowPosition.value
      }))
    }
  )

  function resetViewer() {
    colorMode.value = 'white'
    pointSize.value = 1
    renderDistance.value = 0
    showLabels.value = false
    labelScale.value = 1.5
    labelColor.value = null
    labelStyle.value = 'rounded'
    showCloud.value = true
    lodEnabled.value = true
    hideUnderground.value = false
    groundHeight.value = null
    triViewFollowColor.value = true
    mainProjection.value = 'perspective'
    zoomSpeed.value = 1
    maxFlipAngle.value = 120
    rotateSpeed.value = 1
    showArrow.value = true
    arrowColor.value = '#ffcc00'
    arrowLength.value = 1.5
    arrowWidth.value = 0.06
    arrowPosition.value = 'center'
  }

  return {
    colorMode, pointSize, renderDistance, pointBudget, showLabels,
    labelScale, labelColor, labelStyle,
    showCameraStrip, showOrtho, showProperty, showGrid, showCloud, lodEnabled, hideUnderground,
    groundHeight, triViewFollowColor, mainProjection, zoomSpeed, maxFlipAngle, rotateSpeed,
    showArrow, arrowColor, arrowLength, arrowWidth, arrowPosition, resetViewer
  }
})
