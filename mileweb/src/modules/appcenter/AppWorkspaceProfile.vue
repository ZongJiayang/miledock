<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { readAppAppearance, type AppAppearance, type AppProfile, type CenterApp } from '@/api/appCenter'
import AppTileIcon from '@/components/AppTileIcon.vue'
import Icon from '@/components/Icon.vue'
import AppIconPicker from './AppIconPicker.vue'

const props = defineProps<{
  app: CenterApp
  saveProfile: (appCode: string, profile: AppProfile) => Promise<void>
  startEditing?: boolean
}>()

const appDate = new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeStyle: 'short' })
const createdAt = computed(() => {
  const value = new Date(props.app.createdAt)
  return Number.isNaN(value.getTime()) ? '—' : appDate.format(value)
})
const appIcon = computed(() => readAppAppearance(props.app.appearanceJson))
const defaultIcon: AppAppearance = { type: 'symbol', icon: 'box', background: '#bcecd5' }
const editing = ref(props.startEditing ?? false)
const saving = ref(false)
const formError = ref('')
const announcement = ref('')
const editButton = ref<HTMLButtonElement>()
const nameInput = ref<HTMLInputElement>()
const name = ref(props.app.name)
const description = ref(props.app.description ?? '')
const appearance = ref<AppAppearance | null>(appIcon.value ?? defaultIcon)

// 只有用户实际改过图标才提交该字段，旧应用也可以仅更新名称或简介。
const iconChanged = computed(() => {
  const previous = appIcon.value ?? defaultIcon
  const current = appearance.value
  if (current?.type === 'symbol' && previous.type === 'symbol') {
    return current.icon !== previous.icon || current.background !== previous.background
  }
  if (current?.type === 'image' && previous.type === 'image') return current.src !== previous.src
  return current !== null
})
const changed = computed(() => iconChanged.value || name.value.trim() !== props.app.name ||
  description.value.trim() !== (props.app.description ?? ''))

async function edit() {
  name.value = props.app.name
  description.value = props.app.description ?? ''
  appearance.value = appIcon.value ?? defaultIcon
  announcement.value = ''
  formError.value = ''
  editing.value = true
  await nextTick()
  nameInput.value?.focus()
}

async function closeEditor() {
  editing.value = false
  await nextTick()
  editButton.value?.focus()
}

async function submit() {
  if (saving.value || !appearance.value || !changed.value || !name.value.trim()) return
  saving.value = true
  formError.value = ''
  try {
    await props.saveProfile(props.app.appCode, {
      name: name.value.trim(),
      description: description.value.trim(),
      appearance: iconChanged.value ? appearance.value : undefined,
    })
    announcement.value = '应用信息已保存'
    await closeEditor()
  } catch (cause) {
    formError.value = cause instanceof Error ? cause.message : '保存失败，请重试'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <section class="detail-card overview-app-info" aria-label="应用信息">
    <div class="profile-heading">
      <h3>应用信息</h3>
      <button v-if="!editing" ref="editButton" class="btn" type="button" @click="edit">
        <Icon name="edit" :size="15" /> 编辑信息
      </button>
    </div>
    <form v-if="editing" class="profile-form" @submit.prevent="submit">
      <fieldset :disabled="saving" class="profile-fields">
        <label>
          应用名称
          <input ref="nameInput" v-model="name" required :maxlength="64" />
        </label>
        <label>
          应用简介
          <textarea v-model="description" :maxlength="512" rows="3" placeholder="介绍这个应用的用途" />
        </label>
        <AppIconPicker v-model="appearance" :app-code="app.appCode" :app-name="app.name" />
      </fieldset>
      <p v-if="formError" class="profile-error" role="alert">{{ formError }}</p>
      <div class="profile-actions">
        <button type="button" class="btn" :disabled="saving" @click="closeEditor">取消</button>
        <button
          type="submit"
          class="btn btn-primary"
          :disabled="saving || !name.trim() || !appearance || !changed"
        >
          {{ saving ? '正在保存…' : '保存修改' }}
        </button>
      </div>
    </form>

    <template v-else>
      <div class="profile-identity">
        <AppTileIcon class="workspace-logo profile-icon" :appearance="appIcon" :size="28" />
        <div>
          <strong>{{ app.name }}</strong>
          <p>{{ app.description || '暂无简介' }}</p>
        </div>
      </div>
      <dl class="workspace-facts">
        <dt>应用编码</dt>
        <dd><code>{{ app.appCode }}</code></dd>
        <dt>创建时间</dt>
        <dd>{{ createdAt }}</dd>
        <dt>当前状态</dt>
        <dd>
          <span class="overview-status-dot" :data-on="app.status === 'ENABLED'" />
          {{ app.status === 'ENABLED' ? '已启用，可正常运行与调用后端' : '已停用，后端与入口文件不可用' }}
        </dd>
      </dl>
    </template>
    <p v-if="announcement" class="profile-saved" role="status">{{ announcement }}</p>
  </section>
</template>

<style scoped lang="scss">
.overview-app-info {
  max-width: 680px;
  padding: clamp(14px, 2vw, 20px);
}

.profile-heading,
.profile-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.profile-heading h3 {
  margin: 0;
}

.profile-identity {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 14px;
  align-items: start;
  margin-top: 16px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--center-line);
}

.profile-icon.workspace-logo {
  width: 54px;
  height: 54px;
  border-radius: 12px;
}

.profile-identity strong,
.profile-identity p {
  margin: 0;
  overflow-wrap: anywhere;
}

.profile-identity strong {
  display: block;
  font-size: 16px;
}

.profile-identity p {
  margin-top: 4px;
  color: var(--center-muted);
  white-space: pre-wrap;
}

.profile-fields {
  display: grid;
  min-width: 0;
  gap: 12px;
  margin: 14px 0 0;
  padding: 0;
  border: 0;

  > label {
    display: grid;
    gap: 5px;
  }

  > :deep(.icon-picker) {
    margin: 0;
  }
}

.profile-actions {
  justify-content: flex-end;
  margin-top: 14px;
}

.profile-error,
.profile-saved {
  margin: 10px 0 0;
  font-size: 13px;
}

.profile-error {
  color: var(--workspace-red);
}

.profile-saved {
  color: var(--center-accent);
}
</style>
