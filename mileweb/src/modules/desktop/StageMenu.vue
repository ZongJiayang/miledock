<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

defineProps<{ editing: boolean }>()
const emit = defineEmits<{ toggleEdit: [] }>()

const router = useRouter()
const store = useWorkspace()
const ui = useUi()
const menu = ref<HTMLElement>()
const visible = ref(false)
const left = ref(0)
const top = ref(0)

/** 在鼠标点击位置打开桌面快捷菜单，接近视口边缘时自动向内避让。 */
async function open(x: number, y: number) {
  visible.value = true
  await nextTick()
  if (!menu.value) return
  const { offsetWidth: w, offsetHeight: h } = menu.value
  left.value = Math.max(8, Math.min(x, window.innerWidth - w - 8))
  top.value = Math.max(8, Math.min(y, window.innerHeight - h - 8))
  menu.value.querySelector('button')?.focus({ preventScroll: true })
}

function close() {
  visible.value = false
}

defineExpose({ open, close })

function autoArrange() {
  ui.confirm(
    '自动整理桌面？',
    '将清除手动摆放的位置，并按当前窗口大小重新排列图标。工具和收藏不会被删除。',
    '重新排列',
    () => {
      store.desktop.positions = {}
      store.desktop.page = 0
      ui.toast('已将桌面工具重新排列')
    },
  )
}

function toggleTheme() {
  store.theme = store.theme === 'dark' ? 'light' : 'dark'
}

function toggleSize() {
  store.desktop.size = store.desktop.size === 'compact' ? 'normal' : 'compact'
}

function outside(event: Event) {
  if (!menu.value?.contains(event.target as Node)) close()
}

function escape(event: KeyboardEvent) {
  if (event.key === 'Escape' && visible.value) close()
}

watch(() => ui.dialog, close)
onMounted(() => {
  document.addEventListener('pointerdown', outside, true)
  document.addEventListener('scroll', outside, true)
  document.addEventListener('keydown', escape)
  window.addEventListener('resize', close)
})
onUnmounted(() => {
  document.removeEventListener('pointerdown', outside, true)
  document.removeEventListener('scroll', outside, true)
  document.removeEventListener('keydown', escape)
  window.removeEventListener('resize', close)
})
</script>

<template>
  <Teleport to="body">
    <div
      v-if="visible"
      ref="menu"
      class="menu show"
      role="menu"
      aria-label="桌面快捷菜单"
      :style="{ left: left + 'px', top: top + 'px' }"
      @click="close"
      @contextmenu.prevent
    >
      <button role="menuitem" @click="emit('toggleEdit')">
        <Icon name="edit" />{{ editing ? '完成整理' : '整理桌面' }}
      </button>
      <button role="menuitem" @click="autoArrange">
        <Icon name="undo" />自动排列
      </button>
      <button role="menuitem" @click="ui.open('manage')">
        <Icon name="box" />管理桌面
      </button>
      <hr />
      <button role="menuitem" @click="ui.open('wallpaper')">
        <Icon name="pic" />更换壁纸
      </button>
      <button role="menuitem" @click="toggleSize">
        <Icon name="grid" />{{ store.desktop.size === 'compact' ? '标准图标' : '紧凑图标' }}
      </button>
      <button role="menuitem" @click="toggleTheme">
        <Icon :name="store.theme === 'dark' ? 'sun' : 'moon'" />
        {{ store.theme === 'dark' ? '切换浅色' : '切换深色' }}
      </button>
      <hr />
      <button role="menuitem" @click="router.push('/appcenter')">
        <Icon name="grid" />应用中心
      </button>
      <button role="menuitem" @click="ui.open('settings')">
        <Icon name="gear" />桌面设置
      </button>
    </div>
  </Teleport>
</template>

<style scoped lang="scss">
.menu {
  max-height: calc(100dvh - 20px);
  overflow-y: auto;
}
</style>
