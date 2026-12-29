<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { appAccessApi, type AccessApp, type AppStatus } from '@/api/appAccess'
import { ApiError } from '@/api/auth'
import AppDialog from '@/components/AppDialog.vue'
import Icon from '@/components/Icon.vue'
import { useUi } from '@/stores/ui'
import LoginPoliciesDialog from './LoginPoliciesDialog.vue'

const ui = useUi()
const apps = ref<AccessApp[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 20
const appCodePattern = /^[a-z][a-z0-9\-]{0,63}$/.source
const pages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))
const loading = ref(false)
const loaded = ref(false)
const error = ref('')
const needsLogin = ref(false)
const saving = ref(false)
const selected = ref<AccessApp>()
const nextStatus = computed<AppStatus>(() =>
  selected.value?.status === 'ENABLED' ? 'DISABLED' : 'ENABLED',
)
const statusAction = computed(() =>
  nextStatus.value === 'ENABLED' ? '启用' : '停用',
)
const formError = ref('')
const form = ref({ appCode: '', name: '', description: '' })
const dateFormat = new Intl.DateTimeFormat('zh-CN', {
  dateStyle: 'medium',
  timeStyle: 'short',
})

async function load(targetPage = page.value) {
  if (loading.value) return
  loading.value = true
  error.value = ''
  needsLogin.value = false
  try {
    const data = await appAccessApi.page(targetPage, pageSize)
    apps.value = data.list
    total.value = data.total
    page.value = targetPage
    loaded.value = true
  } catch (cause) {
    loaded.value = false
    needsLogin.value =
      cause instanceof ApiError && (cause.code === 401 || cause.status === 401)
    error.value =
      cause instanceof ApiError ? cause.message : '无法加载应用，请稍后重试'
  } finally {
    loading.value = false
  }
}

function openEditor(app?: AccessApp) {
  selected.value = app
  form.value = {
    appCode: app?.appCode ?? '',
    name: app?.name ?? '',
    description: app?.description ?? '',
  }
  formError.value = ''
  ui.open('appAccessEditor')
}

async function saveApp() {
  if (saving.value) return
  const name = form.value.name.trim()
  if (!name) {
    formError.value = '请输入应用名称'
    return
  }
  const app = selected.value
  const details = { name, description: form.value.description.trim() || null }
  saving.value = true
  formError.value = ''
  try {
    if (app) await appAccessApi.update({ id: app.id, ...details })
    else await appAccessApi.create({ appCode: form.value.appCode, ...details })
    if (ui.dialog === 'appAccessEditor') ui.close()
    ui.toast(app ? '应用资料已保存' : '应用已登记，当前为停用状态')
    await load()
  } catch (cause) {
    formError.value =
      cause instanceof ApiError ? cause.message : '保存失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

function statusBlock(app: AccessApp) {
  if (app.status === 'ENABLED' && app.builtin) return '内置应用不可停用'
  if (app.status === 'DISABLED' && !app.bound) return '绑定服务端路由后才能启用'
  return ''
}

function confirmStatus(app: AccessApp) {
  selected.value = app
  formError.value = ''
  ui.open('appAccessStatus')
}

async function changeStatus() {
  const app = selected.value
  if (!app || saving.value || statusBlock(app)) return
  const status = nextStatus.value
  const action = statusAction.value
  saving.value = true
  formError.value = ''
  try {
    await appAccessApi.updateStatus(app.id, status)
    if (ui.dialog === 'appAccessStatus') ui.close()
    ui.toast(`应用已${action}`)
    await load()
  } catch (cause) {
    formError.value =
      cause instanceof ApiError ? cause.message : `${action}失败，请稍后重试`
  } finally {
    saving.value = false
  }
}

function openPolicies(app: AccessApp) {
  selected.value = app
  ui.open('appAccessPolicies')
}

function timeLabel(value: string | null) {
  return value ? dateFormat.format(new Date(value)) : '—'
}

onMounted(() => void load())
</script>

<template>
  <div class="access-page">
    <header class="page-head">
      <div>
        <h1 tabindex="-1">应用接入管理</h1>
        <p>登记接入认证中心的应用，管理启停状态和登录策略。</p>
      </div>
      <button
        class="btn btn-primary"
        :disabled="!loaded || loading || saving"
        @click="openEditor()"
      >
        <Icon name="plus" :size="17" /> 登记应用
      </button>
    </header>

    <section
      class="apps-panel"
      aria-labelledby="access-list-heading"
      :aria-busy="loading"
    >
      <header class="panel-head">
        <h2 id="access-list-heading" class="panel-title">接入应用</h2>
        <button class="btn" :disabled="loading || saving" @click="load()">
          刷新
        </button>
      </header>
      <p v-if="loading && !loaded" class="empty" role="status">正在加载应用…</p>
      <div v-else-if="error" class="empty access-error-state">
        <p role="alert">{{ error }}</p>
        <button v-if="needsLogin" class="btn" @click="ui.open('login')">
          重新登录
        </button>
      </div>
      <p v-else-if="!apps.length" class="empty">暂无接入应用</p>
      <div v-else class="app-grid">
        <article v-for="app in apps" :key="app.id" class="app-card access-card">
          <div class="app-card-top">
            <span class="app-logo" :class="{ 'logo-blue': !app.bound }">
              <Icon :name="app.builtin ? 'layers' : 'box'" :size="21" />
            </span>
            <div class="app-main">
              <h3>{{ app.name }}</h3>
              <div class="app-code" :title="app.appCode">{{ app.appCode }}</div>
            </div>
            <span v-if="app.builtin" class="access-tag">内置</span>
          </div>
          <p v-if="app.description" class="app-desc">{{ app.description }}</p>
          <div class="app-meta">
            <span
              class="status"
              :class="app.status === 'ENABLED' ? 'on' : 'off'"
            >
              {{ app.status === 'ENABLED' ? '已启用' : '已停用' }}
            </span>
            <span class="access-tag">{{
              app.bound ? '路由已绑定' : '路由未绑定'
            }}</span>
          </div>
          <div v-if="app.updateTime || app.createTime" class="app-meta-right">
            <span
              ><Icon name="clock" :size="13" />
              {{ timeLabel(app.updateTime || app.createTime) }}</span
            >
          </div>
          <div class="access-actions">
            <button
              class="btn"
              :disabled="loading || saving"
              @click="openEditor(app)"
            >
              编辑
            </button>
            <button
              class="btn"
              :disabled="loading || saving"
              @click="openPolicies(app)"
            >
              登录策略
            </button>
            <button
              class="btn"
              :disabled="loading || saving || !!statusBlock(app)"
              @click="confirmStatus(app)"
            >
              {{ app.status === 'ENABLED' ? '停用' : '启用' }}
            </button>
          </div>
          <p v-if="statusBlock(app)" class="app-desc">{{ statusBlock(app) }}</p>
        </article>
      </div>
      <div v-if="loaded" class="app-footer">
        <span aria-live="polite">共 {{ total }} 个应用</span>
        <nav v-if="pages > 1" class="pagination" aria-label="应用列表分页">
          <button
            aria-label="上一页"
            :disabled="page === 1 || loading || saving"
            @click="load(page - 1)"
          >
            <Icon name="chevronLeft" :size="16" />
          </button>
          <span aria-live="polite">{{ page }} / {{ pages }}</span>
          <button
            aria-label="下一页"
            :disabled="page === pages || loading || saving"
            @click="load(page + 1)"
          >
            <Icon name="chevronRight" :size="16" />
          </button>
        </nav>
      </div>
    </section>

    <AppDialog
      v-if="ui.dialog === 'appAccessEditor'"
      class="center-modal access-dialog"
      :title="selected ? '编辑应用' : '登记应用'"
      :busy="saving"
    >
      <form @submit.prevent="saveApp">
        <fieldset class="access-fields" :disabled="saving">
          <label>
            应用编码
            <input
              v-model="form.appCode"
              :readonly="!!selected"
              required
              maxlength="64"
              :pattern="selected ? undefined : appCodePattern"
              :autofocus="!selected"
              spellcheck="false"
            />
            <small v-if="!selected"
              >以小写字母开头，可包含小写字母、数字和连字符，登记后固定。</small
            >
          </label>
          <label
            >应用名称<input
              v-model="form.name"
              required
              maxlength="128"
              :autofocus="!!selected"
          /></label>
          <label
            >应用说明<textarea
              v-model="form.description"
              rows="3"
              maxlength="500"
            />
          </label>
        </fieldset>
        <p v-if="formError" class="access-error" role="alert">
          {{ formError }}
        </p>
        <div class="dialogFoot8">
          <button
            type="button"
            class="btn"
            :disabled="saving"
            @click="ui.close()"
          >
            取消
          </button>
          <button class="btn btn-primary" :disabled="saving">
            {{ saving ? '正在保存…' : '保存' }}
          </button>
        </div>
      </form>
    </AppDialog>
    <AppDialog
      v-if="ui.dialog === 'appAccessStatus' && selected"
      class="center-modal access-dialog"
      :title="statusAction + '应用？'"
      :busy="saving"
    >
      <p v-if="nextStatus === 'DISABLED'">
        停用「{{ selected.name }}」将撤销该应用的现有登录会话。
      </p>
      <p v-else>确认启用「{{ selected.name }}」？</p>
      <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
      <div class="dialogFoot8">
        <button class="btn" :disabled="saving" autofocus @click="ui.close()">
          取消
        </button>
        <button
          class="btn btn-primary"
          :disabled="saving"
          @click="changeStatus"
        >
          {{ saving ? '正在保存…' : statusAction }}
        </button>
      </div>
    </AppDialog>
    <LoginPoliciesDialog
      v-if="ui.dialog === 'appAccessPolicies' && selected"
      :app="selected"
    />
  </div>
</template>

<style src="./appAccess.scss" lang="scss"></style>
