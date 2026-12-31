<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ApiError } from '@/api/auth'
import { appFunctionApi, type AppFunction, type FunctionTestResult } from '@/api/appFunction'
import Icon from '@/components/Icon.vue'
import AppDataTablesTab from './data/AppDataTablesTab.vue'
import AppDataEndpointsTab from './data/AppDataEndpointsTab.vue'
import AppDataPreviewTab from './data/AppDataPreviewTab.vue'

const props = defineProps<{ centerCode: string; appName: string }>()
type BackendTab = 'functions' | 'tables' | 'endpoints' | 'preview'
const tab = ref<BackendTab>('functions')
const tabs: { id: BackendTab; label: string }[] = [
  { id: 'functions', label: 'JavaScript 函数' },
  { id: 'tables', label: '数据表' },
  { id: 'endpoints', label: '接口配置' },
  { id: 'preview', label: '数据预览' },
]

const functions = ref<AppFunction[]>([])
const current = ref<AppFunction>()
const creating = ref(false)
const newName = ref('')
const newCode = ref('')
const source = ref('')
const event = ref('{}')
const result = ref<FunctionTestResult>()
const busy = ref(false)
const error = ref('')
const notice = ref('')
const dirty = computed(() => !!current.value && source.value !== current.value.source)

function select(fn: AppFunction) {
  current.value = fn
  source.value = fn.source ?? ''
  result.value = undefined
  notice.value = ''
}

async function operate(action: () => Promise<void>) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    await action()
  } catch (cause) {
    error.value = cause instanceof ApiError ? cause.message : '请求失败，请稍后重试'
  } finally {
    busy.value = false
  }
}

async function load() {
  await operate(async () => {
    functions.value = await appFunctionApi.list(props.centerCode)
    if (functions.value.length) {
      select(await appFunctionApi.get(props.centerCode, functions.value[0].functionCode))
    }
  })
}
onMounted(load)

async function changeFunction(change: Event) {
  const input = change.target as HTMLSelectElement
  const code = input.value
  await operate(async () => {
    select(await appFunctionApi.get(props.centerCode, code))
  })
  input.value = current.value?.functionCode ?? ''
}

async function create() {
  await operate(async () => {
    const fn = await appFunctionApi.create({
      centerCode: props.centerCode,
      appName: props.appName,
      functionCode: newCode.value.trim(),
      name: newName.value.trim(),
    })
    functions.value.unshift(fn)
    select(fn)
    creating.value = false
    newName.value = newCode.value = ''
    notice.value = '函数已创建'
  })
}

async function save() {
  const fn = current.value
  if (!fn || !dirty.value) return
  if (!source.value.trim()) {
    error.value = '请输入 JavaScript 代码'
    return
  }
  await operate(async () => {
    const saved = await appFunctionApi.save({
      centerCode: props.centerCode,
      functionCode: fn.functionCode,
      source: source.value,
    })
    select(saved)
    notice.value = '代码已保存'
  })
}

function resetCode() {
  if (current.value) select(current.value)
}

async function test() {
  const fn = current.value
  if (!fn || dirty.value) return
  result.value = undefined
  await operate(async () => {
    let input: unknown
    try {
      input = JSON.parse(event.value)
    } catch {
      error.value = '请输入有效的 JSON'
      return
    }
    if (!input || typeof input !== 'object' || Array.isArray(input)) {
      error.value = '测试参数必须是 JSON 对象，例如 {"name":"MileDock"}'
      return
    }
    result.value = await appFunctionApi.test({
      centerCode: props.centerCode,
      functionCode: fn.functionCode,
      event: input as Record<string, unknown>,
    })
  })
}
</script>

<template>
  <section class="detail-card function-panel" aria-label="后端服务">
    <div class="backend-tabs" role="tablist" aria-label="后端服务类型">
      <button
        v-for="item in tabs"
        :key="item.id"
        type="button"
        role="tab"
        :aria-selected="tab === item.id"
        :aria-pressed="tab === item.id"
        @click="tab = item.id"
      >
        {{ item.label }}
      </button>
    </div>

    <template v-if="tab === 'functions'">
      <div class="function-top">
        <h3>JavaScript 函数</h3>
        <button
          type="button"
          class="btn btn-primary"
          :disabled="busy || creating || dirty"
          @click="creating = true"
        >
          <Icon name="plus" :size="16" /> 新建函数
        </button>
      </div>
      <p v-if="error" role="alert">{{ error }}</p>
      <p v-if="notice" role="status">{{ notice }}</p>
      <p v-if="busy" role="status">处理中…</p>
      <form v-if="creating" class="function-create" @submit.prevent="create">
        <div class="function-fields">
          <label>函数名称 <input v-model="newName" required maxlength="80" :disabled="busy" /></label>
          <label
            >函数标识
            <input
              v-model="newCode"
              required
              maxlength="48"
              pattern="[a-z][A-Za-z0-9]{0,47}"
              placeholder="例如 greet"
              :disabled="busy"
          /></label>
        </div>
        <div class="detail-actions">
          <button class="btn btn-primary" type="submit" :disabled="busy">创建函数</button>
          <button class="btn" type="button" :disabled="busy" @click="creating = false">取消</button>
        </div>
      </form>
      <p v-else-if="!functions.length && !busy && !error">还没有函数，可以新建一个开始调试。</p>
      <button
        v-if="error && !functions.length && !creating"
        class="btn"
        type="button"
        :disabled="busy"
        @click="load"
      >
        重新加载
      </button>

      <template v-if="functions.length && !creating">
        <label class="function-select">
          当前函数
          <select
            class="filter"
            :value="current?.functionCode ?? ''"
            :disabled="busy || dirty"
            @change="changeFunction"
          >
            <option v-if="!current" disabled value="">请选择函数</option>
            <option v-for="fn in functions" :key="fn.functionCode" :value="fn.functionCode">
              {{ fn.name }} · {{ fn.functionCode }}
            </option>
          </select>
        </label>
        <template v-if="current">
          <label>
            JavaScript 代码
            <textarea
              v-model="source"
              rows="10"
              maxlength="32768"
              spellcheck="false"
              :disabled="busy"
            />
          </label>
          <p v-if="dirty" class="hint">有未保存的修改。保存代码后即可测试。</p>
          <div class="detail-actions">
            <button class="btn btn-primary" type="button" :disabled="busy || !dirty" @click="save">
              保存代码
            </button>
            <button v-if="dirty" class="btn" type="button" :disabled="busy" @click="resetCode">
              放弃修改
            </button>
          </div>
          <div class="function-test">
            <label>
              测试参数（JSON）
              <textarea
                v-model="event"
                rows="4"
                maxlength="16384"
                spellcheck="false"
                :disabled="busy"
              />
            </label>
            <button class="btn" type="button" :disabled="busy || dirty" @click="test">
              测试运行
            </button>
            <section v-if="result" class="function-result" aria-label="测试结果">
              <h4>{{ result.success ? '执行成功' : '执行失败' }} · {{ result.elapsedMs }} ms</h4>
              <pre>{{ result.success ? JSON.stringify(result.result, null, 2) : result.error }}</pre>
            </section>
          </div>
        </template>
      </template>
    </template>

    <AppDataTablesTab v-else-if="tab === 'tables'" :center-code="centerCode" :app-name="appName" />
    <AppDataEndpointsTab v-else-if="tab === 'endpoints'" :center-code="centerCode" :app-name="appName" />
    <AppDataPreviewTab v-else :center-code="centerCode" />
  </section>
</template>

<style scoped>
.function-top,
.function-fields {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}
.function-top {
  justify-content: space-between;
}
.function-fields label {
  flex: 1 1 190px;
}
.function-create,
.function-test {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--center-line);
}
.function-panel textarea,
.function-result pre {
  font-family: ui-monospace, Consolas, monospace;
}
.function-select select {
  display: block;
  max-width: 100%;
  margin-top: 6px;
  padding-inline: 8px;
}
.function-panel p[role='alert'] {
  color: var(--danger);
}
.function-result {
  margin-top: 12px;
}
.function-result pre {
  overflow: auto;
  max-height: 300px;
  margin: 6px 0 0;
  padding: 10px;
  border-radius: 8px;
  background: var(--glass-input);
  color: var(--text-primary);
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.backend-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 14px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--center-line);
}
.backend-tabs button {
  padding: 5px 10px;
  font-size: 13px;
  color: var(--ink2);
  border: 1px solid var(--center-line);
  border-radius: 8px;
  background: var(--glass-input);
}
.backend-tabs button[aria-pressed='true'] {
  color: var(--accent);
  background: var(--accent-soft);
  border-color: transparent;
}
</style>
