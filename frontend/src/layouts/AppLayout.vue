<template>
  <el-container class="layout">
    <el-header v-if="!isWorkspace" class="header">
      <div class="brand" @click="router.push(homePath)">
        <el-icon :size="22"><Box /></el-icon>
        <span>点云标注平台</span>
      </div>
      <el-menu mode="horizontal" :default-active="activeMenu" :ellipsis="false" class="menu" router>
        <el-menu-item v-if="auth.isAdmin" index="/projects">项目</el-menu-item>
        <el-menu-item index="/tasks">我的任务</el-menu-item>
        <el-menu-item v-if="auth.isAdmin" index="/admin/users">用户管理</el-menu-item>
      </el-menu>
      <div class="spacer" />
      <el-dropdown @command="onCommand">
        <span class="user">
          <el-avatar :size="28">{{ auth.displayName.slice(0, 1).toUpperCase() }}</el-avatar>
          <span class="user-name">{{ auth.displayName }}</span>
          <el-tag v-if="auth.isAdmin" size="small" type="warning" effect="plain">管理员</el-tag>
          <el-icon><ArrowDown /></el-icon>
        </span>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="settings">个人设置</el-dropdown-item>
            <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </el-header>
    <el-main class="main" :class="{ full: isWorkspace }">
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const isWorkspace = computed(() => route.path.startsWith('/workspace'))
const homePath = computed(() => (auth.isAdmin ? '/projects' : '/tasks'))

const activeMenu = computed(() => {
  if (route.path.startsWith('/projects')) return '/projects'
  if (route.path.startsWith('/tasks') || route.path.startsWith('/review')) return '/tasks'
  if (route.path.startsWith('/admin/users')) return '/admin/users'
  return ''
})

async function onCommand(command: string) {
  if (command === 'settings') {
    router.push('/settings')
  } else if (command === 'logout') {
    await ElMessageBox.confirm('确定退出登录吗？', '提示', { type: 'warning' })
    await auth.logout()
    router.push('/login')
  }
}
</script>

<style scoped>
.layout {
  height: 100vh;
}

.header {
  display: flex;
  align-items: center;
  gap: 24px;
  padding: 0 20px;
  background: #fff;
  border-bottom: 1px solid #e4e7ed;
  height: 56px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
  font-size: 17px;
  cursor: pointer;
  white-space: nowrap;
}

.menu {
  border-bottom: none;
  height: 55px;
}

.spacer {
  flex: 1;
}

.user {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  outline: none;
}

.user-name {
  font-size: 14px;
}

.main {
  padding: 0;
  height: calc(100vh - 56px);
  overflow: auto;
  background: #f5f7fa;
}

.main.full {
  height: 100vh;
}
</style>
