<template>
  <el-dialog :model-value="modelValue" :title="`导入序列${datasetName ? ' - ' + datasetName : ''}`" width="640px"
    :close-on-click-modal="false" @update:model-value="(v: boolean) => emit('update:modelValue', v)"
    @closed="reset">
    <el-alert type="info" :closable="false" show-icon style="margin-bottom: 14px">
      <div>直接登记服务器上已挂载的数据目录，无需上传。</div>
      <div style="margin-top: 4px">
        所选目录包含 <code>pcd/</code>、<code>images/</code>、<code>calib/</code> 时导入为单个序列；
        否则将该目录下每个子文件夹各导入为一个序列（每个子文件夹同样必须包含这三个目录）。
      </div>
    </el-alert>
    <el-form label-width="96px">
      <el-form-item label="数据目录" required>
        <el-input v-model="path" placeholder="单个序列目录，或存放多个序列文件夹的父目录" clearable />
      </el-form-item>
      <el-form-item label="帧率 FPS">
        <el-input-number v-model="fps" :min="0.1" :max="240" :precision="1" />
      </el-form-item>
    </el-form>

    <template v-if="result">
      <el-descriptions :column="2" size="small" border>
        <el-descriptions-item label="数据集">{{ result.datasetName }}</el-descriptions-item>
        <el-descriptions-item label="导入序列数">{{ result.sequences.length }}</el-descriptions-item>
      </el-descriptions>
      <el-table :data="result.sequences" size="small" border style="margin-top: 10px" max-height="260">
        <el-table-column prop="sequenceName" label="序列" min-width="140" />
        <el-table-column prop="frameCount" label="帧数" width="70" />
        <el-table-column prop="cameraCount" label="相机" width="70" />
        <el-table-column prop="imageCount" label="图片" width="80" />
        <el-table-column prop="skippedImages" label="跳过图片" width="90" />
      </el-table>
      <el-alert v-for="(seq, i) in result.sequences.filter((s) => s.warnings.length)" :key="i"
        type="warning" :closable="false" style="margin-top: 10px">
        <div>{{ seq.sequenceName }}：</div>
        <div v-for="(w, j) in seq.warnings" :key="j">{{ w }}</div>
      </el-alert>
      <div class="muted tip">点云将在首次打开对应帧时自动解析并缓存，稍等片刻即可开始标注。</div>
    </template>

    <template #footer>
      <el-button @click="emit('update:modelValue', false)" :disabled="importing">关闭</el-button>
      <el-button v-if="canOpenWorkspace" type="primary" @click="openWorkspace">进入标注</el-button>
      <el-button v-else-if="!result" type="primary" :loading="importing" :disabled="!path.trim()" @click="submit">
        开始导入
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { datasetApi } from '@/api'
import type { ServerImportBatchResult } from '@/types'

const props = defineProps<{
  modelValue: boolean
  datasetId: string
  datasetName?: string
}>()
const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  imported: [result: ServerImportBatchResult]
}>()

const router = useRouter()
const path = ref('')
const fps = ref(10)
const importing = ref(false)
const result = ref<ServerImportBatchResult | null>(null)

const canOpenWorkspace = computed(() => !!result.value && result.value.sequences.length === 1)

async function submit() {
  if (!path.value.trim()) {
    ElMessage.warning('请填写服务器数据目录')
    return
  }
  importing.value = true
  try {
    const imported = await datasetApi.importServer(props.datasetId, {
      path: path.value.trim(),
      fps: fps.value
    })
    result.value = imported
    emit('imported', imported)
    ElMessage.success(`导入完成：${imported.sequences.length} 个序列`)
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    importing.value = false
  }
}

function openWorkspace() {
  if (!result.value?.sequences.length) return
  emit('update:modelValue', false)
  router.push(`/workspace/sequence/${result.value.sequences[0].sequenceId}?frame=0`)
}

function reset() {
  path.value = ''
  fps.value = 10
  result.value = null
  importing.value = false
}
</script>

<style scoped>
.tip {
  margin-top: 8px;
  font-size: 12px;
}
</style>
