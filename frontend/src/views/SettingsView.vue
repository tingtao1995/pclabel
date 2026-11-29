<template>
  <div class="page">
    <div class="toolbar">
      <h2 style="margin: 0">设置</h2>
    </div>

    <div class="grid">
      <el-card shadow="never">
        <template #header><b>视图偏好</b></template>
        <el-form label-width="110px">
          <el-form-item label="默认着色">
            <el-select v-model="settings.colorMode" style="width: 180px">
              <el-option label="纯白色" value="white" />
              <el-option label="地面增强" value="ground" />
              <el-option label="强度值" value="intensity" />
              <el-option label="高度区分" value="height" />
              <el-option label="RGB" value="rgb" />
            </el-select>
          </el-form-item>
          <el-form-item label="点大小">
            <el-slider v-model="settings.pointSize" :min="0.01" :max="5" :step="0.01" style="width: 220px" />
            <span class="muted value">{{ settings.pointSize.toFixed(2) }}</span>
          </el-form-item>
          <el-form-item label="最大渲染点数">
            <el-select v-model="settings.pointBudget" style="width: 180px">
              <el-option label="50 万" :value="500000" />
              <el-option label="100 万" :value="1000000" />
              <el-option label="150 万" :value="1500000" />
              <el-option label="300 万" :value="3000000" />
            </el-select>
          </el-form-item>
          <el-form-item label="显示标签">
            <el-switch v-model="settings.showLabels" />
            <span class="muted hint">控制主视图标注标签的显示</span>
          </el-form-item>
          <el-form-item>
            <el-button @click="reset">恢复默认</el-button>
          </el-form-item>
        </el-form>
        <div class="muted note">偏好保存在当前浏览器，不影响其他成员。</div>
      </el-card>

      <el-card shadow="never">
        <template #header><b>账号信息</b></template>
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="用户名">{{ auth.user?.username }}</el-descriptions-item>
          <el-descriptions-item label="昵称">{{ auth.user?.nickname || '-' }}</el-descriptions-item>
          <el-descriptions-item label="邮箱">{{ auth.user?.email || '-' }}</el-descriptions-item>
          <el-descriptions-item label="系统角色">
            <el-tag size="small" :type="auth.isAdmin ? 'danger' : 'info'">{{ auth.isAdmin ? '管理员' : '普通用户' }}</el-tag>
          </el-descriptions-item>
        </el-descriptions>
        <el-alert v-if="auth.isAdmin" type="warning" :closable="false" show-icon style="margin-top: 14px"
          title="部署后请尽快在“用户管理”中修改默认管理员 admin 的密码。" />
      </el-card>
    </div>
  </div>
</template>

<script setup lang="ts">
import { useAuthStore } from '@/stores/auth'
import { useSettingsStore } from '@/stores/settings'

const auth = useAuthStore()
const settings = useSettingsStore()

function reset() {
  settings.resetViewer()
  settings.pointBudget = 1500000
}
</script>

<style scoped>
.grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 16px;
  max-width: 1100px;
}

.value {
  margin-left: 12px;
  font-size: 12px;
}

.hint {
  margin-left: 12px;
  font-size: 12px;
}

.note {
  font-size: 12px;
}

@media (max-width: 900px) {
  .grid {
    grid-template-columns: 1fr;
  }
}
</style>
