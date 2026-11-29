<template>
  <el-tooltip :content="content" placement="left" trigger="click" :show-after="0">
    <button class="help-btn" type="button" title="帮助" @click.stop>
      <el-icon :size="13"><QuestionFilled /></el-icon>
    </button>
  </el-tooltip>
</template>

<script setup lang="ts">
import { QuestionFilled } from '@element-plus/icons-vue'

defineProps<{ content: string }>()
</script>

<style scoped>
.help-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  padding: 0;
  border: 1px solid transparent;
  border-radius: 50%;
  background: transparent;
  color: var(--ws-muted);
  cursor: pointer;
  pointer-events: auto;
}

.help-btn:hover {
  border-color: var(--ws-border);
  color: #9fc0f5;
}
</style>
