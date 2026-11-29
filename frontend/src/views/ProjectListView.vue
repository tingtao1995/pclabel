<template>
  <div class="page">
    <div class="toolbar">
      <h2 style="margin: 0">项目</h2>
      <el-input v-model="keyword" placeholder="搜索项目名称" clearable style="width: 240px" @keyup.enter="load">
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
      <el-button :icon="Refresh" @click="load">刷新</el-button>
      <div class="spacer" />
      <el-button type="primary" :icon="Plus" @click="createVisible = true">新建项目</el-button>
    </div>

    <el-empty v-if="!loading && projects.length === 0" description="暂无项目，点击右上角新建" />

    <div v-loading="loading" class="grid">
      <el-card v-for="project in projects" :key="project.id" shadow="hover" class="card" @click="open(project)">
        <div class="card-head">
          <span class="name ellipsis">{{ project.name }}</span>
          <div class="card-head-right">
            <el-tag size="small" :type="roleType(project.role)" effect="plain">{{ roleLabel(project.role) }}</el-tag>
            <el-button v-if="canManage(project)" class="card-delete" link type="danger" :icon="Delete"
              title="删除项目" @click.stop="remove(project)" />
          </div>
        </div>
        <div class="desc ellipsis">{{ project.description || '暂无描述' }}</div>
        <div class="meta">
          <span><el-icon><User /></el-icon> {{ project.memberCount ?? 0 }} 成员</span>
          <span><el-icon><Calendar /></el-icon> {{ (project.createdAt || '').slice(0, 10) }}</span>
        </div>
      </el-card>
    </div>

    <el-dialog v-model="createVisible" title="新建项目" width="480px" @closed="resetCreate">
      <el-form ref="createRef" :model="createForm" :rules="createRules" label-width="80px">
        <el-form-item label="名称" prop="name">
          <el-input v-model="createForm.name" maxlength="80" placeholder="例如：城市道路点云标注" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="createForm.description" type="textarea" :rows="3" maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="create">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Delete, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { projectApi } from '@/api'
import type { Project } from '@/types'

const router = useRouter()
const projects = ref<Project[]>([])
const loading = ref(false)
const keyword = ref('')
const createVisible = ref(false)
const creating = ref(false)
const createRef = ref<FormInstance>()
const createForm = reactive({ name: '', description: '' })
const createRules: FormRules = {
  name: [{ required: true, message: '请输入项目名称', trigger: 'blur' }]
}

function roleLabel(role?: string | null) {
  return ({ OWNER: '负责人', ANNOTATOR: '标注员', REVIEWER: '审核员', ADMIN: '管理员' } as Record<string, string>)[role || ''] || role || '-'
}

function roleType(role?: string | null): 'success' | 'warning' | 'info' | 'primary' {
  if (role === 'OWNER') return 'success'
  if (role === 'ADMIN') return 'warning'
  if (role === 'REVIEWER') return 'primary'
  return 'info'
}

async function load() {
  loading.value = true
  try {
    const res = await projectApi.list(1, 100, keyword.value.trim())
    projects.value = res.list
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

function open(project: Project) {
  router.push(`/projects/${project.id}`)
}

function resetCreate() {
  createForm.name = ''
  createForm.description = ''
}

function canManage(project: Project) {
  return project.role === 'OWNER' || project.role === 'ADMIN'
}

async function remove(project: Project) {
  try {
    await ElMessageBox.confirm(
      `确定删除项目「${project.name}」吗？将同时删除其下所有数据集、点云文件、标注、任务、相机图片及导出文件，且不可恢复。`,
      '删除项目', { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await projectApi.remove(project.id)
    ElMessage.success('项目已删除')
    await load()
  } catch (e: any) {
    ElMessage.error(e.message || '删除失败')
  }
}

async function create() {
  if (!(await createRef.value?.validate().catch(() => false))) return
  creating.value = true
  try {
    const project = await projectApi.create({
      name: createForm.name.trim(),
      description: createForm.description.trim() || undefined
    })
    ElMessage.success('项目已创建')
    createVisible.value = false
    router.push(`/projects/${project.id}`)
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    creating.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 16px;
  min-height: 120px;
}

.card {
  cursor: pointer;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.card-head-right {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}

.card-delete {
  opacity: 0;
  transition: opacity 0.15s;
}

.card:hover .card-delete {
  opacity: 1;
}

.name {
  font-size: 16px;
  font-weight: 600;
}

.desc {
  color: #909399;
  font-size: 13px;
  height: 36px;
  margin: 10px 0 14px;
  line-height: 18px;
}

.meta {
  display: flex;
  gap: 18px;
  color: #606266;
  font-size: 13px;
}

.meta span {
  display: flex;
  align-items: center;
  gap: 4px;
}
</style>
