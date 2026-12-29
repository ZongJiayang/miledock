<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ApiError } from '@/api/auth'
import {
  PERMISSION_CODE_PATTERN,
  systemPermissionApi,
  type CommonStatus,
  type SystemPermission,
} from '@/api/system'
import Icon from '@/components/Icon.vue'
import { useMenu } from '@/stores/menu'
import { useUi } from '@/stores/ui'
import SystemPanel from './SystemPanel.vue'
import { useSystemPanel } from './useSystemPanel'

const ui = useUi()
const { panel, openPanel, closePanel } = useSystemPanel<'sysPermEditor' | 'sysPermStatus' | 'sysPermDelete'>()
const menu = useMenu()

const permissions = ref<SystemPermission[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 20
const pages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

const queryCode = ref('')
const queryName = ref('')
const queryStatus = ref<CommonStatus | ''>('')

const loading = ref(false)
const loaded = ref(false)
const error = ref('')
const needsLogin = ref(false)
const saving = ref(false)
const formError = ref('')

const selected = ref<SystemPermission>()
const form = ref({ code: '', name: '', remark: '' })

const canCreate = computed(() => menu.canWrite('system:permission:create', true))
const canUpdate = computed(() => menu.canWrite('system:permission:update', true))
const canDelete = computed(() => menu.canWrite('system:permission:delete', true))
const canUpdateStatus = computed(() => menu.canWrite('system:permission:update-status', true))

const nextStatus = computed<CommonStatus>(() =>
  selected.value?.status === 'ENABLED' ? 'DISABLED' : 'ENABLED',
)
const statusAction = computed(() => (nextStatus.value === 'ENABLED' ? '启用' : '停用'))

const dateFormat = new Intl.DateTimeFormat('zh-CN', {
  dateStyle: 'medium',
  timeStyle: 'short',
})

function timeLabel(value: string | null) {
  return value ? dateFormat.format(new Date(value)) : '—'
}

async function load(targetPage = page.value) {
  if (loading.value) return
  loading.value = true
  error.value = ''
  needsLogin.value = false
  try {
    const data = await systemPermissionApi.page({
      pageNo: targetPage,
      pageSize,
      code: queryCode.value,
      name: queryName.value,
      status: queryStatus.value,
    })
    permissions.value = data.list
    total.value = data.total
    page.value = targetPage
    loaded.value = true
  } catch (cause) {
    loaded.value = false
    needsLogin.value = cause instanceof ApiError && (cause.code === 401 || cause.status === 401)
    error.value = cause instanceof ApiError ? cause.message : '无法加载权限列表，请稍后重试'
  } finally {
    loading.value = false
  }
}

function search() {
  void load(1)
}

function resetSearch() {
  queryCode.value = ''
  queryName.value = ''
  queryStatus.value = ''
  void load(1)
}

function openEditor(permission?: SystemPermission) {
  selected.value = permission
  form.value = {
    code: permission?.code ?? '',
    name: permission?.name ?? '',
    remark: permission?.remark ?? '',
  }
  formError.value = ''
  const isCurrent = openPanel('sysPermEditor')
  const initialForm = JSON.stringify(form.value)
  if (permission) {
    void systemPermissionApi
      .get(permission.id)
      .then((fresh) => {
        if (!isCurrent() || selected.value?.id !== permission.id || JSON.stringify(form.value) !== initialForm) return
        selected.value = fresh
        form.value = {
          code: fresh.code,
          name: fresh.name,
          remark: fresh.remark ?? '',
        }
      })
      .catch(() => {
        // 详情刷新失败时保留列表行数据。
      })
  }
}

async function savePermission() {
  if (saving.value) return
  const code = form.value.code.trim()
  const name = form.value.name.trim()
  if (!PERMISSION_CODE_PATTERN.test(code)) {
    formError.value = '权限编码格式须为 模块:资源:操作（小写字母、数字和连字符，不含通配符）'
    return
  }
  if (!name) {
    formError.value = '请输入权限名称'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    if (selected.value) {
      await systemPermissionApi.update({
        id: selected.value.id,
        code,
        name,
        remark: form.value.remark.trim() || null,
      })
      ui.toast('权限信息已更新')
    } else {
      await systemPermissionApi.create({
        code,
        name,
        remark: form.value.remark.trim() || null,
      })
      ui.toast('权限已创建')
    }
    await load()
    if (panel.value === 'sysPermEditor') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : '保存失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

function confirmStatus(permission: SystemPermission) {
  selected.value = permission
  formError.value = ''
  openPanel('sysPermStatus')
}

async function changeStatus() {
  const permission = selected.value
  if (!permission || saving.value) return
  const target = nextStatus.value
  const action = statusAction.value
  saving.value = true
  formError.value = ''
  try {
    await systemPermissionApi.updateStatus(permission.id, target)
    ui.toast(`权限已${action}`)
    await Promise.all([load(), menu.load(true)])
    if (panel.value === 'sysPermStatus') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : `${action}失败，请稍后重试`
  } finally {
    saving.value = false
  }
}

function confirmDelete(permission: SystemPermission) {
  selected.value = permission
  formError.value = ''
  openPanel('sysPermDelete')
}

async function deletePermission() {
  const permission = selected.value
  if (!permission || saving.value) return
  saving.value = true
  formError.value = ''
  try {
    await systemPermissionApi.delete(permission.id)
    ui.toast('权限已删除')
    await Promise.all([load(), menu.load(true)])
    if (panel.value === 'sysPermDelete') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : '删除失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

onMounted(() => void load())
</script>

<template>
  <div class="sys-page">
    <div v-show="!panel" class="sys-page-list">
      <form class="bar-row" @submit.prevent="search">
        <div class="bar-filters">
          <label class="center-search">
            <Icon name="search" :size="15" />
            <input v-model="queryCode" type="search" placeholder="按权限编码搜索…" aria-label="权限编码" />
          </label>
          <label class="center-search">
            <Icon name="search" :size="15" />
            <input v-model="queryName" type="search" placeholder="按权限名称搜索…" aria-label="权限名称" />
          </label>
          <select v-model="queryStatus" class="filter" aria-label="权限状态" @change="search">
            <option value="">全部状态</option>
            <option value="ENABLED">已启用</option>
            <option value="DISABLED">已停用</option>
          </select>
          <button type="submit" class="btn" :disabled="loading">查询</button>
          <button type="button" class="btn" :disabled="loading" @click="resetSearch">重置</button>
        </div>
        <div class="bar-actions">
          <button type="button" class="btn" :disabled="loading || saving" @click="load()">刷新</button>
          <button
            type="button"
            class="btn btn-primary"
            :disabled="!loaded || loading || saving || !canCreate"
            @click="openEditor()"
          >
            <Icon name="plus" :size="15" /> 新增权限
          </button>
        </div>
      </form>

      <section class="apps-panel" aria-label="权限定义列表" :aria-busy="loading">
        <div v-if="menu.permissionsLoaded && !menu.isSuperAdmin" class="sys-notice">
          <Icon name="shield" :size="15" />
          <span>当前账号非超级管理员，权限定义增改启停与删除仅对超级管理员开放。</span>
        </div>

        <p v-if="loading && !loaded" class="empty" role="status">正在加载权限列表…</p>
        <div v-else-if="error" class="empty sys-error-state">
          <p role="alert">{{ error }}</p>
          <button v-if="needsLogin" class="btn" @click="ui.open('login')">重新登录</button>
        </div>
        <p v-else-if="!permissions.length" class="empty">暂无符合条件的权限定义</p>

        <div v-else class="sys-table-wrap">
          <table class="sys-table">
            <thead>
              <tr>
                <th>权限名称</th>
                <th>权限编码</th>
                <th>状态</th>
                <th>备注</th>
                <th>更新时间</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="perm in permissions" :key="perm.id">
                <td><strong>{{ perm.name }}</strong></td>
                <td><span class="sys-code">{{ perm.code }}</span></td>
                <td>
                  <span class="status" :class="perm.status === 'ENABLED' ? 'on' : 'off'">
                    {{ perm.status === 'ENABLED' ? '已启用' : '已停用' }}
                  </span>
                </td>
                <td class="sys-wrap-cell sys-muted">{{ perm.remark || '—' }}</td>
                <td class="sys-muted">{{ timeLabel(perm.updateTime || perm.createTime) }}</td>
                <td>
                  <div class="sys-row-actions">
                    <button
                      type="button"
                      class="btn"
                      :disabled="loading || saving || !canUpdate"
                      @click="openEditor(perm)"
                    >
                      编辑
                    </button>
                    <button
                      type="button"
                      class="btn"
                      :disabled="loading || saving || !canUpdateStatus"
                      @click="confirmStatus(perm)"
                    >
                      {{ perm.status === 'ENABLED' ? '停用' : '启用' }}
                    </button>
                    <button
                      type="button"
                      class="btn btn-danger"
                      :disabled="loading || saving || !canDelete"
                      @click="confirmDelete(perm)"
                    >
                      删除
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div v-if="loaded" class="app-footer">
          <span aria-live="polite">共 {{ total }} 项权限</span>
          <nav v-if="pages > 1" class="pagination" aria-label="权限列表分页">
            <button
              aria-label="上一页"
              :disabled="page === 1 || loading || saving"
              @click="load(page - 1)"
            >
              <Icon name="chevronLeft" :size="16" />
            </button>
            <span>{{ page }} / {{ pages }}</span>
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
    </div>

    <SystemPanel
      @back="closePanel"
      v-if="panel === 'sysPermEditor'"
      :title="selected ? '编辑权限' : '新增权限'"
      :busy="saving"
    >
      <form @submit.prevent="savePermission">
        <fieldset class="sys-form-grid" :disabled="saving">
          <label class="sys-span-2">
            权限编码
            <input
              v-model="form.code"
              required
              maxlength="128"
              placeholder="例如：system:user:export"
              spellcheck="false"
            />
            <small>须符合 模块:资源:操作 格式（小写字母、数字和连字符，禁用通配符）。</small>
          </label>
          <label class="sys-span-2">
            权限名称
            <input v-model="form.name" required maxlength="100" placeholder="例如：导出系统用户" />
          </label>
          <label class="sys-span-2">
            备注
            <textarea v-model="form.remark" rows="3" maxlength="500" placeholder="选填" />
          </label>
        </fieldset>
        <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
        <div class="sys-panel-actions">
          <button type="button" class="btn" :disabled="saving" @click="closePanel()">取消</button>
          <button class="btn btn-primary" :disabled="saving">
            {{ saving ? '正在保存…' : '保存' }}
          </button>
        </div>
      </form>
    </SystemPanel>

    <SystemPanel
      @back="closePanel"
      v-if="panel === 'sysPermStatus' && selected"
      :title="`${statusAction}权限？`"
      :busy="saving"
    >
      <p>确认{{ statusAction }}权限「{{ selected.name }}」（{{ selected.code }}）？</p>
      <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
      <div class="sys-panel-actions">
        <button class="btn" :disabled="saving" @click="closePanel()">取消</button>
        <button class="btn btn-primary" :disabled="saving" @click="changeStatus">
          {{ saving ? '处理中…' : statusAction }}
        </button>
      </div>
    </SystemPanel>

    <SystemPanel
      @back="closePanel"
      v-if="panel === 'sysPermDelete' && selected"
      title="删除权限？"
      :busy="saving"
    >
      <p>确认删除权限「{{ selected.name }}」（{{ selected.code }}）？将同时清理角色权限绑定。</p>
      <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
      <div class="sys-panel-actions">
        <button class="btn" :disabled="saving" @click="closePanel()">取消</button>
        <button class="btn btn-danger" :disabled="saving" @click="deletePermission">
          {{ saving ? '删除中…' : '确认删除' }}
        </button>
      </div>
    </SystemPanel>
  </div>
</template>

<style src="./system.scss" lang="scss"></style>
