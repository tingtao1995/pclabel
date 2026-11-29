<template>
  <div class="settings-dock" :class="{ open: props.open, dragging }" :style="{ width: props.open ? panelWidth + 'px' : '0px' }">
    <div class="set-clip">
      <div class="set-body" :style="{ width: panelWidth + 'px' }">
        <div class="set-head">
          <span class="set-title">设置</span>
          <button class="set-close" title="关闭" @click="emit('close')">
            <el-icon :size="14"><Close /></el-icon>
          </button>
        </div>

        <div class="set-main">
          <nav class="cat-rail">
            <button
              v-for="c in categories"
              :key="c.key"
              class="cat-btn"
              :class="{ active: active === c.key, naive: c.na }"
              @click="active = c.key"
            >{{ c.label }}</button>
          </nav>

          <div class="set-content">
            <template v-if="active === 'general'">
              <div class="section">
                <div class="row is-na">
                  <span class="lbl">显示雷达连线</span>
                  <span class="ctl">
                    <el-switch :model-value="false" disabled size="small" /><span class="na-tag">暂不支持</span>
                    <HelpTip content="在点云中绘制雷达与目标的连线，便于核对雷达探测结果。当前版本暂不支持。" />
                  </span>
                </div>
                <div class="row is-na">
                  <span class="lbl">显示投射范围</span>
                  <span class="ctl">
                    <el-switch :model-value="false" disabled size="small" /><span class="na-tag">暂不支持</span>
                    <HelpTip content="显示相机或雷达在点云中的视锥投射范围。当前版本暂不支持。" />
                  </span>
                </div>
                <div class="row">
                  <span class="lbl">适应视图</span>
                  <span class="ctl">
                    <el-button size="small" @click="emit('fit')">适应</el-button>
                    <HelpTip content="自动调整主视角，使当前点云与标注完整显示在画布中。" />
                  </span>
                </div>
              </div>

              <el-collapse v-model="generalOpen" class="ws-collapse">
                <el-collapse-item title="采集车设置" name="car">
                  <div class="row is-na">
                    <span class="lbl">显示采集车</span>
                    <span class="ctl">
                      <el-switch :model-value="false" disabled size="small" /><span class="na-tag">暂不支持</span>
                      <HelpTip content="在原点显示采集车模型，用于指示车辆位置与朝向。当前版本暂不支持。" />
                    </span>
                  </div>
                  <div class="row is-na">
                    <span class="lbl">小车样式</span>
                    <span class="ctl">
                      <span class="na-tag">暂不支持</span>
                      <HelpTip content="切换采集车模型的显示样式。当前版本暂不支持。" />
                    </span>
                  </div>
                  <div class="row is-na">
                    <span class="lbl">箭头样式</span>
                    <span class="ctl">
                      <span class="na-tag">暂不支持</span>
                      <HelpTip content="切换车辆朝向箭头的样式。当前版本暂不支持。" />
                    </span>
                  </div>
                  <div class="row is-na">
                    <span class="lbl">箭头大小</span>
                    <span class="ctl">
                      <el-slider :model-value="100" disabled :show-tooltip="false" style="width: 110px" /><span class="val">100%</span>
                      <HelpTip content="调整车辆朝向箭头的显示比例。当前版本暂不支持。" />
                    </span>
                  </div>
                </el-collapse-item>

                <el-collapse-item title="视图显隐设置" name="view">
                  <div class="row">
                    <span class="lbl">相机视图</span>
                    <span class="ctl">
                      <el-switch v-model="settings.showCameraStrip" size="small" :disabled="!isSequence" />
                      <HelpTip content="显示画布底部的相机视图缩略图，可快速切换相机视角；仅在序列工作区可用。" />
                    </span>
                  </div>
                  <div class="row">
                    <span class="lbl">三视图</span>
                    <span class="ctl">
                      <el-switch v-model="settings.showOrtho" size="small" />
                      <HelpTip content="开启后在主视图旁显示俯视、侧视等三视图；关闭则仅保留主视图。" />
                    </span>
                  </div>
                  <div class="row">
                    <span class="lbl">属性视图</span>
                    <span class="ctl">
                      <el-switch v-model="settings.showProperty" size="small" />
                      <HelpTip content="显示标注属性面板，用于查看和编辑选中标注的类别、尺寸、朝向等属性。" />
                    </span>
                  </div>
                </el-collapse-item>
              </el-collapse>
            </template>

            <template v-else-if="active === 'cloud'">
              <div class="section">
                <div class="section-actions">
                  <button class="link-btn" @click="settings.resetViewer()">恢复预设值</button>
                </div>
                <div class="row">
                  <span class="lbl">显示点云</span>
                  <span class="ctl">
                    <el-switch v-model="settings.showCloud" size="small" />
                    <HelpTip content="控制点云图层的显隐；关闭后仅保留标注、网格等辅助元素。" />
                  </span>
                </div>
                <div class="row">
                  <span class="lbl">点云模式</span>
                  <span class="ctl">
                    <HelpTip content="选择点云着色方式：默认自动选择；地面增强突出地面结构；强度值/高度区分按强度或高度着色；RGB 使用原始颜色（无颜色数据时自动回退）。" />
                  </span>
                </div>
                <div class="chips">
                  <button
                    v-for="chip in supportedColorChips"
                    :key="chip.value"
                    class="chip"
                    :class="{ active: settings.colorMode === chip.value }"
                    @click="settings.colorMode = chip.value"
                  >{{ chip.label }}</button>
                </div>

                <div class="row">
                  <span class="lbl">点云大小</span>
                  <span class="ctl">
                    <el-slider v-model="settings.pointSize" :min="0.01" :max="5" :step="0.01" :show-tooltip="false" style="width: 110px" />
                    <span class="val">{{ settings.pointSize.toFixed(2) }}</span>
                    <HelpTip content="调整渲染点的大小，数值越大点越粗；过大会影响性能与视觉清晰度。" />
                  </span>
                </div>
                <div class="row">
                  <span class="lbl">渲染距离</span>
                  <span class="ctl">
                    <el-input-number
                      v-model="settings.renderDistance"
                      :min="0"
                      :max="10000"
                      :step="10"
                      :precision="0"
                      :controls="false"
                      size="small"
                      style="width: 84px"
                    />
                    <span class="unit">米</span>
                    <HelpTip content="仅渲染以车辆原点为中心、该水平距离内的点云；输入 0 表示不限制，恢复全量显示。" />
                  </span>
                </div>
                <div class="row">
                  <span class="lbl">最大翻转角度</span>
                  <span class="ctl">
                    <el-slider v-model="settings.maxFlipAngle" :min="90" :max="120" :step="1" :show-tooltip="false" style="width: 110px" />
                    <span class="val">{{ settings.maxFlipAngle }}°</span>
                    <HelpTip content="限制主视图向上或向下旋转的最大角度（90°–120°），避免视角翻转导致方向混乱。" />
                  </span>
                </div>
                <div class="row">
                  <span class="lbl">旋转配速</span>
                  <span class="ctl">
                    <el-slider v-model="settings.rotateSpeed" :min="0.5" :max="1" :step="0.1" :show-tooltip="false" style="width: 110px" />
                    <span class="val">{{ settings.rotateSpeed.toFixed(1) }}</span>
                    <HelpTip content="调整拖拽旋转视角的速度，数值越小转得越慢，便于精细调整视角。" />
                  </span>
                </div>
                <div class="row">
                  <span class="lbl">缩放加速</span>
                  <span class="ctl">
                    <el-slider v-model="settings.zoomSpeed" :min="0.2" :max="3" :step="0.1" :show-tooltip="false" style="width: 110px" />
                    <span class="val">{{ settings.zoomSpeed.toFixed(1) }}</span>
                    <HelpTip content="调整滚轮缩放的速度，数值越大缩放越快，适合大范围快速浏览。" />
                  </span>
                </div>
                <div class="row stack">
                  <span class="lbl">点云渲染模式</span>
                  <span class="ctl">
                    <el-radio-group v-model="settings.mainProjection" size="small">
                      <el-radio value="perspective">透视相机</el-radio>
                      <el-radio value="ortho">正交相机</el-radio>
                    </el-radio-group>
                    <HelpTip content="选择主视图相机类型：透视相机近大远小，接近真实观感；正交相机无透视变形，适合测量与对齐。" />
                  </span>
                </div>
                <div class="row">
                  <span class="lbl">三视图颜色跟随主视图</span>
                  <span class="ctl">
                    <el-switch v-model="settings.triViewFollowColor" size="small" />
                    <HelpTip content="开启后三视图使用与主视图一致的点云着色；关闭则使用统一灰色，更易区分标注。" />
                  </span>
                </div>
              </div>
            </template>

            <template v-else-if="active === 'ground'">
              <div class="section">
                <div class="row">
                  <span class="lbl">隐藏地下点云</span>
                  <span class="ctl">
                    <el-switch v-model="settings.hideUnderground" size="small" />
                    <HelpTip content="以当前地面高度为界，裁剪地面以下的点云，减少地下噪点干扰。" />
                  </span>
                </div>
                <div class="row is-na">
                  <span class="lbl">画线自动吸附</span>
                  <span class="ctl">
                    <el-switch :model-value="false" disabled size="small" /><span class="na-tag">暂不支持</span>
                    <HelpTip content="画线时自动吸附到点云或已有标注的边缘。当前版本暂不支持。" />
                  </span>
                </div>
                <div class="row">
                  <span class="lbl">地面高度</span>
                  <span class="ctl">
                    <template v-if="groundEditing">
                      <el-input-number
                        v-model="groundInput"
                        size="small"
                        :step="0.1"
                        :precision="2"
                        :controls="false"
                        style="width: 78px"
                      />
                      <button class="ic-btn" title="应用" @click="applyGround">
                        <el-icon :size="14"><Check /></el-icon>
                      </button>
                    </template>
                    <template v-else>
                      <span class="ground-val">{{ settings.groundHeight == null ? '默认' : settings.groundHeight.toFixed(2) }}</span>
                      <button class="ic-btn" title="手动设置" @click="startEditGround">
                        <el-icon :size="14"><Edit /></el-icon>
                      </button>
                      <button class="ic-btn" title="恢复默认" :disabled="settings.groundHeight == null" @click="settings.groundHeight = null">
                        <el-icon :size="14"><Refresh /></el-icon>
                      </button>
                    </template>
                    <HelpTip content="当前地面高度；「默认」表示自动推断。可手动输入精确高度，或点击刷新恢复自动推断。" />
                  </span>
                </div>
              </div>
            </template>

            <template v-else-if="active === 'color'">
              <el-collapse v-model="dirOpen" class="ws-collapse">
                <el-collapse-item title="标注朝向设置" name="dir">
                  <div class="row">
                    <span class="lbl">箭头显示</span>
                    <span class="ctl">
                      <el-switch v-model="settings.showArrow" size="small" />
                      <HelpTip content="在每个标注物体上显示方向箭头，箭头指向物体自身坐标系的 +X 方向。" />
                    </span>
                  </div>
                  <template v-if="settings.showArrow">
                  <div class="row">
                    <span class="lbl">箭头位置</span>
                    <span class="ctl">
                      <el-radio-group v-model="settings.arrowPosition" size="small">
                        <el-radio value="center">中心</el-radio>
                        <el-radio value="front">前中</el-radio>
                      </el-radio-group>
                      <HelpTip content="中心：箭头从包围盒几何中心引出；前中：箭头从前方侧面的中心引出，更便于判断物体朝向。" />
                    </span>
                  </div>
                  <div class="row">
                    <span class="lbl">箭头颜色</span>
                    <span class="ctl">
                      <el-color-picker v-model="settings.arrowColor" size="small" :predefine="arrowPresets" />
                      <HelpTip content="统一设置所有标注方向箭头的颜色。" />
                    </span>
                  </div>
                  <div class="row">
                    <span class="lbl">箭头长度</span>
                    <span class="ctl">
                      <el-slider
                        v-model="settings.arrowLength"
                        :min="0.2"
                        :max="5"
                        :step="0.1"
                        :show-tooltip="false"
                        style="width: 110px"
                      />
                      <span class="val wide">{{ settings.arrowLength.toFixed(1) }} m</span>
                      <HelpTip content="设置方向箭头的长度，单位为米。" />
                    </span>
                  </div>
                  <div class="row">
                    <span class="lbl">箭头粗细</span>
                    <span class="ctl">
                      <el-slider
                        v-model="settings.arrowWidth"
                        :min="0.01"
                        :max="0.3"
                        :step="0.005"
                        :show-tooltip="false"
                        style="width: 110px"
                      />
                      <span class="val wide">{{ (settings.arrowWidth * 100).toFixed(1) }} cm</span>
                      <HelpTip content="设置方向箭头杆身的粗细，单位为厘米；箭头头部会按比例缩放。" />
                    </span>
                  </div>
                  </template>
                </el-collapse-item>

                <el-collapse-item title="标注便签设置" name="label">
                  <div class="row">
                    <span class="lbl">便签显示</span>
                    <span class="ctl">
                      <el-switch v-model="settings.showLabels" size="small" />
                      <HelpTip content="控制主视图中标注便签的显示与隐藏；关闭时隐藏下方便签属性设置。" />
                    </span>
                  </div>
                  <template v-if="settings.showLabels">
                  <div class="row wrap">
                    <span class="lbl">便签大小</span>
                    <span class="ctl">
                      <el-slider
                        v-model="settings.labelScale"
                        :min="0.5"
                        :max="5"
                        :step="0.1"
                        :show-tooltip="false"
                        style="width: 130px"
                      />
                      <span class="val wide">{{ Math.round(settings.labelScale * 100) }}%</span>
                      <HelpTip content="调整主视图中标注便签的显示比例，范围 50%–500%，默认 150%。" />
                    </span>
                  </div>
                  <div class="row wrap">
                    <span class="lbl">便签颜色</span>
                    <span class="ctl">
                      <el-radio-group v-model="labelColorMode" size="small">
                        <el-radio value="auto">跟随标签</el-radio>
                        <el-radio value="custom">自定义</el-radio>
                      </el-radio-group>
                      <el-color-picker
                        v-if="labelColorMode === 'custom'"
                        v-model="settings.labelColor"
                        size="small"
                        :predefine="arrowPresets"
                      />
                      <HelpTip content="跟随标签时便签使用类别颜色；自定义可统一设置所有标注便签的颜色。" />
                    </span>
                  </div>
                  <div class="row wrap">
                    <span class="lbl">便签样式</span>
                    <span class="ctl">
                      <el-radio-group v-model="settings.labelStyle" size="small">
                        <el-radio value="rounded">圆角</el-radio>
                        <el-radio value="square">方角</el-radio>
                        <el-radio value="solid">填充</el-radio>
                        <el-radio value="plain">纯文字</el-radio>
                      </el-radio-group>
                      <HelpTip content="设置便签外观：圆角/方角为带描边和底色，填充以标签颜色作为背景，纯文字仅显示带描边的文字。" />
                    </span>
                  </div>
                  </template>
                </el-collapse-item>
              </el-collapse>
            </template>

            <div v-else class="empty">
              <div class="empty-title">{{ categoryLabel(active) }}</div>
              <div>该分类暂不支持</div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="set-splitter" :class="{ open: props.open }" @pointerdown="startResize" />
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { Check, Close, Edit, Refresh } from '@element-plus/icons-vue'
import HelpTip from './HelpTip.vue'
import { useSettingsStore, type ColorMode } from '@/stores/settings'

const props = defineProps<{
  open: boolean
  isSequence: boolean
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'fit'): void
}>()

type Category =
  | 'general' | 'cloud' | 'ground'
  | 'color' | 'interaction' | 'image2d'

const categories: Array<{ key: Category; label: string; na?: boolean }> = [
  { key: 'general', label: '通用配置' },
  { key: 'cloud', label: '点云配置' },
  { key: 'ground', label: '地面调整' },
  { key: 'color', label: '标注设置' },
  { key: 'interaction', label: '元素交互', na: true },
  { key: 'image2d', label: '2D图像', na: true }
]

const supportedColorChips: Array<{ label: string; value: ColorMode }> = [
  { label: '纯白色', value: 'white' },
  { label: '地面增强', value: 'ground' },
  { label: '强度值', value: 'intensity' },
  { label: '高度区分', value: 'height' },
  { label: 'RGB', value: 'rgb' }
]

const settings = useSettingsStore()
const active = ref<Category>('general')

const arrowPresets = ['#ffcc00', '#ff4d4f', '#52c41a', '#2f6fed', '#ffffff']
const dirOpen = ref<string[]>(['dir', 'label'])
const generalOpen = ref<string[]>(['car', 'view'])

const labelColorMode = computed<'auto' | 'custom'>({
  get: () => (settings.labelColor ? 'custom' : 'auto'),
  set: (mode) => {
    settings.labelColor = mode === 'custom' ? (settings.labelColor || '#2f6fed') : null
  }
})

const groundEditing = ref(false)
const groundInput = ref(0)

function categoryLabel(key: Category): string {
  return categories.find((c) => c.key === key)?.label ?? ''
}

function startEditGround() {
  groundInput.value = settings.groundHeight ?? 0
  groundEditing.value = true
}

function applyGround() {
  settings.groundHeight = groundInput.value
  groundEditing.value = false
}

const MIN_W = 280
const MAX_W = 520
const DEFAULT_W = 330

const panelWidth = ref(DEFAULT_W)
const dragging = ref(false)

function clampWidth(value: number): number {
  const max = Math.min(MAX_W, Math.max(MIN_W, window.innerWidth * 0.6))
  return Math.round(Math.min(max, Math.max(MIN_W, value)))
}

function startResize(event: PointerEvent) {
  if (!props.open || event.button !== 0) return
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
.settings-dock {
  position: relative;
  flex: none;
  height: 100%;
  background: var(--ws-panel);
  transition: width 0.22s ease;
}

.settings-dock.dragging {
  transition: none;
}

.set-clip {
  position: absolute;
  inset: 0;
  overflow: hidden;
}

.set-body {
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

.settings-dock.open {
  box-shadow: -4px 0 18px rgba(0, 0, 0, 0.4);
}

.set-head {
  height: 32px;
  flex: none;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 10px 0 12px;
  border-bottom: 1px solid var(--ws-border);
}

.set-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--ws-text);
}

.set-close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--ws-muted);
  cursor: pointer;
}

.set-close:hover {
  background: var(--ws-panel-2);
  color: var(--ws-text);
}

.set-main {
  flex: 1;
  min-height: 0;
  display: flex;
}

.cat-rail {
  width: 34px;
  flex: none;
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 4px;
  padding: 8px 0;
  overflow-y: auto;
  border-right: 1px solid var(--ws-border);
  scrollbar-width: none;
}

.cat-rail::-webkit-scrollbar {
  display: none;
}

.cat-btn {
  padding: 8px 0;
  border: none;
  border-left: 2px solid transparent;
  background: transparent;
  color: var(--ws-muted);
  font-size: 11px;
  line-height: 1.15;
  letter-spacing: 1px;
  writing-mode: vertical-rl;
  text-orientation: upright;
  cursor: pointer;
  align-self: center;
  white-space: nowrap;
}

.cat-btn:hover {
  color: var(--ws-text);
}

.cat-btn.active {
  color: #9fc0f5;
  border-left-color: var(--ws-accent);
}

.cat-btn.na {
  opacity: 0.55;
}

.set-content {
  flex: 1;
  min-width: 0;
  overflow-y: auto;
  padding: 10px 12px 18px;
  color: var(--ws-text);
  scrollbar-width: thin;
  scrollbar-color: var(--ws-border) transparent;
}

.set-content::-webkit-scrollbar {
  width: 8px;
}

.set-content::-webkit-scrollbar-thumb {
  border: 2px solid transparent;
  border-radius: 4px;
  background: var(--ws-border);
  background-clip: padding-box;
}

.section {
  padding-bottom: 6px;
}

.section-actions {
  display: flex;
  justify-content: flex-end;
  margin: 0 0 4px;
}

.row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-height: 30px;
  font-size: 12px;
}

.row .lbl {
  color: var(--ws-text);
  white-space: nowrap;
}

.row .ctl {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: none;
}

.row.is-na {
  opacity: 0.45;
  pointer-events: none;
}

.row.stack {
  flex-direction: column;
  align-items: stretch;
  gap: 4px;
  min-height: 0;
  padding: 4px 0;
}

.row.stack .ctl {
  width: 100%;
}

.row.wrap {
  flex-wrap: wrap;
  justify-content: flex-start;
  gap: 6px 8px;
  padding: 2px 0;
}

.row.wrap .lbl {
  flex: none;
}

.row.wrap .ctl {
  flex: 1 1 auto;
  flex-wrap: wrap;
  justify-content: flex-end;
  min-width: 0;
}

.row.wrap .ctl :deep(.el-radio-group) {
  flex-wrap: wrap;
  row-gap: 4px;
}

.na-tag {
  font-size: 10px;
  color: var(--ws-muted);
}

.val {
  min-width: 38px;
  text-align: right;
  font-size: 11px;
  color: var(--ws-muted);
  font-family: 'JetBrains Mono', Consolas, monospace;
}

.val.wide {
  min-width: 54px;
}

.unit {
  font-size: 11px;
  color: var(--ws-muted);
}

.ground-val {
  min-width: 40px;
  text-align: right;
  font-size: 11px;
  color: var(--ws-text);
  font-family: 'JetBrains Mono', Consolas, monospace;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding: 2px 0 6px;
}

.chip {
  padding: 4px 8px;
  border: 1px solid var(--ws-border);
  border-radius: 4px;
  background: var(--ws-panel-2);
  color: var(--ws-muted);
  font-size: 11px;
  cursor: pointer;
}

.chip:hover {
  border-color: var(--ws-accent);
  color: var(--ws-text);
}

.chip.active {
  border-color: var(--ws-accent);
  background: rgba(47, 111, 237, 0.25);
  color: #cfe0ff;
}

.chip.na {
  opacity: 0.42;
  pointer-events: none;
}

.link-btn {
  padding: 0;
  border: none;
  background: transparent;
  color: #6ea8ff;
  font-size: 11px;
  cursor: pointer;
}

.link-btn:hover {
  color: #9cc0ff;
}

.ic-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  border: 1px solid var(--ws-border);
  border-radius: 4px;
  background: var(--ws-panel-2);
  color: var(--ws-text);
  cursor: pointer;
}

.ic-btn:hover:not(:disabled) {
  border-color: var(--ws-accent);
}

.ic-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.empty {
  padding: 40px 12px;
  text-align: center;
  font-size: 12px;
  color: var(--ws-muted);
}

.empty-title {
  margin-bottom: 6px;
  color: var(--ws-text);
  font-weight: 600;
}

.set-splitter {
  position: absolute;
  top: 0;
  bottom: 0;
  left: -6px;
  width: 12px;
  z-index: 2;
  cursor: default;
  touch-action: none;
}

.set-splitter.open {
  cursor: col-resize;
}

.set-splitter::before {
  content: '';
  position: absolute;
  left: 50%;
  top: 0;
  bottom: 0;
  width: 1px;
  background: var(--ws-border);
}

.set-splitter.open:hover::before {
  background: var(--ws-accent);
}
</style>
