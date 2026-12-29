<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ApiError } from '@/api/auth'
import { PLACEMENT_LABELS, flattenMenus, type MenuItem } from '@/api/menu'
import {
  systemMenuApi,
  systemPermissionApi,
  systemRoleApi,
  systemUserApi,
  type CommonStatus,
  type SystemRole,
  type SystemUser,
  type UserPermissionInfo,
} from '@/api/system'
import Icon from '@/components/Icon.vue'
import { useMenu } from '@/stores/menu'
import { useUi } from '@/stores/ui'
import SystemPanel from './SystemPanel.vue'
import { useSystemPanel } from './useSystemPanel'

const ui = useUi()
const { panel, openPanel, closePanel } = useSystemPanel<'sysUserEditor' | 'sysUserStatus' | 'sysUserDelete' | 'sysUserRoles' | 'sysUserPerms'>()
const menu = useMenu()

const users = ref<SystemUser[]>([])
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

const selected = ref<SystemUser>()
const form = ref({
  accountId: '',
  code: '',
  name: '',
  avatar: '',
  remark: '',
})

const roles = ref<SystemRole[]>([])
const checkedRoleIds = ref<number[]>([])
const rolePanelLoading = ref(false)
const roleSelectionReady = ref(false)

const permissionInfo = ref<UserPermissionInfo | null>(null)
const effectiveMenus = ref<MenuItem[]>([])
const permissionPanelLoading = ref(false)

const canCreate = computed(() => menu.canWrite('system:user:create'))
const canUpdate = computed(() => menu.canWrite('system:user:update', true))
const canDelete = computed(() => menu.canWrite('system:user:delete', true))
const canUpdateStatus = computed(() => menu.canWrite('system:user:update-status', true))
const canAssignRole = computed(() =>
  menu.canWrite('system:permission:assign-user-role', true),
)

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
    const data = await systemUserApi.page({
      pageNo: targetPage,
      pageSize,
      code: queryCode.value,
      name: queryName.value,
      status: queryStatus.value,
    })
    users.value = data.list
    total.value = data.total
    page.value = targetPage
    loaded.value = true
  } catch (cause) {
    loaded.value = false
    needsLogin.value = cause instanceof ApiError && (cause.code === 401 || cause.status === 401)
    error.value = cause instanceof ApiError ? cause.message : '无法加载用户列表，请稍后重试'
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

function openEditor(user?: SystemUser) {
  selected.value = user
  form.value = {
    accountId: user ? String(user.accountId) : '',
    code: user?.code ?? '',
    name: user?.name ?? '',
    avatar: user?.avatar ?? '',
    remark: user?.remark ?? '',
  }
  formError.value = ''
  const isCurrent = openPanel('sysUserEditor')
  const initialForm = JSON.stringify(form.value)
  if (user) {
    void systemUserApi
      .get(user.id)
      .then((fresh) => {
        if (!isCurrent() || selected.value?.id !== user.id || JSON.stringify(form.value) !== initialForm) return
        selected.value = fresh
        form.value = {
          accountId: String(fresh.accountId),
          code: fresh.code,
          name: fresh.name,
          avatar: fresh.avatar ?? '',
          remark: fresh.remark ?? '',
        }
      })
      .catch(() => {
        // 详情刷新失败时保留列表行数据，保存时仍由后端校验。
      })
  }
}

async function saveUser() {
  if (saving.value) return
  const name = form.value.name.trim()
  if (!name) {
    formError.value = '请输入用户名称'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    if (selected.value) {
      await systemUserApi.update({
        id: selected.value.id,
        name,
        avatar: form.value.avatar.trim() || null,
        remark: form.value.remark.trim() || null,
      })
      ui.toast('用户信息已更新')
    } else {
      const accountId = Number(form.value.accountId)
      const code = form.value.code.trim()
      if (!Number.isInteger(accountId) || accountId <= 0) {
        formError.value = '请输入有效的统一账号 ID（正整数）'
        return
      }
      if (!code) {
        formError.value = '请输入用户编码'
        return
      }
      await systemUserApi.create({
        accountId,
        code,
        name,
        avatar: form.value.avatar.trim() || null,
        remark: form.value.remark.trim() || null,
      })
      ui.toast('系统用户已创建')
    }
    await load()
    if (panel.value === 'sysUserEditor') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : '保存失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

function confirmStatus(user: SystemUser) {
  selected.value = user
  formError.value = ''
  openPanel('sysUserStatus')
}

async function changeStatus() {
  const user = selected.value
  if (!user || saving.value) return
  const target = nextStatus.value
  const action = statusAction.value
  saving.value = true
  formError.value = ''
  try {
    await systemUserApi.updateStatus(user.id, target)
    ui.toast(`用户已${action}`)
    await load()
    if (panel.value === 'sysUserStatus') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : `${action}失败，请稍后重试`
  } finally {
    saving.value = false
  }
}

function confirmDelete(user: SystemUser) {
  selected.value = user
  formError.value = ''
  openPanel('sysUserDelete')
}

async function deleteUser() {
  const user = selected.value
  if (!user || saving.value) return
  saving.value = true
  formError.value = ''
  try {
    await systemUserApi.delete(user.id)
    ui.toast('用户已删除')
    await load()
    if (panel.value === 'sysUserDelete') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : '删除失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

async function openAssignRoles(user: SystemUser) {
  selected.value = user
  formError.value = ''
  checkedRoleIds.value = []
  roleSelectionReady.value = false
  rolePanelLoading.value = true
  const isCurrent = openPanel('sysUserRoles')
  try {
    const [roleList, currentRoleIds] = await Promise.all([
      systemRoleApi.simpleList(),
      systemPermissionApi.listUserRoles(user.id),
    ])
    if (!isCurrent()) return
    roles.value = roleList
    checkedRoleIds.value = [...currentRoleIds]
    roleSelectionReady.value = true
  } catch (cause) {
    if (!isCurrent()) return
    formError.value = cause instanceof ApiError ? cause.message : '无法加载角色信息，请稍后重试'
  } finally {
    if (isCurrent()) rolePanelLoading.value = false
  }
}

async function saveUserRoles() {
  const user = selected.value
  if (!user || saving.value) return
  saving.value = true
  formError.value = ''
  try {
    await systemPermissionApi.assignUserRole(user.id, checkedRoleIds.value)
    ui.toast('用户角色已更新，菜单与权限即时生效')
    // 当前用户的角色可能发生变化，刷新工作台菜单与权限状态。
    await menu.load(true)
    if (panel.value === 'sysUserRoles') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : '分配角色失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

async function openUserPermissions(user: SystemUser) {
  selected.value = user
  formError.value = ''
  permissionInfo.value = null
  effectiveMenus.value = []
  permissionPanelLoading.value = true
  const isCurrent = openPanel('sysUserPerms')
  try {
    const [permResult, menuTreeResult] = await Promise.all([
      systemPermissionApi.getUserPermissions(user.id),
      systemMenuApi.getUserMenuTree(user.id).catch(() => []),
    ])
    if (!isCurrent()) return
    permissionInfo.value = permResult
    effectiveMenus.value = flattenMenus(menuTreeResult)
  } catch (cause) {
    if (!isCurrent()) return
    formError.value = cause instanceof ApiError ? cause.message : '无法加载有效权限'
  } finally {
    if (isCurrent()) permissionPanelLoading.value = false
  }
}

function toggleRole(roleId: number) {
  const index = checkedRoleIds.value.indexOf(roleId)
  if (index >= 0) checkedRoleIds.value.splice(index, 1)
  else checkedRoleIds.value.push(roleId)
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
            <input v-model="queryCode" type="search" placeholder="按用户编码搜索…" aria-label="用户编码" />
          </label>
          <label class="center-search">
            <Icon name="search" :size="15" />
            <input v-model="queryName" type="search" placeholder="按用户名称搜索…" aria-label="用户名称" />
          </label>
          <select v-model="queryStatus" class="filter" aria-label="用户状态" @change="search">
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
            :title="canCreate ? '' : '需要 system:user:create 权限'"
            @click="openEditor()"
          >
            <Icon name="plus" :size="15" /> 新增用户
          </button>
        </div>
      </form>

      <section class="apps-panel" aria-label="系统用户列表" :aria-busy="loading">
        <div v-if="menu.permissionsLoaded && !menu.isSuperAdmin" class="sys-notice">
          <Icon name="shield" :size="15" />
          <span>当前账号非超级管理员，用户编辑、启停、删除及角色分配仅对超级管理员开放。</span>
        </div>

        <p v-if="loading && !loaded" class="empty" role="status">正在加载系统用户…</p>
        <div v-else-if="error" class="empty sys-error-state">
          <p role="alert">{{ error }}</p>
          <button v-if="needsLogin" class="btn" @click="ui.open('login')">重新登录</button>
        </div>
        <p v-else-if="!users.length" class="empty">暂无符合条件的系统用户</p>

        <div v-else class="sys-table-wrap">
          <table class="sys-table">
            <thead>
              <tr>
                <th>用户</th>
                <th>用户编码</th>
                <th>统一账号ID</th>
                <th>状态</th>
                <th>备注</th>
                <th>更新时间</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="user in users" :key="user.id">
                <td>
                  <div class="sys-tree-name">
                    <span class="sys-tree-icon">{{ user.name.slice(0, 1).toUpperCase() }}</span>
                    <span>{{ user.name }}</span>
                  </div>
                </td>
                <td><span class="sys-code">{{ user.code }}</span></td>
                <td>{{ user.accountId }}</td>
                <td>
                  <span class="status" :class="user.status === 'ENABLED' ? 'on' : 'off'">
                    {{ user.status === 'ENABLED' ? '已启用' : '已停用' }}
                  </span>
                </td>
                <td class="sys-wrap-cell sys-muted">{{ user.remark || '—' }}</td>
                <td class="sys-muted">{{ timeLabel(user.updateTime || user.createTime) }}</td>
                <td>
                  <div class="sys-row-actions">
                    <button
                      type="button"
                      class="btn"
                      :disabled="loading || saving"
                      @click="openAssignRoles(user)"
                    >
                      分配角色
                    </button>
                    <button
                      type="button"
                      class="btn"
                      :disabled="loading || saving"
                      @click="openUserPermissions(user)"
                    >
                      有效权限
                    </button>
                    <button
                      type="button"
                      class="btn"
                      :disabled="loading || saving || !canUpdate"
                      @click="openEditor(user)"
                    >
                      编辑
                    </button>
                    <button
                      type="button"
                      class="btn"
                      :disabled="loading || saving || !canUpdateStatus"
                      @click="confirmStatus(user)"
                    >
                      {{ user.status === 'ENABLED' ? '停用' : '启用' }}
                    </button>
                    <button
                      type="button"
                      class="btn btn-danger"
                      :disabled="loading || saving || !canDelete"
                      @click="confirmDelete(user)"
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
          <span aria-live="polite">共 {{ total }} 个用户</span>
          <nav v-if="pages > 1" class="pagination" aria-label="用户列表分页">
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
      v-if="panel === 'sysUserEditor'"
      :title="selected ? '编辑系统用户' : '新增系统用户'"
      :busy="saving"
    >
      <form @submit.prevent="saveUser">
        <fieldset class="sys-form-grid" :disabled="saving">
          <label>
            统一账号 ID
            <input
              v-model="form.accountId"
              type="number"
              min="1"
              :readonly="!!selected"
              required
              placeholder="已存在的 auth_account.id"
            />
          </label>
          <label>
            用户编码
            <input
              v-model="form.code"
              :readonly="!!selected"
              required
              maxlength="64"
              placeholder="例如：editor_01"
              spellcheck="false"
            />
          </label>
          <label class="sys-span-2">
            用户名称
            <input v-model="form.name" required maxlength="100" placeholder="显示名称" />
          </label>
          <label class="sys-span-2">
            头像地址
            <input v-model="form.avatar" maxlength="512" placeholder="选填，图片 URL" />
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
      v-if="panel === 'sysUserStatus' && selected"
      :title="`${statusAction}用户？`"
      :busy="saving"
    >
      <p>
        确认{{ statusAction }}系统用户「{{ selected.name }}」（{{ selected.code }}）？
        <template v-if="nextStatus === 'DISABLED'">停用后该用户将失去有效角色与动态菜单。</template>
      </p>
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
      v-if="panel === 'sysUserDelete' && selected"
      title="删除用户？"
      :busy="saving"
    >
      <p>确认删除系统用户「{{ selected.name }}」？将同时清理该用户的角色绑定。</p>
      <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
      <div class="sys-panel-actions">
        <button class="btn" :disabled="saving" @click="closePanel()">取消</button>
        <button class="btn btn-danger" :disabled="saving" @click="deleteUser">
          {{ saving ? '删除中…' : '确认删除' }}
        </button>
      </div>
    </SystemPanel>

    <SystemPanel
      @back="closePanel"
      v-if="panel === 'sysUserRoles' && selected"
      :title="`分配角色 · ${selected.name}`"
      :busy="saving"
    >
      <p v-if="rolePanelLoading" class="empty">正在加载角色…</p>
      <div v-else-if="roleSelectionReady" class="sys-assign-list">
        <div class="sys-assign-group">
          <div class="sys-assign-group-head">
            <span>启用角色（已选 {{ checkedRoleIds.length }} / {{ roles.length }}）</span>
          </div>
          <div v-if="!roles.length" class="sys-muted">暂无启用角色</div>
          <div v-else class="sys-assign-items">
            <label v-for="role in roles" :key="role.id" class="sys-check-card">
              <input
                type="checkbox"
                :checked="checkedRoleIds.includes(role.id)"
                :disabled="!canAssignRole || saving"
                @change="toggleRole(role.id)"
              />
              <span class="sys-check-meta">
                <span class="sys-check-title">{{ role.name }}</span>
                <span class="sys-check-sub">{{ role.code }}</span>
              </span>
            </label>
          </div>
        </div>
      </div>
      <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
      <div class="sys-panel-actions">
        <button class="btn" :disabled="saving" @click="closePanel()">关闭</button>
        <button
          class="btn btn-primary"
          :disabled="saving || !roleSelectionReady || !canAssignRole"
          @click="saveUserRoles"
        >
          {{ saving ? '正在保存…' : '保存角色分配' }}
        </button>
      </div>
    </SystemPanel>

    <SystemPanel
      @back="closePanel"
      v-if="panel === 'sysUserPerms' && selected"
      :title="`有效权限 · ${selected.name}`"
    >
      <p v-if="permissionPanelLoading" class="empty">正在查询有效权限…</p>
      <p v-else-if="formError" class="access-error" role="alert">{{ formError }}</p>
      <div v-else-if="permissionInfo" class="sys-perm-preview">
        <div class="sys-assign-group">
          <div class="sys-assign-group-head">
            <span>有效角色（{{ permissionInfo.roleCodes.length }}）</span>
          </div>
          <div v-if="permissionInfo.roleCodes.length" class="sys-chip-cloud">
            <span v-for="code in permissionInfo.roleCodes" :key="code" class="sys-code">
              {{ code }}
            </span>
          </div>
          <span v-else class="sys-muted">暂无有效角色</span>
        </div>
        <div class="sys-assign-group">
          <div class="sys-assign-group-head">
            <span>有效权限码（{{ permissionInfo.permissionCodes.length }}）</span>
          </div>
          <div v-if="permissionInfo.permissionCodes.length" class="sys-chip-cloud">
            <span v-for="code in permissionInfo.permissionCodes" :key="code" class="sys-code">
              {{ code }}
            </span>
          </div>
          <span v-else class="sys-muted">暂无管理权限</span>
        </div>
        <div class="sys-assign-group">
          <div class="sys-assign-group-head">
            <span>有效菜单（{{ effectiveMenus.length }}）</span>
          </div>
          <div v-if="effectiveMenus.length" class="sys-chip-cloud">
            <span v-for="item in effectiveMenus" :key="item.id" class="sys-badge">
              {{ PLACEMENT_LABELS[item.placement] }} · {{ item.name }}
            </span>
          </div>
          <span v-else class="sys-muted">暂无授权菜单</span>
        </div>
      </div>
      <div class="sys-panel-actions">
        <button class="btn btn-primary" @click="closePanel()">关闭</button>
      </div>
    </SystemPanel>
  </div>
</template>

<style src="./system.scss" lang="scss"></style>
