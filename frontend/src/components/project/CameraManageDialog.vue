<template>
  <el-dialog
    v-model="visible"
    :title="`相机管理 - ${sequence?.name || ''}`"
    width="920px"
    top="6vh"
    @closed="reset"
  >
    <el-tabs v-model="activeTab">
      <el-tab-pane label="相机" name="list">
        <div class="toolbar">
          <el-button v-if="manage" size="small" type="primary" :icon="Plus" @click="createCamera">新建相机</el-button>
          <el-button v-if="manage" size="small" :icon="Document" @click="activeTab = 'kitti'">KITTI 导入</el-button>
          <el-button v-if="manage" size="small" :icon="FolderOpened" @click="activeTab = 'images'">导入图片</el-button>
          <span class="spacer" />
          <span class="muted">共 {{ cameras.length }} 个相机</span>
        </div>
        <el-table v-loading="loading" :data="cameras" size="small" empty-text="暂无相机，可通过 KITTI 导入或扫描目录创建">
          <el-table-column prop="name" label="名称" min-width="120" />
          <el-table-column prop="source" label="来源" width="90" />
          <el-table-column label="标定" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.calibrated ? 'success' : 'info'">{{ row.calibrated ? '已标定' : '未标定' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="分辨率" width="120">
            <template #default="{ row }">
              {{ row.imageWidth && row.imageHeight ? `${row.imageWidth} × ${row.imageHeight}` : '-' }}
            </template>
          </el-table-column>
          <el-table-column prop="imageCount" label="图片数" width="90" />
          <el-table-column label="操作" width="130" fixed="right">
            <template #default="{ row }">
              <template v-if="manage">
                <el-button link type="primary" @click="openEdit(row)">标定</el-button>
                <el-button link type="danger" @click="removeCamera(row)">删除</el-button>
              </template>
              <span v-else class="muted">只读</span>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="KITTI 导入" name="kitti" :disabled="!manage">
        <el-alert
          type="info"
          :closable="false"
          show-icon
          style="margin-bottom: 10px"
          title="粘贴 KITTI calib.txt 内容，将按 P0–P3 自动创建相机并换算 K / T"
          description="支持 P0-P3、R0_rect、Tr_velo_to_cam（12 值）或 Tr_velo_to_cam_rot(9) + Tr_velo_to_cam_trans(3)；已存在的同名相机会被覆盖。"
        />
        <el-input
          v-model="kittiText"
          type="textarea"
          :rows="12"
          class="mono"
          placeholder="P0: 7.215377e+02 0.000000e+00 ...&#10;P1: ...&#10;R0_rect: ...&#10;Tr_velo_to_cam: ..."
        />
        <div class="actions">
          <el-button type="primary" :loading="saving" @click="importKitti">解析并导入</el-button>
        </div>
      </el-tab-pane>

      <el-tab-pane label="图片" name="images" :disabled="!manage">
        <el-form label-width="96px">
          <el-form-item label="目标相机">
            <el-select v-model="uploadCameraId" style="width: 240px" placeholder="选择相机">
              <el-option v-for="c in cameras" :key="c.id" :label="`${c.name}（${c.imageCount}）`" :value="c.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="帧号来源">
            <el-radio-group v-model="frameMode">
              <el-radio value="filename">按文件名数字</el-radio>
              <el-radio value="start">指定起始帧递增</el-radio>
            </el-radio-group>
            <el-input-number
              v-if="frameMode === 'start'"
              v-model="startFrame"
              :min="0"
              :step="1"
              style="margin-left: 12px"
            />
          </el-form-item>
          <el-form-item label="覆盖已有">
            <el-switch v-model="overwrite" />
          </el-form-item>
          <el-form-item label="选择图片">
            <input
              ref="fileInput"
              type="file"
              multiple
              accept=".png,.jpg,.jpeg,.webp,.bmp"
              hidden
              @change="onFilesChosen"
            />
            <el-button :disabled="!uploadCameraId || uploading" :loading="uploading" @click="fileInput?.click()">
              选择文件并上传
            </el-button>
            <span v-if="uploadText" class="muted" style="margin-left: 10px">{{ uploadText }}</span>
          </el-form-item>
        </el-form>

        <el-divider />

        <el-form label-width="96px">
          <el-form-item label="扫描目录">
            <el-input v-model="scanDir" placeholder="/data/camera/sequence_0001" />
          </el-form-item>
          <el-form-item label="单相机名称">
            <el-input v-model="scanCameraName" placeholder="可选：目录直接放图片时作为相机名" style="width: 280px" />
          </el-form-item>
          <el-form-item label="覆盖已有">
            <el-switch v-model="scanOverwrite" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" plain :loading="scanning" @click="runScan">扫描注册</el-button>
            <span class="muted" style="margin-left: 10px">
              约定：根目录下 image_N/ 子目录，文件名中的数字为帧号；根目录可选 calib.txt
            </span>
          </el-form-item>
        </el-form>
        <el-alert
          v-if="scanResult"
          type="success"
          :closable="false"
          show-icon
          :title="`相机 ${scanResult.cameras.join(', ')}：新增 ${scanResult.imported}，更新 ${scanResult.updated}，跳过 ${scanResult.skipped}`"
        />
        <el-alert
          v-if="scanResult?.errors.length"
          type="warning"
          :closable="false"
          show-icon
          style="margin-top: 8px"
          :title="`${scanResult.errors.length} 条提示`"
        >
          <div v-for="(err, i) in scanResult.errors" :key="i" class="muted">{{ err }}</div>
        </el-alert>
      </el-tab-pane>
    </el-tabs>

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="editVisible" :title="`相机标定 - ${editForm.name}`" width="640px" append-to-body>
    <el-form label-width="100px">
      <el-form-item label="名称">
        <el-input v-model="editForm.name" maxlength="64" />
      </el-form-item>
      <el-form-item label="内参 3x3">
        <el-input v-model="editForm.intrinsics" type="textarea" :rows="3" class="mono" placeholder="[[fx, 0, cx], [0, fy, cy], [0, 0, 1]]" />
      </el-form-item>
      <el-form-item label="外参 4x4">
        <el-input v-model="editForm.extrinsics" type="textarea" :rows="4" class="mono" placeholder="[[r00, r01, r02, tx], …, [0, 0, 0, 1]]" />
      </el-form-item>
      <el-form-item label="畸变">
        <el-input v-model="editForm.distortion" placeholder="[k1, k2, p1, p2, k3]，可留空" />
      </el-form-item>
      <el-form-item label="图像尺寸">
        <el-input-number v-model="editForm.imageWidth" :min="0" placeholder="宽" />
        <span class="dim-sep">×</span>
        <el-input-number v-model="editForm.imageHeight" :min="0" placeholder="高" />
      </el-form-item>
    </el-form>
    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="外参为 LiDAR → 相机的 4x4 刚体变换；投影假定图像已校正，畸变仅保存不参与计算。"
    />
    <template #footer>
      <el-button @click="editVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="saveEdit">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Document, FolderOpened, Plus } from '@element-plus/icons-vue'
import { cameraApi } from '@/api'
import type { Camera, CameraScanResult, Sequence } from '@/types'

const props = defineProps<{
  modelValue: boolean
  sequence: Sequence | null
  manage: boolean
}>()
const emit = defineEmits<{ 'update:modelValue': [boolean]; refresh: [] }>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value)
})

const activeTab = ref('list')
const loading = ref(false)
const saving = ref(false)
const cameras = ref<Camera[]>([])

const editVisible = ref(false)
const editForm = reactive({
  id: '',
  name: '',
  intrinsics: '',
  extrinsics: '',
  distortion: '',
  imageWidth: undefined as number | undefined,
  imageHeight: undefined as number | undefined
})

const kittiText = ref('')

const uploadCameraId = ref<string>()
const frameMode = ref<'filename' | 'start'>('filename')
const startFrame = ref(0)
const overwrite = ref(false)
const uploading = ref(false)
const uploadText = ref('')
const fileInput = ref<HTMLInputElement | null>(null)

const scanDir = ref('')
const scanCameraName = ref('')
const scanOverwrite = ref(false)
const scanning = ref(false)
const scanResult = ref<CameraScanResult | null>(null)

const sequenceId = computed(() => props.sequence?.id ?? '')

watch(() => props.modelValue, (open) => {
  if (open) {
    activeTab.value = 'list'
    kittiText.value = ''
    scanResult.value = null
    scanDir.value = ''
    scanCameraName.value = ''
    scanOverwrite.value = false
    overwrite.value = false
    frameMode.value = 'filename'
    uploadText.value = ''
    void load()
  }
})

function reset() {
  cameras.value = []
  uploadCameraId.value = undefined
  scanResult.value = null
}

async function load() {
  if (!sequenceId.value) return
  loading.value = true
  try {
    cameras.value = await cameraApi.list(sequenceId.value)
    if (!cameras.value.some((c) => c.id === uploadCameraId.value)) {
      uploadCameraId.value = cameras.value[0]?.id
    }
  } catch (e) {
    cameras.value = []
    ElMessage.error(errorMessage(e))
  } finally {
    loading.value = false
  }
}

function errorMessage(e: unknown): string {
  return e instanceof Error ? e.message : String(e)
}

async function createCamera() {
  if (!sequenceId.value) return
  try {
    const { value } = await ElMessageBox.prompt('相机名称（字母、数字、下划线、点或短横线）', '新建相机', {
      inputPattern: /^[A-Za-z0-9_.-]{1,64}$/,
      inputErrorMessage: '仅支持字母、数字、下划线、点和短横线，最长 64 字符',
      confirmButtonText: '创建',
      cancelButtonText: '取消'
    })
    await cameraApi.create(sequenceId.value, { name: value.trim() })
    ElMessage.success('相机已创建')
    await load()
    emit('refresh')
  } catch (e) {
    if (e !== 'cancel') ElMessage.error(errorMessage(e))
  }
}

async function removeCamera(camera: Camera) {
  try {
    await ElMessageBox.confirm(`删除相机「${camera.name}」及其图片记录？上传的文件会一并删除。`, '删除相机', { type: 'warning' })
  } catch {
    return
  }
  try {
    await cameraApi.remove(camera.id)
    ElMessage.success('相机已删除')
    await load()
    emit('refresh')
  } catch (e) {
    ElMessage.error(errorMessage(e))
  }
}

function openEdit(camera: Camera) {
  editForm.id = camera.id
  editForm.name = camera.name
  editForm.intrinsics = camera.intrinsics ? JSON.stringify(camera.intrinsics, null, 1) : ''
  editForm.extrinsics = camera.extrinsics ? JSON.stringify(camera.extrinsics, null, 1) : ''
  editForm.distortion = camera.distortion?.length ? JSON.stringify(camera.distortion) : ''
  editForm.imageWidth = camera.imageWidth ?? undefined
  editForm.imageHeight = camera.imageHeight ?? undefined
  editVisible.value = true
}

async function saveEdit() {
  if (!editForm.name.trim()) {
    ElMessage.warning('请输入相机名称')
    return
  }
  const body: {
    name: string
    intrinsics?: number[][]
    extrinsics?: number[][]
    distortion?: number[]
    imageWidth?: number
    imageHeight?: number
  } = { name: editForm.name.trim() }
  const hasIntrinsics = editForm.intrinsics.trim().length > 0
  const hasExtrinsics = editForm.extrinsics.trim().length > 0
  if (hasIntrinsics !== hasExtrinsics) {
    ElMessage.error('内参与外参必须同时填写')
    return
  }
  try {
    if (hasIntrinsics) {
      body.intrinsics = JSON.parse(editForm.intrinsics)
      body.extrinsics = JSON.parse(editForm.extrinsics)
    }
    body.distortion = editForm.distortion.trim() ? JSON.parse(editForm.distortion) : []
  } catch {
    ElMessage.error('标定参数必须是合法的 JSON 数组')
    return
  }
  if (editForm.imageWidth) body.imageWidth = editForm.imageWidth
  if (editForm.imageHeight) body.imageHeight = editForm.imageHeight
  saving.value = true
  try {
    await cameraApi.update(editForm.id, body)
    ElMessage.success('相机已保存')
    editVisible.value = false
    await load()
    emit('refresh')
  } catch (e) {
    ElMessage.error(errorMessage(e))
  } finally {
    saving.value = false
  }
}

async function importKitti() {
  if (!sequenceId.value) return
  if (!kittiText.value.trim()) {
    ElMessage.warning('请粘贴 KITTI calib.txt 内容')
    return
  }
  saving.value = true
  try {
    const result = await cameraApi.importKitti(sequenceId.value, kittiText.value)
    ElMessage.success(`已导入 ${result.length} 个相机`)
    kittiText.value = ''
    activeTab.value = 'list'
    await load()
    emit('refresh')
  } catch (e) {
    ElMessage.error(errorMessage(e))
  } finally {
    saving.value = false
  }
}

function parseFrame(name: string): number | null {
  const stem = name.replace(/\.[^.]+$/, '')
  const match = stem.match(/(\d+)(?!.*\d)/)
  if (!match) return null
  const value = Number(match[1])
  return Number.isFinite(value) && value >= 0 ? value : null
}

async function onFilesChosen(event: Event) {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files || [])
  input.value = ''
  if (!files.length) return
  const cameraId = uploadCameraId.value
  if (!cameraId) {
    ElMessage.warning('请先选择目标相机')
    return
  }
  uploading.value = true
  let success = 0
  const errors: string[] = []
  for (let i = 0; i < files.length; i++) {
    const file = files[i]
    uploadText.value = `上传中 ${i + 1}/${files.length}：${file.name}`
    const frame = frameMode.value === 'filename' ? parseFrame(file.name) : (startFrame.value ?? 0) + i
    if (frame == null) {
      errors.push(`${file.name}：文件名中没有帧号`)
      continue
    }
    try {
      await cameraApi.uploadImage(cameraId, file, frame, overwrite.value)
      success++
    } catch (e) {
      errors.push(`${file.name}：${errorMessage(e)}`)
    }
  }
  uploading.value = false
  uploadText.value = ''
  await load()
  if (errors.length) {
    ElMessage.warning(`成功 ${success} 张，失败 ${errors.length} 张：${errors.slice(0, 3).join('；')}`)
  } else {
    ElMessage.success(`已上传 ${success} 张图片`)
  }
  emit('refresh')
}

async function runScan() {
  if (!sequenceId.value) return
  if (!scanDir.value.trim()) {
    ElMessage.warning('请输入要扫描的目录')
    return
  }
  scanning.value = true
  scanResult.value = null
  try {
    scanResult.value = await cameraApi.scan(sequenceId.value, {
      directory: scanDir.value.trim(),
      cameraName: scanCameraName.value.trim() || undefined,
      overwrite: scanOverwrite.value
    })
    ElMessage.success(`扫描完成：新增 ${scanResult.value.imported} 张，更新 ${scanResult.value.updated} 张`)
    await load()
    emit('refresh')
  } catch (e) {
    ElMessage.error(errorMessage(e))
  } finally {
    scanning.value = false
  }
}
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}

.spacer {
  flex: 1;
}

.actions {
  margin-top: 10px;
  text-align: right;
}

.dim-sep {
  margin: 0 8px;
}

.muted {
  color: #909399;
  font-size: 12px;
}
</style>
