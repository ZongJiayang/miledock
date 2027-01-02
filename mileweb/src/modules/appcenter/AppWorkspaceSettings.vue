<script setup lang="ts">
import { computed } from 'vue'
import type { AppProfile, CenterApp } from '@/api/appCenter'
import AppWorkspaceProfile from './AppWorkspaceProfile.vue'

const props = defineProps<{
  app: CenterApp
  saveProfile: (appCode: string, profile: AppProfile) => Promise<void>
  /** 当前应用正在执行启停、发布或删除时为 true，操作按钮统一禁用。 */
  busy: boolean
  toggleStatus: (app: CenterApp) => void
  togglePublish: (app: CenterApp) => void
  removeApp: (app: CenterApp) => void
}>()

const enabled = computed(() => props.app.status === 'ENABLED')
const published = computed(() => props.app.published === true)
const dateFormat = new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeStyle: 'short' })
const publishedAt = computed(() => {
  if (!props.app.publishedAt) return '—'
  const value = new Date(props.app.publishedAt)
  return Number.isNaN(value.getTime()) ? '—' : dateFormat.format(value)
})
</script>

<template>
  <div class="workspace-settings">
    <AppWorkspaceProfile :app="app" :save-profile="saveProfile" start-editing />

    <section class="detail-card settings-card" aria-label="发布与状态">
      <div class="settings-head">
        <h3>发布与状态</h3>
        <div class="settings-badges">
          <span class="settings-badge" :class="{ on: enabled }">{{ enabled ? '运行中' : '已停用' }}</span>
          <span class="settings-badge" :class="{ on: published }">{{ published ? '已发布' : '未发布' }}</span>
        </div>
      </div>
      <dl class="workspace-facts">
        <dt>运行状态</dt>
        <dd>
          <span class="overview-status-dot" :data-on="enabled" />
          {{ enabled ? '已启用，可正常运行与调用后端' : '已停用，不可在「我的空间」打开或调用后端' }}
        </dd>
        <dt>发布状态</dt>
        <dd>{{ published ? '已发布，展示为已发布应用' : '未发布，仅自己可见和维护' }}</dd>
        <dt>最近发布</dt>
        <dd>{{ publishedAt }}</dd>
      </dl>
      <div class="settings-actions">
        <button
          type="button"
          class="btn btn-primary"
          :disabled="busy"
          @click="togglePublish(app)"
        >
          {{ published ? '取消发布' : '发布应用' }}
        </button>
        <button
          type="button"
          class="btn"
          :disabled="busy"
          @click="toggleStatus(app)"
        >
          {{ enabled ? '停用应用' : '启用应用' }}
        </button>
      </div>
      <p class="settings-hint">
        {{ enabled
          ? '停用后应用不会出现在「我的空间」，网页上传与后端数据接口也会暂停，可随时重新启用。'
          : '启用后应用恢复运行与后端数据接口，并重新出现在「我的空间」中。' }}
      </p>
    </section>

    <section class="detail-card settings-card settings-danger" aria-label="危险操作">
      <div class="settings-head">
        <h3>删除应用</h3>
      </div>
      <p class="settings-hint">
        将删除该应用的记录、网页文件与关联数据，删除后无法恢复，也无法继续在「我的空间」打开。
      </p>
      <div class="settings-actions">
        <button
          type="button"
          class="btn btn-danger"
          :disabled="busy"
          @click="removeApp(app)"
        >
          删除应用
        </button>
      </div>
    </section>
  </div>
</template>

<style scoped lang="scss">
// 与其他菜单分区保持一致：撑满工作台正文宽度，不再限制为窄卡片。
.workspace-settings {
  display: grid;
  gap: 14px;
  width: 100%;
  min-width: 0;
}

.workspace-settings :deep(.overview-app-info.overview-app-info) {
  max-width: none;
}

.settings-card {
  padding: clamp(14px, 2vw, 20px);
}

.settings-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;

  h3 {
    margin: 0;
  }
}

.settings-badges {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.settings-badge {
  padding: 3px 9px;
  border: 1px solid var(--center-line);
  border-radius: 999px;
  color: var(--center-muted);
  font-size: 12px;
  font-weight: 600;

  &.on {
    border-color: transparent;
    background: var(--center-accent-soft, var(--glass-chip));
    color: var(--center-accent);
  }
}

.settings-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 14px;
}

.settings-hint {
  margin: 10px 0 0;
  color: var(--center-muted);
  font-size: 12px;
  line-height: 1.6;
}

.settings-danger {
  border-color: color-mix(in srgb, var(--workspace-red) 34%, var(--center-line));
}
</style>
