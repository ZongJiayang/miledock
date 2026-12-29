<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ApiError } from '@/api/auth'
import { PLACEMENT_LABELS, type MenuItem, type MenuPlacement } from '@/api/menu'
import {
  isBuiltinRole,
  systemMenuApi,
  systemPermissionApi,
  systemRoleApi,
  type CommonStatus,
  type SystemPermission,
  type SystemRole,
} from '@/api/system'
import Icon from '@/components/Icon.vue'
import { useMenu } from '@/stores/menu'
import { useUi } from '@/stores/ui'
import SystemPanel from './SystemPanel.vue'
import { useSystemPanel } from './useSystemPanel'

const ui = useUi()
const { panel, openPanel, closePanel } = useSystemPanel<'sysRoleEditor' | 'sysRoleStatus' | 'sysRoleDelete' | 'sysRolePerms' | 'sysRoleMenus'>()
const menu = useMenu()

const roles = ref<SystemRole[]>([])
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

const selected = ref<SystemRole>()
const form = ref({ code: '', name: '', remark: '' })

// 分配权限页面状态
const allPermissions = ref<SystemPermission[]>([])
const checkedPermissionIds = ref<number[]>([])
const permSearch = ref('')
const permPanelLoading = ref(false)
const permSelectionReady = ref(false)

// 分配菜单页面状态
const menuTree = ref<MenuItem[]>([])
const checkedMenuIds = ref<number[]>([])
const menuSearch = ref('')
const menuPanelLoading = ref(false)
const menuSelectionReady = ref(false)

const canCreate = computed(() => menu.canWrite('system:role:create', true))
const canUpdate = computed(() => menu.canWrite('system:role:update', true))
const canDelete = computed(() => menu.canWrite('system:role:delete', true))
const canUpdateStatus = computed(() => menu.canWrite('system:role:update-status', true))
const canAssignPerm = computed(() =>
  menu.canWrite('system:permission:assign-role-permission', true),
)
const canAssignMenu = computed(() => menu.canWrite('system:menu:create', true))

const selectedIsBuiltin = computed(() => (selected.value ? isBuiltinRole(selected.value.code) : false))
const selectedIsSuperAdmin = computed(() => selected.value?.code === 'super_admin')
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

/** 按权限前缀（模块:资源）分组，方便大批量权限勾选。 */
const groupedPermissions = computed(() => {
  const keyword = permSearch.value.trim().toLowerCase()
  const groups = new Map<string, SystemPermission[]>()
  for (const perm of allPermissions.value) {
    if (
      keyword &&
      !`${perm.code} ${perm.name}`.toLowerCase().includes(keyword)
    ) {
      continue
    }
    const parts = perm.code.split(':')
    const key = parts.length >= 2 ? `${parts[0]}:${parts[1]}` : '其他'
    const list = groups.get(key)
    if (list) list.push(perm)
    else groups.set(key, [perm])
  }
  return Array.from(groups.entries()).map(([key, items]) => ({ key, items }))
})

interface FlatMenuNode {
  item: MenuItem
  depth: number
}

/** 按位置（TOP / ACCOUNT / APPCENTER）分组并保留树层级缩进。 */
const groupedMenus = computed(() => {
  const keyword = menuSearch.value.trim().toLowerCase()
  const order: MenuPlacement[] = ['TOP', 'ACCOUNT', 'APPCENTER']
  const buckets = new Map<MenuPlacement, FlatMenuNode[]>()
  for (const placement of order) buckets.set(placement, [])

  const visit = (nodes: MenuItem[], depth: number) => {
    for (const node of nodes) {
      const matched =
        !keyword ||
        `${node.name} ${node.code} ${node.path ?? ''} ${node.groupName ?? ''}`
          .toLowerCase()
          .includes(keyword)
      if (matched) {
        const list = buckets.get(node.placement)
        if (list) list.push({ item: node, depth })
      }
      if (node.children?.length) visit(node.children, depth + 1)
    }
  }
  visit(menuTree.value, 0)

  return order
    .map((placement) => ({
      placement,
      label: PLACEMENT_LABELS[placement],
      nodes: buckets.get(placement) ?? [],
    }))
    .filter((group) => group.nodes.length > 0)
})

async function load(targetPage = page.value) {
  if (loading.value) return
  loading.value = true
  error.value = ''
  needsLogin.value = false
  try {
    const data = await systemRoleApi.page({
      pageNo: targetPage,
      pageSize,
      code: queryCode.value,
      name: queryName.value,
      status: queryStatus.value,
    })
    roles.value = data.list
    total.value = data.total
    page.value = targetPage
    loaded.value = true
  } catch (cause) {
    loaded.value = false
    needsLogin.value = cause instanceof ApiError && (cause.code === 401 || cause.status === 401)
    error.value = cause instanceof ApiError ? cause.message : '无法加载角色列表，请稍后重试'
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

function openEditor(role?: SystemRole) {
  selected.value = role
  form.value = {
    code: role?.code ?? '',
    name: role?.name ?? '',
    remark: role?.remark ?? '',
  }
  formError.value = ''
  const isCurrent = openPanel('sysRoleEditor')
  const initialForm = JSON.stringify(form.value)
  if (role) {
    void systemRoleApi
      .get(role.id)
      .then((fresh) => {
        if (!isCurrent() || selected.value?.id !== role.id || JSON.stringify(form.value) !== initialForm) return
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

async function saveRole() {
  if (saving.value) return
  const code = form.value.code.trim()
  const name = form.value.name.trim()
  if (!code || !name) {
    formError.value = '请填写角色编码和角色名称'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    if (selected.value) {
      await systemRoleApi.update({
        id: selected.value.id,
        code,
        name,
        remark: form.value.remark.trim() || null,
      })
      ui.toast('角色信息已更新')
    } else {
      await systemRoleApi.create({
        code,
        name,
        remark: form.value.remark.trim() || null,
      })
      ui.toast('角色已创建')
    }
    await load()
    if (panel.value === 'sysRoleEditor') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : '保存失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

function confirmStatus(role: SystemRole) {
  selected.value = role
  formError.value = ''
  openPanel('sysRoleStatus')
}

async function changeStatus() {
  const role = selected.value
  if (!role || saving.value) return
  const target = nextStatus.value
  const action = statusAction.value
  saving.value = true
  formError.value = ''
  try {
    await systemRoleApi.updateStatus(role.id, target)
    ui.toast(`角色已${action}`)
    await Promise.all([load(), menu.load(true)])
    if (panel.value === 'sysRoleStatus') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : `${action}失败，请稍后重试`
  } finally {
    saving.value = false
  }
}

function confirmDelete(role: SystemRole) {
  selected.value = role
  formError.value = ''
  openPanel('sysRoleDelete')
}

async function deleteRole() {
  const role = selected.value
  if (!role || saving.value) return
  saving.value = true
  formError.value = ''
  try {
    await systemRoleApi.delete(role.id)
    ui.toast('角色已删除')
    await Promise.all([load(), menu.load(true)])
    if (panel.value === 'sysRoleDelete') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : '删除失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

async function openAssignPermissions(role: SystemRole) {
  selected.value = role
  formError.value = ''
  permSearch.value = ''
  checkedPermissionIds.value = []
  permSelectionReady.value = false
  permPanelLoading.value = true
  const isCurrent = openPanel('sysRolePerms')
  try {
    const [permList, currentIds] = await Promise.all([
      systemPermissionApi.listAll(),
      systemPermissionApi.listRolePermissions(role.id),
    ])
    if (!isCurrent()) return
    allPermissions.value = permList
    checkedPermissionIds.value = [...currentIds]
    permSelectionReady.value = true
  } catch (cause) {
    if (!isCurrent()) return
    formError.value = cause instanceof ApiError ? cause.message : '无法加载权限数据'
  } finally {
    if (isCurrent()) permPanelLoading.value = false
  }
}

function togglePermission(id: number) {
  const idx = checkedPermissionIds.value.indexOf(id)
  if (idx >= 0) checkedPermissionIds.value.splice(idx, 1)
  else checkedPermissionIds.value.push(id)
}

function togglePermissionGroup(items: SystemPermission[]) {
  const ids = items.map((i) => i.id)
  const allSelected = ids.every((id) => checkedPermissionIds.value.includes(id))
  if (allSelected) {
    checkedPermissionIds.value = checkedPermissionIds.value.filter((id) => !ids.includes(id))
  } else {
    const merged = new Set([...checkedPermissionIds.value, ...ids])
    checkedPermissionIds.value = Array.from(merged)
  }
}

async function saveRolePermissions() {
  const role = selected.value
  if (!role || saving.value) return
  saving.value = true
  formError.value = ''
  try {
    await systemPermissionApi.assignRolePermission(role.id, checkedPermissionIds.value)
    ui.toast('角色权限已更新')
    await menu.load(true)
    if (panel.value === 'sysRolePerms') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : '保存角色权限失败'
  } finally {
    saving.value = false
  }
}

async function openAssignMenus(role: SystemRole) {
  selected.value = role
  formError.value = ''
  menuSearch.value = ''
  checkedMenuIds.value = []
  menuSelectionReady.value = false
  menuPanelLoading.value = true
  const isCurrent = openPanel('sysRoleMenus')
  try {
    const [tree, currentIds] = await Promise.all([
      systemMenuApi.tree(),
      systemMenuApi.listRoleMenus(role.id),
    ])
    if (!isCurrent()) return
    menuTree.value = tree
    checkedMenuIds.value = [...currentIds]
    menuSelectionReady.value = true
  } catch (cause) {
    if (!isCurrent()) return
    formError.value = cause instanceof ApiError ? cause.message : '无法加载菜单树'
  } finally {
    if (isCurrent()) menuPanelLoading.value = false
  }
}

function toggleMenu(id: number) {
  const idx = checkedMenuIds.value.indexOf(id)
  if (idx >= 0) checkedMenuIds.value.splice(idx, 1)
  else checkedMenuIds.value.push(id)
}

function toggleMenuGroup(nodes: FlatMenuNode[]) {
  const ids = nodes.map((n) => n.item.id)
  const allSelected = ids.every((id) => checkedMenuIds.value.includes(id))
  if (allSelected) {
    checkedMenuIds.value = checkedMenuIds.value.filter((id) => !ids.includes(id))
  } else {
    const merged = new Set([...checkedMenuIds.value, ...ids])
    checkedMenuIds.value = Array.from(merged)
  }
}

async function saveRoleMenus() {
  const role = selected.value
  if (!role || saving.value) return
  saving.value = true
  formError.value = ''
  try {
    await systemMenuApi.assignRoleMenu(role.id, checkedMenuIds.value)
    ui.toast('角色菜单已更新，导航栏已同步刷新')
    await menu.load(true)
    if (panel.value === 'sysRoleMenus') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : '保存角色菜单失败'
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
            <input v-model="queryCode" type="search" placeholder="按角色编码搜索…" aria-label="角色编码" />
          </label>
          <label class="center-search">
            <Icon name="search" :size="15" />
            <input v-model="queryName" type="search" placeholder="按角色名称搜索…" aria-label="角色名称" />
          </label>
          <select v-model="queryStatus" class="filter" aria-label="角色状态" @change="search">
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
            <Icon name="plus" :size="15" /> 新增角色
          </button>
        </div>
      </form>

      <section class="apps-panel" aria-label="系统角色列表" :aria-busy="loading">
        <div v-if="menu.permissionsLoaded && !menu.isSuperAdmin" class="sys-notice">
          <Icon name="shield" :size="15" />
          <span>当前账号非超级管理员，角色变更与授权分配仅对超级管理员开放。</span>
        </div>

        <p v-if="loading && !loaded" class="empty" role="status">正在加载系统角色…</p>
        <div v-else-if="error" class="empty sys-error-state">
          <p role="alert">{{ error }}</p>
          <button v-if="needsLogin" class="btn" @click="ui.open('login')">重新登录</button>
        </div>
        <p v-else-if="!roles.length" class="empty">暂无符合条件的角色</p>

        <div v-else class="sys-table-wrap">
          <table class="sys-table">
            <thead>
              <tr>
                <th>角色名称</th>
                <th>角色编码</th>
                <th>状态</th>
                <th>备注</th>
                <th>更新时间</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="role in roles" :key="role.id">
                <td>
                  <div class="sys-tree-name">
                    <span>{{ role.name }}</span>
                    <span v-if="isBuiltinRole(role.code)" class="sys-badge accent">内置</span>
                  </div>
                </td>
                <td><span class="sys-code">{{ role.code }}</span></td>
                <td>
                  <span class="status" :class="role.status === 'ENABLED' ? 'on' : 'off'">
                    {{ role.status === 'ENABLED' ? '已启用' : '已停用' }}
                  </span>
                </td>
                <td class="sys-wrap-cell sys-muted">{{ role.remark || '—' }}</td>
                <td class="sys-muted">{{ timeLabel(role.updateTime || role.createTime) }}</td>
                <td>
                  <div class="sys-row-actions">
                    <button
                      type="button"
                      class="btn"
                      :disabled="loading || saving"
                      @click="openAssignMenus(role)"
                    >
                      分配菜单
                    </button>
                    <button
                      type="button"
                      class="btn"
                      :disabled="loading || saving"
                      @click="openAssignPermissions(role)"
                    >
                      分配权限
                    </button>
                    <button
                      type="button"
                      class="btn"
                      :disabled="loading || saving || !canUpdate"
                      @click="openEditor(role)"
                    >
                      编辑
                    </button>
                    <button
                      type="button"
                      class="btn"
                      :disabled="loading || saving || !canUpdateStatus || isBuiltinRole(role.code)"
                      :title="isBuiltinRole(role.code) ? '内置角色不可停用' : ''"
                      @click="confirmStatus(role)"
                    >
                      {{ role.status === 'ENABLED' ? '停用' : '启用' }}
                    </button>
                    <button
                      type="button"
                      class="btn btn-danger"
                      :disabled="loading || saving || !canDelete || isBuiltinRole(role.code)"
                      :title="isBuiltinRole(role.code) ? '内置角色不可删除' : ''"
                      @click="confirmDelete(role)"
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
          <span aria-live="polite">共 {{ total }} 个角色</span>
          <nav v-if="pages > 1" class="pagination" aria-label="角色列表分页">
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
      v-if="panel === 'sysRoleEditor'"
      :title="selected ? '编辑角色' : '新增角色'"
      :busy="saving"
    >
      <form @submit.prevent="saveRole">
        <fieldset class="sys-form-grid" :disabled="saving">
          <label>
            角色编码
            <input
              v-model="form.code"
              :readonly="selectedIsBuiltin"
              required
              maxlength="64"
              placeholder="例如：content_editor"
              spellcheck="false"
            />
            <small v-if="selectedIsBuiltin">内置角色编码受保护，不可修改。</small>
          </label>
          <label>
            角色名称
            <input v-model="form.name" required maxlength="100" placeholder="例如：内容编辑" />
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
      v-if="panel === 'sysRoleStatus' && selected"
      :title="`${statusAction}角色？`"
      :busy="saving"
    >
      <p>
        确认{{ statusAction }}角色「{{ selected.name }}」（{{ selected.code }}）？
        <template v-if="nextStatus === 'DISABLED'">停用后该角色授予的权限与菜单将立即失效。</template>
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
      v-if="panel === 'sysRoleDelete' && selected"
      title="删除角色？"
      :busy="saving"
    >
      <p>确认删除角色「{{ selected.name }}」？将同时移除用户、权限及菜单绑定。</p>
      <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
      <div class="sys-panel-actions">
        <button class="btn" :disabled="saving" @click="closePanel()">取消</button>
        <button class="btn btn-danger" :disabled="saving" @click="deleteRole">
          {{ saving ? '删除中…' : '确认删除' }}
        </button>
      </div>
    </SystemPanel>

    <SystemPanel
      @back="closePanel"
      v-if="panel === 'sysRolePerms' && selected"
      :title="`分配权限 · ${selected.name}`"
      :busy="saving"
    >
      <div v-if="selectedIsSuperAdmin" class="sys-notice">
        <Icon name="shield" :size="15" />
        <span>超级管理员权限集合由后端保护，禁止改写，避免锁死平台。</span>
      </div>
      <div class="sys-toolbar">
        <label class="center-search">
          <Icon name="search" :size="15" />
          <input v-model="permSearch" type="search" placeholder="筛选权限编码或名称…" />
        </label>
        <span class="sys-muted">已选 {{ checkedPermissionIds.length }} / {{ allPermissions.length }}</span>
      </div>
      <p v-if="permPanelLoading" class="empty">正在加载权限列表…</p>
      <div v-else-if="permSelectionReady" class="sys-assign-list">
        <div v-for="group in groupedPermissions" :key="group.key" class="sys-assign-group">
          <div class="sys-assign-group-head">
            <span class="sys-code">{{ group.key }}</span>
            <button
              type="button"
              class="btn"
              style="min-height: 24px; padding: 2px 8px; font-size: 11px"
              :disabled="saving || selectedIsSuperAdmin || !canAssignPerm"
              @click="togglePermissionGroup(group.items)"
            >
              全选/反选
            </button>
          </div>
          <div class="sys-assign-items">
            <label v-for="perm in group.items" :key="perm.id" class="sys-check-card">
              <input
                type="checkbox"
                :checked="checkedPermissionIds.includes(perm.id)"
                :disabled="saving || selectedIsSuperAdmin || !canAssignPerm"
                @change="togglePermission(perm.id)"
              />
              <span class="sys-check-meta">
                <span class="sys-check-title">{{ perm.name }}</span>
                <span class="sys-check-sub">{{ perm.code }}</span>
              </span>
            </label>
          </div>
        </div>
        <p v-if="!groupedPermissions.length" class="empty">未找到匹配的权限</p>
      </div>
      <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
      <div class="sys-panel-actions">
        <button class="btn" :disabled="saving" @click="closePanel()">关闭</button>
        <button
          class="btn btn-primary"
          :disabled="saving || !permSelectionReady || selectedIsSuperAdmin || !canAssignPerm"
          @click="saveRolePermissions"
        >
          {{ saving ? '正在保存…' : '保存权限分配' }}
        </button>
      </div>
    </SystemPanel>

    <SystemPanel
      @back="closePanel"
      v-if="panel === 'sysRoleMenus' && selected"
      :title="`分配菜单 · ${selected.name}`"
      :busy="saving"
    >
      <div class="sys-toolbar">
        <label class="center-search">
          <Icon name="search" :size="15" />
          <input v-model="menuSearch" type="search" placeholder="筛选菜单名称、编码或路径…" />
        </label>
        <span class="sys-muted">已选 {{ checkedMenuIds.length }} 项</span>
      </div>
      <p v-if="menuPanelLoading" class="empty">正在加载菜单树…</p>
      <div v-else-if="menuSelectionReady" class="sys-assign-list">
        <div v-for="group in groupedMenus" :key="group.placement" class="sys-assign-group">
          <div class="sys-assign-group-head">
            <span>{{ group.label }}（{{ group.placement }}）</span>
            <button
              type="button"
              class="btn"
              style="min-height: 24px; padding: 2px 8px; font-size: 11px"
              :disabled="saving || !canAssignMenu"
              @click="toggleMenuGroup(group.nodes)"
            >
              全选/反选
            </button>
          </div>
          <div class="sys-assign-items stack">
            <label
              v-for="node in group.nodes"
              :key="node.item.id"
              class="sys-check-card"
              :style="{ marginInlineStart: `${node.depth * 20}px` }"
            >
              <input
                type="checkbox"
                :checked="checkedMenuIds.includes(node.item.id)"
                :disabled="saving || !canAssignMenu"
                @change="toggleMenu(node.item.id)"
              />
              <span class="sys-check-meta">
                <span class="sys-check-title">
                  <Icon :name="node.item.icon ?? 'box'" :size="13" />
                  {{ node.item.name }}
                  <span v-if="node.item.groupName" class="sys-badge">{{ node.item.groupName }}</span>
                  <span v-if="node.item.requiresAccount" class="sys-badge warn">需账密</span>
                  <span v-if="node.item.status === 'DISABLED'" class="sys-badge">已停用</span>
                  <span v-if="!node.item.visible" class="sys-badge">隐藏</span>
                </span>
                <span class="sys-check-sub">
                  {{ node.item.code }} · {{ node.item.path || '（目录）' }}
                  <template v-if="node.item.permissionCode"> · 权限 {{ node.item.permissionCode }}</template>
                </span>
              </span>
            </label>
          </div>
        </div>
        <p v-if="!groupedMenus.length" class="empty">未找到匹配的菜单</p>
      </div>
      <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
      <div class="sys-panel-actions">
        <button class="btn" :disabled="saving" @click="closePanel()">关闭</button>
        <button
          class="btn btn-primary"
          :disabled="saving || !menuSelectionReady || !canAssignMenu"
          @click="saveRoleMenus"
        >
          {{ saving ? '正在保存…' : '保存菜单分配' }}
        </button>
      </div>
    </SystemPanel>
  </div>
</template>

<style src="./system.scss" lang="scss"></style>
