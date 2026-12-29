<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import UserAvatar from '@/modules/profile/UserAvatar.vue'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'
import { useMenu } from '@/stores/menu'

const props = defineProps<{ compact?: boolean }>()
const route = useRoute()
const router = useRouter()
const store = useWorkspace()
const ui = useUi()
const root = ref<HTMLElement>()
const open = ref(false)
const menu = useMenu()
// 账号菜单由配置驱动；跳过无路径的目录项，requiresAccount 项仅账密账号可见，后端授权结果为准。
const items = computed(() =>
  menu
    .list('ACCOUNT')
    .filter((item) => !!item.path?.trim() && (!item.requiresAccount || store.isAccount)),
)

function switchToAccount() {
  open.value = false
  ui.open('login')
}

function toggle() {
  open.value = !open.value
}

function go(path: string) {
  open.value = false
  void router.push(path)
}

function signOut() {
  open.value = false
  store.logout()
}

function outside(event: Event) {
  if (!root.value?.contains(event.target as Node)) open.value = false
}

function escape(event: KeyboardEvent) {
  if (event.key === 'Escape' && open.value) {
    open.value = false
    root.value?.querySelector('button')?.focus({ preventScroll: true })
  }
}

watch(
  () => route.fullPath,
  () => {
    open.value = false
  },
)
onMounted(() => {
  document.addEventListener('click', outside)
  document.addEventListener('keydown', escape)
})
onBeforeUnmount(() => {
  document.removeEventListener('click', outside)
  document.removeEventListener('keydown', escape)
})
</script>

<template>
  <div ref="root" class="who">
    <template v-if="store.signed">
      <button class="avatar" aria-label="个人菜单" :aria-expanded="open" @click="toggle">
        <span
          v-if="store.isGuest"
          class="pfp guestBadgeAvatar"
          :style="
            props.compact
              ? 'width: 20px; height: 20px; font-size: 10px'
              : 'width: 36px; height: 36px; font-size: 14px'
          "
          >游</span
        >
        <UserAvatar v-else :user="store.me" :size="props.compact ? 20 : 36" />
      </button>
      <div v-if="open" id="whoMenu" class="accountList">
        <div v-if="store.isGuest" class="row miniUser">
          <span class="pfp guestBadgeAvatar" style="width: 40px; height: 40px; font-size: 16px"
            >游</span
          >
          <div>
            <b>游客</b>
            <p class="muted">游客模式 · 本次会话</p>
          </div>
        </div>
        <div v-else class="row miniUser">
          <UserAvatar :user="store.me" />
          <div>
            <b>{{ store.me.name }}</b>
            <p class="muted">@{{ store.me.handle }}</p>
          </div>
        </div>
        <button v-if="store.isGuest" @click="switchToAccount">
          <Icon name="edit" />切换账密登录
        </button>
        <button
          v-for="item in items"
          :key="item.code"
          @click="go(item.path ?? '/home')"
        >
          <Icon :name="item.icon ?? 'box'" />{{ item.name }}
        </button>
        <button class="danger" @click="signOut">
          <Icon name="undo" />{{ store.isGuest ? '退出游客模式' : '退出登录' }}
        </button>
      </div>
    </template>
    <button
      v-else-if="props.compact"
      class="deskAccountDot"
      aria-label="登录"
      @click="ui.open('login')"
    >
      <Icon name="user" :size="14" />
    </button>
    <button v-else class="loginBtn" @click="ui.open('login')">登录</button>
  </div>
</template>
