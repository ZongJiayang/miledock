<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { appAccessApi, type AccessApp, type AppStatus } from '@/api/appAccess'
import { ApiError } from '@/api/auth'
import AppDialog from '@/components/AppDialog.vue'
import Icon from '@/components/Icon.vue'
import { useMenu } from '@/stores/menu'
import { useUi } from '@/stores/ui'
import LoginPoliciesDialog from './LoginPoliciesDialog.vue'

const ui = useUi()
const menu = useMenu()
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
const detail = ref<AccessApp | null>(null)
const detailLoading = ref(false)
const detailError = ref('')

const nextStatus = computed<AppStatus>(() =>
  selected.value?.status === 'ENABLED' ? 'DISABLED' : 'ENABLED',
)
const statusAction = computed(() =>
  nextStatus.value === 'ENABLED' ? '启用' : '停用',
)
const formError = ref('')
const form = ref({ appCode: '', name: '', description: '' })
const keyword = ref('')
const statusFilter = ref<'ALL' | AppStatus>('ALL')

const canCreate = computed(() => menu.canWrite('auth:app:create'))
const canUpdate = computed(() => menu.canWrite('auth:app:update'))
const canUpdateStatus = computed(() => menu.canWrite('auth:app:update-status'))

const filteredApps = computed(() => {
  const key = keyword.value.trim().toLowerCase()
  return apps.value.filter(
    (app) =>
      (!key || `${app.name} ${app.appCode} ${app.description ?? ''}`.toLowerCase().includes(key)) &&
      (statusFilter.value === 'ALL' || app.status === statusFilter.value),
  )
})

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

async function openDetail(app: AccessApp) {
  selected.value = app
  detail.value = app
  detailError.value = ''
  detailLoading.value = true
  ui.open('appAccessDetail')
  try {
    detail.value = await appAccessApi.get(app.id)
  } catch (cause) {
    detailError.value = cause instanceof ApiError ? cause.message : '无法加载应用详情'
  } finally {
    detailLoading.value = false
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
  <div class="access-page sys-page">
    <form class="bar-row" @submit.prevent="load()">
      <div class="bar-filters">
        <label class="center-search">
          <Icon name="search" :size="15" />
          <input
            v-model="keyword"
            type="search"
            placeholder="按应用名称或编码搜索…"
            aria-label="搜索应用"
          />
        </label>
        <select v-model="statusFilter" class="filter" aria-label="应用状态">
          <option value="ALL">全部状态</option>
          <option value="ENABLED">已启用</option>
          <option value="DISABLED">已停用</option>
        </select>
        <button
          v-if="keyword || statusFilter !== 'ALL'"
          type="button"
          class="btn"
          @click="keyword = ''; statusFilter = 'ALL'"
        >
          重置
        </button>
      </div>
      <div class="bar-actions">
        <button type="button" class="btn" :disabled="loading || saving" @click="load()">
          刷新
        </button>
        <button
          type="button"
          class="btn btn-primary"
          :disabled="!loaded || loading || saving || !canCreate"
          :title="canCreate ? '' : '需要 auth:app:create 权限'"
          @click="openEditor()"
        >
          <Icon name="plus" :size="15" /> 登记应用
        </button>
      </div>
    </form>

    <section class="apps-panel" aria-label="接入应用" :aria-busy="loading">
      <p v-if="loading && !loaded" class="empty" role="status">正在加载应用…</p>
      <div v-else-if="error" class="empty sys-error-state access-error-state">
        <p role="alert">{{ error }}</p>
        <button v-if="needsLogin" class="btn" @click="ui.open('login')">
          重新登录
        </button>
      </div>
      <p v-else-if="!filteredApps.length" class="empty">
        {{ apps.length ? '没有匹配的接入应用' : '暂无接入应用' }}
      </p>

      <div v-else class="sys-table-wrap">
        <table class="sys-table">
          <thead>
            <tr>
              <th>应用名称</th>
              <th>应用编码</th>
              <th>状态</th>
              <th>路由绑定</th>
              <th>会话版本</th>
              <th>应用说明</th>
              <th>更新时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="app in filteredApps" :key="app.id">
              <td>
                <div class="sys-tree-name">
                  <span class="sys-tree-icon">
                    <Icon :name="app.builtin ? 'layers' : 'box'" :size="14" />
                  </span>
                  <span>{{ app.name }}</span>
                  <span v-if="app.builtin" class="sys-badge accent">内置</span>
                </div>
              </td>
              <td><span class="sys-code">{{ app.appCode }}</span></td>
              <td>
                <span class="status" :class="app.status === 'ENABLED' ? 'on' : 'off'">
                  {{ app.status === 'ENABLED' ? '已启用' : '已停用' }}
                </span>
              </td>
              <td>
                <span class="sys-badge" :class="{ accent: app.bound }">
                  {{ app.bound ? '路由已绑定' : '路由未绑定' }}
                </span>
              </td>
              <td>
                <span v-if="app.sessionVersion !== undefined" class="sys-code">
                  v{{ app.sessionVersion }}
                </span>
                <span v-else class="sys-muted">—</span>
              </td>
              <td class="sys-wrap-cell sys-muted">{{ app.description || '—' }}</td>
              <td class="sys-muted">{{ timeLabel(app.updateTime || app.createTime) }}</td>
              <td>
                <div class="sys-row-actions">
                  <button
                    type="button"
                    class="btn"
                    :disabled="loading || saving"
                    @click="openDetail(app)"
                  >
                    详情
                  </button>
                  <button
                    type="button"
                    class="btn"
                    :disabled="loading || saving || !canUpdate"
                    @click="openEditor(app)"
                  >
                    编辑
                  </button>
                  <button
                    type="button"
                    class="btn"
                    :disabled="loading || saving"
                    @click="openPolicies(app)"
                  >
                    登录策略
                  </button>
                  <button
                    type="button"
                    class="btn"
                    :disabled="loading || saving || !canUpdateStatus || !!statusBlock(app)"
                    :title="statusBlock(app)"
                    @click="confirmStatus(app)"
                  >
                    {{ app.status === 'ENABLED' ? '停用' : '启用' }}
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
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
      v-if="ui.dialog === 'appAccessDetail' && detail"
      class="center-modal access-dialog wide"
      :title="`应用详情 · ${detail.name}`"
    >
      <p v-if="detailLoading" class="empty">正在查询应用详情…</p>
      <p v-else-if="detailError" class="access-error" role="alert">{{ detailError }}</p>
      <div v-else class="sys-perm-preview">
        <div class="sys-assign-group">
          <div class="kv"><span>应用主键</span><b>{{ detail.id }}</b></div>
          <div class="kv"><span>应用编码</span><b class="sys-code">{{ detail.appCode }}</b></div>
          <div class="kv"><span>应用名称</span><b>{{ detail.name }}</b></div>
          <div class="kv">
            <span>状态</span>
            <span class="status" :class="detail.status === 'ENABLED' ? 'on' : 'off'">
              {{ detail.status === 'ENABLED' ? '已启用' : '已停用' }}
            </span>
          </div>
          <div class="kv"><span>内置应用</span><b>{{ detail.builtin ? '是' : '否' }}</b></div>
          <div class="kv"><span>路由绑定</span><b>{{ detail.bound ? '已绑定' : '未绑定' }}</b></div>
          <div class="kv"><span>会话版本</span><b>{{ detail.sessionVersion ?? '—' }}</b></div>
          <div class="kv"><span>应用说明</span><b>{{ detail.description || '—' }}</b></div>
          <div class="kv"><span>创建时间</span><b>{{ timeLabel(detail.createTime) }}</b></div>
          <div class="kv"><span>更新时间</span><b>{{ timeLabel(detail.updateTime) }}</b></div>
        </div>
      </div>
      <div class="dialogFoot8">
        <button class="btn btn-primary" @click="ui.close()">关闭</button>
      </div>
    </AppDialog>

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

<style src="../system/system.scss" lang="scss"></style>
<style src="./appAccess.scss" lang="scss"></style>
