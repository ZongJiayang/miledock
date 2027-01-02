<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

const store = useWorkspace()
const ui = useUi()
const router = useRouter()
const drawer = ref<HTMLDialogElement>()

// 统一收拢桌面与平台设置，桌面本身仅保留工具、搜索和分页。
const sections = [
  {
    title: '桌面外观',
    rows: [
      ['grid', '图标大小', '调整桌面图标占用空间', 'size'],
      ['pic', '桌面壁纸', '选择内置壁纸、纯色或本地图片', 'wallpaper'],
      ['sun', '平台外观', '应用内的浅色 / 深色主题', 'theme'],
      ['undo', '自动整理', '按当前图标尺寸重新排列', 'reset'],
    ],
  },
  {
    title: '工具管理',
    rows: [
      ['grid', '应用中心', '查看我的应用', '/appcenter'],
      ['grid', '管理桌面', '隐藏、恢复、分组和调整顺序', 'manage'],
      ['clock', '使用记录', '查看最近打开的工具', '/history'],
    ],
  },
  { title: '数据与安全', rows: [['box', '数据与备份', '导出、恢复本地平台数据', '/data']] },
] as const

function activate(action: string) {
  if (action === 'reset') {
    ui.confirm('自动整理桌面？', '将清除手动摆放的位置，并按当前窗口大小重新排列图标。工具和收藏不会被删除。', '重新排列', () => {
      store.desktop.positions = {}
      store.desktop.page = 0
      ui.toast('已将桌面工具重新排列')
    })
  } else if (action.startsWith('/')) {
    ui.close()
    router.push(action)
  } else if (action === 'manage' || action === 'wallpaper') {
    ui.open(action)
  }
}

function backdrop(event: MouseEvent) {
  if (event.clientX < drawer.value!.getBoundingClientRect().left) ui.close()
}
onMounted(() => drawer.value?.showModal())
onBeforeUnmount(() => drawer.value?.close())
</script>

<template>
  <dialog id="deskSettingsDrawer9" ref="drawer" aria-label="桌面设置"
    @cancel.prevent="ui.close()" @click.self="backdrop">
    <div class="drawer9head">
      <div>
        <h2>桌面设置</h2>
        <p>自由布局与工具管理</p>
      </div>
      <button type="button" class="ui-icon-button" aria-label="关闭设置" @click="ui.close()"><Icon name="x" :size="17" /></button>
    </div>
    <div id="drawerBody9" class="drawer9content">
      <template v-for="section in sections" :key="section.title">
        <div class="drawer9section">{{ section.title }}</div>
        <component v-for="[icon, title, desc, action] in section.rows" :key="action"
          :is="action === 'size' || action === 'theme' ? 'div' : 'button'" class="setting9row" @click="activate(action)">
          <span class="setting9left">
            <span class="setting9ico"><Icon :name="icon" :size="17" /></span>
            <span><b>{{ title }}</b><small>{{ desc }}</small></span>
          </span>
          <div v-if="action === 'size'" class="seg9">
            <button :class="{ on: store.desktop.size === 'compact' }" @click="store.desktop.size = 'compact'">紧凑</button>
            <button :class="{ on: store.desktop.size === 'normal' }" @click="store.desktop.size = 'normal'">标准</button>
          </div>
          <div v-else-if="action === 'theme'" class="seg9">
            <button :class="{ on: store.theme === 'light' }" @click="store.theme = 'light'">浅色</button>
            <button :class="{ on: store.theme === 'dark' }" @click="store.theme = 'dark'">深色</button>
          </div>
          <span v-else class="chev9">›</span>
        </component>
      </template>
    </div>
  </dialog>
</template>
