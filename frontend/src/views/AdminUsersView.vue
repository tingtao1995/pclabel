<template>
  <div class="page">
    <div class="toolbar">
      <h2 style="margin: 0">用户管理</h2>
      <div class="filters">
        <el-input v-model="keyword" size="small" placeholder="用户名 / 昵称" clearable style="width: 200px"
          @keyup.enter="reload" @clear="reload" />
        <el-button size="small" :icon="Search" @click="reload">搜索</el-button>
        <el-button size="small" type="primary" :icon="Plus" @click="openCreate">新建用户</el-button>
      </div>
    </div>

    <el-card shadow="never">
      <el-table :data="rows" v-loading="loading" size="small" border>
        <el-table-column label="ID" width="110">
          <template #default="{ row }">{{ shortId(row.id) }}</template>
        </el-table-column>
        <el-table-column prop="username" label="用户名" min-width="130" />
        <el-table-column prop="nickname" label="昵称" min-width="130" />
        <el-table-column prop="email" label="邮箱" min-width="170" />
        <el-table-column label="系统角色" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.systemRole === 'ADMIN' ? 'danger' : 'info'">
              {{ row.systemRole === 'ADMIN' ? '管理员' : '普通用户' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.enabled ? 'success' : 'info'">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="row.enabled" link type="danger" :disabled="row.id === auth.user?.id"
              @click="disable(row)">禁用</el-button>
            <el-button v-else link type="success" @click="enable(row)">启用</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && !rows.length" description="暂无用户" :image-size="70" />
      <div class="pager">
        <el-pagination background layout="total, sizes, prev, pager, next" :total="total" :page-size="size"
          :current-page="page" :page-sizes="[10, 20, 50]" @current-change="onPage" @size-change="onSize" />
      </div>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑用户' : '新建用户'" width="480px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" :disabled="editing" />
        </el-form-item>
        <el-form-item :label="editing ? '重置密码' : '密码'" prop="password">
          <el-input v-model="form.password" type="password" show-password
            :placeholder="editing ? '留空表示不修改' : '至少 6 位'" />
        </el-form-item>
        <el-form-item label="昵称">
          <el-input v-model="form.nickname" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="form.email" />
        </el-form-item>
        <el-form-item label="系统角色">
          <el-radio-group v-model="form.systemRole">
            <el-radio value="USER">普通用户</el-radio>
            <el-radio value="ADMIN">管理员</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="editing" label="启用">
          <el-switch v-model="form.enabled" :disabled="editing?.id === auth.user?.id" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Plus, Search } from '@element-plus/icons-vue'
import { userApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { formatTime, shortId } from '@/utils/format'
import type { User } from '@/types'

const auth = useAuthStore()
const rows = ref<User[]>([])
const loading = ref(false)
const total = ref(0)
const page = ref(1)
const size = ref(20)
const keyword = ref('')

const dialogVisible = ref(false)
const saving = ref(false)
const editing = ref<User | null>(null)
const formRef = ref<FormInstance>()
const form = reactive({
  username: '',
  password: '',
  nickname: '',
  email: '',
  systemRole: 'USER',
  enabled: true
})

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [
    {
      validator: (_rule, value: string, callback) => {
        if (!editing.value && !value) return callback(new Error('请输入密码'))
        if (value && value.length < 6) return callback(new Error('密码至少 6 位'))
        callback()
      },
      trigger: 'blur'
    }
  ]
}

async function reload() {
  loading.value = true
  try {
    const res = await userApi.list(page.value, size.value, keyword.value.trim())
    rows.value = res.list
    total.value = res.total
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

function onPage(value: number) {
  page.value = value
  reload()
}

function onSize(value: number) {
  size.value = value
  page.value = 1
  reload()
}

function openCreate() {
  editing.value = null
  Object.assign(form, { username: '', password: '', nickname: '', email: '', systemRole: 'USER', enabled: true })
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEdit(row: User) {
  editing.value = row
  Object.assign(form, {
    username: row.username,
    password: '',
    nickname: row.nickname || '',
    email: row.email || '',
    systemRole: row.systemRole,
    enabled: row.enabled !== false
  })
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function save() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    if (editing.value) {
      await userApi.update(editing.value.id, {
        nickname: form.nickname,
        email: form.email,
        systemRole: form.systemRole,
        enabled: form.enabled,
        password: form.password || undefined
      })
      ElMessage.success('用户已更新')
    } else {
      await userApi.create({
        username: form.username.trim(),
        password: form.password,
        nickname: form.nickname || undefined,
        email: form.email || undefined,
        systemRole: form.systemRole
      })
      ElMessage.success('用户已创建')
    }
    dialogVisible.value = false
    reload()
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}

async function disable(row: User) {
  try {
    await userApi.disable(row.id)
    ElMessage.success('用户已禁用')
    reload()
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

async function enable(row: User) {
  try {
    await userApi.update(row.id, { enabled: true })
    ElMessage.success('用户已启用')
    reload()
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

onMounted(reload)
</script>

<style scoped>
.filters {
  display: flex;
  gap: 8px;
  align-items: center;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
</style>
