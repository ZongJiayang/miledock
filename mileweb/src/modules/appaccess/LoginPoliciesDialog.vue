<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import {
  appAccessApi,
  type AccessApp,
  type AuthType,
  type IdentityType,
  type LoginPolicy,
  type LoginPolicyFields,
} from '@/api/appAccess'
import { ApiError } from '@/api/auth'
import AppDialog from '@/components/AppDialog.vue'
import { useUi } from '@/stores/ui'

const props = defineProps<{ app: AccessApp }>()
const ui = useUi()
const authTypes: Record<
  AuthType,
  { label: string; identities: IdentityType[] }
> = {
  PASSWORD: { label: '密码', identities: ['USERNAME'] },
  OTP: { label: '验证码', identities: ['EMAIL', 'PHONE'] },
  LARK: { label: '飞书', identities: ['OPEN_ID'] },
  TUJI: { label: 'Tuji', identities: ['OPEN_ID'] },
}
const identityLabels: Record<IdentityType, string> = {
  USERNAME: '用户名',
  EMAIL: '邮箱',
  PHONE: '手机号',
  OPEN_ID: 'Open ID',
}
const policyCodePattern = /^[A-Za-z][A-Za-z0-9_\-]{0,63}$/.source
const policies = ref<LoginPolicy[]>([])
const loading = ref(false)
const saving = ref(false)
const loadError = ref('')
const formError = ref('')
const editing = ref<LoginPolicy>()
const form = ref<LoginPolicyFields>()
const formElement = ref<HTMLFormElement>()
const isDefaultPassword = computed(
  () => props.app.builtin && editing.value?.code === 'PASSWORD',
)

watch(
  () => form.value?.authType,
  (authType) => {
    const draft = form.value
    if (!draft || !authType) return
    const identities = authTypes[authType].identities
    if (!identities.includes(draft.identityType))
      draft.identityType = identities[0]
  },
)

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    policies.value = await appAccessApi.loginPolicies(props.app.id)
  } catch (cause) {
    loadError.value =
      cause instanceof ApiError ? cause.message : '无法加载登录策略，请稍后重试'
  } finally {
    loading.value = false
  }
}

async function edit(policy?: LoginPolicy) {
  editing.value = policy
  formError.value = ''
  form.value = policy
    ? { ...policy }
    : {
        code: '',
        name: '',
        authType: 'PASSWORD',
        identityType: 'USERNAME',
        accessTokenTtl: 0,
        refreshTokenTtl: 0,
        status: 'DISABLED',
      }
  await nextTick()
  formElement.value
    ?.querySelector<HTMLInputElement>(policy ? 'input[name="name"]' : 'input')
    ?.focus()
}

async function save() {
  if (!form.value || saving.value) return
  const {
    code,
    name,
    authType,
    identityType,
    accessTokenTtl,
    refreshTokenTtl,
    status,
  } = form.value
  if (!name.trim()) {
    formError.value = '请输入登录方式名称'
    return
  }
  if (
    !editing.value &&
    (policies.value.some((policy) => policy.code === code) ||
      (props.app.builtin && code === 'PASSWORD'))
  ) {
    formError.value = '此策略编码已存在或已保留，请使用其他编码'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    await appAccessApi.saveLoginPolicy(props.app.id, {
      code,
      name: name.trim(),
      authType,
      identityType,
      accessTokenTtl,
      refreshTokenTtl,
      status,
    })
    form.value = undefined
    ui.toast('登录策略已保存')
    await load()
  } catch (cause) {
    formError.value =
      cause instanceof ApiError ? cause.message : '保存失败，请稍后重试'
  } finally {
    saving.value = false
  }
}

onMounted(() => void load())
</script>

<template>
  <AppDialog
    class="center-modal access-dialog"
    :title="app.name + ' · 登录策略'"
    :busy="saving"
    wide
  >
    <form v-if="form" ref="formElement" @submit.prevent="save">
      <h3>{{ editing ? '编辑登录策略' : '新增登录策略' }}</h3>
      <fieldset class="access-fields access-policy-fields" :disabled="saving">
        <label>
          策略编码
          <input
            v-model="form.code"
            :readonly="!!editing"
            required
            maxlength="64"
            :pattern="policyCodePattern"
            spellcheck="false"
          />
          <small v-if="!editing"
            >以字母开头，可包含字母、数字、下划线和连字符。</small
          >
        </label>
        <label
          >登录方式名称<input
            v-model="form.name"
            name="name"
            required
            maxlength="128"
        /></label>
        <label>
          认证方式
          <select v-model="form.authType" :disabled="isDefaultPassword">
            <option v-for="(type, code) in authTypes" :key="code" :value="code">
              {{ type.label }}
            </option>
          </select>
        </label>
        <label>
          登录标识
          <select v-model="form.identityType" :disabled="isDefaultPassword">
            <option
              v-for="type in authTypes[form.authType].identities"
              :key="type"
              :value="type"
            >
              {{ identityLabels[type] }}
            </option>
          </select>
        </label>
        <label
          >访问令牌有效期（秒）<input
            v-model.number="form.accessTokenTtl"
            type="number"
            min="1"
            max="2147483647"
            step="1"
            required
        /></label>
        <label
          >刷新会话有效期（秒）<input
            v-model.number="form.refreshTokenTtl"
            type="number"
            min="1"
            max="2147483647"
            step="1"
            required
        /></label>
        <label>
          策略状态
          <select v-model="form.status" :disabled="isDefaultPassword">
            <option value="ENABLED">启用</option>
            <option value="DISABLED">停用</option>
          </select>
        </label>
      </fieldset>
      <p v-if="editing?.status === 'ENABLED'" class="muted">
        调整认证方式、登录标识、有效期或启停状态会影响该策略下的已有会话。
      </p>
      <p v-if="formError" class="access-error" role="alert">{{ formError }}</p>
      <div class="dialogFoot8">
        <button
          class="btn"
          type="button"
          :disabled="saving"
          @click="form = undefined"
        >
          返回策略列表
        </button>
        <button class="btn btn-primary" :disabled="saving">
          {{ saving ? '正在保存…' : '保存策略' }}
        </button>
      </div>
    </form>
    <template v-else>
      <p v-if="loading" class="empty access-message" role="status">
        正在加载登录策略…
      </p>
      <div v-else-if="loadError" class="empty access-message">
        <p role="alert">{{ loadError }}</p>
        <button class="btn" @click="load()">重试</button>
      </div>
      <template v-else>
        <div class="row spread access-policy-toolbar">
          <span class="muted">共 {{ policies.length }} 条可配置策略</span>
          <button class="btn btn-primary" @click="edit()">新增策略</button>
        </div>
        <p v-if="!policies.length" class="empty access-message">
          暂无可配置的登录策略
        </p>
        <ul v-else class="access-policy-list">
          <li v-for="policy in policies" :key="policy.code">
            <div>
              <div class="row">
                <strong>{{ policy.name }}</strong>
                <span
                  class="status"
                  :class="policy.status === 'ENABLED' ? 'on' : 'off'"
                >
                  {{ policy.status === 'ENABLED' ? '已启用' : '已停用' }}
                </span>
              </div>
              <p class="muted">
                <code>{{ policy.code }}</code> ·
                {{ authTypes[policy.authType].label }} ·
                {{ identityLabels[policy.identityType] }}
              </p>
              <p class="muted">
                访问令牌 {{ policy.accessTokenTtl }} 秒 · 刷新会话
                {{ policy.refreshTokenTtl }} 秒
              </p>
            </div>
            <button
              v-if="policy.configurable"
              class="btn"
              @click="edit(policy)"
            >
              编辑策略
            </button>
          </li>
        </ul>
      </template>
    </template>
  </AppDialog>
</template>
