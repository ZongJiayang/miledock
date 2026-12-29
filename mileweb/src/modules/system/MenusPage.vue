<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ApiError } from '@/api/auth'
import {
  PLACEMENT_LABELS,
  flattenMenus,
  type MenuItem,
  type MenuPlacement,
} from '@/api/menu'
import {
  PERMISSION_CODE_PATTERN,
  systemMenuApi,
  type CommonStatus,
} from '@/api/system'
import { paths as iconPaths } from '@/assets/icons'
import Icon from '@/components/Icon.vue'
import { useMenu } from '@/stores/menu'
import { useUi } from '@/stores/ui'
import MenuTreeList from './MenuTreeList.vue'
import { buildMenuBranches, type MenuBranch } from './menuTree'
import SystemPanel from './SystemPanel.vue'
import { useSystemPanel } from './useSystemPanel'

const ui = useUi()
const { panel, openPanel, closePanel } = useSystemPanel<'sysMenuEditor' | 'sysMenuStatus' | 'sysMenuDelete'>()
const menuStore = useMenu()

const tree = ref<MenuItem[]>([])
const loading = ref(false)
const loaded = ref(false)
const error = ref('')
const needsLogin = ref(false)
const saving = ref(false)
const formError = ref('')

const keyword = ref('')
const placementFilter = ref<MenuPlacement | 'ALL'>('ALL')
const collapsedIds = ref(new Set<string>())

const selected = ref<MenuItem>()
const form = ref({
  parentId: 0,
  code: '',
  name: '',
  placement: 'APPCENTER' as MenuPlacement,
  groupName: '',
  path: '',
  icon: 'box',
  permissionCode: '',
  sort: 10,
  requiresAccount: false,
  visible: true,
  remark: '',
})

const canCreate = computed(() => menuStore.canWrite('system:menu:create', true))
const canUpdate = computed(() => menuStore.canWrite('system:menu:update', true))
const canDelete = computed(() => menuStore.canWrite('system:menu:delete', true))
const canUpdateStatus = computed(() => menuStore.canWrite('system:menu:update-status', true))

const iconChoices = Object.keys(iconPaths).filter((name) =>
  [
    'grid',
    'box',
    'compass',
    'user',
    'gear',
    'layers',
    'shield',
    'menu',
    'folder',
    'edit',
    'heart',
    'clock',
    'sparkles',
    'chart',
    'activity',
    'code',
    'list',
  ].includes(name),
)

const allFlat = computed(() => flattenMenus(tree.value))

const counts = computed(() => {
  const flat = allFlat.value
  return {
    ALL: flat.length,
    TOP: flat.filter((m) => m.placement === 'TOP').length,
    ACCOUNT: flat.filter((m) => m.placement === 'ACCOUNT').length,
    APPCENTER: flat.filter((m) => m.placement === 'APPCENTER').length,
    ENABLED: flat.filter((m) => m.status === 'ENABLED').length,
  }
})

const branches = computed(() => buildMenuBranches(tree.value, placementFilter.value, keyword.value))

/** 分组目录不计入菜单数量，折叠时仅统计当前可见节点。 */
function countVisible(nodes: MenuBranch[]): number {
  return nodes.reduce((count, node) => {
    return count + Number(!!node.item) + (collapsedIds.value.has(node.key) ? 0 : countVisible(node.children))
  }, 0)
}

const visibleCount = computed(() => countVisible(branches.value))

/** 收集目标菜单的所有子孙 ID，编辑时禁止把父菜单选为自身或后代。 */
function collectDescendantIds(targetId: number): Set<number> {
  const excluded = new Set<number>([targetId])
  const walk = (nodes: MenuItem[], inside: boolean) => {
    for (const node of nodes) {
      const nowInside = inside || node.id === targetId
      if (nowInside) excluded.add(node.id)
      if (node.children?.length) walk(node.children, nowInside)
    }
  }
  walk(tree.value, false)
  return excluded
}

const parentOptions = computed(() => {
  const excluded = selected.value ? collectDescendantIds(selected.value.id) : new Set<number>()
  const options: { id: number; label: string }[] = [{ id: 0, label: '根目录（无父菜单）' }]
  const visit = (nodes: MenuItem[], depth: number) => {
    for (const node of nodes) {
      if (excluded.has(node.id)) continue
      const prefix = depth > 0 ? `${'　'.repeat(depth)}└ ` : ''
      options.push({
        id: node.id,
        label: `${prefix}${node.name}（${PLACEMENT_LABELS[node.placement]} · ${node.code}）`,
      })
      if (node.children?.length) visit(node.children, depth + 1)
    }
  }
  visit(tree.value, 0)
  return options
})

const nextStatus = computed<CommonStatus>(() =>
  selected.value?.status === 'ENABLED' ? 'DISABLED' : 'ENABLED',
)
const statusAction = computed(() => (nextStatus.value === 'ENABLED' ? '启用' : '停用'))

function toggleCollapse(id: string) {
  const next = new Set(collapsedIds.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  collapsedIds.value = next
}

function expandAll() {
  collapsedIds.value = new Set()
}

function collapseAll() {
  const keys = new Set<string>()
  function collect(nodes: MenuBranch[]) {
    for (const node of nodes) {
      if (!node.children.length) continue
      keys.add(node.key)
      collect(node.children)
    }
  }
  collect(branches.value)
  collapsedIds.value = keys
}

// 切换筛选时展开命中路径，之后可继续手动折叠。
watch([keyword, placementFilter], expandAll)

async function load() {
  if (loading.value) return
  loading.value = true
  error.value = ''
  needsLogin.value = false
  try {
    tree.value = await systemMenuApi.tree()
    loaded.value = true
  } catch (cause) {
    loaded.value = false
    needsLogin.value = cause instanceof ApiError && (cause.code === 401 || cause.status === 401)
    error.value = cause instanceof ApiError ? cause.message : '无法加载菜单树，请稍后重试'
  } finally {
    loading.value = false
  }
}

function openCreate(parent?: MenuItem) {
  selected.value = undefined
  form.value = {
    parentId: parent?.id ?? 0,
    code: '',
    name: '',
    placement: parent?.placement ?? (placementFilter.value === 'ALL' ? 'APPCENTER' : placementFilter.value),
    groupName: parent?.groupName ?? '',
    path: '',
    icon: 'box',
    permissionCode: '',
    sort: 10,
    requiresAccount: parent?.requiresAccount ?? false,
    visible: true,
    remark: '',
  }
  formError.value = ''
  openPanel('sysMenuEditor')
}

function openEdit(item: MenuItem) {
  selected.value = item
  form.value = {
    parentId: item.parentId ?? 0,
    code: item.code,
    name: item.name,
    placement: item.placement,
    groupName: item.groupName ?? '',
    path: item.path ?? '',
    icon: item.icon ?? '',
    permissionCode: item.permissionCode ?? '',
    sort: item.sort ?? 0,
    requiresAccount: !!item.requiresAccount,
    visible: item.visible !== false,
    remark: item.remark ?? '',
  }
  formError.value = ''
  const isCurrent = openPanel('sysMenuEditor')
  const initialForm = JSON.stringify(form.value)
  void systemMenuApi
    .get(item.id)
    .then((fresh) => {
      if (!isCurrent() || selected.value?.id !== item.id || JSON.stringify(form.value) !== initialForm) return
      selected.value = fresh
      form.value = {
        parentId: fresh.parentId ?? 0,
        code: fresh.code,
        name: fresh.name,
        placement: fresh.placement,
        groupName: fresh.groupName ?? '',
        path: fresh.path ?? '',
        icon: fresh.icon ?? '',
        permissionCode: fresh.permissionCode ?? '',
        sort: fresh.sort ?? 0,
        requiresAccount: !!fresh.requiresAccount,
        visible: fresh.visible !== false,
        remark: fresh.remark ?? '',
      }
    })
    .catch(() => {
      // 详情刷新失败时保留列表行数据。
    })
}

async function saveMenu() {
  if (saving.value) return
  const code = form.value.code.trim()
  const name = form.value.name.trim()
  const permissionCode = form.value.permissionCode.trim()
  if (!code || !name) {
    formError.value = '请填写菜单编码和菜单名称'
    return
  }
  if (permissionCode && !PERMISSION_CODE_PATTERN.test(permissionCode)) {
    formError.value = '权限编码格式须为 模块:资源:操作（小写字母、数字和连字符）'
    return
  }
  const sort = Number(form.value.sort)
  if (!Number.isInteger(sort) || sort < 0) {
    formError.value = '排序须为大于或等于 0 的整数'
    return
  }

  const payload = {
    parentId: Number(form.value.parentId) || 0,
    code,
    name,
    placement: form.value.placement,
    groupName: form.value.groupName.trim() || null,
    path: form.value.path.trim() || null,
    icon: form.value.icon.trim() || null,
    permissionCode: permissionCode || null,
    sort,
    requiresAccount: form.value.requiresAccount,
    visible: form.value.visible,
    remark: form.value.remark.trim() || null,
  }

  saving.value = true
  formError.value = ''
  try {
    if (selected.value) {
      await systemMenuApi.update({ id: selected.value.id, ...payload })
      ui.toast('菜单已更新，导航栏已同步刷新')
    } else {
      await systemMenuApi.create(payload)
      ui.toast('菜单已创建（请在角色管理中为角色授权后生效）')
    }
    await Promise.all([load(), menuStore.load(true)])
    if (panel.value === 'sysMenuEditor') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : '保存失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

function confirmStatus(item: MenuItem) {
  selected.value = item
  formError.value = ''
  openPanel('sysMenuStatus')
}

async function changeStatus() {
  const item = selected.value
  if (!item || saving.value) return
  const target = nextStatus.value
  const action = statusAction.value
  saving.value = true
  formError.value = ''
  try {
    await systemMenuApi.updateStatus(item.id, target)
    ui.toast(`菜单已${action}，导航栏已同步刷新`)
    await Promise.all([load(), menuStore.load(true)])
    if (panel.value === 'sysMenuStatus') closePanel()
  } catch (cause) {
    formError.value = cause instanceof ApiError ? cause.message : `${action}失败，请稍后重试`
  } finally {
    saving.value = false
  }
}

function confirmDelete(item: MenuItem) {
  selected.value = item
  formError.value = ''
  openPanel('sysMenuDelete')
}

async function deleteMenu() {
  const item = selected.value
  if (!item || saving.value) return
  saving.value = true
  formError.value = ''
  try {
    await systemMenuApi.delete(item.id)
    ui.toast('菜单已删除，导航栏已同步刷新')
    await Promise.all([load(), menuStore.load(true)])
    if (panel.value === 'sysMenuDelete') closePanel()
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
      <div class="bar-row">
        <div class="bar-filters">
          <label class="center-search">
            <Icon name="search" :size="15" />
            <input
              v-model="keyword"
              type="search"
              placeholder="搜索菜单名称、编码、路径或权限…"
              aria-label="搜索菜单"
            />
          </label>
          <select v-model="placementFilter" class="filter" aria-label="展示位置筛选">
            <option value="ALL">全部位置</option>
            <option value="TOP">顶部导航（TOP）</option>
            <option value="ACCOUNT">账号菜单（ACCOUNT）</option>
            <option value="APPCENTER">应用中心侧栏（APPCENTER）</option>
          </select>
          <button
            v-if="keyword || placementFilter !== 'ALL'"
            type="button"
            class="btn"
            @click="keyword = ''; placementFilter = 'ALL'"
          >
            重置
          </button>
        </div>
        <div class="bar-actions">
          <button type="button" class="btn" :disabled="!loaded" @click="expandAll">展开</button>
          <button type="button" class="btn" :disabled="!loaded" @click="collapseAll">折叠</button>
          <button type="button" class="btn" :disabled="loading || saving" @click="load()">刷新</button>
          <button
            type="button"
            class="btn btn-primary"
            :disabled="!loaded || loading || saving || !canCreate"
            @click="openCreate()"
          >
            <Icon name="plus" :size="15" /> 新增菜单
          </button>
        </div>
      </div>

      <section class="apps-panel" aria-label="全站菜单树" :aria-busy="loading">
        <div v-if="menuStore.permissionsLoaded && !menuStore.isSuperAdmin" class="sys-notice">
          <Icon name="shield" :size="15" />
          <span>当前账号非超级管理员，菜单配置增改启停与删除仅对超级管理员开放。</span>
        </div>

        <div class="sys-stats-bar">
          <button
            type="button"
            class="sys-stat-pill"
            :class="{ active: placementFilter === 'ALL' }"
            @click="placementFilter = 'ALL'"
          >
            全部 <strong>{{ counts.ALL }}</strong>
          </button>
          <button
            type="button"
            class="sys-stat-pill"
            :class="{ active: placementFilter === 'TOP' }"
            @click="placementFilter = 'TOP'"
          >
            顶部导航 <strong>{{ counts.TOP }}</strong>
          </button>
          <button
            type="button"
            class="sys-stat-pill"
            :class="{ active: placementFilter === 'ACCOUNT' }"
            @click="placementFilter = 'ACCOUNT'"
          >
            账号菜单 <strong>{{ counts.ACCOUNT }}</strong>
          </button>
          <button
            type="button"
            class="sys-stat-pill"
            :class="{ active: placementFilter === 'APPCENTER' }"
            @click="placementFilter = 'APPCENTER'"
          >
            应用中心侧栏 <strong>{{ counts.APPCENTER }}</strong>
          </button>
          <span class="sys-stat-pill" style="cursor: default">
            已启用 <strong>{{ counts.ENABLED }}</strong>
          </span>
        </div>

        <p v-if="loading && !loaded" class="empty" role="status">正在加载菜单树…</p>
        <div v-else-if="error" class="empty sys-error-state">
          <p role="alert">{{ error }}</p>
          <button v-if="needsLogin" class="btn" @click="ui.open('login')">重新登录</button>
        </div>
        <p v-else-if="!branches.length" class="empty">暂无匹配的菜单项</p>

        <MenuTreeList
          v-else
          :nodes="branches"
          :collapsed="collapsedIds"
          @toggle="toggleCollapse"
        >
          <template #default="{ item }">
            <div class="sys-menu-description">
              <div class="sys-tree-name">
                <span class="sys-tree-icon">
                  <Icon :name="item.icon ?? (item.path ? 'box' : 'folder')" :size="15" />
                </span>
                <span>{{ item.name }}</span>
              </div>
              <div class="sys-badges sys-menu-details">
                <code class="sys-code">{{ item.code }}</code>
                <code v-if="item.path" class="sys-code">{{ item.path }}</code>
                <span v-else class="sys-muted">目录</span>
                <span class="sys-muted">排序 {{ item.sort }}</span>
              </div>
            </div>
            <div class="sys-menu-access sys-badges">
              <code v-if="item.permissionCode" class="sys-code">{{ item.permissionCode }}</code>
              <span v-if="item.requiresAccount" class="sys-badge warn">需账密</span>
              <span v-if="!item.visible" class="sys-badge">隐藏</span>
              <span v-else-if="!item.permissionCode && !item.requiresAccount" class="sys-muted">公开</span>
              <span class="status" :class="item.status === 'ENABLED' ? 'on' : 'off'">
                {{ item.status === 'ENABLED' ? '已启用' : '已停用' }}
              </span>
            </div>
            <div class="sys-row-actions">
              <button
                type="button"
                class="btn"
                :disabled="loading || saving || !canCreate"
                @click="openCreate(item)"
              >
                新增子项
              </button>
              <button
                type="button"
                class="btn"
                :disabled="loading || saving || !canUpdate"
                @click="openEdit(item)"
              >
                编辑
              </button>
              <button
                type="button"
                class="btn"
                :disabled="loading || saving || !canUpdateStatus"
                @click="confirmStatus(item)"
              >
                {{ item.status === 'ENABLED' ? '停用' : '启用' }}
              </button>
              <button
                type="button"
                class="btn btn-danger"
                :disabled="loading || saving || !canDelete || !!item.children?.length"
                :title="item.children?.length ? '存在子菜单，请先移除子节点' : ''"
                @click="confirmDelete(item)"
              >
                删除
              </button>
            </div>
          </template>
        </MenuTreeList>

        <div v-if="loaded" class="app-footer">
          <span aria-live="polite">
            当前显示 {{ visibleCount }} 项 / 共 {{ counts.ALL }} 项菜单
          </span>
          <span class="sys-muted">修改菜单后将自动刷新当前账号导航</span>
        </div>
      </section>
    </div>

    <SystemPanel
      @back="closePanel"
      v-if="panel === 'sysMenuEditor'"
      :title="selected ? '编辑菜单' : '新增菜单'"
      :busy="saving"
    >
      <form @submit.prevent="saveMenu">
        <fieldset class="sys-form-grid" :disabled="saving">
          <label class="sys-span-2">
            上级菜单
            <select v-model.number="form.parentId">
              <option v-for="option in parentOptions" :key="option.id" :value="option.id">
                {{ option.label }}
              </option>
            </select>
          </label>
          <label>
            菜单名称
            <input v-model="form.name" required maxlength="100" placeholder="例如：数据看板" />
          </label>
          <label>
            菜单编码
            <input
              v-model="form.code"
              required
              maxlength="64"
              placeholder="例如：center-dashboard"
              spellcheck="false"
            />
          </label>
          <label>
            展示位置
            <select v-model="form.placement">
              <option value="TOP">顶部导航（TOP）</option>
              <option value="ACCOUNT">账号菜单（ACCOUNT）</option>
              <option value="APPCENTER">应用中心侧栏（APPCENTER）</option>
            </select>
          </label>
          <label>
            分组名称
            <input
              v-model="form.groupName"
              maxlength="64"
              placeholder="应用中心侧栏分组，如：系统管理"
            />
          </label>
          <label>
            路由路径
            <input
              v-model="form.path"
              maxlength="255"
              placeholder="例如：/systemUsers，留空为目录"
              spellcheck="false"
            />
          </label>
          <label>
            同级排序
            <input v-model.number="form.sort" type="number" min="0" required />
          </label>
          <label class="sys-span-2">
            关联权限编码
            <input
              v-model="form.permissionCode"
              maxlength="128"
              placeholder="选填，例如：system:user:query"
              spellcheck="false"
            />
            <small>用于标识该菜单关联的访问权限；实际可见性由“角色管理 → 分配菜单”控制。</small>
          </label>
          <div class="sys-span-2">
            <label>
              菜单图标
              <input v-model="form.icon" maxlength="64" placeholder="图标名称，如：gear" />
            </label>
            <div class="sys-icon-picker">
              <button
                v-for="name in iconChoices"
                :key="name"
                type="button"
                class="sys-icon-chip"
                :class="{ active: form.icon === name }"
                @click="form.icon = name"
              >
                <Icon :name="name" :size="13" />
                <span>{{ name }}</span>
              </button>
            </div>
          </div>
          <div class="sys-span-2 sys-checkbox-row">
            <label class="sys-checkbox-label">
              <input v-model="form.requiresAccount" type="checkbox" />
              <span>仅账密账号可见</span>
            </label>
            <label class="sys-checkbox-label">
              <input v-model="form.visible" type="checkbox" />
              <span>在用户端展示</span>
            </label>
          </div>
          <label class="sys-span-2">
            备注
            <textarea v-model="form.remark" rows="2" maxlength="500" placeholder="选填" />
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
      v-if="panel === 'sysMenuStatus' && selected"
      :title="`${statusAction}菜单？`"
      :busy="saving"
    >
      <p>
        确认{{ statusAction }}菜单「{{ selected.name }}」（{{ selected.code }}）？
        <template v-if="nextStatus === 'DISABLED' && selected.children?.length">
          停用父菜单后，其整个子树将不会在用户端下发。
        </template>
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
      v-if="panel === 'sysMenuDelete' && selected"
      title="删除菜单？"
      :busy="saving"
    >
      <p>确认删除菜单「{{ selected.name }}」（{{ selected.code }}）？将同时清理角色菜单绑定。</p>
      <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
      <div class="sys-panel-actions">
        <button class="btn" :disabled="saving" @click="closePanel()">取消</button>
        <button class="btn btn-danger" :disabled="saving" @click="deleteMenu">
          {{ saving ? '删除中…' : '确认删除' }}
        </button>
      </div>
    </SystemPanel>
  </div>
</template>

<style src="./system.scss" lang="scss"></style>
