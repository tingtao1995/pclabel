<template>
  <div class="labels-tab">
    <div class="toolbar">
      <div class="spacer" />
      <template v-if="manage">
        <el-button :icon="Download" @click="exportLabels">导出标签体系</el-button>
        <el-button :icon="Upload" @click="pickImportFile">导入标签体系</el-button>
        <el-button :icon="Collection" @click="openSaveTemplate">保存模板</el-button>
        <el-button :icon="FolderOpened" @click="openTemplates">加载模板</el-button>
        <el-button type="primary" :icon="Plus" @click="openDialog()">新建一级类别</el-button>
      </template>
    </div>
    <input ref="fileInput" type="file" accept="application/json,.json" class="hidden-file" @change="onImportFile" />

    <div class="tree-wrap">
      <el-table :data="tree" row-key="id" size="small" border default-expand-all height="100%"
        :tree-props="{ children: 'children' }" class="label-tree">
      <el-table-column label="一级类别" min-width="240">
        <template #default="{ row }">
          <span class="level-tag">{{ row.level }}</span>
          <span class="color" :style="{ background: row.resolvedColor || row.color || '#FF0000' }" />
          <span>{{ row.name }}</span>
          <span v-if="row.englishName" class="muted english">{{ row.englishName }}</span>
        </template>
      </el-table-column>
      <el-table-column label="路径" min-width="220">
        <template #default="{ row }">
          <span class="muted mono">{{ row.displayPath || row.name }}</span>
        </template>
      </el-table-column>
      <el-table-column label="可标注" width="90">
        <template #default="{ row }">
          <el-tag size="small" :type="row.annotatable ? 'success' : 'info'" effect="plain">
            {{ row.annotatable ? '是' : '否' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag size="small" :type="row.enabled === false ? 'info' : 'success'" effect="plain">
            {{ row.enabled === false ? '停用' : '启用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column v-if="manage" label="操作" width="190">
        <template #default="{ row }">
          <el-button v-if="(row.level || 1) < 3 && row.allowAnnotate !== true" link @click="openDialog(undefined, row)">加子级</el-button>
          <el-button link @click="openDialog(row)">编辑</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
      <el-table-column v-if="manage" label="排序" width="100" align="center">
        <template #default="{ row }">
          <div class="sort-actions">
            <el-button class="sort-btn" :disabled="!canMove(row, -1)" title="上移"
              @click="moveLabel(row, -1)">
              <el-icon :size="15"><CaretTop /></el-icon>
            </el-button>
            <el-button class="sort-btn" :disabled="!canMove(row, 1)" title="下移"
              @click="moveLabel(row, 1)">
              <el-icon :size="15"><CaretBottom /></el-icon>
            </el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>
    </div>

    <el-dialog v-model="visible" :title="form.id ? '编辑类别' : '新建类别'" width="760px">
      <el-form label-width="100px">
        <el-form-item label="父类别">
          <el-select v-model="form.parentId" clearable placeholder="无（一级类别）" style="width: 100%">
            <el-option v-for="n in parentOptions" :key="n.id"
              :label="`${n.displayPath || n.name}（L${n.level}）`" :value="n.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="名称" required>
          <el-input v-model="form.name" maxlength="40" />
        </el-form-item>
        <el-form-item label="英文名">
          <el-input v-model="form.englishName" maxlength="60" placeholder="如 Car / Pedestrian" />
        </el-form-item>
        <el-form-item label="颜色">
          <el-color-picker v-model="form.color" />
          <el-input v-model="form.color" style="width: 120px; margin-left: 10px" class="mono" />
          <el-checkbox v-model="form.inheritColor" style="margin-left: 12px">继承父级颜色</el-checkbox>
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="form.shapeType" style="width: 100%">
            <el-option label="3D 包围盒 (BOX)" value="BOX" />
            <el-option label="点云分割 (SEGMENT)" value="SEGMENT" />
            <el-option label="多边形 (POLYGON)" value="POLYGON" />
            <el-option label="图像框 (IMAGE_BOX)" value="IMAGE_BOX" />
          </el-select>
        </el-form-item>
        <el-form-item label="允许标注">
          <el-switch v-model="form.allowAnnotate" :disabled="formHasChildren" />
          <span class="muted hint">{{ formHasChildren ? '存在子节点，不能开启标注' : '开启后该节点可用于标注，且不可再创建子节点' }}</span>
        </el-form-item>
        <el-form-item label="导出名称">
          <el-input v-model="form.exportName" style="width: 180px" placeholder="导出名称" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-form-item label="属性模板">
          <AttributeTemplateEditor ref="attrEditor" v-model="form.attributeSchema" />
        </el-form-item>
        <el-form-item label="几何约束">
          <el-input v-model="form.geometrySchema" type="textarea" :rows="3" class="mono"
            placeholder='{"size":{"length":[1,20],"width":[0.5,5],"height":[0.5,5]},"enforce":"WARN"}' />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="form.description" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="importVisible" title="导入标签体系" width="520px">
      <el-descriptions :column="1" border size="small">
        <el-descriptions-item label="来源">{{ importSource }}</el-descriptions-item>
        <el-descriptions-item label="一级类别数">{{ importNodes.length }}</el-descriptions-item>
      </el-descriptions>
      <el-form label-width="90px" style="margin-top: 16px">
        <el-form-item label="导入方式">
          <el-radio-group v-model="importMode">
            <el-radio value="merge">合并（保留现有）</el-radio>
            <el-radio value="replace">替换（清空现有）</el-radio>
          </el-radio-group>
          <div class="muted tab-hint">替换模式要求项目尚无标注数据</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="importVisible = false">取消</el-button>
        <el-button type="primary" :loading="importing" @click="confirmImport">开始导入</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="saveTplVisible" title="保存为模板" width="420px">
      <el-form label-width="80px">
        <el-form-item label="模板名称">
          <el-input v-model="tplName" maxlength="40" placeholder="如 矿区车辆三级体系" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="saveTplVisible = false">取消</el-button>
        <el-button type="primary" @click="saveTemplate">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="tplListVisible" title="加载模板" width="640px">
      <el-table :data="templates" size="small" border>
        <el-table-column prop="name" label="模板名称" min-width="160" />
        <el-table-column prop="nodeCount" label="一级类别数" width="100" />
        <el-table-column prop="savedAt" label="保存时间" width="170" />
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-button link type="primary" @click="loadTemplate(row)">加载</el-button>
            <el-button link type="danger" @click="deleteTemplate(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!templates.length" description="暂无模板" :image-size="60" />
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, CaretTop, CaretBottom, Download, Upload, Collection, FolderOpened } from '@element-plus/icons-vue'
import { labelApi } from '@/api'
import { canManage } from '@/utils/permissions'
import AttributeTemplateEditor from './AttributeTemplateEditor.vue'
import type { LabelClass, LabelNodeInput, Project } from '@/types'

const props = defineProps<{ project: Project | null; labels: LabelClass[] }>()
const emit = defineEmits<{ refresh: [] }>()
const manage = computed(() => canManage(props.project))
const visible = ref(false)
const saving = ref(false)
const attrEditor = ref<InstanceType<typeof AttributeTemplateEditor>>()

const TEMPLATE_KEY = 'pclabel.label-templates'

interface LabelTemplate {
  id: string
  name: string
  savedAt: string
  nodes: unknown[]
  nodeCount: number
}

const fileInput = ref<HTMLInputElement>()
const importing = ref(false)
const importVisible = ref(false)
const importMode = ref<'merge' | 'replace'>('merge')
const importNodes = ref<unknown[]>([])
const importSource = ref('')
const saveTplVisible = ref(false)
const tplName = ref('')
const tplListVisible = ref(false)
const templates = ref<LabelTemplate[]>([])

const flat = computed(() => props.labels || [])

const tree = computed<LabelClass[]>(() => {
  const byId = new Map(flat.value.map((n) => [n.id, { ...n, children: [] as LabelClass[] }]))
  const roots: LabelClass[] = []
  for (const node of byId.values()) {
    const parent = node.parentId ? byId.get(node.parentId) : undefined
    if (parent) {
      parent.children!.push(node)
    } else {
      roots.push(node)
    }
  }
  const sort = (nodes: LabelClass[]) => {
    nodes.sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0) || a.name.localeCompare(b.name))
    nodes.forEach((n) => n.children && n.children.length && sort(n.children))
  }
  sort(roots)
  return roots
})

const parentOptions = computed(() => {
  const excluded = new Set<string>()
  if (form.id) {
    excluded.add(form.id)
    let changed = true
    while (changed) {
      changed = false
      for (const n of flat.value) {
        if (n.parentId && excluded.has(n.parentId) && !excluded.has(n.id)) {
          excluded.add(n.id)
          changed = true
        }
      }
    }
  }
  return flat.value.filter((n) => (n.level || 1) < 3 && !excluded.has(n.id))
})

const form = reactive<{
  id?: string
  parentId: string | null
  name: string
  englishName: string
  color: string
  inheritColor: boolean
  shapeType: string
  allowAnnotate: boolean
  exportName: string
  enabled: boolean
  attributeSchema: string
  geometrySchema: string
  description: string
}>({
  parentId: null, name: '', englishName: '', color: '#409eff', inheritColor: false, shapeType: 'BOX',
  allowAnnotate: true, exportName: '', enabled: true,
  attributeSchema: '', geometrySchema: '', description: ''
})

const formHasChildren = computed(() => !!form.id && flat.value.some((n) => n.parentId === form.id))

function siblingsOf(row: LabelClass): LabelClass[] {
  return flat.value
    .filter((n) => (n.parentId || null) === (row.parentId || null))
    .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0) || a.name.localeCompare(b.name))
}

function canMove(row: LabelClass, delta: number): boolean {
  const siblings = siblingsOf(row)
  const index = siblings.findIndex((n) => n.id === row.id)
  const target = index + delta
  return index >= 0 && target >= 0 && target < siblings.length
}

async function moveLabel(row: LabelClass, delta: number) {
  if (!props.project) return
  const siblings = siblingsOf(row)
  const index = siblings.findIndex((n) => n.id === row.id)
  const target = index + delta
  if (index < 0 || target < 0 || target >= siblings.length) return
  const orderedIds = siblings.map((n) => n.id)
  orderedIds[index] = siblings[target].id
  orderedIds[target] = siblings[index].id
  try {
    await labelApi.reorder(props.project.id, { parentId: row.parentId || null, orderedIds })
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

function openDialog(label?: LabelClass, parent?: LabelClass) {
  form.id = label?.id
  form.parentId = label ? label.parentId || null : parent?.id || null
  form.name = label?.name || ''
  form.englishName = label?.englishName || ''
  form.color = label?.color || '#409eff'
  form.inheritColor = label?.inheritColor === true
  form.shapeType = label?.shapeType || 'BOX'
  form.allowAnnotate = label ? label.allowAnnotate !== false
    : (parent ? (parent.level || 1) + 1 >= 3 : false)
  form.exportName = label?.exportName || ''
  form.enabled = label?.enabled !== false
  form.attributeSchema = label?.attributeSchema || ''
  form.geometrySchema = label?.geometrySchema || ''
  form.description = label?.description || ''
  visible.value = true
}

function validJson(value: string): boolean {
  if (!value.trim()) return true
  try {
    JSON.parse(value)
    return true
  } catch {
    return false
  }
}

async function save() {
  if (!form.name.trim()) {
    ElMessage.warning('请输入名称')
    return
  }
  const attrError = attrEditor.value?.validate()
  if (attrError) {
    ElMessage.error(attrError)
    return
  }
  if (!validJson(form.attributeSchema)) {
    ElMessage.error('属性模板必须是合法 JSON')
    return
  }
  if (!validJson(form.geometrySchema)) {
    ElMessage.error('几何约束必须是合法 JSON')
    return
  }
  const body: LabelNodeInput = {
    parentId: form.parentId,
    name: form.name.trim(),
    englishName: form.englishName.trim() || undefined,
    color: form.inheritColor ? undefined : form.color,
    inheritColor: form.inheritColor,
    shapeType: form.shapeType,
    allowAnnotate: form.allowAnnotate,
    exportName: form.exportName.trim() || undefined,
    enabled: form.enabled,
    attributeSchema: form.attributeSchema.trim() || undefined,
    geometrySchema: form.geometrySchema.trim() || undefined,
    description: form.description.trim() || undefined
  }
  saving.value = true
  try {
    if (form.id) {
      await labelApi.update(props.project!.id, form.id, body)
    } else {
      await labelApi.create(props.project!.id, body)
    }
    ElMessage.success('已保存')
    visible.value = false
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}

async function remove(label: LabelClass) {
  await ElMessageBox.confirm(`确定删除类别「${label.displayPath || label.name}」吗？已被标注使用的类别将改为停用。`,
    '提示', { type: 'warning' })
  try {
    await labelApi.remove(props.project!.id, label.id)
    ElMessage.success('已删除')
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

function nowText(): string {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

function readTemplates(): LabelTemplate[] {
  try {
    const raw = localStorage.getItem(TEMPLATE_KEY)
    const parsed = raw ? JSON.parse(raw) : []
    return Array.isArray(parsed) ? parsed.filter((t) => t && typeof t.name === 'string' && Array.isArray(t.nodes)) : []
  } catch {
    return []
  }
}

function writeTemplates(list: LabelTemplate[]) {
  localStorage.setItem(TEMPLATE_KEY, JSON.stringify(list))
  templates.value = list
}

async function exportLabels() {
  if (!props.project) return
  try {
    const data = await labelApi.exportTree(props.project.id)
    const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' })
    const url = URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = `${props.project.name.replace(/[\\/:*?"<>|\s]+/g, '_')}-标签体系-${new Date().toISOString().slice(0, 10)}.json`
    anchor.click()
    URL.revokeObjectURL(url)
    ElMessage.success('已导出标签体系')
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

function pickImportFile() {
  fileInput.value?.click()
}

async function onImportFile(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  try {
    const parsed = JSON.parse(await file.text())
    if (!parsed || !Array.isArray(parsed.nodes)) {
      throw new Error('文件格式不正确：缺少 nodes 数组')
    }
    importNodes.value = parsed.nodes
    importSource.value = `文件：${file.name}`
    importMode.value = 'merge'
    importVisible.value = true
  } catch (e: any) {
    ElMessage.error(e.message || 'JSON 解析失败')
  }
}

async function confirmImport() {
  if (!props.project) return
  if (!importNodes.value.length) {
    ElMessage.warning('没有可导入的类别')
    return
  }
  if (importMode.value === 'replace') {
    try {
      await ElMessageBox.confirm('替换模式会清空当前项目的全部类别，确定继续？', '危险操作', { type: 'warning' })
    } catch {
      return
    }
  }
  importing.value = true
  try {
    const result = await labelApi.importTree(props.project.id, {
      mode: importMode.value,
      nodes: importNodes.value
    })
    ElMessage.success(`导入完成，共 ${result.actions.length} 项变更`)
    importVisible.value = false
    emit('refresh')
  } catch (e: any) {
    ElMessage.error(e.message)
  } finally {
    importing.value = false
  }
}

function openSaveTemplate() {
  tplName.value = props.project ? `${props.project.name} 标签体系` : ''
  saveTplVisible.value = true
}

async function saveTemplate() {
  if (!props.project) return
  const name = tplName.value.trim()
  if (!name) {
    ElMessage.warning('请输入模板名称')
    return
  }
  try {
    const data = await labelApi.exportTree(props.project.id)
    const nodes = Array.isArray(data.nodes) ? data.nodes : []
    const list = readTemplates().filter((t) => t.name !== name)
    list.unshift({ id: `${Date.now()}`, name, savedAt: nowText(), nodes, nodeCount: nodes.length })
    writeTemplates(list)
    saveTplVisible.value = false
    ElMessage.success('模板已保存')
  } catch (e: any) {
    ElMessage.error(e.message)
  }
}

function openTemplates() {
  templates.value = readTemplates()
  tplListVisible.value = true
}

function loadTemplate(tpl: LabelTemplate) {
  importNodes.value = tpl.nodes
  importSource.value = `模板：${tpl.name}`
  importMode.value = 'merge'
  tplListVisible.value = false
  importVisible.value = true
}

async function deleteTemplate(tpl: LabelTemplate) {
  try {
    await ElMessageBox.confirm(`删除模板「${tpl.name}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  writeTemplates(readTemplates().filter((t) => t.id !== tpl.id))
  ElMessage.success('模板已删除')
}
</script>
<style scoped>
.labels-tab {
  height: 100%;
  display: flex;
  flex-direction: column;
}
.tree-wrap {
  flex: 1;
  min-height: 0;
}
.toolbar :deep(.el-button + .el-button) {
  margin-left: 0;
}
.hidden-file {
  display: none;
}
.tab-hint {
  width: 100%;
  margin-top: 4px;
  font-size: 12px;
}
.color {
  display: inline-block;
  width: 14px;
  height: 14px;
  border-radius: 3px;
  border: 1px solid #dcdfe6;
  vertical-align: middle;
  margin: 0 6px;
}
.level-tag {
  display: inline-block;
  min-width: 18px;
  height: 18px;
  line-height: 18px;
  text-align: center;
  border-radius: 3px;
  background: #ecf5ff;
  color: #409eff;
  font-size: 12px;
  margin-right: 6px;
}
.english {
  margin-left: 8px;
  font-size: 12px;
}
.sort-actions {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.sort-btn {
  width: 28px;
  height: 28px;
  margin: 0;
  padding: 0;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  background: var(--el-bg-color);
  color: var(--el-text-color-regular);
}
.sort-actions .sort-btn + .sort-btn {
  margin-left: 0;
}
.sort-btn:hover:not(.is-disabled) {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
}
.sort-btn.is-disabled {
  border-color: var(--el-border-color-lighter);
  background: var(--el-fill-color-lighter);
  color: var(--el-text-color-disabled);
  opacity: 0.4;
}
</style>
