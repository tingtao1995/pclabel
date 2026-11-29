<template>
  <div class="review-page">
    <div v-if="loading" class="center">
      <el-icon class="spin" :size="28"><Loading /></el-icon>
      <p>正在打开审核工作区...</p>
    </div>
    <el-result v-else-if="error" icon="error" title="无法打开审核" :sub-title="error">
      <template #extra>
        <el-button type="primary" @click="router.push('/tasks')">返回任务列表</el-button>
      </template>
    </el-result>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Loading } from '@element-plus/icons-vue'
import { taskApi } from '@/api'

const props = defineProps<{ taskId: string }>()
const router = useRouter()
const loading = ref(true)
const error = ref('')

onMounted(async () => {
  try {
    const task = await taskApi.get(props.taskId)
    if (task.sequenceId) {
      const query: Record<string, string> = { taskId: String(task.id), review: '1' }
      if (task.frameStart != null) query.frame = String(task.frameStart)
      await router.replace({ path: `/workspace/sequence/${task.sequenceId}`, query })
    } else if (task.fileId) {
      await router.replace({ path: `/workspace/file/${task.fileId}`, query: { taskId: String(task.id), review: '1' } })
    } else {
      error.value = '任务未关联点云文件或序列'
    }
  } catch (e: any) {
    error.value = e.message || '任务加载失败'
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.review-page {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #fff;
}

.center {
  text-align: center;
  color: #606266;
}

.spin {
  animation: spin 1.2s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
