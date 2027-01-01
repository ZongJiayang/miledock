<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import { useUi } from '@/stores/ui'
import { useWorkspace } from '@/stores/workspace'
import DesktopBookmarks from './DesktopBookmarks.vue'

// 桌面图标按来源分为自建应用、标签类应用与应用库新增应用；标签类复用「自定义图标」面板交互。
type Tab = 'self' | 'tag' | 'library'
const tabs: { id: Tab; label: string; icon: string }[] = [
  { id: 'self', label: '我的自建应用', icon: 'sparkles' },
  { id: 'tag', label: '标签类应用', icon: 'edit' },
  { id: 'library', label: '应用库新增的应用', icon: 'layers' },
]
const store = useWorkspace()
const ui = useUi()
const router = useRouter()
const dialog = ref<HTMLDialogElement>()
const panel = ref<HTMLDivElement>()
const tab = ref<Tab>('tag')
const editingToolId = ref(-1)

const selfApps = computed(() => store.apps.filter((a) => a.mine && !a.deleted))
const libraryApps = computed(() => store.apps.filter((a) => !a.mine && !a.deleted))
function gotoCatalog() {
  ui.close()
  void router.push(tab.value === 'self' ? '/appcenter' : '/games')
}

onMounted(() => {
  const tool = ui.editToolId >= 0 ? store.apps[ui.editToolId] : undefined
  if (tool && !tool.deleted) {
    editingToolId.value = tool.id
    tab.value = tool.mine ? 'self' : 'library'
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
    class="custom-icon-dialog"
    aria-label="自定义图标"
    @cancel.prevent="ui.close"
    @click.self="ui.close"
  >
    <header class="icon-dialog-head">
      <div>
        <h2>
          {{ ui.tagId ? '编辑标签类应用' : editingToolId >= 0 ? '编辑应用图标' : '自定义图标' }}
        </h2>
        <p>按来源管理个人空间图标，或创建自己的网址标签</p>
      </div>
      <div class="head-right">
        <span class="lights" aria-hidden="true"><i class="green"></i><i class="red"></i></span>
        <button type="button" class="icon-close" aria-label="关闭" @click="ui.close">
          <Icon name="x" :size="16" />
        </button>
      </div>
    </header>

    <div class="icon-dialog-body">
      <nav class="icon-cats" aria-label="图标分类">
        <button
          v-for="item in tabs"
          :key="item.id"
          type="button"
          :class="{ active: tab === item.id }"
          :aria-pressed="tab === item.id"
          @click="tab = item.id"
        >
          <Icon :name="item.icon" :size="16" />
          <span>{{ item.label }}</span>
        </button>
        <div class="cat-foot">提交网址</div>
      </nav>

      <div ref="panel" class="icon-panel" :class="{ 'bookmark-panel': tab === 'tag' }">
        <DesktopBookmarks v-show="tab === 'tag'" :active="tab === 'tag'" />

        <template v-if="tab !== 'tag'">
          <section class="icon-card app-list-card">
            <div class="list-head">
              <h3>{{ tab === 'self' ? '我的自建应用' : '应用库新增的应用' }}</h3>
              <p>
                {{
                  tab === 'self'
                    ? '从应用中心创建或归属于我的小应用，可直接固定到个人空间。'
                    : '从应用库挑选并加入到个人空间的工具。'
                }}
              </p>
            </div>
            <div class="app-list">
              <div
                v-for="app in tab === 'self' ? selfApps : libraryApps"
                :key="app.id"
                class="app-row"
                :class="{ current: editingToolId === app.id }"
                :data-tool-id="app.id"
              >
                <span class="app-badge"><Icon :name="app.icon" :size="18" /></span>
                <span class="app-info"><b>{{ app.name }}</b><small>{{ app.desc }}</small></span>
                <button
                  type="button"
                  class="row-btn"
                  :class="{ added: app.owned }"
                  @click="app.owned ? store.removeFromDesk(app.id) : store.addToDesk(app.id)"
                >
                  {{ app.owned ? '已在桌面' : '加到桌面' }}
                </button>
              </div>
            </div>
          </section>
          <div class="icon-actions">
            <button type="button" class="continue-btn" @click="gotoCatalog">
              {{ tab === 'self' ? '前往应用中心创建应用' : '前往应用库浏览更多' }}
            </button>
          </div>
        </template>
      </div>
    </div>
  </dialog>
</template>

<style scoped lang="scss">
.custom-icon-dialog {
  width: min(980px, 94vw);
  max-width: 94vw;
  max-height: min(680px, 90vh);
  padding: 0;
  overflow: hidden;
  border: 1px solid rgb(255 255 255 / 18%);
  border-radius: 20px;
  background: rgb(24 32 30 / 86%);
  color: #f1f5f9;
  box-shadow: 0 28px 90px rgb(0 0 0 / 45%);
  backdrop-filter: blur(28px);
  -webkit-backdrop-filter: blur(28px);
}
.custom-icon-dialog::backdrop {
  background: rgb(8 12 14 / 44%);
  backdrop-filter: blur(8px);
  -webkit-backdrop-filter: blur(8px);
}
.icon-dialog-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 22px 24px 12px;
  h2 {
    font-size: 19px;
    font-weight: 650;
  }
  p {
    margin-top: 3px;
    color: rgb(241 245 249 / 62%);
    font-size: 12px;
  }
}
.head-right {
  display: flex;
  align-items: center;
  gap: 12px;
}
.lights {
  display: flex;
  gap: 7px;
  i {
    width: 10px;
    height: 10px;
    border-radius: 50%;
    display: block;
  }
  .green {
    background: #4ade80;
  }
  .red {
    background: #f87171;
  }
}
.icon-close {
  width: 28px;
  height: 28px;
  padding: 0;
  border-radius: 8px;
  color: rgb(241 245 249 / 70%);
}
.icon-close:hover {
  background: rgb(255 255 255 / 12%);
  color: #fff;
}
.icon-dialog-body {
  display: grid;
  grid-template-columns: 190px minmax(0, 1fr);
  height: min(580px, calc(90vh - 84px));
}
.icon-cats {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 14px 12px;
  border-top: 1px solid rgb(255 255 255 / 10%);
  button {
    position: relative;
    justify-content: flex-start;
    gap: 10px;
    padding: 10px 12px;
    border-radius: 10px;
    color: rgb(241 245 249 / 72%);
    font-size: 13px;
    text-align: left;
    white-space: normal;
  }
  button:hover {
    background: rgb(255 255 255 / 8%);
    color: #fff;
  }
  button.active {
    background: rgb(255 255 255 / 12%);
    color: #fff;
    font-weight: 600;
  }
  button.active::before {
    content: '';
    position: absolute;
    left: 0;
    top: 20%;
    bottom: 20%;
    width: 3px;
    border-radius: 3px;
    background: #38bdf8;
  }
}
.cat-foot {
  margin-top: auto;
  padding: 8px 12px;
  color: rgb(241 245 249 / 48%);
  font-size: 11px;
}
.icon-panel {
  display: grid;
  align-content: start;
  gap: 10px;
  padding: 4px 24px 18px;
  overflow: auto;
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
  padding: 13px 18px;
  border: 1px solid rgb(255 255 255 / 12%);
  border-radius: 15px;
  background: rgb(255 255 255 / 7%);
}
.custom-icon-dialog :focus-visible {
  outline: 2px solid #38bdf8;
  outline-offset: 1px;
}
.icon-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.save-btn,
.continue-btn,
.cancel-edit {
  height: 38px;
  padding: 0 20px;
  border-radius: 9px;
  font-size: 13px;
  font-weight: 600;
}
.save-btn {
  background: #0a84ff;
  color: #fff;
}
.save-btn:hover {
  background: #2c9aff;
}
.continue-btn {
  background: rgb(24 42 68 / 92%);
  color: #9dd4ff;
  border: 1px solid rgb(56 189 248 / 30%);
}
.continue-btn:hover {
  background: rgb(32 56 90 / 92%);
}
.cancel-edit {
  background: rgb(255 255 255 / 10%);
  color: rgb(241 245 249 / 80%);
}
.list-head h3 {
  font-size: 15px;
}
.list-head p {
  margin-top: 3px;
  color: rgb(241 245 249 / 60%);
  font-size: 12px;
}
.app-list {
  display: grid;
  gap: 8px;
  max-height: 340px;
  overflow: auto;
  scrollbar-width: thin;
}
.app-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 10px;
  border: 1px solid rgb(255 255 255 / 10%);
  border-radius: 10px;
  background: rgb(12 18 20 / 30%);
}
.app-row.current {
  border-color: rgb(56 189 248 / 70%);
  background: rgb(56 189 248 / 12%);
}
.app-badge {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  flex: none;
  border-radius: 9px;
  background: rgb(255 255 255 / 12%);
  color: #9dd4ff;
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
    color: rgb(241 245 249 / 55%);
    font-size: 11px;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}
.row-btn {
  flex: none;
  padding: 6px 11px;
  border-radius: 8px;
  background: #0a84ff;
  color: #fff;
  font-size: 12px;
}
.row-btn.added {
  background: rgb(255 255 255 / 12%);
  color: rgb(241 245 249 / 72%);
}
@media (max-width: 700px) {
  .custom-icon-dialog {
    width: 96vw;
    max-height: 94vh;
  }
  .icon-dialog-body {
    grid-template-columns: 1fr;
    height: auto;
    max-height: calc(94vh - 84px);
    overflow: auto;
  }
  .icon-cats {
    flex-direction: row;
    flex-wrap: wrap;
    border-top: 0;
    border-bottom: 1px solid rgb(255 255 255 / 10%);
  }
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
