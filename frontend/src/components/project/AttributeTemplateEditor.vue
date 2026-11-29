<template>
  <div class="attr-editor">
    <div class="editor-head">
      <el-radio-group v-model="mode" size="small" @change="onModeChange">
        <el-radio-button value="visual">可视化编辑</el-radio-button>
        <el-radio-button value="json">JSON 文本</el-radio-button>
      </el-radio-group>
      <span v-if="mode === 'visual'" class="muted count">{{ fields.length }} 个属性</span>
      <span class="spacer" />
      <el-button v-if="mode === 'json'" size="small" @click="formatJson">格式化</el-button>
    </div>

    <template v-if="mode === 'visual'">
      <div v-for="(f, i) in fields" :key="f.uid" class="attr-row">
        <div class="attr-grid">
          <el-input v-model="f.key" size="small" maxlength="48" placeholder="字段键，如 occluded" class="mono" />
          <el-input v-model="f.title" size="small" maxlength="40" placeholder="显示名称，如 遮挡" />
          <el-select v-model="f.type" size="small" @change="onTypeChange(f)">
            <el-option label="文本" value="text" />
            <el-option label="数字" value="number" />
            <el-option label="布尔" value="boolean" />
            <el-option label="枚举" value="enum" />
          </el-select>
          <el-checkbox v-model="f.required" size="small">必填</el-checkbox>
          <div class="row-ops">
            <el-button link size="small" :disabled="i === 0" title="上移" @click="move(i, -1)">↑</el-button>
            <el-button link size="small" :disabled="i === fields.length - 1" title="下移" @click="move(i, 1)">↓</el-button>
            <el-button link size="small" type="danger" title="删除" @click="removeField(i)">×</el-button>
          </div>
        </div>

        <div class="attr-detail">
          <template v-if="f.type === 'enum'">
            <span class="detail-label">选项</span>
            <el-select v-model="f.options" size="small" multiple filterable allow-create
              default-first-option :reserve-keyword="false" placeholder="输入选项后回车添加"
              class="grow">
              <el-option v-for="opt in f.options" :key="String(opt)" :label="String(opt)" :value="opt" />
            </el-select>
          </template>
          <template v-else-if="f.type === 'number'">
            <span class="detail-label">范围</span>
            <el-input-number v-model="f.min" size="small" :controls="false" placeholder="最小" class="num" />
            <span class="muted">~</span>
            <el-input-number v-model="f.max" size="small" :controls="false" placeholder="最大" class="num" />
          </template>
          <template v-else-if="f.type === 'text'">
            <span class="detail-label">最大长度</span>
            <el-input-number v-model="f.maxLength" size="small" :controls="false" :min="1"
              placeholder="不限" class="num" />
          </template>

          <span class="detail-label">默认值</span>
          <el-select v-if="f.type === 'enum'" v-model="f.default" size="small" clearable
            placeholder="无" class="default-input">
            <el-option v-for="opt in f.options" :key="String(opt)" :label="String(opt)" :value="opt" />
          </el-select>
          <el-select v-else-if="f.type === 'boolean'" v-model="f.default" size="small" clearable
            placeholder="无" class="default-input">
            <el-option label="开" :value="true" />
            <el-option label="关" :value="false" />
          </el-select>
          <el-input-number v-else-if="f.type === 'number'" v-model="f.default" size="small"
            :controls="false" placeholder="无" class="default-input" />
          <el-input v-else v-model="f.default" size="small" clearable placeholder="无" class="default-input" />
        </div>
      </div>

      <el-empty v-if="!fields.length" description="暂无属性，点击下方按钮添加" :image-size="48" />
      <el-button size="small" type="primary" plain :icon="Plus" @click="addField">添加属性</el-button>
    </template>

    <template v-else>
      <el-input v-model="jsonText" type="textarea" :rows="10" class="mono json-input"
        placeholder='可直接粘贴 JSON，例如：[{"key":"occluded","label":"遮挡","type":"select","options":[0,1,2]}]' />
      <div class="muted hint">支持对象或数组格式，切换到可视化编辑时自动校验并转换。</div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'

type AttrType = 'text' | 'number' | 'boolean' | 'enum'
type OptionValue = string | number
type AttrDefault = string | number | boolean | null

interface AttrField {
  uid: number
  key: string
  title: string
  type: AttrType
  options: OptionValue[]
  min?: number | null
  max?: number | null
  maxLength?: number | null
  required: boolean
  default: AttrDefault
  extra: Record<string, unknown>
}

const model = defineModel<string>({ default: '' })

const mode = ref<'visual' | 'json'>('visual')
const fields = ref<AttrField[]>([])
const jsonText = ref('')
const format = ref<'map' | 'array'>('map')

let uidSeq = 0
let lastEmitted = ''

const KNOWN_KEYS = new Set([
  'key', 'title', 'label', 'type', 'values', 'options',
  'default', 'required', 'min', 'max', 'maxLength', 'max_length'
])

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return !!value && typeof value === 'object' && !Array.isArray(value)
}

function normalizeType(value: unknown): AttrType {
  const type = String(value || 'text').toLowerCase()
  if (type === 'enum' || type === 'select') return 'enum'
  if (type === 'number' || type === 'integer') return 'number'
  if (type === 'boolean' || type === 'bool') return 'boolean'
  return 'text'
}

function toNumberOrNull(value: unknown): number | null {
  if (value === null || value === undefined || value === '') return null
  const num = Number(value)
  return Number.isFinite(num) ? num : null
}

function normalizeDefault(value: unknown, type: AttrType): AttrDefault {
  if (value === null || value === undefined) return null
  if (type === 'boolean') return value === true || value === 'true' || value === 1
  if (type === 'number') return toNumberOrNull(value)
  if (type === 'enum') {
    return typeof value === 'string' || typeof value === 'number' ? value : String(value)
  }
  return String(value)
}

function toField(key: string, raw: unknown): AttrField {
  const source = isPlainObject(raw) ? raw : {}
  const type = normalizeType(source.type)
  const optionsRaw = Array.isArray(source.values) ? source.values
    : Array.isArray(source.options) ? source.options : []
  const extra: Record<string, unknown> = {}
  for (const [k, v] of Object.entries(source)) {
    if (!KNOWN_KEYS.has(k)) extra[k] = v
  }
  return {
    uid: ++uidSeq,
    key,
    title: typeof source.title === 'string' ? source.title
      : typeof source.label === 'string' ? source.label : key,
    type,
    options: optionsRaw.map((opt) => (typeof opt === 'string' || typeof opt === 'number') ? opt : String(opt)),
    min: toNumberOrNull(source.min),
    max: toNumberOrNull(source.max),
    maxLength: toNumberOrNull(source.maxLength ?? source.max_length),
    required: source.required === true,
    default: normalizeDefault(source.default, type),
    extra
  }
}

function parseSchema(text: string): AttrField[] {
  const content = text.trim()
  if (!content) {
    format.value = 'map'
    return []
  }
  let parsed: unknown
  try {
    parsed = JSON.parse(content)
  } catch {
    throw new Error('属性模板不是合法 JSON')
  }
  if (Array.isArray(parsed)) {
    format.value = 'array'
    return parsed
      .filter(isPlainObject)
      .filter((item) => typeof item.key === 'string' && (item.key as string).trim())
      .map((item) => toField((item.key as string).trim(), item))
  }
  if (isPlainObject(parsed)) {
    format.value = 'map'
    return Object.entries(parsed).map(([key, value]) => toField(key, value))
  }
  throw new Error('属性模板必须是 JSON 对象或数组')
}

function fieldOutput(field: AttrField): Record<string, unknown> {
  const out: Record<string, unknown> = { ...field.extra }
  const title = field.title.trim()
  if (format.value === 'array') {
    out.key = field.key.trim()
    if (title) out.label = title
    out.type = field.type === 'enum' ? 'select' : field.type
    if (field.type === 'enum') out.options = field.options
  } else {
    if (title) out.title = title
    out.type = field.type
    if (field.type === 'enum') out.values = field.options
  }
  if (field.required) out.required = true
  if (field.min !== null && field.min !== undefined) out.min = field.min
  if (field.max !== null && field.max !== undefined) out.max = field.max
  if (field.maxLength !== null && field.maxLength !== undefined) out.maxLength = field.maxLength
  if (field.default !== null && field.default !== '') out.default = field.default
  return out
}

function serializeFields(): string {
  if (!fields.value.length) return ''
  if (format.value === 'array') {
    return JSON.stringify(fields.value.map(fieldOutput), null, 2)
  }
  const map: Record<string, unknown> = {}
  for (const field of fields.value) {
    const key = field.key.trim()
    if (!key) continue
    map[key] = fieldOutput(field)
  }
  return Object.keys(map).length ? JSON.stringify(map, null, 2) : ''
}

function currentSchema(): string {
  return mode.value === 'json' ? jsonText.value : serializeFields()
}

function sync() {
  const value = currentSchema()
  lastEmitted = value
  model.value = value
}

function loadFromString(text: string) {
  const content = (text || '').trim()
  if (!content) {
    fields.value = []
    jsonText.value = ''
    format.value = 'map'
    return
  }
  try {
    fields.value = parseSchema(content)
    jsonText.value = JSON.stringify(JSON.parse(content), null, 2)
  } catch {
    fields.value = []
    jsonText.value = text
  }
}

watch(model, (value) => {
  if (value !== lastEmitted) loadFromString(value)
}, { immediate: true })

watch(fields, () => {
  if (mode.value === 'visual') sync()
}, { deep: true })

watch(jsonText, () => {
  if (mode.value === 'json') sync()
})

function onModeChange() {
  if (mode.value === 'json') {
    jsonText.value = serializeFields()
    sync()
    return
  }
  try {
    fields.value = parseSchema(jsonText.value)
    sync()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : 'JSON 格式不正确')
    mode.value = 'json'
  }
}

function formatJson() {
  try {
    jsonText.value = JSON.stringify(JSON.parse(jsonText.value), null, 2)
    sync()
  } catch {
    ElMessage.error('JSON 格式不正确，无法格式化')
  }
}

function onTypeChange(field: AttrField) {
  field.default = null
}

function addField() {
  fields.value.push({
    uid: ++uidSeq,
    key: '',
    title: '',
    type: 'text',
    options: [],
    min: null,
    max: null,
    maxLength: null,
    required: false,
    default: null,
    extra: {}
  })
}

function removeField(index: number) {
  fields.value.splice(index, 1)
}

function move(index: number, delta: number) {
  const target = index + delta
  if (target < 0 || target >= fields.value.length) return
  const [item] = fields.value.splice(index, 1)
  fields.value.splice(target, 0, item)
}

function validate(): string | null {
  sync()
  if (mode.value === 'json') {
    const content = jsonText.value.trim()
    if (!content) return null
    let parsed: unknown
    try {
      parsed = JSON.parse(content)
    } catch {
      return '属性模板不是合法 JSON'
    }
    if (!Array.isArray(parsed) && !isPlainObject(parsed)) {
      return '属性模板必须是 JSON 对象或数组'
    }
    const keys: string[] = []
    if (Array.isArray(parsed)) {
      for (const item of parsed) {
        if (!isPlainObject(item)) return '数组中的每个属性必须是 JSON 对象'
        const key = typeof item.key === 'string' ? item.key.trim() : ''
        if (!key) return '数组格式中每个属性必须包含 key 字段'
        keys.push(key)
      }
    } else {
      keys.push(...Object.keys(parsed))
    }
    const duplicated = keys.find((key, index) => keys.indexOf(key) !== index)
    return duplicated ? `属性键「${duplicated}」重复` : null
  }
  const keys: string[] = []
  for (const field of fields.value) {
    const key = field.key.trim()
    if (!key) return '请填写属性字段键'
    if (!/^[A-Za-z_][A-Za-z0-9_]*$/.test(key)) {
      return `字段键「${key}」只能包含字母、数字、下划线，且不能以数字开头`
    }
    if (keys.includes(key)) return `属性键「${key}」重复`
    keys.push(key)
    if (field.type === 'enum' && !field.options.length) {
      return `属性「${field.title.trim() || key}」至少需要一个枚举选项`
    }
  }
  return null
}

defineExpose({ validate })
</script>

<style scoped>
.attr-editor {
  width: 100%;
}
.editor-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}
.editor-head .count {
  font-size: 12px;
}
.spacer {
  flex: 1;
}
.attr-row {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  padding: 8px;
  margin-bottom: 8px;
  background: var(--el-fill-color-blank);
}
.attr-grid {
  display: grid;
  grid-template-columns: minmax(120px, 1fr) minmax(120px, 1fr) 96px auto auto;
  gap: 6px;
  align-items: center;
}
.row-ops {
  display: flex;
  align-items: center;
  white-space: nowrap;
}
.attr-detail {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 8px;
}
.detail-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  flex: none;
}
.grow {
  flex: 1;
  min-width: 0;
}
.num {
  width: 88px;
  flex: none;
}
.default-input {
  width: 130px;
  flex: none;
}
.json-input :deep(textarea) {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
}
.hint {
  margin-top: 6px;
  font-size: 12px;
}
</style>
