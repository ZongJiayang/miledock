<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import { useUi } from '@/stores/ui'
import { useWorkspace } from '@/stores/workspace'
import DesktopBookmarks from './DesktopBookmarks.vue'

// 个人空间弹窗固定高度：顶部组件库 / 应用库 / 自定义书签页签，切页只滚动内容区，不改变框高。
type Tab = 'widgets' | 'apps' | 'bookmarks'
type AppScope = 'mine' | 'all'
const tabs: { id: Tab; label: string; icon: string; en: string }[] = [
  { id: 'widgets', label: '组件库', icon: 'grid', en: 'Widgets' },
  { id: 'apps', label: '应用库', icon: 'layers', en: 'Apps' },
  { id: 'bookmarks', label: '自定义书签', icon: 'compass', en: '' },
]
const store = useWorkspace()
const ui = useUi()
const router = useRouter()
const dialog = ref<HTMLDialogElement>()
const panel = ref<HTMLDivElement>()
const tab = ref<Tab>('bookmarks')
const appScope = ref<AppScope>('mine')
type WidgetScope = 'all' | 'added' | 'todo'
// 组件库 / 应用库共用搜索与分类筛选，切页签时重置，避免旧筛选带到另一库。
const catalogQuery = ref('')
const catalogCat = ref(-1)
const widgetScope = ref<WidgetScope>('all')
const tileColors = ['#3b82c4', '#e0664f', '#3d9b78', '#d9943a', '#c2517d', '#2d6b55']
const editingToolId = ref(-1)

// 组件库收录内置工具组件；应用库在「我的应用 / 全部应用」之间切换查看范围。
const widgetApps = computed(() => store.apps.filter((a) => !a.deleted && a.type === 'builtin'))
const myApps = computed(() => store.apps.filter((a) => a.mine && !a.deleted))
const allApps = computed(() => store.apps.filter((a) => !a.deleted))
const visibleApps = computed(() => (appScope.value === 'mine' ? myApps.value : allApps.value))
function matchesCatalog(app: (typeof store.apps)[number]) {
  const key = catalogQuery.value.trim().toLowerCase()
  const hit = !key || [app.name, app.desc, store.cats[app.cat]].join(' ').toLowerCase().includes(key)
  return hit && (catalogCat.value < 0 || app.cat === catalogCat.value)
}
const filteredWidgets = computed(() =>
  widgetApps.value.filter(
    (a) => matchesCatalog(a) && (widgetScope.value === 'all' || (widgetScope.value === 'added') === a.owned),
  ),
)
const filteredApps = computed(() => visibleApps.value.filter(matchesCatalog))
function catCount(list: (typeof store.apps)[number][], cat: number) {
  return list.filter((a) => a.cat === cat).length
}
const widgetCats = computed(() => store.cats.map((name, i) => ({ name, i })).filter((c) => catCount(widgetApps.value, c.i) > 0))
const appCats = computed(() => store.cats.map((name, i) => ({ name, i })).filter((c) => catCount(visibleApps.value, c.i) > 0))
function tileColor(app: (typeof store.apps)[number]) {
  return tileColors[Math.abs(app.cat) % tileColors.length]
}
function gotoCatalog() {
  ui.close()
  void router.push('/appcenter')
}
function switchTab(next: Tab) {
  tab.value = next
  catalogQuery.value = ''
  catalogCat.value = -1
  panel.value?.scrollTo({ top: 0 })
}
onMounted(() => {
  const tool = ui.editToolId >= 0 ? store.apps[ui.editToolId] : undefined
  if (tool && !tool.deleted) {
    editingToolId.value = tool.id
    if (tool.type === 'builtin') {
      tab.value = 'widgets'
    } else {
      tab.value = 'apps'
      appScope.value = tool.mine ? 'mine' : 'all'
    }
  }
  dialog.value?.showModal()
  if (editingToolId.value >= 0) {
    void nextTick(() => panel.value?.querySelector('.app-row.current')?.scrollIntoView({ block: 'nearest' }))
  }
})
onBeforeUnmount(() => dialog.value?.close())
</script>

<template>
  <dialog
    ref="dialog"
    class="custom-icon-dialog add-icon-single-body"
    aria-label="自定义图标"
    @cancel.prevent="ui.close"
    @click.self="ui.close"
  >
    <div class="icon-dialog-body">
      <div class="dialog-top">
        <nav class="icon-cats" aria-label="图标分类">
        <button
          v-for="item in tabs"
          :key="item.id"
          type="button"
          :class="{ active: tab === item.id }"
          :aria-pressed="tab === item.id"
          @click="switchTab(item.id)"
        >
          <Icon :name="item.icon" :size="16" />
          <span>{{ item.label }}<small v-if="item.en"> ({{ item.en }})</small></span>
        </button>
        </nav>
        <button type="button" class="icon-close" aria-label="关闭" @click="ui.close">
          <Icon name="x" :size="15" />
        </button>
      </div>

      <div ref="panel" class="icon-panel" :class="{ 'bookmark-panel': tab === 'bookmarks' }">
        <DesktopBookmarks v-show="tab === 'bookmarks'" :active="tab === 'bookmarks'" />

        <!-- 组件库：参考网址导航的玻璃卡片样式，左侧范围导航 + 顶部搜索/分类 + 卡片网格 -->
        <template v-if="tab === 'widgets'">
          <div class="catalog-layout">
            <aside class="catalog-side" aria-label="组件范围">
              <h3>组件库</h3>
              <button type="button" :aria-pressed="widgetScope === 'all'" @click="widgetScope = 'all'">
                <Icon name="grid" :size="15" /> 全部组件 <b>{{ widgetApps.length }}</b>
              </button>
              <button type="button" :aria-pressed="widgetScope === 'added'" @click="widgetScope = 'added'">
                <Icon name="layers" :size="15" /> 已在桌面 <b>{{ widgetApps.filter((a) => a.owned).length }}</b>
              </button>
              <button type="button" :aria-pressed="widgetScope === 'todo'" @click="widgetScope = 'todo'">
                <Icon name="plus" :size="15" /> 未添加 <b>{{ widgetApps.filter((a) => !a.owned).length }}</b>
              </button>
              <button type="button" class="catalog-side-foot" @click="gotoCatalog">
                <Icon name="external" :size="14" /> 前往应用库
              </button>
            </aside>
            <div class="catalog-main">
              <div class="catalog-tools">
                <label class="catalog-search">
                  <Icon name="search" :size="14" />
                  <input v-model="catalogQuery" type="search" placeholder="输入并搜索" aria-label="搜索组件" />
                </label>
                <span class="catalog-count">共 {{ filteredWidgets.length }} 个组件</span>
              </div>
              <div class="catalog-chips" role="group" aria-label="组件分类">
                <button type="button" :aria-pressed="catalogCat < 0" @click="catalogCat = -1">全部</button>
                <button
                  v-for="cat in widgetCats"
                  :key="cat.i"
                  type="button"
                  :aria-pressed="catalogCat === cat.i"
                  @click="catalogCat = cat.i"
                >
                  {{ cat.name }}
                </button>
              </div>
              <p v-if="!filteredWidgets.length" class="app-empty">
                {{ widgetApps.length ? '没有匹配的组件，换个关键词或分类试试。' : '组件库暂无可用组件。' }}
              </p>
              <div v-else class="catalog-grid">
                <article
                  v-for="app in filteredWidgets"
                  :key="app.id"
                  class="app-row app-card"
                  :class="{ current: editingToolId === app.id }"
                  :data-tool-id="app.id"
                >
                  <span class="app-badge app-card-icon" :style="{ background: tileColor(app) }">
                    <Icon :name="app.icon" :size="20" />
                  </span>
                  <span class="app-info app-card-info"><b>{{ app.name }}</b><small>{{ app.desc }}</small></span>
                  <Icon name="external" :size="13" class="card-link-icon" />
                  <button
                    type="button"
                    class="row-btn card-add"
                    :class="{ added: app.owned }"
                    :title="app.owned ? '点击移除出桌面' : '添加到桌面'"
                    @click="app.owned ? store.removeFromDesk(app.id) : store.addToDesk(app.id)"
                  >
                    {{ app.owned ? '已在桌面' : '添加' }}
                  </button>
                </article>
              </div>
            </div>
          </div>
        </template>

        <template v-else-if="tab === 'apps'">
          <div class="catalog-layout">
            <aside class="catalog-side" aria-label="应用范围">
              <h3>应用库</h3>
              <button type="button" :aria-pressed="appScope === 'mine'" @click="appScope = 'mine'; catalogCat = -1">
                <Icon name="user" :size="15" /> 我的应用 <b>{{ myApps.length }}</b>
              </button>
              <button type="button" :aria-pressed="appScope === 'all'" @click="appScope = 'all'; catalogCat = -1">
                <Icon name="layers" :size="15" /> 全部应用 <b>{{ allApps.length }}</b>
              </button>
              <button type="button" class="catalog-side-foot" @click="gotoCatalog">
                <Icon name="external" :size="14" /> {{ appScope === 'mine' ? '前往应用中心创建' : '前往应用库浏览' }}
              </button>
            </aside>
            <div class="catalog-main">
              <div class="catalog-tools">
                <label class="catalog-search">
                  <Icon name="search" :size="14" />
                  <input v-model="catalogQuery" type="search" placeholder="输入并搜索" aria-label="搜索应用" />
                </label>
                <span class="catalog-count">共 {{ filteredApps.length }} 个应用</span>
              </div>
              <div class="catalog-chips" role="group" aria-label="应用分类">
                <button type="button" :aria-pressed="catalogCat < 0" @click="catalogCat = -1">全部</button>
                <button
                  v-for="cat in appCats"
                  :key="cat.i"
                  type="button"
                  :aria-pressed="catalogCat === cat.i"
                  @click="catalogCat = cat.i"
                >
                  {{ cat.name }}
                </button>
              </div>
              <p v-if="!filteredApps.length" class="app-empty">
                {{ appScope === 'mine' ? '还没有自建应用，可前往应用中心创建。' : '应用库暂无应用。' }}
              </p>
              <div v-else class="catalog-grid">
                <article
                  v-for="app in filteredApps"
                  :key="app.id"
                  class="app-row app-card"
                  :class="{ current: editingToolId === app.id }"
                  :data-tool-id="app.id"
                >
                  <span class="app-badge app-card-icon" :style="{ background: tileColor(app) }">
                    <Icon :name="app.icon" :size="20" />
                  </span>
                  <span class="app-info app-card-info"><b>{{ app.name }}</b><small>{{ app.desc }}</small></span>
                  <Icon name="external" :size="13" class="card-link-icon" />
                  <button
                    type="button"
                    class="row-btn card-add"
                    :class="{ added: app.owned }"
                    :title="app.owned ? '点击移除出桌面' : '添加到桌面'"
                    @click="app.owned ? store.removeFromDesk(app.id) : store.addToDesk(app.id)"
                  >
                    {{ app.owned ? '已在桌面' : '添加' }}
                  </button>
                </article>
              </div>
            </div>
          </div>
        </template>
      </div>
    </div>
  </dialog>
</template>

<style scoped lang="scss">
.custom-icon-dialog {
  width: min(880px, calc(100% - 32px));
  max-width: none;
  height: min(600px, calc(100dvh - 32px));
  max-height: calc(100dvh - 32px);
  padding: 0;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-dialog-radius);
  background: var(--ui-dialog);
  color: var(--ui-ink);
  font-size: 13px;
  box-shadow: var(--ui-dialog-shadow);
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);

  --icon-dialog-surface: var(--ui-dialog);
  --icon-dialog-panel: var(--ui-field);
  --icon-dialog-strong: var(--ui-control);
  --icon-dialog-ink: var(--ui-ink);
  --icon-dialog-muted: var(--ui-muted);
  --icon-dialog-border: var(--ui-border);
  --icon-dialog-accent: var(--ui-accent);
  --icon-dialog-accent-ink: var(--ui-on-action);
  --icon-dialog-tint: var(--ui-selection);
}
.custom-icon-dialog.add-icon-single-body[open] {
  grid-template-rows: minmax(0, 1fr);
}
.custom-icon-dialog::backdrop {
  background: var(--ui-backdrop);
  backdrop-filter: blur(6px);
  -webkit-backdrop-filter: blur(8px);
}
.dialog-top {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 14px 14px 0 20px;
}
.icon-close {
  flex: none;
  width: 30px;
  height: 30px;
  padding: 0;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-control-radius);
  background: var(--ui-control);
  color: var(--ui-muted);
}
.icon-close:hover {
  border-color: var(--ui-focus);
  background: var(--ui-control-hover);
  color: var(--ui-accent);
}
.icon-dialog-body {
  display: grid;
  grid-template-rows: auto minmax(0, 1fr);
  min-height: 0;
  height: 100%;
}
.icon-cats {
  display: flex;
  flex: 1;
  min-width: 0;
  gap: 4px;
  margin: 0;
  padding: 3px;
  border-radius: 10px;
  background: rgb(255 255 255 / 8%);
  button {
    flex: 1;
    position: relative;
    justify-content: center;
    gap: 8px;
    min-height: 34px;
    padding: 7px 10px;
    border-radius: 7px;
    color: rgb(241 245 249 / 72%);
    font-size: 13px;
    text-align: center;
    white-space: normal;
  }
  small { opacity: .55; font-size: 11px; }
  button:hover {
    background: rgb(255 255 255 / 8%);
    color: #fff;
  }
  button.active {
    background: rgb(255 255 255 / 12%);
    color: #fff;
    font-weight: 600;
  }
  button.active::before { display: none; }
}
.icon-panel {
  display: grid;
  align-content: start;
  gap: 12px;
  min-height: 0;
  height: 100%;
  padding: 14px 20px 16px;
  overflow-y: auto;
  overscroll-behavior: contain;
  border-top: 1px solid rgb(255 255 255 / 10%);
}
// 书签内部固定标题和提交区，外层只负责应用库和组件库滚动。
.custom-icon-dialog .icon-panel.bookmark-panel {
  display: block;
  min-height: 0;
  padding: 0;
  overflow: hidden;
}
.icon-card {
  display: grid;
  gap: 8px;
  padding: 14px 16px;
  border: 1px solid rgb(255 255 255 / 12%);
  border-radius: 12px;
  background: rgb(255 255 255 / 7%);
}
.custom-icon-dialog :focus-visible {
  outline: 2px solid var(--ui-focus);
  outline-offset: 1px;
}
.app-empty {
  padding: 18px 12px;
  border: 1px dashed rgb(255 255 255 / 18%);
  border-radius: 12px;
  color: rgb(241 245 249 / 62%);
  font-size: 12px;
  text-align: center;
}
.app-list {
  display: grid;
  gap: 7px;
  scrollbar-width: thin;
}
.app-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  border: 1px solid rgb(255 255 255 / 10%);
  border-radius: 10px;
  background: rgb(12 18 20 / 30%);
}
.app-row.current {
  border-color: var(--icon-dialog-accent);
  background: var(--icon-dialog-tint);
}
.app-badge {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  flex: none;
  border-radius: 9px;
  background: var(--icon-dialog-tint);
  color: var(--icon-dialog-accent);
}
.app-info {
  display: grid;
  flex: 1;
  min-width: 0;
  gap: 2px;
  b {
    font-size: 13px;
    font-weight: 600;
  }
  small {
    overflow: hidden;
    color: var(--icon-dialog-muted);
    font-size: 11px;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}
.row-btn {
  flex: none;
  min-height: 30px;
  padding: 5px 12px;
  border: 1px solid transparent;
  border-radius: var(--ui-control-radius);
  background: var(--icon-dialog-accent);
  color: var(--icon-dialog-accent-ink);
  font-size: 12px;
}
.row-btn:hover:not(.added) {
  background: var(--ui-action-hover);
}
.row-btn.added {
  border-color: var(--icon-dialog-border);
  background: var(--icon-dialog-strong);
  color: var(--icon-dialog-muted);
}
.row-btn.added:hover {
  border-color: var(--icon-dialog-accent);
  color: var(--icon-dialog-accent);
}

.catalog-layout {
  display: grid;
  grid-template-columns: 132px minmax(0, 1fr);
  gap: 14px;
  align-items: start;
  min-width: 0;
}
.catalog-side {
  position: sticky;
  top: 0;
  display: grid;
  gap: 4px;
  align-content: start;
  min-width: 0;
  h3 { margin: 2px 8px 8px; font-size: 13px; font-weight: 650; }
  button {
    display: flex;
    align-items: center;
    gap: 7px;
    min-height: 32px;
    padding: 6px 9px;
    border-radius: 8px;
    color: rgb(219 227 223 / 82%);
    font-size: 12px;
    text-align: left;
  }
  button:hover { background: rgb(255 255 255 / 8%); color: #fff; }
  button[aria-pressed='true'] {
    background: var(--icon-dialog-tint);
    color: var(--icon-dialog-accent);
    box-shadow: inset 2px 0 0 var(--icon-dialog-accent);
    font-weight: 600;
  }
  b { margin-inline-start: auto; opacity: .65; font-size: 11px; font-weight: 500; }
  .catalog-side-foot { margin-top: 14px; color: rgb(219 227 223 / 60%); font-size: 11px; }
}
.catalog-main { display: grid; gap: 10px; align-content: start; min-width: 0; }
.catalog-tools { display: flex; align-items: center; gap: 10px; min-width: 0; }
.catalog-search {
  display: flex;
  align-items: center;
  gap: 7px;
  flex: 1;
  min-width: 0;
  height: 32px;
  padding: 0 11px;
  border: 1px solid rgb(255 255 255 / 16%);
  border-radius: 999px;
  background: rgb(255 255 255 / 8%);
  color: rgb(219 227 223 / 65%);
  input {
    flex: 1;
    min-width: 0;
    height: 100%;
    margin: 0;
    padding: 0;
    border: 0;
    background: transparent;
    color: #fafcfb;
    font-size: 12px;
  }
  input::placeholder { color: rgb(219 227 223 / 45%); }
  &:focus-within {
    border-color: var(--icon-dialog-accent);
  }
}
.catalog-count { flex: none; color: rgb(219 227 223 / 55%); font-size: 11px; white-space: nowrap; }
.catalog-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  button {
    min-height: 26px;
    padding: 4px 11px;
    border: 1px solid rgb(255 255 255 / 14%);
    border-radius: 999px;
    background: rgb(255 255 255 / 7%);
    color: rgb(219 227 223 / 78%);
    font-size: 11px;
  }
  button:hover { background: rgb(255 255 255 / 13%); color: #fff; }
  button[aria-pressed='true'] {
    border-color: var(--icon-dialog-accent);
    background: var(--icon-dialog-tint);
    color: var(--icon-dialog-accent);
    font-weight: 600;
  }
}
.catalog-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}
.app-card {
  position: relative;
  display: grid;
  grid-template-columns: 44px minmax(0, 1fr);
  column-gap: 10px;
  align-items: start;
  min-width: 0;
  min-height: 92px;
  padding: 12px;
  border: 1px solid rgb(255 255 255 / 14%);
  border-radius: 12px;
  background: rgb(255 255 255 / 7%);
}
.app-card:hover { background: var(--icon-dialog-strong); }
.app-card.current {
  border-color: var(--icon-dialog-accent);
  background: var(--icon-dialog-tint);
}
.app-card-icon {
  width: 44px;
  height: 44px;
  border-radius: 10px;
  color: #fff;
  box-shadow: inset 0 1px 0 rgb(255 255 255 / 22%);
}
.app-card-info {
  padding-right: 16px;
  small {
    display: -webkit-box;
    overflow: hidden;
    line-height: 1.45;
    white-space: normal;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
  }
}
.card-link-icon {
  position: absolute;
  top: 10px;
  right: 10px;
  color: rgb(219 227 223 / 45%);
}
.card-add {
  grid-column: 2;
  justify-self: end;
  align-self: end;
  margin-top: 8px;
  min-height: 26px;
  padding: 4px 13px;
  border-radius: 999px;
  font-size: 11px;
}

@media (max-width: 900px) {
  .bookmark-layout { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 700px) {
  .catalog-layout { grid-template-columns: minmax(0, 1fr); }
  .catalog-side {
    position: static;
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    h3 { margin: 0 6px 0 0; }
    button[aria-pressed='true'] { box-shadow: none; }
    .catalog-side-foot { margin: 0 0 0 auto; }
  }
  .catalog-grid { grid-template-columns: minmax(0, 1fr); }
  .custom-icon-dialog {
    width: 96vw;
    height: min(600px, 94dvh);
    max-height: 94dvh;
  }
  .icon-dialog-body {
    grid-template-columns: 1fr;
    grid-template-rows: auto minmax(0, 1fr);
    height: auto;
    min-height: 0;
    overflow: hidden;
  }
  .dialog-top { padding: 10px 10px 0 14px; }
  .icon-cats {
    flex-direction: row;
    flex-wrap: wrap;
    margin: 0;
    border-top: 0;
  }
  .dialog-foot { padding: 14px; }
  .foot-actions { width: 100%; }
  .foot-actions :is(.save-btn, .continue-btn, .cancel-edit) { flex: 1; }
  .icon-cats button.active::before {
    top: auto;
    bottom: 0;
    left: 20%;
    right: 20%;
    width: auto;
    height: 3px;
  }
  .cat-foot {
    display: none;
  }
  .icon-panel {
    border-top: 0;
    padding: 14px;
  }
}

// 应用分类有自己的布局，不继承桌面顶部 nav 的固定高度和排序。
.custom-icon-dialog .icon-cats {
  order: 0;
  width: auto;
  height: auto;
}
@media (max-width: 650px) {
  .custom-icon-dialog .icon-cats {
    flex-wrap: nowrap;
  }
  .custom-icon-dialog .icon-cats button {
    flex: 1 1 0;
    min-width: 0;
    white-space: normal;
  }
  .custom-icon-dialog .icon-cats small {
    display: none;
  }
}
</style>
