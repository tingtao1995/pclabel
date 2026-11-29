<template>
  <div class="workspace">
    <div v-if="loading" class="full-overlay">
      <el-icon class="spin" :size="30"><Loading /></el-icon>
      <span>加载工作区...</span>
    </div>
    <el-result v-else-if="loadError" icon="error" title="工作区加载失败" :sub-title="loadError">
      <template #extra>
        <el-button @click="router.push('/projects')">返回项目列表</el-button>
        <el-button type="primary" @click="bootstrap">重试</el-button>
      </template>
    </el-result>

    <template v-else>
      <WorkspaceHeader
        :title="title"
        :subtitle="subtitle"
        :is-sequence="isSequence"
        :task="task"
        :save-state="saveState"
        :save-text="saveText"
        :save-error="saveError"
        :read-only="effectiveReadOnly"
        :lock-held="lockHeld"
        :lock-owner="lockOwner"
        :timer-label="timerLabel"
        :timer-urgent="timerUrgent"
        :can-submit="canSubmitTask"
        :review-mode="reviewMode"
        :can-review="canReviewTask"
        @back="goBack"
        @exit="goBack"
        @submit="submitTask"
        @review="reviewVisible = true"
        @help="helpVisible = true"
        @settings="openSettings"
        @fullscreen="toggleFullscreen"
      />

      <div class="ws-body">
        <CameraPanel
          v-if="isSequence && settings.showCameraStrip"
          :views="cameraViews"
          :annotations="annotations"
          :labels="labels"
          :selected-id="selectedId"
          :has-cameras="cameras.length > 0"
        />

        <div class="ws-center">
          <div class="canvas-wrap">
            <PointCloudCanvas
              v-show="viewMode === 'normal'"
              ref="viewer"
              :meta="meta"
              :annotations="annotations"
              :labels="labels"
              :selected-id="selectedId"
              :tool="tool"
              :read-only="effectiveReadOnly"
              :color-mode="settings.colorMode"
              :point-size="settings.pointSize"
              :render-distance="settings.renderDistance"
              :point-budget="settings.pointBudget"
              :show-labels="settings.showLabels"
              :label-scale="settings.labelScale"
              :label-color="settings.labelColor"
              :label-style="settings.labelStyle"
              :show-grid="settings.showGrid"
              :ortho-enabled="settings.showOrtho"
              :show-cloud="settings.showCloud"
              :lod-enabled="settings.lodEnabled"
              :hide-underground="settings.hideUnderground"
              :ground-height="settings.groundHeight"
              :tri-view-follow-color="settings.triViewFollowColor"
              :main-projection="settings.mainProjection"
              :zoom-speed="settings.zoomSpeed"
              :show-arrow="settings.showArrow"
              :arrow-color="settings.arrowColor"
              :arrow-length="settings.arrowLength"
              :arrow-width="settings.arrowWidth"
              :arrow-position="settings.arrowPosition"
              :max-flip-angle="settings.maxFlipAngle"
              :rotate-speed="settings.rotateSpeed"
              :hidden-label-ids="hiddenLabelIds"
              :hidden-annotation-ids="hiddenAnnotationIds"
              :gizmo-mode="gizmoMode"
              :gizmo-space="gizmoSpace"
              :drag-boxes="selectTool === 'hand'"
              @select="onSelect"
              @create="onCreate"
              @change="onChange"
              @loaded="onCloudLoaded"
              @menu="openObjectMenu"
            />
            <AnnotationTriViewGrid
              v-if="viewMode === 'grid'"
              :annotations="annotations"
              :labels="labels"
              :selected-id="selectedId"
              :frame-no="isSequence ? frameDisplayNo(currentFrameIndex) : 1"
              :meta="meta"
              :color-mode="settings.colorMode"
              :read-only="effectiveReadOnly"
              :show-arrow="settings.showArrow"
              :arrow-color="settings.arrowColor"
              :arrow-length="settings.arrowLength"
              :arrow-width="settings.arrowWidth"
              :arrow-position="settings.arrowPosition"
              @select="onSelect"
              @change="onChange"
            />
            <div v-show="viewMode === 'normal'" class="transform-tools">
              <button
                class="tt-btn"
                :class="{ active: selectTool === 'pointer' && tool === 'select' && gizmoMode === null }"
                title="指针：仅选择，不操作物体"
                @click="chooseSelectTool('pointer')"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                  <path d="m3 3 7.07 16.97 2.51-7.39 7.39-2.51L3 3Z" />
                  <path d="m13 13 6 6" />
                </svg>
              </button>
              <button
                class="tt-btn"
                :class="{ active: selectTool === 'hand' && tool === 'select' && gizmoMode === null }"
                title="抓手：按住左键拖拽选中物体"
                @click="chooseSelectTool('hand')"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M18 11V6a2 2 0 0 0-4 0" />
                  <path d="M14 10V4a2 2 0 0 0-4 0v2" />
                  <path d="M10 10.5V6a2 2 0 0 0-4 0v8" />
                  <path d="M18 8a2 2 0 1 1 4 0v6a8 8 0 0 1-8 8h-2c-2.8 0-4.5-.86-5.99-2.34l-3.6-3.6a2 2 0 0 1 2.83-2.82L7 15" />
                </svg>
              </button>
              <button
                class="tt-btn"
                :class="{ active: tool === 'create' }"
                :disabled="effectiveReadOnly"
                title="框选：地面拖拽绘制包围盒"
                @click="chooseBoxTool"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                  <rect x="3.5" y="5.5" width="17" height="13" rx="1" stroke-dasharray="3 2.2" />
                  <path d="M9 12h6" />
                  <path d="M12 9v6" />
                </svg>
              </button>
              <button
                class="tt-btn"
                :class="{ active: gizmoMode === 'translate' }"
                :disabled="effectiveReadOnly"
                title="平移工具"
                @click="chooseTransform('translate')"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M12 2v20" />
                  <path d="M2 12h20" />
                  <path d="m15 5-3-3-3 3" />
                  <path d="m15 19-3 3-3-3" />
                  <path d="m19 9 3 3-3 3" />
                  <path d="m5 9-3 3 3 3" />
                </svg>
              </button>
              <button
                class="tt-btn"
                :class="{ active: gizmoMode === 'rotate' }"
                :disabled="effectiveReadOnly"
                title="旋转工具"
                @click="chooseTransform('rotate')"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8" />
                  <path d="M21 3v5h-5" />
                  <path d="M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16" />
                  <path d="M8 16H3v5" />
                </svg>
              </button>
              <button
                class="tt-btn"
                :class="{ active: gizmoMode === 'scale' }"
                :disabled="effectiveReadOnly"
                title="缩放工具"
                @click="chooseTransform('scale')"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
                  <rect x="5" y="6.5" width="14" height="11" rx="0.5" />
                  <rect x="3.3" y="4.8" width="3.4" height="3.4" rx="0.4" fill="currentColor" />
                  <rect x="17.3" y="4.8" width="3.4" height="3.4" rx="0.4" fill="currentColor" />
                  <rect x="3.3" y="15.8" width="3.4" height="3.4" rx="0.4" fill="currentColor" />
                  <rect x="17.3" y="15.8" width="3.4" height="3.4" rx="0.4" fill="currentColor" />
                </svg>
              </button>
              <button
                class="tt-btn tt-axis"
                :disabled="effectiveReadOnly"
                :title="gizmoSpace === 'local' ? '坐标轴：自身（点击切换为世界）' : '坐标轴：世界（点击切换为自身）'"
                @click="toggleGizmoSpace"
              >
                <svg v-if="gizmoSpace === 'local'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M12 12V4M12 12l6.9 4M12 12L5.1 16" />
                  <circle cx="12" cy="12" r="1.7" fill="currentColor" stroke="none" />
                  <path d="M12 4l-1.6 2h3.2z" fill="currentColor" stroke="none" />
                </svg>
                <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                  <circle cx="12" cy="12" r="8.5" />
                  <ellipse cx="12" cy="12" rx="3.8" ry="8.5" />
                  <path d="M3.5 12h17" />
                </svg>
                <span>{{ gizmoSpace === 'local' ? '自身' : '世界' }}</span>
              </button>
              <div class="tt-sep" />
              <button
                class="tt-btn tt-danger"
                :disabled="effectiveReadOnly || !annotations.length"
                title="清空当前帧全部标注"
                @click="clearFrame"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M4 7h16" />
                  <path d="M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2" />
                  <path d="M6 7l1 12a1 1 0 0 0 1 1h8a1 1 0 0 0 1-1l1-12" />
                  <path d="M10 11v6M14 11v6" />
                </svg>
              </button>
            </div>
            <div v-if="effectiveReadOnly" class="readonly-banner">
              <el-icon><Warning /></el-icon>
              {{ readOnlyReason || (mode === 'view' ? '查看模式：只读浏览' : '只读模式') }}
            </div>
            <Teleport to="body">
              <div
                v-if="ctxMenu.open"
                class="ctx-menu"
                :style="{ left: ctxMenu.x + 'px', top: ctxMenu.y + 'px' }"
                @pointerdown.stop
                @contextmenu.prevent.stop
              >
                <template v-if="isSequence">
                  <button type="button" :disabled="framePos <= 0" @click="ctxPrev">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                      <path d="m14 6-6 6 6 6" />
                    </svg>
                    <span class="ctx-label">上一帧</span><span class="ctx-key">←</span>
                  </button>
                  <button type="button" :disabled="framePos >= frames.length - 1" @click="ctxNext">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                      <path d="m10 6 6 6-6 6" />
                    </svg>
                    <span class="ctx-label">下一帧</span><span class="ctx-key">→</span>
                  </button>
                  <div class="ctx-sep" />
                  <button
                    v-if="selected"
                    type="button"
                    :disabled="effectiveReadOnly || framePos <= 0"
                    @click="ctxCopyToPrev"
                  >
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                      <rect x="14" y="7" width="7" height="10" rx="1" />
                      <path d="M3 12h8M9 9l-3 3 3 3" />
                    </svg>
                    <span class="ctx-label">复制到上一帧</span><span class="ctx-key">Ctrl+Shift+←</span>
                  </button>
                  <button
                    v-if="selected"
                    type="button"
                    :disabled="effectiveReadOnly || framePos >= frames.length - 1"
                    @click="ctxCopyToNext"
                  >
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                      <rect x="3" y="7" width="7" height="10" rx="1" />
                      <path d="M13 12h8M18 9l3 3-3 3" />
                    </svg>
                    <span class="ctx-label">复制到下一帧</span><span class="ctx-key">Ctrl+Shift+→</span>
                  </button>
                  <button
                    type="button"
                    :disabled="annotations.length === 0 || effectiveReadOnly || framePos <= 0"
                    @click="ctxCopyAllToPrev"
                  >
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                      <rect x="13" y="4" width="8" height="8" rx="1" />
                      <rect x="13" y="12" width="8" height="8" rx="1" />
                      <path d="M10 12H3M6 9l-3 3 3 3" />
                    </svg>
                    <span class="ctx-label">全部复制到上一帧</span><span class="ctx-key">Alt+Shift+←</span>
                  </button>
                  <button
                    type="button"
                    :disabled="annotations.length === 0 || effectiveReadOnly || framePos >= frames.length - 1"
                    @click="ctxCopyAllToNext"
                  >
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                      <rect x="3" y="4" width="8" height="8" rx="1" />
                      <rect x="3" y="12" width="8" height="8" rx="1" />
                      <path d="M14 12h7M18 9l3 3-3 3" />
                    </svg>
                    <span class="ctx-label">全部复制到下一帧</span><span class="ctx-key">Alt+Shift+→</span>
                  </button>
                  <div class="ctx-sep" />
                </template>
                <div v-if="selected && !isSequence" class="ctx-sep" />
                <button v-if="selected" type="button" :disabled="effectiveReadOnly" @click="ctxRotateCW">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M21 12a9 9 0 1 1-2.64-6.36" />
                    <path d="M21 3v6h-6" />
                  </svg>
                  <span class="ctx-label">方向顺时针90度旋转</span><span class="ctx-key">E</span>
                </button>
                <button v-if="selected" type="button" :disabled="effectiveReadOnly" @click="ctxRotateCCW">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M3 12a9 9 0 1 0 2.64-6.36" />
                    <path d="M3 3v6h6" />
                  </svg>
                  <span class="ctx-label">方向逆时针90度旋转</span><span class="ctx-key">Q</span>
                </button>
                <button type="button" :disabled="!selected" @click="ctxCopy">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                    <rect x="9" y="9" width="11" height="11" rx="1.5" />
                    <path d="M5 15V5a1 1 0 0 1 1-1h10" />
                  </svg>
                  <span class="ctx-label">复制</span><span class="ctx-key">Ctrl+C</span>
                </button>
                <button type="button" :disabled="!clipboard || effectiveReadOnly" @click="ctxPaste">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                    <rect x="7" y="5" width="10" height="16" rx="1.5" />
                    <path d="M9 5V3.5h6V5" />
                  </svg>
                  <span class="ctx-label">粘贴</span><span class="ctx-key">Ctrl+V</span>
                </button>
                <button type="button" class="danger" :disabled="!selected || effectiveReadOnly" @click="ctxDelete">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M4 7h16M9 7V4h6v3M6.5 7l1 13h9l1-13" />
                    <path d="M10 11v5M14 11v5" />
                  </svg>
                  <span class="ctx-label">删除</span><span class="ctx-key">Del</span>
                </button>
              </div>
            </Teleport>
          </div>
        </div>

        <PropertyDock v-if="settings.showProperty" v-model:open="propDockOpen">
          <div class="prop-scroll">
            <el-collapse v-model="openSections" class="ws-collapse">
              <el-collapse-item title="标注属性" name="attrs">
                <div class="prop-panel">
                  <template v-if="selected">
                    <div class="prop-group">
                      <div class="group-label">ID</div>
                      <el-input
                        v-model="form.trackId"
                        size="small"
                        class="full"
                        maxlength="64"
                        placeholder="未设置"
                        title="多帧填写相同 ID 可将同一物体关联"
                        :disabled="effectiveReadOnly"
                        @change="applyForm"
                      />
                    </div>

                    <div class="prop-group">
                      <div class="group-label">一级分类</div>
                      <div class="chip-group">
                        <button
                          v-for="l in labelRoots"
                          :key="l.id"
                          type="button"
                          class="value-chip"
                          :class="{ active: labelLevel1Id === l.id }"
                          :disabled="effectiveReadOnly || !!selected.trackId"
                          @click="chooseLabelChip(l, 1)"
                        >{{ l.name }}</button>
                      </div>
                    </div>

                    <div v-if="labelLevel1Id && (level2Options.length || selectedLabel?.level === 2)" class="prop-group">
                      <div class="group-label">二级分类</div>
                      <div class="chip-group">
                        <button
                          v-for="l in level2Options"
                          :key="l.id"
                          type="button"
                          class="value-chip"
                          :class="{ active: labelLevel2Id === l.id }"
                          :disabled="effectiveReadOnly || !!selected.trackId"
                          @click="chooseLabelChip(l, 2)"
                        >{{ l.name }}</button>
                      </div>
                    </div>

                    <div v-if="labelLevel2Id && (level3Options.length || selectedLabel?.level === 3)" class="prop-group">
                      <div class="group-label">三级分类</div>
                      <div class="chip-group">
                        <button
                          v-for="l in level3Options"
                          :key="l.id"
                          type="button"
                          class="value-chip"
                          :class="{ active: form.labelClassId === l.id }"
                          :disabled="effectiveReadOnly || !!selected.trackId"
                          @click="chooseLabelChip(l, 3)"
                        >{{ l.name }}</button>
                      </div>
                    </div>

                    <template v-if="attributeFields.length">
                      <div v-for="f in attributeFields" :key="f.key" class="attr-row">
                        <span class="attr-label" :title="f.key">{{ f.label }}</span>
                        <div v-if="f.type === 'select'" class="chip-group">
                          <button
                            v-for="opt in (f.options || [])"
                            :key="String(opt)"
                            type="button"
                            class="value-chip"
                            :class="{ active: attrValueIs(f.key, opt) }"
                            :disabled="effectiveReadOnly"
                            @click="toggleAttrValue(f.key, opt)"
                          >{{ String(opt) }}</button>
                        </div>
                        <div v-else-if="f.type === 'boolean'" class="chip-group">
                          <button type="button" class="value-chip" :class="{ active: attrValueIs(f.key, true) }"
                            :disabled="effectiveReadOnly" @click="toggleAttrValue(f.key, true)">开</button>
                          <button type="button" class="value-chip" :class="{ active: attrValueIs(f.key, false) || attrValueIs(f.key, 0) }"
                            :disabled="effectiveReadOnly" @click="toggleAttrValue(f.key, false)">关</button>
                        </div>
                        <el-input-number
                          v-else-if="f.type === 'number'"
                          :model-value="attrNumber(f.key)"
                          size="small"
                          :controls="false"
                          :disabled="effectiveReadOnly"
                          @change="setAttrValue(f.key, $event)"
                        />
                        <el-input
                          v-else
                          :model-value="attrText(f.key)"
                          size="small"
                          placeholder="未设置"
                          :disabled="effectiveReadOnly"
                          @change="setAttrValue(f.key, $event)"
                        />
                      </div>
                    </template>
                    <div v-else class="section-empty">
                      {{ currentLabel?.annotatable ? '当前类别未配置标注属性' : '选择可标注叶子类别后显示模板属性' }}
                    </div>
                  </template>
                  <div v-else class="section-empty">选中标注后可编辑属性</div>
                </div>
              </el-collapse-item>

              <el-collapse-item title="变换属性" name="transform">
                <div class="prop-panel">
                  <template v-if="selected">
                    <div class="prop-group prop-inline">
                      <div class="group-label">位置 <em>m</em></div>
                      <div class="axis-row">
                        <label class="axis-cell">
                          <span class="axis-tag x">X</span>
                          <el-input-number v-model="form.cx" size="small" :controls="false" :step="0.1" :precision="3" :disabled="effectiveReadOnly" @change="applyForm" />
                        </label>
                        <label class="axis-cell">
                          <span class="axis-tag y">Y</span>
                          <el-input-number v-model="form.cy" size="small" :controls="false" :step="0.1" :precision="3" :disabled="effectiveReadOnly" @change="applyForm" />
                        </label>
                        <label class="axis-cell">
                          <span class="axis-tag z">Z</span>
                          <el-input-number v-model="form.cz" size="small" :controls="false" :step="0.1" :precision="3" :disabled="effectiveReadOnly" @change="applyForm" />
                        </label>
                      </div>
                    </div>

                    <div class="prop-group prop-inline">
                      <div class="group-label">尺寸 <em>m</em></div>
                      <div class="axis-row">
                        <label class="axis-cell">
                          <span class="axis-tag x">X</span>
                          <el-input-number v-model="form.sx" size="small" :controls="false" :step="0.1" :min="0.01" :precision="3" :disabled="effectiveReadOnly" @change="applyForm" />
                        </label>
                        <label class="axis-cell">
                          <span class="axis-tag y">Y</span>
                          <el-input-number v-model="form.sy" size="small" :controls="false" :step="0.1" :min="0.01" :precision="3" :disabled="effectiveReadOnly" @change="applyForm" />
                        </label>
                        <label class="axis-cell">
                          <span class="axis-tag z">Z</span>
                          <el-input-number v-model="form.sz" size="small" :controls="false" :step="0.1" :min="0.01" :precision="3" :disabled="effectiveReadOnly" @change="applyForm" />
                        </label>
                      </div>
                    </div>

                    <div class="prop-group prop-inline">
                      <div class="group-label">旋转 <em>°</em></div>
                      <div class="axis-row">
                        <label class="axis-cell" title="绕 X 轴旋转">
                          <span class="axis-tag x">X</span>
                          <el-input-number v-model="form.roll" size="small" :controls="false" :step="1" :precision="1" :disabled="effectiveReadOnly" @change="applyForm" />
                        </label>
                        <label class="axis-cell" title="绕 Y 轴旋转">
                          <span class="axis-tag y">Y</span>
                          <el-input-number v-model="form.pitch" size="small" :controls="false" :step="1" :precision="1" :disabled="effectiveReadOnly" @change="applyForm" />
                        </label>
                        <label class="axis-cell" title="绕 Z 轴旋转">
                          <span class="axis-tag z">Z</span>
                          <el-input-number v-model="form.yaw" size="small" :controls="false" :step="1" :precision="1" :disabled="effectiveReadOnly" @change="applyForm" />
                        </label>
                      </div>
                    </div>
                  </template>

                  <div v-else class="no-selection">
                    <svg viewBox="0 0 24 24" aria-hidden="true">
                      <rect x="4" y="6.5" width="16" height="12" rx="2" />
                      <path d="M4 11.5h16M9 6.5V4M15 6.5V4" />
                    </svg>
                    <span>未选中标注</span>
                    <em>在画布或结果列表中点击选择</em>
                  </div>
                </div>
              </el-collapse-item>

              <el-collapse-item title="帧属性" name="frame">
                <div class="prop-panel">
                  <div v-if="selected && isSequence" class="prop-toggle-row">
                    <span>标记为关键帧</span>
                    <el-switch v-model="form.isKeyframe" size="small" :disabled="effectiveReadOnly" @change="applyForm" />
                  </div>

                  <div v-if="selected" class="prop-meta">
                    <span>版本 <b>v{{ selected.version }}</b></span>
                    <span v-if="selected.frameIndex != null">帧号 <b>{{ selected.frameIndex }}</b></span>
                  </div>

                  <div class="frame-stats">
                    <div class="stat"><span>本帧标注</span><b>{{ annotations.length }}</b></div>
                    <div v-if="isSequence" class="stat"><span>关键帧</span><b>{{ keyframeCount }}</b></div>
                    <div class="stat"><span>点数</span><b>{{ pointInfo.count.toLocaleString() }}</b></div>
                    <div class="stat"><span>已显示</span><b>{{ pointInfo.displayed.toLocaleString() }}</b></div>
                  </div>
                </div>

                <ResultPanel
                  :annotations="annotations"
                  :labels="labels"
                  :selected-id="selectedId"
                  :hidden-ids="hiddenAnnotationIds"
                  :read-only="effectiveReadOnly"
                  @select="onSelect"
                  @toggle="toggleAnnotationVisibility"
                  @delete="deleteAnnotationById"
                  @clear="clearFrame"
                />
              </el-collapse-item>
            </el-collapse>

            <el-collapse v-model="openSections" class="ws-collapse">
              <el-collapse-item title="批量操作" name="batch">
                <div class="prop-panel">
                  <div v-if="!selected" class="section-empty">选中标注后可进行批量操作</div>
                  <template v-else>
                    <div class="prop-group">
                      <div class="group-label">批量操作类型</div>
                      <el-radio-group v-model="batchForm.type" size="small" class="batch-radios" :disabled="effectiveReadOnly">
                        <el-radio value="attribute">属性标签</el-radio>
                        <el-radio value="size">点云框长宽高</el-radio>
                        <el-radio value="heading">点云框方向</el-radio>
                      </el-radio-group>
                    </div>

                    <div v-if="batchForm.type === 'attribute'" class="prop-group">
                      <el-checkbox v-model="batchAllChecked" size="small" :disabled="effectiveReadOnly">全选</el-checkbox>
                      <div class="batch-checks">
                        <el-checkbox v-model="batchChecked.__id" size="small" :disabled="effectiveReadOnly">ID</el-checkbox>
                        <el-checkbox v-model="batchChecked.__sub" size="small" :disabled="effectiveReadOnly">细分类</el-checkbox>
                        <el-checkbox
                          v-for="f in attributeFields"
                          :key="f.key"
                          v-model="batchChecked[f.key]"
                          size="small"
                          :disabled="effectiveReadOnly"
                        >{{ f.label }}</el-checkbox>
                      </div>
                    </div>

                    <div v-else-if="batchForm.type === 'size'" class="prop-group">
                      <div class="group-label">长宽高 <em>m</em></div>
                      <div class="batch-axis-row">
                        <label class="axis-cell">
                          <span class="batch-axis-tag">长</span>
                          <el-input-number v-model="batchForm.sx" size="small" :controls="false" :step="0.1" :min="0.01" :precision="3" :disabled="effectiveReadOnly" />
                        </label>
                        <label class="axis-cell">
                          <span class="batch-axis-tag">宽</span>
                          <el-input-number v-model="batchForm.sy" size="small" :controls="false" :step="0.1" :min="0.01" :precision="3" :disabled="effectiveReadOnly" />
                        </label>
                        <label class="axis-cell">
                          <span class="batch-axis-tag">高</span>
                          <el-input-number v-model="batchForm.sz" size="small" :controls="false" :step="0.1" :min="0.01" :precision="3" :disabled="effectiveReadOnly" />
                        </label>
                      </div>
                    </div>

                    <div v-else class="prop-group">
                      <div class="group-label">方向 <em>°</em></div>
                      <div class="batch-axis-row">
                        <label class="axis-cell">
                          <span class="batch-axis-tag">航向</span>
                          <el-input-number v-model="batchForm.yawDeg" size="small" :controls="false" :step="1" :precision="1" :disabled="effectiveReadOnly" />
                        </label>
                        <label class="axis-cell">
                          <span class="batch-axis-tag">俯仰</span>
                          <el-input-number v-model="batchForm.pitchDeg" size="small" :controls="false" :step="1" :precision="1" :disabled="effectiveReadOnly" />
                        </label>
                        <label class="axis-cell">
                          <span class="batch-axis-tag">横滚</span>
                          <el-input-number v-model="batchForm.rollDeg" size="small" :controls="false" :step="1" :precision="1" :disabled="effectiveReadOnly" />
                        </label>
                      </div>
                    </div>

                    <div v-if="isSequence" class="prop-group">
                      <div class="group-label">批量操作范围</div>
                      <el-radio-group v-model="batchForm.scope" size="small" class="batch-radios" :disabled="effectiveReadOnly">
                        <el-radio value="all">全部帧</el-radio>
                        <el-radio value="forward">当前帧向前</el-radio>
                        <el-radio value="backward">当前帧向后</el-radio>
                        <el-radio value="range">范围帧</el-radio>
                      </el-radio-group>
                      <div v-if="batchForm.scope === 'range'" class="batch-range">
                        <div class="batch-range-head">
                          <span>已选 {{ batchForm.selectedFrames.length }} / {{ batchMatchedFrames.length }} 帧</span>
                          <span class="batch-range-actions">
                            <button
                              type="button"
                              class="batch-range-action"
                              :disabled="effectiveReadOnly || !batchMatchedFrames.length"
                              @click="selectAllFrames"
                            >全选</button>
                            <button
                              type="button"
                              class="batch-range-action"
                              :disabled="effectiveReadOnly || !batchForm.selectedFrames.length"
                              @click="clearFrameSelection"
                            >清空</button>
                          </span>
                        </div>
                        <div v-if="batchMatchedFrames.length" class="batch-frame-list batch-frame-picker">
                          <button
                            v-for="frameIndex in batchMatchedFrames"
                            :key="frameIndex"
                            type="button"
                            class="batch-frame-pick"
                            :class="{ active: batchForm.selectedFrames.includes(frameIndex) }"
                            :disabled="effectiveReadOnly"
                            @click="toggleFrameSelection(frameIndex)"
                          >{{ frameDisplayNo(frameIndex) }}</button>
                        </div>
                        <span v-else class="batch-frames-empty">范围内无 ID 相同的标注</span>
                      </div>
                      <div v-if="batchForm.scope !== 'range'" class="batch-frames">
                        <div class="batch-frames-title">
                          修改帧（{{ batchFrames.length }}）
                          <span v-if="!batchFrames.length" class="batch-frames-empty">范围内无 ID 相同的标注</span>
                        </div>
                        <div v-if="batchFrames.length" class="batch-frame-list">
                          <span v-for="f in batchFrames" :key="f.frameIndex" class="batch-frame-chip">{{ f.label }}</span>
                        </div>
                      </div>
                    </div>

                    <div class="batch-hint">
                      将作用于 {{ batchTargetCount }} 个标注<template v-if="isSequence"> · 仅同步 ID 相同的标注</template>
                    </div>
                    <div v-if="!batchSourceId" class="batch-hint warn">
                      当前标注未设置 ID，请先在「标注属性」中填写 ID
                    </div>
                    <div class="batch-apply">
                      <el-button
                        size="small"
                        type="primary"
                        :loading="batchApplying"
                        :disabled="effectiveReadOnly || !selected || !batchTargetCount"
                        @click="applyBatch"
                      >应用批量操作</el-button>
                    </div>
                  </template>
                </div>
              </el-collapse-item>

              <el-collapse-item v-if="task" title="任务" name="task">
                <div class="meta-list">
                  <div class="meta-row"><span>任务</span><span>#{{ shortId(task.id) }}</span></div>
                  <div class="meta-row"><span>状态</span><span>{{ taskStatusLabel(task.status) }}</span></div>
                  <div class="meta-row"><span>标注员</span><span>{{ task.assigneeName || '-' }}</span></div>
                  <div class="meta-row"><span>审核员</span><span>{{ task.reviewerName || '-' }}</span></div>
                </div>
                <div v-if="task.instruction" class="task-instruction">{{ task.instruction }}</div>
              </el-collapse-item>
            </el-collapse>
          </div>

          <div class="prop-footer">
            <el-button class="prop-delete" type="danger" plain size="small" :icon="Delete" :disabled="!selected || effectiveReadOnly" @click="deleteSelected">删除标注</el-button>
          </div>
        </PropertyDock>

        <SettingsPanel
          :open="settingsOpen"
          :is-sequence="isSequence"
          @close="settingsOpen = false"
          @fit="viewer?.fitAll()"
        />
      </div>

      <FrameTimeline
        :frames="frames"
        :position="framePos"
        :playing="playing"
        :is-sequence="isSequence"
        :view-mode="viewMode"
        @goto="goToFrameIndex"
        @toggle-play="togglePlay"
        @update:view-mode="viewMode = $event"
      />
    </template>

    <HelpDialog v-model="helpVisible" />


    <el-dialog v-model="reviewVisible" title="审核标注" width="480px" :teleported="false">
      <el-form label-width="70px">
        <el-form-item label="审核结果">
          <el-radio-group v-model="reviewForm.result">
            <el-radio value="APPROVED">通过</el-radio>
            <el-radio value="REJECTED">驳回</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="审核意见">
          <el-input v-model="reviewForm.comment" type="textarea" :rows="3" placeholder="可选" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reviewVisible = false">取消</el-button>
        <el-button type="primary" :loading="reviewing" @click="submitReview">提交审核</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Delete, Loading, Warning } from '@element-plus/icons-vue'
import { Euler, Quaternion, Vector3 } from 'three'
import PointCloudCanvas from '@/components/viewer/PointCloudCanvas.vue'
import AnnotationTriViewGrid from '@/components/viewer/AnnotationTriViewGrid.vue'
import WorkspaceHeader from '@/components/workspace/WorkspaceHeader.vue'
import CameraPanel from '@/components/workspace/CameraPanel.vue'
import SettingsPanel from '@/components/workspace/SettingsPanel.vue'
import PropertyDock from '@/components/workspace/PropertyDock.vue'
import ResultPanel from '@/components/workspace/ResultPanel.vue'
import FrameTimeline from '@/components/workspace/FrameTimeline.vue'
import HelpDialog from '@/components/workspace/HelpDialog.vue'
import {
  annotationApi, cameraApi, fileApi, labelApi, lockApi, projectApi, sequenceApi, taskApi, type BatchChange
} from '@/api'
import { useAuthStore } from '@/stores/auth'
import { useSettingsStore } from '@/stores/settings'
import { canAnnotate, canManage, canReview } from '@/utils/permissions'
import { formatBytes, shortId, taskStatusLabel } from '@/utils/format'
import type {
  Annotation, BoxData, Camera, CameraFrameView, CloudMeta, FrameVo, LabelClass, PointCloudFile, Project,
  Sequence, Task
} from '@/types'

interface AttributeField {
  key: string
  label: string
  type: string
  options?: unknown[]
}

const props = defineProps<{ fileId?: string; sequenceId?: string }>()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const settings = useSettingsStore()

const isSequence = computed(() => !!props.sequenceId)
const sequenceKey = computed(() => props.sequenceId || '')
const fileKey = computed(() => props.fileId || '')
const taskIdQuery = computed(() => {
  const value = route.query.taskId
  const id = Array.isArray(value) ? value[0] : value
  return id || null
})
const reviewMode = computed(() => (Array.isArray(route.query.review) ? route.query.review[0] : route.query.review) === '1')
const viewOnly = computed(() => (Array.isArray(route.query.view) ? route.query.view[0] : route.query.view) === '1')

const loading = ref(true)
const loadError = ref('')
const project = ref<Project | null>(null)
const labels = ref<LabelClass[]>([])
const sequence = ref<Sequence | null>(null)
const file = ref<PointCloudFile | null>(null)
const frames = ref<FrameVo[]>([])
const meta = ref<CloudMeta | null>(null)
const allAnnotations = ref<Annotation[]>([])
const annotations = ref<Annotation[]>([])
const task = ref<Task | null>(null)
const cameras = ref<Camera[]>([])
const cameraViews = ref<CameraFrameView[]>([])

const currentFrameIndex = ref(0)
const currentFileId = ref<string | null>(null)
const selectedId = ref<string | null>(null)
const propDockOpen = ref(false)
const viewMode = ref<'normal' | 'grid'>('normal')
const activeLabelId = ref<string | null>(null)
const tool = ref<'select' | 'create' | 'rotate' | 'scale'>('select')

const mode = ref<'edit' | 'view'>('edit')
const gizmoMode = ref<'translate' | 'rotate' | 'scale' | null>(null)
const gizmoSpace = ref<'local' | 'world'>('local')
const selectTool = ref<'pointer' | 'hand'>('pointer')
const hiddenLabelIds = ref<string[]>([])
const hiddenAnnotationIds = ref<string[]>([])
const settingsOpen = ref(false)
const helpVisible = ref(false)
const openSections = ref<string[]>(['transform', 'attrs', 'frame'])

const readOnly = ref(true)
const readOnlyReason = ref('')
const lockHeld = ref(false)
const lockOwner = ref('')
const saveState = ref<'saved' | 'pending' | 'saving' | 'error'>('saved')
const saveError = ref('')
const pointInfo = reactive({ count: 0, displayed: 0 })
const playing = ref(false)
const saving = ref(false)

const reviewVisible = ref(false)
const reviewing = ref(false)
const reviewForm = reactive({ result: 'APPROVED', comment: '' })

const viewer = ref<InstanceType<typeof PointCloudCanvas> | null>(null)

let baseline = new Map<string, Annotation>()
const undoStack = ref<string[]>([])
const redoStack = ref<string[]>([])
const dirty = ref(false)
let tempSeq = 0
function newTempId(): string {
  tempSeq += 1
  return `local-${tempSeq}`
}
let saveTimer: number | undefined
let saveInFlight: Promise<boolean> | null = null
let heartbeatTimer: number | undefined
let playTimer: number | undefined
let metaCache = new Map<string, CloudMeta>()
let cameraViewToken = 0

const mountedAt = Date.now()
const now = ref(Date.now())
let clockTimer: number | undefined

const effectiveReadOnly = computed(() => readOnly.value || mode.value === 'view')

const labelLevel1Id = ref('')
const labelLevel2Id = ref('')

const labelMap = computed(() => new Map(labels.value.map((l) => [l.id, l])))

function childrenOf(parentId: string | null): LabelClass[] {
  return labels.value
    .filter((l) => (l.parentId || null) === (parentId || null))
    .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0) || a.name.localeCompare(b.name))
}

function labelChain(labelId: string | null): LabelClass[] {
  const chain: LabelClass[] = []
  let current = labelId ? labelMap.value.get(labelId) : undefined
  const seen = new Set<string>()
  while (current && !seen.has(current.id)) {
    seen.add(current.id)
    chain.unshift(current)
    current = current.parentId ? labelMap.value.get(current.parentId) : undefined
  }
  return chain
}

const labelRoots = computed(() => childrenOf(null))
const level2Options = computed(() => childrenOf(labelLevel1Id.value || null))
const level3Options = computed(() => childrenOf(labelLevel2Id.value || null).filter((l) => l.annotatable))

function onLevel1Change() {
  labelLevel2Id.value = ''
  form.labelClassId = ''
  const root = labelMap.value.get(labelLevel1Id.value)
  if (root?.annotatable && !childrenOf(root.id).length) {
    form.labelClassId = root.id
    applyForm()
  }
}

function onLevel2Change() {
  form.labelClassId = ''
  const mid = labelLevel2Id.value ? labelMap.value.get(labelLevel2Id.value) : null
  if (mid?.annotatable && !childrenOf(mid.id).length) {
    form.labelClassId = mid.id
    applyForm()
  }
}

function chooseLabelChip(label: LabelClass, level: number) {
  if (effectiveReadOnly.value || selected.value?.trackId) return
  if (level === 1) {
    labelLevel1Id.value = label.id
    onLevel1Change()
  } else if (level === 2) {
    labelLevel2Id.value = label.id
    onLevel2Change()
  } else {
    form.labelClassId = label.id
    applyForm()
  }
}

const selected = computed(() => annotations.value.find((a) => a.id === selectedId.value) || null)
const selectedLabel = computed(() => labels.value.find((l) => l.id === selected.value?.labelClassId) || null)
const attributeFields = computed<AttributeField[]>(() => {
  const label = currentLabel.value
  if (!label || !label.annotatable) return []
  const resolved = label.resolvedAttributeSchema
  if (resolved && typeof resolved === 'object' && Object.keys(resolved).length) {
    return Object.entries(resolved).map(([key, raw]) => {
      const field = (raw && typeof raw === 'object' ? raw : {}) as Record<string, unknown>
      const type = String(field.type || 'text').toLowerCase()
      const values = Array.isArray(field.values) ? field.values
        : Array.isArray(field.options) ? field.options : undefined
      return {
        key,
        label: typeof field.title === 'string' ? field.title : key,
        type: type === 'enum' || type === 'select' ? 'select' : type,
        options: values
      }
    })
  }
  const raw = currentLabel.value?.attributeSchema
  if (!raw) return []
  try {
    const parsed: unknown = JSON.parse(raw)
    if (Array.isArray(parsed)) {
      return (parsed as Record<string, unknown>[])
        .filter((f) => f && typeof f === 'object' && typeof f.key === 'string')
        .map((f) => ({
          key: f.key as string,
          label: typeof f.label === 'string' ? f.label : (f.key as string),
          type: typeof f.type === 'string' ? f.type : 'text',
          options: Array.isArray(f.options) ? f.options
            : Array.isArray(f.values) ? f.values : undefined
        }))
    }
    if (parsed && typeof parsed === 'object') {
      return Object.keys(parsed).map((key) => ({ key, label: key, type: 'text' as const }))
    }
  } catch {
    return []
  }
  return []
})
const keyframeCount = computed(() => annotations.value.filter((a) => a.isKeyframe).length)
const framePos = computed(() => frames.value.findIndex((f) => f.frameIndex === currentFrameIndex.value))

const title = computed(() => (isSequence.value ? sequence.value?.name || `序列 #${sequenceKey.value}` : file.value?.name || `文件 #${fileKey.value}`))
const subtitle = computed(() => {
  if (isSequence.value) return `${project.value?.name || ''} · ${frames.value.length} 帧`
  return `${project.value?.name || ''} · ${formatBytes(file.value?.sizeBytes)}`
})

const saveText = computed(() => ({ saved: '已保存', pending: '待保存', saving: '保存中', error: '保存失败' })[saveState.value])
const canSubmitTask = computed(() => {
  if (!task.value || reviewMode.value || viewOnly.value) return false
  if (!['CREATED', 'IN_PROGRESS', 'REJECTED'].includes(task.value.status)) return false
  return canManage(project.value) || task.value.assigneeId === auth.user?.id
})
const canReviewTask = computed(() => !!task.value && canReview(project.value, task.value.reviewerId, auth.user?.id) && task.value.status === 'SUBMITTED')

const dueMs = computed(() => {
  const value = task.value?.dueAt
  if (!value) return null
  const parsed = Date.parse(value)
  return Number.isFinite(parsed) ? parsed : null
})
const timerUrgent = computed(() => dueMs.value != null && dueMs.value - now.value < 0)
const timerLabel = computed(() => {
  if (dueMs.value != null) {
    const remain = dueMs.value - now.value
    return remain >= 0 ? `倒计时 ${formatDuration(remain)}` : `已超时 ${formatDuration(-remain)}`
  }
  return `已用时 ${formatDuration(now.value - mountedAt)}`
})

const form = reactive({
  labelClassId: '', trackId: '', cx: 0, cy: 0, cz: 0, sx: 1, sy: 1, sz: 1,
  yaw: 0, pitch: 0, roll: 0, isKeyframe: false
})

const attrValues = reactive<Record<string, unknown>>({})
const currentLabel = computed(() => (form.labelClassId ? labelMap.value.get(form.labelClassId) || null : null))

function clone<T>(value: T): T {
  return JSON.parse(JSON.stringify(value)) as T
}

function errorMessage(e: unknown): string {
  return e instanceof Error ? e.message : String(e)
}

function num(value: unknown, fallback = 0): number {
  const n = Number(value)
  return Number.isFinite(n) ? n : fallback
}

function vec(value: unknown, fallback: [number, number, number] = [0, 0, 0]): [number, number, number] {
  if (Array.isArray(value) && value.length >= 3) return [num(value[0]), num(value[1]), num(value[2])]
  return fallback
}

function setVec(target: unknown, values: [number, number, number]): number[] {
  if (Array.isArray(target)) {
    target[0] = values[0]
    target[1] = values[1]
    target[2] = values[2]
    return target
  }
  return [...values]
}

function toDeg(rad: number): number {
  return Math.round((rad * 180 / Math.PI) * 10) / 10
}

function toRad(deg: number): number {
  return deg * Math.PI / 180
}

function formatDuration(ms: number): string {
  const total = Math.max(0, Math.floor(ms / 1000))
  const h = Math.floor(total / 3600)
  const m = Math.floor((total % 3600) / 60)
  const s = total % 60
  return [h, m, s].map((v) => String(v).padStart(2, '0')).join(':')
}

function syncAttrs() {
  for (const key of Object.keys(attrValues)) delete attrValues[key]
  const attrs = selected.value?.data?.attributes
  if (attrs && typeof attrs === 'object') Object.assign(attrValues, clone(attrs))
}

function attrText(key: string): string {
  const value = attrValues[key]
  return value == null ? '' : String(value)
}

function attrNumber(key: string): number {
  return num(attrValues[key], 0)
}

function attrBool(key: string): boolean {
  return attrValues[key] === true || attrValues[key] === 1 || attrValues[key] === 'true'
}

function setAttrValue(key: string, value: unknown) {
  attrValues[key] = value
  applyAttr(key)
}

function attrValueIs(key: string, expected: unknown): boolean {
  const value = attrValues[key]
  return value != null && String(value) === String(expected)
}

function toggleAttrValue(key: string, value: unknown) {
  if (effectiveReadOnly.value) return
  const active = value === true
    ? attrValueIs(key, true) || attrValueIs(key, 1)
    : value === false
      ? attrValueIs(key, false) || attrValueIs(key, 0)
      : attrValueIs(key, value)
  if (active) setAttrValue(key, null)
  else setAttrValue(key, value)
}

function applyAttr(key: string) {
  const a = selected.value
  if (!a || effectiveReadOnly.value) return
  const attrs: Record<string, unknown> = { ...(a.data.attributes || {}) }
  const value = attrValues[key]
  if (value == null || value === '') delete attrs[key]
  else attrs[key] = value
  pushHistory()
  a.data = { ...a.data, attributes: attrs }
  markDirty()
}

function syncForm() {
  const a = selected.value
  if (!a) return
  const center = vec(a.data.center)
  const size = vec(a.data.size, [1, 1, 1])
  form.labelClassId = a.labelClassId
  if (a.labelClassId) activeLabelId.value = a.labelClassId
  const chain = labelChain(a.labelClassId)
  labelLevel1Id.value = chain[0]?.id || ''
  labelLevel2Id.value = chain[1]?.id || ''
  form.cx = center[0]
  form.cy = center[1]
  form.cz = center[2]
  form.sx = size[0]
  form.sy = size[1]
  form.sz = size[2]
  form.trackId = typeof a.data.trackId === 'string' ? a.data.trackId : ''
  form.yaw = toDeg(num(a.data.yaw))
  form.pitch = toDeg(num(a.data.pitch))
  form.roll = toDeg(num(a.data.roll))
  form.isKeyframe = !!a.isKeyframe
  syncAttrs()
}

function applyForm() {
  const a = selected.value
  if (!a || effectiveReadOnly.value) return
  const data: BoxData = {
    ...a.data,
    center: setVec(a.data.center, [num(form.cx), num(form.cy), num(form.cz)]) as [number, number, number],
    size: setVec(a.data.size, [Math.max(0.01, num(form.sx, 1)), Math.max(0.01, num(form.sy, 1)), Math.max(0.01, num(form.sz, 1))]) as [number, number, number],
    yaw: toRad(num(form.yaw)),
    pitch: toRad(num(form.pitch)),
    roll: toRad(num(form.roll))
  }
  const manualTrackId = form.trackId.trim()
  if (manualTrackId) data.trackId = manualTrackId
  else delete data.trackId
  pushHistory()
  a.data = data
  if (!a.trackId && form.labelClassId) {
    a.labelClassId = form.labelClassId
    activeLabelId.value = form.labelClassId
  }
  a.isKeyframe = !!form.isKeyframe
  markDirty()
}

watch(() => selected.value, syncForm, { deep: true, immediate: true })

const batchForm = reactive({
  type: 'attribute' as 'attribute' | 'size' | 'heading',
  scope: 'all' as 'all' | 'forward' | 'backward' | 'range',
  selectedFrames: [] as number[],
  sx: 1,
  sy: 1,
  sz: 1,
  yawDeg: 0,
  pitchDeg: 0,
  rollDeg: 0
})

const batchChecked = reactive<Record<string, boolean>>({ __id: false, __sub: false })
const batchApplying = ref(false)

const batchAttributeKeys = computed(() => ['__id', '__sub', ...attributeFields.value.map((f) => f.key)])

const batchAllChecked = computed({
  get: () => {
    const keys = batchAttributeKeys.value
    return keys.length > 0 && keys.every((key) => !!batchChecked[key])
  },
  set: (value: boolean) => {
    for (const key of batchAttributeKeys.value) batchChecked[key] = value
  }
})

watch(attributeFields, (fields) => {
  for (const f of fields) {
    if (!(f.key in batchChecked)) batchChecked[f.key] = false
  }
}, { immediate: true })

const framePositionByIndex = computed(() => {
  const map = new Map<number, number>()
  frames.value.forEach((f, i) => map.set(f.frameIndex, i + 1))
  return map
})

const frameDisplayNo = (frameIndex: number) =>
  framePositionByIndex.value.get(frameIndex) ?? frameIndex + 1

watch(selected, () => {
  const a = selected.value
  if (a) {
    batchForm.sx = num(a.data.size?.[0], 1)
    batchForm.sy = num(a.data.size?.[1], 1)
    batchForm.sz = num(a.data.size?.[2], 1)
    batchForm.yawDeg = toDeg(num(a.data.yaw))
    batchForm.pitchDeg = toDeg(num(a.data.pitch))
    batchForm.rollDeg = toDeg(num(a.data.roll))
  }
}, { immediate: true })

watch(
  () => selected.value?.data.size,
  (size) => {
    if (!size) return
    batchForm.sx = num(size[0], 1)
    batchForm.sy = num(size[1], 1)
    batchForm.sz = num(size[2], 1)
  },
  { deep: true }
)

function rootLabelId(labelClassId: string | null | undefined): string | null {
  if (!labelClassId) return null
  return labelChain(labelClassId)[0]?.id ?? labelClassId
}

function annotationIdKey(a: Annotation): string | null {
  const manual = typeof a.data.trackId === 'string' ? a.data.trackId.trim() : ''
  if (manual) return `manual:${manual}`
  return a.trackId ? `track:${a.trackId}` : null
}

const batchSourceId = computed(() => (selected.value ? annotationIdKey(selected.value) : null))

const batchMatchedFrames = computed(() => {
  const source = selected.value
  if (!isSequence.value || !source) return []
  const sourceKey = annotationIdKey(source)
  if (!sourceKey) return []
  const set = new Set<number>()
  for (const a of allAnnotations.value) {
    if (a.frameIndex == null || a.frameIndex === currentFrameIndex.value) continue
    if (a.id === source.id || annotationIdKey(a) === sourceKey) set.add(a.frameIndex)
  }
  return [...set].sort((x, y) => x - y)
})

watch(selected, () => {
  batchForm.selectedFrames = isSequence.value ? batchMatchedFrames.value.slice() : []
}, { immediate: true })

function toggleFrameSelection(frameIndex: number) {
  const index = batchForm.selectedFrames.indexOf(frameIndex)
  if (index >= 0) batchForm.selectedFrames.splice(index, 1)
  else batchForm.selectedFrames.push(frameIndex)
}

function selectAllFrames() {
  batchForm.selectedFrames = batchMatchedFrames.value.slice()
}

function clearFrameSelection() {
  batchForm.selectedFrames = []
}


function inBatchScope(a: Annotation): boolean {
  if (!isSequence.value) return true
  const frame = a.frameIndex ?? -Infinity
  switch (batchForm.scope) {
    case 'all':
      return true
    case 'forward':
      return frame >= currentFrameIndex.value
    case 'backward':
      return frame <= currentFrameIndex.value
    case 'range':
      return a.frameIndex != null && batchForm.selectedFrames.includes(a.frameIndex)
    default:
      return false
  }
}

function collectBatchTargets(pool: Annotation[], source: Annotation): Annotation[] {
  const sourceKey = annotationIdKey(source)
  if (!sourceKey) return []
  return pool.filter((a) => inBatchScope(a)
    && !(isSequence.value && a.frameIndex === currentFrameIndex.value)
    && (a.id === source.id || annotationIdKey(a) === sourceKey))
}

const batchTargets = computed(() => {
  const source = selected.value
  if (!source) return []
  const pool = isSequence.value ? allAnnotations.value : annotations.value
  return collectBatchTargets(pool, source)
})

const batchTargetCount = computed(() => batchTargets.value.length)

const batchFrames = computed(() => {
  if (!isSequence.value) return []
  const set = new Set<number>()
  for (const a of batchTargets.value) {
    if (a.frameIndex != null) set.add(a.frameIndex)
  }
  return [...set].sort((x, y) => x - y).map((frameIndex) => ({
    frameIndex,
    label: frameDisplayNo(frameIndex)
  }))
})

function buildBatchChange(a: Annotation, source: Annotation): BatchChange | null {
  const data = clone(a.data)
  let labelClassId = a.labelClassId

  if (batchForm.type === 'attribute') {
    if (batchChecked.__sub && !a.trackId) labelClassId = source.labelClassId
    const attrs: Record<string, unknown> = { ...(data.attributes || {}) }
    for (const field of attributeFields.value) {
      if (!batchChecked[field.key]) continue
      const value = source.data.attributes?.[field.key]
      if (value == null || value === '') delete attrs[field.key]
      else attrs[field.key] = clone(value)
    }
    data.attributes = attrs
    if (batchChecked.__id) {
      const manualId = typeof source.data.trackId === 'string' ? source.data.trackId : ''
      if (manualId) data.trackId = manualId
      else delete data.trackId
    }
  } else if (batchForm.type === 'size') {
    data.size = [
      Math.max(0.01, num(batchForm.sx, 1)),
      Math.max(0.01, num(batchForm.sy, 1)),
      Math.max(0.01, num(batchForm.sz, 1))
    ]
  } else {
    data.yaw = toRad(num(batchForm.yawDeg))
    data.pitch = toRad(num(batchForm.pitchDeg))
    data.roll = toRad(num(batchForm.rollDeg))
  }

  const labelChanged = labelClassId !== a.labelClassId
  const dataChanged = JSON.stringify(data) !== JSON.stringify(a.data)
  if (!labelChanged && !dataChanged) return null
  const change: BatchChange = { op: 'update', id: a.id, version: a.version }
  if (labelChanged) change.labelClassId = labelClassId
  if (dataChanged) change.data = data as unknown as Record<string, unknown>
  return change
}

async function reloadCurrentFile() {
  if (!currentFileId.value) return
  const list = await annotationApi.listByFile(currentFileId.value)
  annotations.value = list.map(clone)
  baseline = new Map(annotations.value.map((a) => [a.id, clone(a)]))
  undoStack.value = []
  redoStack.value = []
  dirty.value = false
  saveState.value = 'saved'
  if (selectedId.value && !annotations.value.some((a) => a.id === selectedId.value)) {
    selectedId.value = null
  }
}

async function applyBatch() {
  const localSource = selected.value
  if (!localSource || effectiveReadOnly.value) return
  if (!batchSourceId.value) {
    ElMessage.warning('当前标注未设置 ID，批量操作需要相同 ID')
    return
  }
  if (batchForm.type === 'attribute') {
    if (!batchAttributeKeys.value.some((key) => batchChecked[key])) {
      ElMessage.warning('请至少勾选一个要同步的属性')
      return
    }
  }
  if (batchForm.type === 'size' && !(batchForm.sx > 0 && batchForm.sy > 0 && batchForm.sz > 0)) {
    ElMessage.warning('长宽高必须大于 0')
    return
  }
  if (batchForm.scope === 'range' && !batchForm.selectedFrames.length) {
    ElMessage.warning('请至少选择一帧')
    return
  }

  batchApplying.value = true
  let attempted = false
  try {
    await saveNow()
    if (hasPending()) {
      ElMessage.warning('当前修改尚未保存完成，请稍后重试')
      return
    }
    const pool = isSequence.value ? allAnnotations.value : annotations.value
    const source = pool.find((a) => a.id === localSource.id) || localSource
    const changes: BatchChange[] = []
    for (const target of collectBatchTargets(pool, source)) {
      const change = buildBatchChange(target, source)
      if (change) changes.push(change)
    }
    if (!changes.length) {
      ElMessage.info('没有需要修改的标注')
      return
    }
    try {
      await ElMessageBox.confirm(
        `将批量修改 ID 相同的 ${changes.length} 个标注，是否继续？`,
        '批量操作',
        { type: 'warning', confirmButtonText: '应用', cancelButtonText: '取消', customClass: 'ws-dark-dialog' }
      )
    } catch {
      return
    }
    attempted = true
    const CHUNK = 400
    for (let i = 0; i < changes.length; i += CHUNK) {
      const slice = changes.slice(i, i + CHUNK)
      if (isSequence.value) await annotationApi.batchSaveSequence(sequenceKey.value, slice)
      else if (currentFileId.value) await annotationApi.batchSave(currentFileId.value, slice)
    }
    ElMessage.success(`已批量修改 ${changes.length} 个标注`)
  } catch (e) {
    ElMessage.error(`批量操作失败：${errorMessage(e)}`)
  } finally {
    if (attempted) {
      try {
        if (isSequence.value) await reloadSequence()
        else await reloadCurrentFile()
      } catch {
        // 刷新失败时保留本地状态，用户可手动切换帧刷新
      }
    }
    batchApplying.value = false
  }
}

function metaFor(fileId: string): Promise<CloudMeta> {
  const cached = metaCache.get(fileId)
  if (cached) return Promise.resolve(cached)
  return fileApi.meta(fileId).then((m) => {
    metaCache.set(fileId, m)
    return m
  })
}

async function loadCameraViews(frameIndex: number) {
  const token = ++cameraViewToken
  if (!isSequence.value || !cameras.value.length) {
    cameraViews.value = []
    return
  }
  try {
    const views = await cameraApi.frameViews(sequenceKey.value, frameIndex)
    if (token === cameraViewToken) cameraViews.value = views
  } catch {
    if (token === cameraViewToken) cameraViews.value = []
  }
}

function chooseFrameIndex(): number {
  const queryValue = Array.isArray(route.query.frame) ? route.query.frame[0] : route.query.frame
  const queryFrame = Number(queryValue)
  const has = (idx: number) => frames.value.some((f) => f.frameIndex === idx)
  if (Number.isFinite(queryFrame) && has(queryFrame)) return queryFrame
  if (task.value?.frameStart != null && has(task.value.frameStart)) return task.value.frameStart
  const ready = frames.value.find((f) => f.status === 'READY')
  return ready?.frameIndex ?? frames.value[0]?.frameIndex ?? 0
}

async function bootstrap() {
  loading.value = true
  loadError.value = ''
  try {
    let projectId: string
    if (isSequence.value) {
      if (!sequenceKey.value) throw new Error('无效的序列 ID')
      const [seq, frameList] = await Promise.all([
        sequenceApi.get(sequenceKey.value),
        sequenceApi.frames(sequenceKey.value)
      ])
      sequence.value = seq
      frames.value = [...frameList].sort((a, b) => a.frameIndex - b.frameIndex)
      projectId = seq.projectId
    } else {
      if (!fileKey.value) throw new Error('无效的文件 ID')
      const f = await fileApi.get(fileKey.value)
      file.value = f
      currentFileId.value = f.id
      projectId = f.projectId
    }

    const [p, labelList, cameraList] = await Promise.all([
      projectApi.get(projectId),
      labelApi.list(projectId),
      isSequence.value
        ? cameraApi.list(sequenceKey.value).catch(() => [] as Camera[])
        : Promise.resolve([] as Camera[])
    ])
    project.value = p
    labels.value = labelList
    cameras.value = cameraList
    if (activeLabelId.value == null) {
      activeLabelId.value = labelList.find((l) => l.annotatable)?.id
        ?? labelList.find((l) => l.enabled !== false)?.id ?? labelList[0]?.id ?? null
    }

    if (taskIdQuery.value) {
      try {
        task.value = await taskApi.get(taskIdQuery.value)
      } catch (e) {
        ElMessage.warning(`任务加载失败：${errorMessage(e)}`)
      }
    }

    if (isSequence.value) {
      const res = await sequenceApi.annotations(sequenceKey.value)
      allAnnotations.value = res.annotations
      const target = frames.value.find((f) => f.frameIndex === chooseFrameIndex()) || frames.value[0]
      if (target) await switchFrame(target, false)
    } else {
      const list = await annotationApi.listByFile(currentFileId.value!)
      annotations.value = list.map(clone)
      baseline = new Map(annotations.value.map((a) => [a.id, clone(a)]))
      dirty.value = false
      saveState.value = 'saved'
      meta.value = await metaFor(currentFileId.value!)
    }

    await acquireLock()
  } catch (e) {
    loadError.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

async function switchFrame(frame: FrameVo, syncUrl = true) {
  currentFrameIndex.value = frame.frameIndex
  currentFileId.value = frame.fileId
  const list = allAnnotations.value.filter((a) => a.fileId === frame.fileId).map(clone)
  annotations.value = list
  baseline = new Map(list.map((a) => [a.id, clone(a)]))
  selectedId.value = null
  hiddenAnnotationIds.value = []
  undoStack.value = []
  redoStack.value = []
  dirty.value = false
  saveState.value = 'saved'
  try {
    meta.value = await metaFor(frame.fileId)
  } catch (e) {
    meta.value = null
    ElMessage.error(`帧 ${frame.frameIndex} 点云加载失败：${errorMessage(e)}`)
  }
  if (syncUrl && isSequence.value) {
    router.replace({ query: { ...route.query, frame: String(frame.frameIndex) } })
  }
  if (isSequence.value) void loadCameraViews(frame.frameIndex)
}

async function goToFrameIndex(index: number) {
  if (!isSequence.value) return
  const frame = frames.value.find((f) => f.frameIndex === index)
  if (!frame || frame.frameIndex === currentFrameIndex.value) return
  stopPlay()
  await saveNow()
  await switchFrame(frame, true)
}

async function goToPosition(position: number) {
  if (position < 0 || position >= frames.value.length) return
  await goToFrameIndex(frames.value[position].frameIndex)
}

function startPlay() {
  if (!isSequence.value || frames.value.length < 2) return
  playing.value = true
  const fps = sequence.value?.fps && sequence.value.fps > 0 ? sequence.value.fps : 5
  const interval = Math.max(150, Math.round(1000 / fps))
  const tick = async () => {
    if (!playing.value) return
    if (framePos.value >= frames.value.length - 1) {
      stopPlay()
      return
    }
    const next = frames.value[framePos.value + 1]
    if (next) await switchFrame(next, false)
    if (playing.value) playTimer = window.setTimeout(tick, interval)
  }
  void saveNow()
  playTimer = window.setTimeout(tick, interval)
}

function stopPlay() {
  playing.value = false
  if (playTimer) {
    clearTimeout(playTimer)
    playTimer = undefined
  }
}

function togglePlay() {
  if (playing.value) stopPlay()
  else startPlay()
}

function pushHistory() {
  if (effectiveReadOnly.value) return
  undoStack.value.push(JSON.stringify(annotations.value))
  if (undoStack.value.length > 80) undoStack.value.shift()
  redoStack.value = []
}

function afterRestore() {
  if (selectedId.value != null && !annotations.value.some((a) => a.id === selectedId.value)) {
    selectedId.value = null
  }
  markDirty()
}

function undo() {
  if (effectiveReadOnly.value || !undoStack.value.length) return
  redoStack.value.push(JSON.stringify(annotations.value))
  const snapshot = undoStack.value.pop()
  if (!snapshot) return
  annotations.value = JSON.parse(snapshot) as Annotation[]
  afterRestore()
}

function redo() {
  if (effectiveReadOnly.value || !redoStack.value.length) return
  undoStack.value.push(JSON.stringify(annotations.value))
  const snapshot = redoStack.value.pop()
  if (!snapshot) return
  annotations.value = JSON.parse(snapshot) as Annotation[]
  afterRestore()
}

function remapHistory(map: Map<string, string>) {
  if (!map.size) return
  const remap = (snapshot: string) => {
    try {
      const list = JSON.parse(snapshot) as Annotation[]
      for (const item of list) {
        const next = map.get(item.id)
        if (next != null) item.id = next
      }
      return JSON.stringify(list)
    } catch {
      return snapshot
    }
  }
  undoStack.value = undoStack.value.map(remap)
  redoStack.value = redoStack.value.map(remap)
}

function hasPending(): boolean {
  if (annotations.value.length !== baseline.size) return true
  for (const a of annotations.value) {
    const b = baseline.get(a.id)
    if (!b) return true
    if (a.labelClassId !== b.labelClassId) return true
    if (!!a.isKeyframe !== !!b.isKeyframe) return true
    if (JSON.stringify(a.data) !== JSON.stringify(b.data)) return true
  }
  return false
}

function markDirty() {
  if (effectiveReadOnly.value) return
  dirty.value = true
  saveState.value = 'pending'
  if (saveTimer) clearTimeout(saveTimer)
  saveTimer = window.setTimeout(() => {
    saveTimer = undefined
    void saveNow()
  }, 1800)
}

async function saveNow(): Promise<boolean> {
  if (readOnly.value) return true
  if (saveInFlight) {
    await saveInFlight.catch(() => false)
    if (!hasPending()) return true
  }
  if (!currentFileId.value) return true
  if (!hasPending()) {
    dirty.value = false
    if (saveState.value !== 'error') saveState.value = 'saved'
    return true
  }
  if (saveTimer) {
    clearTimeout(saveTimer)
    saveTimer = undefined
  }
  saveInFlight = doSave()
  saving.value = true
  try {
    return await saveInFlight
  } finally {
    saveInFlight = null
    saving.value = false
  }
}

async function doSave(): Promise<boolean> {
  const fileId = currentFileId.value
  if (!fileId) return true
  const changes: BatchChange[] = []
  const links: Array<{ kind: 'create' | 'update'; tempId?: string; id?: string }> = []
  for (const a of annotations.value) {
    if (a.id.startsWith('local-') || !baseline.has(a.id)) {
      changes.push({
        op: 'create',
        fileId,
        taskId: taskIdQuery.value,
        type: 'BOX',
        labelClassId: a.labelClassId,
        trackId: a.trackId ?? null,
        isKeyframe: !!a.isKeyframe,
        data: a.data as unknown as Record<string, unknown>,
        source: a.source || 'MANUAL'
      })
      links.push({ kind: 'create', tempId: a.id })
    } else {
      const b = baseline.get(a.id)!
      const changed = JSON.stringify(a.data) !== JSON.stringify(b.data)
        || a.labelClassId !== b.labelClassId
        || !!a.isKeyframe !== !!b.isKeyframe
      if (changed) {
        changes.push({
          op: 'update',
          id: a.id,
          version: b.version,
          labelClassId: a.labelClassId,
          isKeyframe: !!a.isKeyframe,
          data: a.data as unknown as Record<string, unknown>
        })
        links.push({ kind: 'update', id: a.id })
      }
    }
  }
  for (const [id, b] of baseline) {
    if (!annotations.value.some((a) => a.id === id)) {
      changes.push({ op: 'delete', id, version: b.version })
    }
  }
  if (!changes.length) {
    dirty.value = false
    saveState.value = 'saved'
    return true
  }
  saveState.value = 'saving'
  try {
    const res = isSequence.value
      ? await annotationApi.batchSaveSequence(sequenceKey.value, changes)
      : await annotationApi.batchSave(fileId, changes)
    let index = 0
    const remap = new Map<string, string>()
    for (const link of links) {
      const saved = res.saved[index++]
      if (!saved) continue
      baseline.set(saved.id, clone(saved))
      if (link.kind === 'create') {
        const local = annotations.value.find((a) => a.id === link.tempId)
        if (local) {
          const oldId = local.id
          local.id = saved.id
          local.version = saved.version
          local.projectId = saved.projectId
          local.fileId = saved.fileId
          local.sequenceId = saved.sequenceId
          local.frameIndex = saved.frameIndex
          remap.set(oldId, saved.id)
          if (selectedId.value === oldId) selectedId.value = saved.id
        }
      } else {
        const local = annotations.value.find((a) => a.id === saved.id)
        if (local) local.version = saved.version
      }
    }
    for (const id of res.deleted || []) baseline.delete(id)
    if (remap.size) remapHistory(remap)
    if (isSequence.value) {
      allAnnotations.value = allAnnotations.value
        .filter((a) => a.fileId !== fileId)
        .concat(annotations.value.map(clone))
    }
    dirty.value = hasPending()
    saveState.value = dirty.value ? 'pending' : 'saved'
    saveError.value = ''
    if (dirty.value) {
      if (saveTimer) clearTimeout(saveTimer)
      saveTimer = window.setTimeout(() => {
        saveTimer = undefined
        void saveNow()
      }, 500)
    }
    return true
  } catch (e) {
    saveState.value = 'error'
    saveError.value = errorMessage(e)
    dirty.value = true
    ElMessage.error(`保存失败：${saveError.value}`)
    return false
  }
}

function onCreate(data: BoxData) {
  if (effectiveReadOnly.value) return
  stopPlay()
  if (!activeLabelId.value) {
    ElMessage.warning('请先选择标注类别')
    return
  }
  const activeLabel = labelMap.value.get(activeLabelId.value)
  if (!activeLabel || activeLabel.annotatable === false) {
    ElMessage.warning('请先选择可标注类别')
    return
  }
  pushHistory()
  const id = newTempId()
  annotations.value.push({
    id,
    projectId: project.value?.id ?? '',
    fileId: currentFileId.value ?? '',
    sequenceId: sequence.value?.id,
    frameIndex: isSequence.value ? currentFrameIndex.value : undefined,
    type: 'BOX',
    labelClassId: activeLabelId.value,
    trackId: null,
    isKeyframe: false,
    data,
    source: 'MANUAL',
    version: 0
  })
  selectedId.value = id
  propDockOpen.value = true
  markDirty()
}

function onChange(id: string, data: BoxData) {
  if (effectiveReadOnly.value) return
  stopPlay()
  const target = annotations.value.find((a) => a.id === id)
  if (!target) return
  pushHistory()
  target.data = data
  markDirty()
}

function onSelect(id: string | null) {
  selectedId.value = id
}

function onCloudLoaded(info: { count: number; displayed: number }) {
  pointInfo.count = info.count
  pointInfo.displayed = info.displayed
}

function setGizmoMode(next: 'translate' | 'rotate' | 'scale' | null) {
  gizmoMode.value = next
}

function chooseTransform(mode: 'translate' | 'rotate' | 'scale' | null) {
  if (mode !== null && effectiveReadOnly.value) return
  tool.value = 'select'
  gizmoMode.value = mode
}

function toggleGizmoSpace() {
  gizmoSpace.value = gizmoSpace.value === 'local' ? 'world' : 'local'
}

function chooseSelectTool(mode: 'pointer' | 'hand') {
  tool.value = 'select'
  gizmoMode.value = null
  selectTool.value = mode
}

function chooseBoxTool() {
  if (effectiveReadOnly.value) return
  if (tool.value === 'create') {
    tool.value = 'select'
    selectTool.value = 'pointer'
    return
  }
  gizmoMode.value = null
  tool.value = 'create'
}

function duplicateSelected() {
  const target = selected.value
  if (!target || effectiveReadOnly.value) return
  stopPlay()
  pushHistory()
  const data = clone(target.data)
  const center = vec(data.center)
  data.center = [center[0] + 0.8, center[1], center[2]]
  const id = newTempId()
  annotations.value.push({
    ...clone(target),
    id,
    taskId: taskIdQuery.value ?? undefined,
    data,
    trackId: null,
    isKeyframe: false,
    version: 0,
    source: 'MANUAL'
  })
  selectedId.value = id
  markDirty()
}

const ctxMenu = ref({ open: false, x: 0, y: 0 })
const clipboard = ref<Annotation | null>(null)

function openObjectMenu(id: string | null, x: number, y: number) {
  if (id && !annotations.value.some((a) => a.id === id)) return
  const menuWidth = 236
  const menuHeight = (isSequence.value ? 324 : 124) + (selected.value ? 82 : 0)
  ctxMenu.value = {
    open: true,
    x: Math.max(8, Math.min(x, window.innerWidth - menuWidth - 8)),
    y: Math.max(8, Math.min(y, window.innerHeight - menuHeight - 8))
  }
}

function closeObjectMenu() {
  ctxMenu.value.open = false
}

function copySelected() {
  const target = selected.value
  if (!target) return
  clipboard.value = clone(target)
  ElMessage.success('已复制')
}

function pasteClipboard() {
  const src = clipboard.value
  if (!src || effectiveReadOnly.value) return
  stopPlay()
  pushHistory()
  const data = clone(src.data)
  const center = vec(data.center)
  data.center = [center[0] + 0.8, center[1], center[2]]
  const id = newTempId()
  annotations.value.push({
    ...clone(src),
    id,
    taskId: taskIdQuery.value ?? undefined,
    data,
    trackId: null,
    isKeyframe: false,
    version: 0,
    source: 'MANUAL'
  })
  selectedId.value = id
  markDirty()
}

function ctxCopy() {
  closeObjectMenu()
  copySelected()
}

function ctxPaste() {
  closeObjectMenu()
  pasteClipboard()
}

function ctxDelete() {
  closeObjectMenu()
  void deleteSelected()
}

function rotateSelectedHeading(clockwise: boolean) {
  const target = selected.value
  if (!target || effectiveReadOnly.value) return
  stopPlay()
  const angle = clockwise ? -Math.PI / 2 : Math.PI / 2
  const rotation = new Quaternion().setFromEuler(
    new Euler(num(target.data.roll), num(target.data.pitch), num(target.data.yaw), 'ZYX')
  )
  rotation.multiply(new Quaternion().setFromAxisAngle(new Vector3(0, 0, 1), angle))
  const euler = new Euler().setFromQuaternion(rotation, 'ZYX')
  const size = vec(target.data.size, [1, 1, 1])
  pushHistory()
  // Rotate the local frame 90° and swap X/Y extents so the eight corners stay put.
  target.data = {
    ...target.data,
    size: setVec(target.data.size, [size[1], size[0], size[2]]) as [number, number, number],
    roll: euler.x,
    pitch: euler.y,
    yaw: euler.z
  }
  markDirty()
}

function ctxRotateCW() {
  closeObjectMenu()
  rotateSelectedHeading(true)
}

function ctxRotateCCW() {
  closeObjectMenu()
  rotateSelectedHeading(false)
}

async function copySelectedToFrame(dir: 1 | -1) {
  const target = selected.value
  if (!target || effectiveReadOnly.value || !isSequence.value) return
  const dest = frames.value[framePos.value + dir]
  if (!dest) {
    ElMessage.warning(dir > 0 ? '已是最后一帧' : '已是第一帧')
    return
  }
  stopPlay()
  const source = clone(target)
  await goToFrameIndex(dest.frameIndex)
  pushHistory()
  const id = newTempId()
  annotations.value.push({
    ...clone(source),
    id,
    fileId: currentFileId.value ?? source.fileId,
    sequenceId: sequence.value?.id,
    frameIndex: dest.frameIndex,
    taskId: taskIdQuery.value ?? undefined,
    trackId: null,
    isKeyframe: false,
    version: 0,
    source: 'MANUAL'
  })
  selectedId.value = id
  markDirty()
  ElMessage.success(`已复制到第 ${dest.frameIndex} 帧`)
}

async function copySelectedToNextFrame() {
  await copySelectedToFrame(1)
}

async function copySelectedToPrevFrame() {
  await copySelectedToFrame(-1)
}

function ctxCopyToNext() {
  closeObjectMenu()
  void copySelectedToNextFrame()
}

function ctxCopyToPrev() {
  closeObjectMenu()
  void copySelectedToPrevFrame()
}

async function copyAllToFrame(dir: 1 | -1) {
  if (effectiveReadOnly.value || !isSequence.value) return
  const sources = annotations.value.map(clone)
  if (!sources.length) {
    ElMessage.warning('当前帧没有标注')
    return
  }
  const dest = frames.value[framePos.value + dir]
  if (!dest) {
    ElMessage.warning(dir > 0 ? '已是最后一帧' : '已是第一帧')
    return
  }
  stopPlay()
  await goToFrameIndex(dest.frameIndex)
  pushHistory()
  for (const src of sources) {
    annotations.value.push({
      ...clone(src),
      id: newTempId(),
      fileId: currentFileId.value ?? src.fileId,
      sequenceId: sequence.value?.id,
      frameIndex: dest.frameIndex,
      taskId: taskIdQuery.value ?? undefined,
      trackId: null,
      isKeyframe: false,
      version: 0,
      source: 'MANUAL'
    })
  }
  selectedId.value = null
  markDirty()
  ElMessage.success(`已复制 ${sources.length} 个标注到第 ${dest.frameIndex} 帧`)
}

async function copyAllToNextFrame() {
  await copyAllToFrame(1)
}

async function copyAllToPrevFrame() {
  await copyAllToFrame(-1)
}

function ctxCopyAllToNext() {
  closeObjectMenu()
  void copyAllToNextFrame()
}

function ctxCopyAllToPrev() {
  closeObjectMenu()
  void copyAllToPrevFrame()
}

function ctxPrev() {
  closeObjectMenu()
  void goToPosition(framePos.value - 1)
}

function ctxNext() {
  closeObjectMenu()
  void goToPosition(framePos.value + 1)
}

function onWindowPointerDown() {
  if (ctxMenu.value.open) closeObjectMenu()
}

async function deleteSelected() {
  const target = selected.value
  if (!target) return
  deleteAnnotationById(target.id)
}

function deleteAnnotationById(id: string) {
  if (effectiveReadOnly.value) return
  const target = annotations.value.find((a) => a.id === id)
  if (!target) return
  stopPlay()
  pushHistory()
  annotations.value = annotations.value.filter((a) => a.id !== id)
  if (selectedId.value === id) selectedId.value = null
  hiddenAnnotationIds.value = hiddenAnnotationIds.value.filter((v) => v !== id)
  markDirty()
}

async function clearFrame() {
  if (effectiveReadOnly.value || !annotations.value.length) return
  try {
    await ElMessageBox.confirm(
      `清空当前帧的全部 ${annotations.value.length} 个标注？该操作可撤销。`,
      '清空标注',
      { type: 'warning', confirmButtonText: '清空', cancelButtonText: '取消', customClass: 'ws-dark-dialog' }
    )
  } catch {
    return
  }
  stopPlay()
  pushHistory()
  annotations.value = []
  selectedId.value = null
  hiddenAnnotationIds.value = []
  markDirty()
}

function toggleAnnotationVisibility(id: string) {
  const set = new Set(hiddenAnnotationIds.value)
  if (set.has(id)) set.delete(id)
  else set.add(id)
  hiddenAnnotationIds.value = [...set]
  if (selectedId.value === id && hiddenAnnotationIds.value.includes(id)) {
    selectedId.value = null
  }
}

function toggleFullscreen() {
  if (!document.fullscreenElement) {
    document.documentElement.requestFullscreen().catch((e) => {
      ElMessage.error(`全屏失败：${errorMessage(e)}`)
    })
  } else {
    document.exitFullscreen().catch(() => undefined)
  }
}

async function reloadSequence(keepFrame = true) {
  const res = await sequenceApi.annotations(sequenceKey.value)
  allAnnotations.value = res.annotations
  if (!keepFrame) return
  const list = allAnnotations.value.filter((a) => a.fileId === currentFileId.value).map(clone)
  annotations.value = list
  baseline = new Map(list.map((a) => [a.id, clone(a)]))
  undoStack.value = []
  redoStack.value = []
  dirty.value = false
  saveState.value = 'saved'
  if (selectedId.value != null && !annotations.value.some((a) => a.id === selectedId.value)) {
    selectedId.value = null
  }
}

async function acquireLock() {
  if (reviewMode.value) {
    readOnly.value = true
    readOnlyReason.value = '审核模式：只读浏览'
    return
  }
  if (viewOnly.value) {
    readOnly.value = true
    readOnlyReason.value = '查看模式：只读浏览'
    return
  }
  if (project.value && !canAnnotate(project.value)) {
    readOnly.value = true
    readOnlyReason.value = '当前角色没有标注权限'
    return
  }
  try {
    const lock = isSequence.value
      ? await lockApi.acquireSequence(sequenceKey.value)
      : await lockApi.acquireFile(fileKey.value)
    lockHeld.value = true
    lockOwner.value = lock.username || ''
    readOnly.value = false
    readOnlyReason.value = ''
    startHeartbeat()
  } catch (e) {
    lockHeld.value = false
    readOnly.value = true
    readOnlyReason.value = errorMessage(e)
  }
}

function startHeartbeat() {
  stopHeartbeat()
  heartbeatTimer = window.setInterval(async () => {
    if (!lockHeld.value) return
    try {
      const lock = isSequence.value
        ? await lockApi.acquireSequence(sequenceKey.value)
        : await lockApi.acquireFile(fileKey.value)
      lockOwner.value = lock.username || ''
    } catch (e) {
      lockHeld.value = false
      readOnly.value = true
      readOnlyReason.value = `编辑锁已失效：${errorMessage(e)}`
      stopHeartbeat()
    }
  }, 60000)
}

function stopHeartbeat() {
  if (heartbeatTimer) {
    clearInterval(heartbeatTimer)
    heartbeatTimer = undefined
  }
}

async function releaseLock() {
  if (!lockHeld.value) return
  lockHeld.value = false
  stopHeartbeat()
  try {
    if (isSequence.value) await lockApi.releaseSequence(sequenceKey.value)
    else await lockApi.releaseFile(fileKey.value)
  } catch {
    // lock may have expired
  }
}

async function submitTask() {
  if (!task.value) return
  await saveNow()
  if (hasPending()) {
    ElMessage.warning('存在未保存的修改，请先保存成功后再提交')
    return
  }
  try {
    task.value = await taskApi.submit(task.value.id)
    ElMessage.success('任务已提交')
  } catch (e) {
    ElMessage.error(errorMessage(e))
  }
}

async function submitReview() {
  if (!task.value) return
  reviewing.value = true
  try {
    task.value = await taskApi.review(task.value.id, {
      result: reviewForm.result,
      comment: reviewForm.comment || undefined
    })
    reviewVisible.value = false
    ElMessage.success(reviewForm.result === 'APPROVED' ? '审核通过' : '已驳回')
    router.push('/tasks')
  } catch (e) {
    ElMessage.error(errorMessage(e))
  } finally {
    reviewing.value = false
  }
}

function goBack() {
  const projectId = project.value?.id
  if (window.history.length > 1) router.back()
  else if (projectId && auth.isAdmin) router.push(`/projects/${projectId}`)
  else router.push(auth.isAdmin ? '/projects' : '/tasks')
}

function openSettings() {
  settingsOpen.value = !settingsOpen.value
}

function onKeydown(event: KeyboardEvent) {
  const mod = event.ctrlKey || event.metaKey
  if (mod && ['+', '=', '-', '_', '0'].includes(event.key)) {
    event.preventDefault()
    return
  }
  const target = event.target as HTMLElement | null
  if (target) {
    const tag = target.tagName
    const type = (target as HTMLInputElement).type
    const textEntry = tag === 'TEXTAREA' || tag === 'SELECT' || target.isContentEditable
      || (tag === 'INPUT' && !['radio', 'checkbox', 'button'].includes(type))
    if (textEntry) return
  }
  if (mod && event.key.toLowerCase() === 'z') {
    event.preventDefault()
    if (event.shiftKey) redo()
    else undo()
    return
  }
  if (mod && event.key.toLowerCase() === 's') {
    event.preventDefault()
    void saveNow()
    return
  }
  if (mod && event.shiftKey && (event.key === 'ArrowLeft' || event.key === 'ArrowRight')) {
    event.preventDefault()
    if (event.key === 'ArrowLeft') void copySelectedToPrevFrame()
    else void copySelectedToNextFrame()
    return
  }
  if (!mod && event.altKey && event.shiftKey && (event.key === 'ArrowLeft' || event.key === 'ArrowRight')) {
    event.preventDefault()
    if (event.key === 'ArrowLeft') void copyAllToPrevFrame()
    else void copyAllToNextFrame()
    return
  }
  if (mod && event.key.toLowerCase() === 'd') {
    event.preventDefault()
    duplicateSelected()
    return
  }
  if (mod && event.key.toLowerCase() === 'c') {
    event.preventDefault()
    copySelected()
    return
  }
  if (mod && event.key.toLowerCase() === 'v') {
    event.preventDefault()
    pasteClipboard()
    return
  }
  if (event.key === 'Escape') {
    closeObjectMenu()
    selectedId.value = null
    if (helpVisible.value) helpVisible.value = false
    return
  }
  if (!mod && !event.altKey) {
    const key = event.key.toLowerCase()
    if (key === 'g') {
      setGizmoMode(gizmoMode.value === 'translate' ? null : 'translate')
      return
    }
    if (key === 'r') {
      setGizmoMode(gizmoMode.value === 'rotate' ? null : 'rotate')
      return
    }
    if (key === 's') {
      setGizmoMode(gizmoMode.value === 'scale' ? null : 'scale')
      return
    }
    if (key === 'q') {
      rotateSelectedHeading(false)
      return
    }
    if (key === 'e') {
      rotateSelectedHeading(true)
      return
    }
    if (key === 'f') {
      event.preventDefault()
      toggleFullscreen()
      return
    }
    if (event.key === '?') {
      helpVisible.value = !helpVisible.value
      return
    }
  }
  if ((event.key === 'Delete' || event.key === 'Backspace') && selectedId.value != null) {
    event.preventDefault()
    void deleteSelected()
    return
  }
  if (!isSequence.value) return
  if (event.key === 'ArrowLeft') {
    event.preventDefault()
    goToPosition(framePos.value - 1)
  } else if (event.key === 'ArrowRight') {
    event.preventDefault()
    goToPosition(framePos.value + 1)
  }
}

function onBeforeUnload(event: BeforeUnloadEvent) {
  if (hasPending()) {
    event.preventDefault()
    event.returnValue = ''
  }
}

function onZoomWheel(event: WheelEvent) {
  if (event.ctrlKey || event.metaKey) event.preventDefault()
}

watch(() => [props.fileId, props.sequenceId], async (next, prev) => {
  if (next[0] === prev[0] && next[1] === prev[1]) return
  stopPlay()
  await saveNow().catch(() => false)
  await releaseLock()
  metaCache = new Map()
  sequence.value = null
  file.value = null
  frames.value = []
  allAnnotations.value = []
  annotations.value = []
  baseline = new Map()
  meta.value = null
  task.value = null
  cameras.value = []
  cameraViews.value = []
  cameraViewToken++
  undoStack.value = []
  redoStack.value = []
  hiddenLabelIds.value = []
  hiddenAnnotationIds.value = []
  await bootstrap()
})

watch(mode, (next) => {
  if (next === 'view') void saveNow()
})

onBeforeRouteLeave(async () => {
  stopPlay()
  if (!readOnly.value && hasPending()) {
    await saveNow().catch(() => false)
  }
  await releaseLock()
  return true
})

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
  window.addEventListener('pointerdown', onWindowPointerDown)
  window.addEventListener('beforeunload', onBeforeUnload)
  window.addEventListener('wheel', onZoomWheel, { passive: false })
  clockTimer = window.setInterval(() => { now.value = Date.now() }, 1000)
  void bootstrap()
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  window.removeEventListener('pointerdown', onWindowPointerDown)
  window.removeEventListener('beforeunload', onBeforeUnload)
  window.removeEventListener('wheel', onZoomWheel)
  if (clockTimer) clearInterval(clockTimer)
  stopPlay()
  stopHeartbeat()
  if (saveTimer) clearTimeout(saveTimer)
  if (saveTimer) saveTimer = undefined
  if (!readOnly.value) {
    void saveNow()
    void releaseLock()
  }
})
</script>

<style scoped>
.workspace {
  --ws-bg: #10151d;
  --ws-panel: #171e28;
  --ws-panel-2: #1d2531;
  --ws-border: #2a3342;
  --ws-text: #d6dce6;
  --ws-muted: #7f8a9c;
  --ws-accent: #2f6fed;
  --el-color-primary: #2f6fed;
  --el-bg-color: #171e28;
  --el-bg-color-overlay: #1d2531;
  --el-text-color-primary: #d6dce6;
  --el-text-color-regular: #c3cbd8;
  --el-text-color-secondary: #7f8a9c;
  --el-text-color-placeholder: #5c6674;
  --el-border-color: #2a3342;
  --el-border-color-light: #2a3342;
  --el-border-color-lighter: #232b38;
  --el-border-color-extra-light: #1d2531;
  --el-fill-color-blank: #171e28;
  --el-fill-color: #1d2531;
  --el-fill-color-light: #1d2531;
  --el-fill-color-lighter: #1a212b;
  --el-mask-color: rgba(5, 7, 10, 0.7);
  height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--ws-bg);
  color: var(--ws-text);
  overflow: hidden;
}

.full-overlay {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: var(--ws-muted);
}

.spin {
  animation: spin 1.2s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.ws-body {
  flex: 1;
  min-height: 0;
  display: flex;
}

.ws-center {
  flex: 1;
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.canvas-wrap {
  position: relative;
  flex: 1;
  min-width: 0;
  min-height: 0;
}

.transform-tools {
  position: absolute;
  top: 12px;
  left: 12px;
  z-index: 6;
  display: flex;
  flex-direction: column;
  gap: 1px;
  padding: 3px;
  border: 1px solid var(--ws-border);
  border-radius: 5px;
  background: rgba(28, 32, 38, 0.92);
  backdrop-filter: blur(4px);
}

.tt-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--ws-text);
  cursor: pointer;
}

.tt-btn:hover:not(:disabled) {
  background: var(--ws-panel-2);
}

.tt-btn.active {
  background: var(--ws-accent);
  color: #fff;
}

.tt-btn:disabled {
  color: #55606f;
  cursor: not-allowed;
}

.tt-btn svg {
  width: 17px;
  height: 17px;
}

.tt-axis {
  flex-direction: column;
  gap: 1px;
  font-size: 8px;
  line-height: 1;
}

.tt-axis svg {
  width: 14px;
  height: 14px;
}

.tt-axis span {
  font-size: 8px;
  opacity: 0.85;
}

.tt-sep {
  height: 1px;
  margin: 2px 3px;
  background: var(--ws-border);
}

.tt-btn.tt-danger:hover:not(:disabled) {
  color: #f56c6c;
  background: rgba(245, 108, 108, 0.14);
}

.prop-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: var(--ws-border) transparent;
}

.prop-scroll::-webkit-scrollbar {
  width: 8px;
  height: 8px;
}

.prop-scroll::-webkit-scrollbar-track {
  background: transparent;
}

.prop-scroll::-webkit-scrollbar-thumb {
  border: 2px solid transparent;
  border-radius: 4px;
  background: var(--ws-border);
  background-clip: padding-box;
}

.prop-scroll::-webkit-scrollbar-thumb:hover {
  background: #3b4a5f;
  background-clip: padding-box;
}

.ctx-menu {
  position: fixed;
  z-index: 3000;
  display: flex;
  flex-direction: column;
  min-width: 216px;
  padding: 4px;
  border: 1px solid #2a3342;
  border-radius: 6px;
  background: rgba(28, 32, 38, 0.97);
  color: #d6dce6;
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.45);
}

.ctx-menu button {
  display: grid;
  grid-template-columns: 16px 1fr auto;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 7px 10px;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: #d6dce6;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
}

.ctx-menu button svg {
  width: 15px;
  height: 15px;
}

.ctx-key {
  color: #7b8798;
  font-size: 11px;
  white-space: nowrap;
}

.ctx-sep {
  height: 1px;
  margin: 4px 2px;
  background: #2a3342;
}

.ctx-menu button:hover:not(:disabled) {
  background: #1d2531;
}

.ctx-menu button.danger {
  color: #ef6b6b;
}

.ctx-menu button:disabled {
  color: #55606f;
  cursor: not-allowed;
}

.readonly-banner {
  position: absolute;
  top: 10px;
  left: 50%;
  transform: translateX(-50%);
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 5px 12px;
  border-radius: 4px;
  background: rgba(230, 162, 60, 0.92);
  color: #1a1d21;
  font-size: 12px;
  z-index: 6;
  pointer-events: none;
}

.prop-panel {
  padding: 0 10px 10px;
}

.chip-group {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  min-width: 0;
}

.value-chip {
  padding: 1px 8px;
  border: 1px solid var(--ws-border);
  border-radius: 3px;
  background: var(--ws-panel-2);
  color: var(--ws-text);
  font-size: 11px;
  line-height: 18px;
  white-space: nowrap;
  cursor: pointer;
  transition: border-color 0.15s, background 0.15s, color 0.15s;
}

.value-chip:hover:not(:disabled) {
  border-color: var(--ws-accent);
}

.value-chip.active {
  border-color: var(--ws-accent);
  background: var(--ws-accent);
  color: #fff;
}

.value-chip:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.label-path {
  margin-top: 6px;
  font-size: 11px;
  line-height: 1.4;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.label-path.warn {
  color: #d48806;
}

.prop-group {
  margin-top: 10px;
}

.prop-panel > .prop-group:first-child {
  margin-top: 0;
}

.group-label {
  display: flex;
  align-items: baseline;
  gap: 5px;
  margin-bottom: 5px;
  font-size: 11px;
  color: var(--ws-muted);
}

.prop-inline {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  align-items: center;
  gap: 6px;
}

.prop-inline .group-label {
  margin-bottom: 0;
  white-space: nowrap;
}

.group-label em {
  font-style: normal;
  font-size: 10px;
  opacity: 0.6;
}

.full {
  width: 100%;
}

.axis-row {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 5px;
}

.axis-cell {
  display: flex;
  align-items: center;
  gap: 3px;
  height: 28px;
  padding: 0 4px;
  min-width: 0;
  border: 1px solid var(--ws-border);
  border-radius: 5px;
  background: var(--ws-panel-2);
  transition: border-color 0.15s, box-shadow 0.15s;
}

.axis-cell:focus-within {
  border-color: #2f6fed;
  box-shadow: 0 0 0 1px rgba(47, 111, 237, 0.35);
}

.axis-tag {
  flex: none;
  width: 10px;
  text-align: center;
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 9px;
  font-weight: 700;
}

.axis-tag.x { color: #e06060; }
.axis-tag.y { color: #5cc46c; }
.axis-tag.z { color: #5a8ef5; }

.axis-cell :deep(.el-input-number) {
  width: 100%;
  min-width: 0;
}

.axis-cell :deep(.el-input__wrapper) {
  padding: 0;
  background: transparent;
  box-shadow: none;
}

.axis-cell :deep(.el-input__inner) {
  height: 24px;
  text-align: left;
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 10px;
}

.prop-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  margin: 10px 0 8px;
  font-size: 11px;
  color: var(--ws-muted);
}

.prop-toggle-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 10px;
  padding: 5px 8px;
  border: 1px solid var(--ws-border);
  border-radius: 5px;
  font-size: 11px;
  color: var(--ws-muted);
}

.prop-meta b {
  color: var(--ws-text);
  font-weight: 500;
  font-family: 'JetBrains Mono', Consolas, monospace;
}

.prop-delete {
  width: 100%;
  margin-left: 0 !important;
}

.prop-footer {
  flex: none;
  padding: 8px 10px;
  border-top: 1px solid var(--ws-border);
  background: var(--ws-panel);
}

.attr-row {
  display: grid;
  grid-template-columns: minmax(56px, auto) minmax(0, 1fr);
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}

.prop-group + .attr-row {
  margin-top: 8px;
}

.attr-row:last-child {
  margin-bottom: 0;
}

.attr-row :deep(.el-select),
.attr-row :deep(.el-input-number),
.attr-row :deep(.el-input) {
  width: 100%;
}

.attr-label {
  font-size: 11px;
  color: var(--ws-muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.section-empty {
  padding: 8px 2px;
  font-size: 11px;
  color: var(--ws-muted);
}

.frame-stats {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(50px, 1fr));
  gap: 5px;
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--ws-border);
}

.stat {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  padding: 5px 6px;
  border-radius: 5px;
  background: var(--ws-panel-2);
}

.stat span {
  font-size: 10px;
  color: var(--ws-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.stat b {
  font-size: 13px;
  font-weight: 600;
  color: var(--ws-text);
  font-variant-numeric: tabular-nums;
}

.prop-panel .no-selection {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 22px 12px;
  border: 1px dashed var(--ws-border);
  border-radius: 6px;
  text-align: center;
  font-size: 12px;
  color: var(--ws-muted);
}

.prop-panel .no-selection svg {
  width: 26px;
  height: 26px;
  margin-bottom: 2px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.4;
  opacity: 0.55;
}

.prop-panel .no-selection span {
  font-size: 12px;
  color: var(--ws-text);
}

.prop-panel .no-selection em {
  font-style: normal;
  font-size: 11px;
  opacity: 0.8;
}

.meta-list {
  display: grid;
  gap: 4px;
  padding: 2px 12px 8px;
  font-size: 12px;
}

.meta-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  color: var(--ws-muted);
}

.meta-row > span:last-child {
  color: var(--ws-text);
}

.no-selection {
  padding: 12px;
  font-size: 12px;
  color: var(--ws-muted);
}

.batch-radios {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 10px;
}

.batch-radios :deep(.el-radio) {
  height: 22px;
  margin-right: 0;
  font-size: 11px;
}

.batch-radios :deep(.el-radio__label) {
  padding-left: 5px;
  font-size: 11px;
}

.batch-radios :deep(.el-radio__input) {
  margin-right: 0;
}

.batch-checks {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 10px;
  margin-top: 4px;
}

.batch-checks :deep(.el-checkbox) {
  height: 20px;
  margin-right: 0;
}

.batch-checks :deep(.el-checkbox__label) {
  padding-left: 4px;
  font-size: 11px;
}

.batch-axis-row {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 5px;
}

.batch-axis-tag {
  flex: none;
  font-size: 9px;
  color: var(--ws-muted);
  white-space: nowrap;
}

.batch-range {
  margin-top: 6px;
}

.batch-range-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 10px;
  color: var(--ws-muted);
}

.batch-range-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.batch-range-action {
  padding: 0;
  border: none;
  font-size: 10px;
  color: #79bbff;
  background: transparent;
  cursor: pointer;
}

.batch-range-action:disabled {
  color: var(--ws-muted);
  cursor: not-allowed;
}

.batch-frame-picker {
  max-height: 108px;
}

.batch-frame-pick {
  padding: 0 5px;
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 3px;
  font-family: inherit;
  font-size: 10px;
  line-height: 16px;
  color: var(--ws-muted);
  background: rgba(255, 255, 255, 0.04);
  cursor: pointer;
}

.batch-frame-pick:hover:not(:disabled) {
  border-color: rgba(64, 158, 255, 0.45);
  color: #a0cfff;
}

.batch-frame-pick.active {
  border-color: rgba(64, 158, 255, 0.6);
  color: #79bbff;
  background: rgba(64, 158, 255, 0.16);
}

.batch-frame-pick:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.batch-frames {
  margin-top: 8px;
}

.batch-frames-title {
  font-size: 10px;
  color: var(--ws-muted);
}

.batch-frames-empty {
  margin-left: 4px;
  color: #e6a23c;
}

.batch-frame-list {
  display: flex;
  flex-wrap: wrap;
  gap: 3px;
  max-height: 84px;
  margin-top: 5px;
  overflow-y: auto;
}

.batch-frame-chip {
  padding: 0 5px;
  border: 1px solid rgba(64, 158, 255, 0.35);
  border-radius: 3px;
  font-size: 10px;
  line-height: 16px;
  color: #79bbff;
  background: rgba(64, 158, 255, 0.1);
}

.batch-hint {
  margin-top: 6px;
  font-size: 10px;
  color: var(--ws-muted);
}

.batch-hint.warn {
  color: #e6a23c;
}

.batch-apply {
  margin-top: 10px;
}

.batch-apply .el-button {
  width: 100%;
  margin-left: 0;
}

.task-instruction {
  margin: 0 12px 10px;
  padding: 6px 8px;
  background: #2b2416;
  color: #e0b76a;
  border-radius: 4px;
  font-size: 12px;
}

/* Element Plus dark overrides scoped to the workspace */
.workspace :deep(.el-button) {
  --el-button-bg-color: var(--ws-panel-2);
  --el-button-text-color: var(--ws-text);
  --el-button-border-color: var(--ws-border);
  --el-button-hover-bg-color: #24303f;
  --el-button-hover-text-color: #ffffff;
  --el-button-hover-border-color: var(--ws-accent);
  --el-button-active-bg-color: #24303f;
  --el-button-active-border-color: var(--ws-accent);
  --el-button-disabled-bg-color: #1a212b;
  --el-button-disabled-text-color: #56606e;
  --el-button-disabled-border-color: #232b38;
}

.workspace :deep(.el-button--primary) {
  --el-button-bg-color: var(--ws-accent);
  --el-button-border-color: var(--ws-accent);
  --el-button-text-color: #ffffff;
  --el-button-hover-bg-color: #4a84f5;
  --el-button-hover-border-color: #4a84f5;
  --el-button-hover-text-color: #ffffff;
}

.workspace :deep(.el-button--danger) {
  --el-button-text-color: #f08a8a;
  --el-button-border-color: #5a3136;
  --el-button-hover-bg-color: #3a2126;
  --el-button-hover-text-color: #ffb3b3;
  --el-button-hover-border-color: #f56c6c;
}

.workspace :deep(.el-tag) {
  --el-tag-bg-color: #232c39;
  --el-tag-border-color: #33404f;
  --el-tag-text-color: #c3cbd8;
}

.workspace :deep(.el-tag--success) {
  --el-tag-bg-color: #1d3b26;
  --el-tag-border-color: #2f5d3d;
  --el-tag-text-color: #8bd69c;
}

.workspace :deep(.el-tag--warning) {
  --el-tag-bg-color: #3d3019;
  --el-tag-border-color: #5f4a26;
  --el-tag-text-color: #e6c07a;
}

.workspace :deep(.el-tag--danger) {
  --el-tag-bg-color: #3d1f23;
  --el-tag-border-color: #5f3238;
  --el-tag-text-color: #f08a8a;
}

.workspace :deep(.el-collapse) {
  border-top: none;
  border-bottom: none;
  --el-collapse-header-height: 28px;
  --el-collapse-header-bg-color: var(--ws-panel-2);
  --el-collapse-content-bg-color: var(--ws-panel);
  --el-collapse-header-text-color: var(--ws-text);
  --el-collapse-content-text-color: var(--ws-text);
  --el-collapse-border-color: var(--ws-border);
}

.workspace :deep(.el-collapse-item__header) {
  height: 28px;
  min-height: 28px;
  padding-left: 10px;
  font-size: 12px;
  border-bottom: 1px solid var(--ws-border);
  background: var(--ws-panel-2);
  color: var(--ws-text);
}

.workspace :deep(.el-collapse-item__wrap) {
  background: var(--ws-panel);
  border-bottom: 1px solid var(--ws-border);
}

.workspace :deep(.el-collapse-item__content) {
  padding: 8px 0 10px;
  color: var(--ws-text);
}

.workspace :deep(.el-form-item__label) {
  color: var(--ws-muted);
}

.workspace :deep(.el-input__wrapper),
.workspace :deep(.el-textarea__inner) {
  background-color: var(--ws-panel-2);
  box-shadow: 0 0 0 1px var(--ws-border) inset;
}

.workspace :deep(.el-input__inner),
.workspace :deep(.el-textarea__inner) {
  color: var(--ws-text);
}

.workspace :deep(.el-input-number) {
  --el-input-bg-color: var(--ws-panel-2);
}

.workspace :deep(.el-input-number__decrease),
.workspace :deep(.el-input-number__increase) {
  background: #232c39;
  color: var(--ws-muted);
}

.workspace :deep(.el-dialog) {
  --el-dialog-bg-color: var(--ws-panel);
  --el-dialog-title-font-size: 15px;
  border: 1px solid var(--ws-border);
}

.workspace :deep(.el-dialog__title) {
  color: var(--ws-text);
}

.workspace :deep(.el-dialog__body) {
  color: var(--ws-text);
}

.workspace :deep(.el-alert) {
  --el-alert-bg-color: #1d2531;
}

.workspace :deep(.el-table) {
  --el-table-bg-color: var(--ws-panel);
  --el-table-tr-bg-color: var(--ws-panel);
  --el-table-header-bg-color: var(--ws-panel-2);
  --el-table-border-color: var(--ws-border);
  --el-table-text-color: var(--ws-text);
  --el-table-header-text-color: var(--ws-muted);
  --el-table-row-hover-bg-color: var(--ws-panel-2);
}

.workspace :deep(.el-empty) {
  --el-empty-description-color: var(--ws-muted);
}

.workspace :deep(.el-loading-mask) {
  background-color: rgba(5, 7, 10, 0.7);
}

.workspace :deep(.el-popper) {
  --el-bg-color-overlay: #1d2531;
  --el-border-color-light: #2a3342;
  color: var(--ws-text);
}

.workspace :deep(.el-select-dropdown__item.is-hovering) {
  background-color: #24303f;
}

.workspace :deep(.el-select-dropdown__item.is-selected) {
  color: #9fc0f5;
}

.workspace :deep(.el-radio__label) {
  color: var(--ws-text);
}

.workspace :deep(.el-checkbox__label) {
  color: var(--ws-text);
}

.workspace :deep(.el-slider__runway) {
  background-color: #2a3342;
}
</style>
