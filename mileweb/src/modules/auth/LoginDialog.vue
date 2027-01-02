<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import SignArt from '@/modules/auth/SignArt.vue'
import { ApiError, PASSWORD_MAX, USERNAME_PATTERN } from '@/api/auth'
import type { AuthMode } from '@/api/types'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

// 账密登录调用统一认证中心，游客登录沿用本地会话。

const route = useRoute()
const router = useRouter()
const store = useWorkspace()
const ui = useUi()
const dialog = ref<HTMLDialogElement>()
const mode = ref<AuthMode>('account')
const account = ref('')
const password = ref('')
const showPassword = ref(false)
const remember = ref(false)
const busy = ref(false)
const error = ref('')

const ADMIN_ROUTES = new Set([
  '/appAccess',
  '/systemUsers',
  '/systemRoles',
  '/systemPermissions',
  '/systemMenus',
])

const subtitle = computed(() => {
  if (ui.redirect === '/profile') {
    return mode.value === 'guest'
      ? '编辑个人信息需要账密登录，游客仅可浏览与使用工具'
      : '登录后继续编辑个人信息'
  }
  const targetPath = ui.redirect.split('?')[0]
  if (targetPath === '/appcenter') return '登录后继续进入应用中心'
  if (targetPath === '/appAccess') return '应用接入管理需要使用有权限的账号登录'
  if (ADMIN_ROUTES.has(targetPath)) return '系统管理需要使用有权限的账号登录'
  return mode.value === 'guest'
    ? '无需账号密码，立即以游客身份体验'
    : '使用账号密码登录，或切换至游客登录'
})

function focus(selector: string) {
  nextTick(() =>
    dialog.value?.querySelector<HTMLInputElement>(selector)?.focus({ preventScroll: true }),
  )
}

function switchMode(next: AuthMode) {
  if (busy.value) return
  mode.value = next
  error.value = ''
  if (next === 'account') focus(account.value ? '#loginPassword' : '#loginAccount')
}

/** 优先展示后端提示；网络不通时 fetch 抛出的是 TypeError，给出可理解的说明。 */
function describe(e: unknown, fallback: string) {
  return e instanceof ApiError ? e.message : fallback
}

async function proceed() {
  const target = ui.redirect
  ui.redirect = ''
  ui.close()
  // 先离开用作登录背景的桌面，避免在目标页加载前后台读取应用列表。
  try {
    if (target && target !== route.fullPath) await router.push(target)
  } finally {
    void store.restoreAccount()
  }
}

async function submitAccount() {
  const user = account.value.trim()
  if (!user) {
    error.value = '请输入账号'
    return
  }
  if (!USERNAME_PATTERN.test(user)) {
    error.value = '账号需为 3 到 64 位字母、数字或 . _ -'
    return
  }
  if (!password.value) {
    error.value = '请输入密码'
    return
  }
  busy.value = true
  try {
    await store.login(user, password.value, remember.value)
    await proceed()
  } catch (e) {
    error.value = describe(e, '无法连接服务器，请稍后重试')
  } finally {
    busy.value = false
  }
}

function submitGuest() {
  error.value = ''
  const target = ui.redirect
  ui.redirect = ''
  store.loginGuest()
  ui.close()
  const targetPath = target.split('?')[0]
  if (target === '/profile' || ADMIN_ROUTES.has(targetPath)) {
    ui.toast(
      target === '/profile'
        ? '游客模式暂不支持编辑个人信息，请使用账密登录'
        : '请使用有权限的账号进入系统管理页面',
    )
    return
  }
  if (target && target !== route.fullPath) void router.push(target)
}

function submit() {
  if (busy.value) return
  if (mode.value === 'guest') submitGuest()
  else submitAccount()
}

function backdrop(event: MouseEvent) {
  const el = dialog.value
  if (!el || event.target !== el) return
  const rect = el.getBoundingClientRect()
  if (
    event.clientX < rect.left ||
    event.clientX > rect.right ||
    event.clientY < rect.top ||
    event.clientY > rect.bottom
  ) {
    ui.close()
  }
}

onMounted(() => {
  const el = dialog.value!
  el.showModal()
  el.querySelector<HTMLInputElement>(account.value ? '#loginPassword' : '#loginAccount')?.focus({
    preventScroll: true,
  })
})
onBeforeUnmount(() => dialog.value?.close())
</script>

<template>
  <dialog
    id="auth"
    ref="dialog"
    class="person"
    aria-labelledby="loginTitle"
    @cancel.prevent="ui.close"
    @click="backdrop"
  >
    <button type="button" class="dismiss ui-icon-button" aria-label="关闭登录" @click="ui.close">
      <Icon name="x" :size="18" />
    </button>
    <div class="signBox">
      <div class="signArt">
        <h2>把灵感装进工具箱</h2>
        <p>随时打开你的工具，整理你的作品。</p>
        <SignArt />
      </div>
      <form class="signForm" novalidate @submit.prevent="submit">
        <h1 id="loginTitle">登录 MileDock</h1>
        <p class="sub">{{ subtitle }}</p>

        <div class="tabs authTabs" role="tablist" aria-label="登录模式">
          <button
            id="tab-account"
            type="button"
            role="tab"
            :aria-selected="mode === 'account'"
            aria-controls="panel-account"
            :class="{ on: mode === 'account' }"
            @click="switchMode('account')"
          >
            账密登录
          </button>
          <button
            id="tab-guest"
            type="button"
            role="tab"
            :aria-selected="mode === 'guest'"
            aria-controls="panel-guest"
            :class="{ on: mode === 'guest' }"
            @click="switchMode('guest')"
          >
            游客登录
          </button>
        </div>

        <template v-if="mode === 'account'">
          <div id="panel-account" role="tabpanel" aria-labelledby="tab-account">
            <label for="loginAccount">
              账号
              <input
                id="loginAccount"
                v-model="account"
                type="text"
                name="account"
                placeholder="输入账号"
                autocomplete="username"
              />
            </label>
            <label for="loginPassword">密码</label>
            <span class="passwordField">
              <input
                id="loginPassword"
                v-model="password"
                :type="showPassword ? 'text' : 'password'"
                name="password"
                placeholder="输入密码"
                autocomplete="current-password"
                :maxlength="PASSWORD_MAX"
              />
              <button
                type="button"
                class="eyeBtn"
                :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                @click="showPassword = !showPassword"
              >
                {{ showPassword ? '隐藏' : '显示' }}
              </button>
            </span>
            <p id="signErr" role="alert" class="danger">{{ error }}</p>
            <label class="rememberLine">
              <input v-model="remember" type="checkbox" /> 在此设备保持登录
            </label>
            <button type="submit" class="primary confirm" :disabled="busy">
              {{ busy ? '登录中…' : '账密登录' }}
            </button>
            <button class="cancelLogin" type="button" @click="ui.close">暂不登录，继续浏览</button>
            <p class="demoNote">登录即连接 MileDock 统一账号 · 本机工具与资料不受影响</p>
          </div>
        </template>

        <template v-else>
          <div id="panel-guest" role="tabpanel" aria-labelledby="tab-guest" class="guestPanel">
            <div class="guestCard">
              <div class="guestBadge">
                <span class="pfp guestAvatar" aria-hidden="true">游</span>
                <div>
                  <b>游客身份</b>
                  <p class="muted">仅本次会话有效 · 无需注册</p>
                </div>
              </div>
              <ul class="guestTips">
                <li>可使用全部工具与自定义桌面布局</li>
                <li>可访问应用中心并管理本地数据</li>
                <li>编辑个人资料与发布展示需切换账密登录</li>
              </ul>
            </div>
            <p id="signErr" role="alert" class="danger">{{ error }}</p>
            <button type="submit" class="primary confirm">以游客身份登录</button>
            <button class="cancelLogin" type="button" @click="switchMode('account')">
              改用账密登录
            </button>
            <button class="cancelLogin" type="button" @click="ui.close">暂不登录，继续浏览</button>
            <p class="demoNote">随时可在右上角菜单切换为账密登录</p>
          </div>
        </template>
      </form>
    </div>
  </dialog>
</template>
