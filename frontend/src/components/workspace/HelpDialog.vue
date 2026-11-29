<template>
  <el-dialog v-model="visible" title="快捷键与操作帮助" width="620px" :teleported="false" class="help-dialog">
    <div class="help-grid">
      <section>
        <h4>编辑</h4>
        <dl>
          <dt><kbd>Ctrl</kbd> + <kbd>Z</kbd></dt><dd>撤销</dd>
          <dt><kbd>Ctrl</kbd> + <kbd>Shift</kbd> + <kbd>Z</kbd></dt><dd>重做</dd>
          <dt><kbd>Ctrl</kbd> + <kbd>S</kbd></dt><dd>立即保存</dd>
          <dt><kbd>Ctrl</kbd> + <kbd>D</kbd></dt><dd>复制选中框</dd>
          <dt><kbd>Ctrl</kbd> + <kbd>C</kbd></dt><dd>复制选中框</dd>
          <dt><kbd>Ctrl</kbd> + <kbd>V</kbd></dt><dd>粘贴为新框</dd>
          <dt><kbd>Ctrl</kbd> + <kbd>Shift</kbd> + <kbd>←</kbd></dt><dd>复制标注到上一帧</dd>
          <dt><kbd>Ctrl</kbd> + <kbd>Shift</kbd> + <kbd>→</kbd></dt><dd>复制标注到下一帧</dd>
          <dt><kbd>Alt</kbd> + <kbd>Shift</kbd> + <kbd>←</kbd></dt><dd>全部复制到上一帧</dd>
          <dt><kbd>Alt</kbd> + <kbd>Shift</kbd> + <kbd>→</kbd></dt><dd>全部复制到下一帧</dd>
          <dt><kbd>Q</kbd> / <kbd>E</kbd></dt><dd>方向逆时针 / 顺时针90度旋转</dd>
          <dt><kbd>Delete</kbd></dt><dd>删除选中框</dd>
          <dt><kbd>Esc</kbd></dt><dd>取消选中 / 关闭菜单</dd>
        </dl>
      </section>
      <section>
        <h4>工具</h4>
        <dl>
          <dt><kbd>G</kbd></dt><dd>平移操作轴</dd>
          <dt><kbd>R</kbd></dt><dd>旋转操作轴</dd>
          <dt><kbd>S</kbd></dt><dd>缩放操作轴</dd>
          <dt><kbd>F</kbd></dt><dd>全屏切换</dd>
          <dt><kbd>?</kbd></dt><dd>打开/关闭帮助</dd>
          <dt><kbd>←</kbd> <kbd>→</kbd></dt><dd>上一帧 / 下一帧</dd>
          <dt>坐标轴按钮</dt><dd>在自身坐标轴 / 世界坐标轴间切换</dd>
        </dl>
      </section>
      <section>
        <h4>鼠标</h4>
        <dl>
          <dt>左键拖拽</dt><dd>旋转视角 / 拖拽移动标注</dd>
          <dt>右键拖拽</dt><dd>平移视角</dd>
          <dt>滚轮</dt><dd>缩放视角</dd>
          <dt>左键点击</dt><dd>选中包围盒</dd>
          <dt>右键点击</dt><dd>复制 / 粘贴 / 复制到上一帧 / 复制到下一帧 / 全部复制到上一帧 / 全部复制到下一帧 / 方向顺时针90度旋转 / 方向逆时针90度旋转 / 删除 / 切换帧菜单</dd>
          <dt>三视图</dt><dd>点击选中框，滚轮缩放该视图</dd>
          <dt>画框模式</dt><dd>在地面拖拽绘制包围盒</dd>
        </dl>
      </section>
    </div>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
const visible = defineModel<boolean>({ required: true })
</script>

<style scoped>
.help-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
}

.help-grid h4 {
  margin: 0 0 8px;
  font-size: 13px;
  color: var(--ws-text);
}

.help-grid dl {
  margin: 0;
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 6px 10px;
  font-size: 12px;
}

.help-grid dt {
  white-space: nowrap;
}

.help-grid dd {
  margin: 0;
  color: var(--ws-muted);
}

kbd {
  display: inline-block;
  padding: 1px 5px;
  border: 1px solid var(--ws-border);
  border-bottom-width: 2px;
  border-radius: 3px;
  background: var(--ws-panel-2);
  color: var(--ws-text);
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 11px;
}
</style>
