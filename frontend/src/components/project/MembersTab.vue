<template>
  <div>
    <div class="toolbar">
      <span class="muted">项目成员可以标注/审核项目数据</span>
      <div class="spacer" />
      <el-button v-if="manage" type="primary" :icon="Plus" @click="openAdd">添加成员</el-button>
    </div>

    <el-table :data="members" size="small" border max-height="420">
      <el-table-column label="用户" min-width="180">
        <template #default="{ row }">
          <div>{{ row.nickname || row.username }}</div>
          <div class="muted">@{{ row.username }}</div>
        </template>
      </el-table-column>
      <el-table-column label="系统角色" width="120">
        <template #default="{ row }">
          <el-tag v-if="row.systemRole === 'ADMIN'" size="small" type="warning" effect="plain">管理员</el-tag>
          <span v-else class="muted">普通用户</span>
        </template>
      </el-table-column>
      <el-table-column label="项目角色" width="180">
        <template #default="{ row }">
          <el-select v-if="manage && row.projectRole !== 'OWNER'" :model-value="row.projectRole" size="small"
            style="width: 130px" @change="(role: string) => changeRole(row, role)">
            <el-option label="标注员" value="ANNOTATOR" />
            <el-option label="审核员" value="REVIEWER" />
          </el-select>
          <el-tag v-else size="small" :type="row.projectRole === 'OWNER' ? 'success' : 'info'">
            {{ projectRoleLabel(row.projectRole) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="加入时间" width="170">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column v-if="manage" label="操作" width="90">
        <template #default="{ row }">
          <el-button v-if="row.projectRole !== 'OWNER'" link type="danger" @click="remove(row)">移除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="addVisible" title="添加成员" width="440px">
      <el-form label-width="80px">
        <el-form-item label="用户">
          <el-select v-model="addForm.userId" filterable style="width: 100%" placeholder="选择用户">
            <el-option v-for="u in candidates" :key="u.id" :value="u.id"
              :label="`${u.nickname || u.username} (@${u.username})`" />
          </el-select>
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="addForm.projectRole" style="width: 100%">
            <el-option label="标注员" value="ANNOTATOR" />
            <el-option label="审核员" value="REVIEWER" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="add">添加</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { projectApi, userApi } from '@/api'
import { canManage, projectRoleLabel } from '@/utils/permissions'
import { formatTime } from '@/utils/format'
import type { Member, Project, User } from '@/types'

const props = defineProps<{ project: Project | null; members: Member[] }>()
const emit = defineEmits<{ refresh: [] }>()
const manage = computed(() => canManage(props.project))
const addVisible = ref(false)
const saving = ref(false)
const users = ref<User[]>([])
const addForm = reactive<{ userId?: string; projectRole: string }>({ projectRole: 'ANNOTATOR' })

const candidates = computed(() => users.value.filter((u) => !props.members.some((m) => m.userId === u.id)))

async function openAdd() {
  addForm.userId = undefined
  addForm.projectRole = 'ANNOTATOR'
  addVisible.value = true
  try {
    users.value = await userApi.options()
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

async function add() {
  if (!addForm.userId || !props.project) {
    ElMessage.warning('请选择用户')
    return
  }
  saving.value = true
  try {
    await projectApi.addMember(props.project.id, { userId: addForm.userId, projectRole: addForm.projectRole })
    ElMessage.success('已添加')
    addVisible.value = false
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}

async function changeRole(member: Member, role: string) {
  try {
    await projectApi.addMember(props.project!.id, { userId: member.userId, projectRole: role })
    ElMessage.success('角色已更新')
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
    emit('refresh')
  }
}

async function remove(member: Member) {
  await ElMessageBox.confirm(`确定移除成员「${member.nickname || member.username}」吗？`, '提示', { type: 'warning' })
  try {
    await projectApi.removeMember(props.project!.id, member.userId)
    ElMessage.success('已移除')
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}
</script>
