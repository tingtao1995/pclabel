<template>
  <div class="tool-palette">
    <el-popover v-model:visible="viewOpen" placement="right-start" :width="150" :teleported="false" trigger="click">
      <template #reference>
        <button class="pal-btn" :class="{ active: viewOpen }" title="视角">
          <el-icon :size="18"><View /></el-icon>
        </button>
      </template>
      <div class="pal-list">
        <button @click="pickView('top')">顶视图</button>
        <button @click="pickView('front')">前视图</button>
        <button @click="pickView('side')">侧视图</button>
        <button @click="pickView('perspective')">透视图</button>
        <button @click="pickView('fit')">适应视图</button>
      </div>
    </el-popover>

    <button
      class="pal-btn"
      :class="{ active: tool === 'create' }"
      :disabled="readOnly"
      title="框选：地面拖拽绘制包围盒"
      @click="emit('update:tool', tool === 'create' ? 'select' : 'create')"
    >
      <el-icon :size="18"><Crop /></el-icon>
    </button>

    <button class="pal-btn" :disabled="readOnly" title="标准框：在视图中心创建 4.5×1.9×1.8 包围盒" @click="emit('standard')">
      <el-icon :size="18"><Box /></el-icon>
    </button>

    <button
      class="pal-btn"
      :class="{ active: tool === 'select' && hasSelection }"
      :title="hasSelection ? '居中选中框' : '适应视图'"
      @click="emit('focus')"
    >
      <el-icon :size="18"><Aim /></el-icon>
    </button>

    <el-popover v-model:visible="moveOpen" placement="right-start" :width="130" :teleported="false" trigger="click">
      <template #reference>
        <button class="pal-btn" :class="{ active: gizmoMode != null || moveOpen }" :disabled="readOnly" title="移动：操作轴">
          <el-icon :size="18"><Rank /></el-icon>
        </button>
      </template>
      <div class="pal-list">
        <button :class="{ on: gizmoMode === 'translate' }" @click="pickGizmo('translate')">平移 (G)</button>
        <button :class="{ on: gizmoMode === 'rotate' }" @click="pickGizmo('rotate')">旋转 (R)</button>
        <button :class="{ on: gizmoMode === 'scale' }" @click="pickGizmo('scale')">缩放 (S)</button>
        <button class="muted" @click="pickGizmo(null)">关闭操作轴</button>
      </div>
    </el-popover>

    <button class="pal-btn" title="设置" @click="emit('settings')">
      <el-icon :size="18"><Setting /></el-icon>
    </button>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { Aim, Box, Crop, Rank, Setting, View } from '@element-plus/icons-vue'

const props = defineProps<{
  tool: 'select' | 'create' | 'rotate' | 'scale'
  gizmoMode: 'translate' | 'rotate' | 'scale' | null
  readOnly: boolean
  hasSelection: boolean
}>()

const emit = defineEmits<{
  (e: 'update:tool', value: 'select' | 'create' | 'rotate' | 'scale'): void
  (e: 'update:gizmoMode', value: 'translate' | 'rotate' | 'scale' | null): void
  (e: 'view', preset: 'top' | 'front' | 'side' | 'perspective'): void
  (e: 'fit'): void
  (e: 'focus'): void
  (e: 'standard'): void
  (e: 'settings'): void
}>()

const viewOpen = ref(false)
const moveOpen = ref(false)

function pickView(preset: 'top' | 'front' | 'side' | 'perspective' | 'fit') {
  viewOpen.value = false
  if (preset === 'fit') emit('fit')
  else emit('view', preset)
}

function pickGizmo(mode: 'translate' | 'rotate' | 'scale' | null) {
  moveOpen.value = false
  if (mode !== null && props.gizmoMode === mode) emit('update:gizmoMode', null)
  else emit('update:gizmoMode', mode)
}
</script>

<style scoped>
.tool-palette {
  width: 44px;
  flex: none;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 8px 0;
  background: var(--ws-panel);
  border-right: 1px solid var(--ws-border);
}

.pal-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border: 1px solid transparent;
  border-radius: 5px;
  background: transparent;
  color: var(--ws-text);
  cursor: pointer;
}

.pal-btn:hover:not(:disabled) {
  background: var(--ws-panel-2);
  border-color: var(--ws-border);
}

.pal-btn.active {
  background: rgba(47, 111, 237, 0.22);
  border-color: var(--ws-accent);
  color: #9fc0f5;
}

.pal-btn:disabled {
  color: #55606f;
  cursor: not-allowed;
}

.pal-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.pal-list button {
  padding: 6px 8px;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--ws-text);
  font-size: 12px;
  text-align: left;
  cursor: pointer;
}

.pal-list button:hover {
  background: var(--ws-panel-2);
}

.pal-list button.on {
  background: rgba(47, 111, 237, 0.25);
  color: #9fc0f5;
}

.pal-list button.muted {
  color: var(--ws-muted);
}
</style>
