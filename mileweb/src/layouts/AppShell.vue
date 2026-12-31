<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'
import AccountMenu from './AccountMenu.vue'
import { useWorkBar } from '@/composables/useWorkBar'
import { useMenu } from '@/stores/menu'

const route = useRoute()
const router = useRouter()
const store = useWorkspace()
const ui = useUi()
const header = ref<HTMLElement>()
const edge = ref<HTMLElement>()
const scroll = ref<HTMLElement>()
const scrolled = ref(false)

const appCenter = computed(() => !!route.meta.appCenter)
const desk = computed(() => !!route.meta.desk)
const market = computed(() => !!route.meta.market)
const runPage = computed(() => !!route.meta.runPage)
const work = useWorkBar(header, edge, () => desk.value)

const menu = useMenu()
// 顶部导航由系统菜单配置驱动，授权过滤由后端完成；跳过无路径的目录项。
const nav = computed(() => menu.list('TOP').filter((item) => !!item.path?.trim()))

watch(
  () => store.isAccount,
  (isAccount) => {
    if (isAccount) void menu.load(true)
    else menu.clear()
  },
  { immediate: true },
)

watch(
  desk,
  (isDesk) => {
    document.body.classList.toggle('desk', isDesk)
    work.hide(true)
  },
  { immediate: true },
)

// 退出或登录态失效时，受限页面也要退回桌面。
watch(
  () => route.meta.requiresSession && (route.meta.auth ? !store.isAccount : !store.signed),
  (needsSession) => {
    if (needsSession) void router.replace('/home')
  },
)

// 切换页面与原型的 setPage 一致：关闭浮层、清空搜索并回到顶部。
// 登录窗口可能正由路由守卫打开，此时保留。
watch(
  () => route.fullPath,
  () => {
    if (ui.dialog !== 'login') ui.close()
    scrolled.value = false
    ui.query = ''
    if (scroll.value) scroll.value.scrollTop = 0
  },
)

function onScroll() {
  scrolled.value = (scroll.value?.scrollTop ?? 0) > 8
}

function toggleTheme() {
  store.theme = store.theme === 'dark' ? 'light' : 'dark'
}

// Ctrl / Cmd + K 与 / 从任意页面回到个人空间并聚焦搜索。
function shortcut(event: KeyboardEvent) {
  if (document.querySelector('dialog[open]')) return
  const typing = /^(INPUT|TEXTAREA|SELECT)$/.test((event.target as HTMLElement).tagName)
  const key = event.key.toLowerCase()
  if (!((event.ctrlKey || event.metaKey) && key === 'k') && !(event.key === '/' && !typing)) return
  event.preventDefault()
  void (route.path === '/home' ? Promise.resolve() : router.push('/home')).then(() =>
    nextTick(() => {
      const input = document.querySelector<HTMLInputElement>('#q')
      input?.focus()
      if (key === 'k') input?.select()
    }),
  )
}

onMounted(() => document.addEventListener('keydown', shortcut))
onBeforeUnmount(() => document.removeEventListener('keydown', shortcut))
</script>

<template>
  <header v-show="!appCenter && !runPage" ref="header" class="top" :class="{ scrolled }">
    <div class="wrap">
      <button class="brand" aria-label="MileDock 首页" @click="router.push('/home')">
        <svg viewBox="0 0 40 40" aria-hidden="true">
          <rect width="40" height="40" rx="13" fill="#7453ed" />
          <path
            d="M8 28V13Q8 10 10 12L20 22 30 12Q32 10 32 13V28"
            stroke="white"
            stroke-width="4.7"
            fill="none"
            stroke-linejoin="round"
            stroke-linecap="round"
          />
          <circle cx="20" cy="10" r="3" fill="#ffde64" />
        </svg>
        MileDock
      </button>
      <nav id="nav" aria-label="主导航">
        <button
          v-for="item in nav"
          :key="item.code"
          :class="{ chosen: route.path === (item.path ?? '').split('?')[0] }"
          :aria-current="route.path === (item.path ?? '').split('?')[0] ? 'page' : undefined"
          @click="item.path && router.push(item.path)"
        >
          {{ item.name }}
        </button>
      </nav>
      <button
        id="deskSettings9"
        aria-label="桌面设置"
        :aria-expanded="ui.dialog === 'settings'"
        @click="ui.open('settings')"
      >
        <Icon name="gear" :size="18" :stroke="1.7" /> 设置
      </button>
      <button
        class="iconBtn"
        id="themeBtn"
        :aria-label="store.theme === 'dark' ? '切换到浅色' : '切换到深色'"
        @click="toggleTheme"
      >
        <Icon :name="store.theme === 'dark' ? 'sun' : 'moon'" />
      </button>
      <AccountMenu />
    </div>
  </header>
  <button
    v-show="!appCenter && !runPage"
    ref="edge"
    class="workReveal9"
    aria-label="显示顶部导航栏"
    :aria-expanded="false"
    title="移动鼠标到顶部显示导航栏"
  >
    <span></span>
  </button>
  <div id="pageScroll9" ref="scroll" @scroll.passive="onScroll">
    <RouterView v-slot="{ Component }">
      <component v-if="runPage" :is="Component" :key="route.fullPath" />
      <Transition v-else-if="desk || appCenter" name="desk-route">
        <component :is="Component" :key="desk ? 'desk' : 'appcenter'" />
      </Transition>
      <template v-else>
        <div v-if="market" id="hero" class="hero compact">
          <h1 id="h1">{{ route.path === '/fav' ? '我的收藏' : '小游戏' }}</h1>
          <div class="search" :class="{ hasValue: ui.query.trim() }">
            <Icon name="search" :size="20" />
            <input
              id="q"
              v-model="ui.query"
              type="search"
              placeholder="搜索工具、用途、作者或分类"
              autocomplete="off"
              aria-label="搜索应用"
              @keydown.esc="ui.query = ''; ($event.target as HTMLInputElement).blur()"
            />
            <button class="clear" aria-label="清空搜索" @click="ui.query = ''">
              <Icon name="x" :size="16" />
            </button>
            <kbd>Ctrl K</kbd>
          </div>
        </div>
        <main>
          <section id="view" :class="{ person: route.meta.personal }">
            <component :is="Component" />
          </section>
          <footer>MileDock · 本地体验</footer>
        </main>
      </template>
    </RouterView>
  </div>
</template>
