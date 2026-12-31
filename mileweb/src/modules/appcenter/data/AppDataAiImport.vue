<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { appDataApi, type AppDataTable } from '@/api/appData'
import { ApiError } from '@/api/auth'
import { appDataImportExample, appDataImportRules } from './appDataImportRules'

const props = defineProps<{ centerCode: string; appName: string }>()
const bundleText = ref('')
const tables = ref<AppDataTable[]>([])
const error = ref('')
const notice = ref('')
const busy = ref(false)

// 只附上表、字段和索引标识，让 AI 能给现有表生成接口。
const rules = computed(() => {
  if (!tables.value.length) return appDataImportRules
  const context = tables.value.map(({ tableCode, schema, indexes }) => ({
    tableCode,
    fields: schema.fields.map(({ name, type, required }) => ({ name, type, required })),
    indexes,
  }))
  return appDataImportRules + '\n\n当前应用已有表（只用于匹配标识；引用已有表时不要将它重新放入 tables）：\n'
    + JSON.stringify(context, null, 2)
})

onMounted(async () => {
  try {
    tables.value = (await appDataApi.tableList(props.centerCode)).filter((table) => table.status === 1)
  } catch {
    // 规则始终可用，现有表摘要加载失败时可直接按示例生成配置。
  }
})

async function copyRules() {
  error.value = ''
  notice.value = ''
  try {
    await navigator.clipboard.writeText(rules.value)
    notice.value = '生成规则已复制'
  } catch {
    error.value = '无法复制，请展开并手动复制生成规则'
  }
}

function insertExample() {
  bundleText.value = JSON.stringify(appDataImportExample, null, 2)
  error.value = ''
  notice.value = ''
}

async function importBundle() {
  if (busy.value) return
  error.value = ''
  notice.value = ''
  const text = bundleText.value.trim()
  // 允许整段粘贴 AI 输出的 JSON 代码块，保留配置原文中的数字精度。
  const bundleJson = /^```(?:json)?[ \t]*\r?\n([\s\S]*?)\r?\n```$/i.exec(text)?.[1] ?? text
  try {
    JSON.parse(bundleJson)
  } catch {
    error.value = '请粘贴有效的配置 JSON 或一个完整的 JSON 代码块'
    return
  }
  busy.value = true
  try {
    const imported = await appDataApi.importBundle({
      centerCode: props.centerCode,
      appName: props.appName,
      bundleJson,
    })
    notice.value = "导入完成，数据表 " + imported.tableCodes.length + " 张，接口草稿 "
      + imported.endpointCodes.length + " 个。可在「后端服务」查看和测试。"
  } catch (cause) {
    error.value = cause instanceof ApiError ? cause.message : '导入失败，请稍后重试'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="detail-card ai-import" aria-labelledby="ai-import-title">
    <h3 id="ai-import-title">用 AI 生成数据配置</h3>
    <p class="sub">复制规则给 AI，描述需要保存的数据和操作，再把生成的 JSON 粘贴到下方。</p>
    <div class="detail-actions">
      <button type="button" class="btn btn-primary" :disabled="busy" @click="copyRules">复制生成规则</button>
      <button type="button" class="btn" :disabled="busy || !!bundleText.trim()" @click="insertExample">填入 JSON 示例</button>
    </div>
    <details>
      <summary>查看生成规则</summary>
      <pre class="import-rules">{{ rules }}</pre>
    </details>
    <form class="import-form" @submit.prevent="importBundle">
      <label for="ai-bundle-json">AI 生成的配置 JSON</label>
      <textarea id="ai-bundle-json" v-model="bundleText" rows="12" spellcheck="false"
        :disabled="busy" placeholder="粘贴 AI 生成的 JSON" />
      <p class="sub">导入会创建数据表和接口草稿。同名且相同的配置可复用，遇到同名不同配置时整批导入失败。</p>
      <div class="detail-actions">
        <button type="submit" class="btn btn-primary" :disabled="busy || !bundleText.trim()">
          {{ busy ? '正在导入…' : '导入数据表和接口草稿' }}
        </button>
      </div>
    </form>
    <p v-if="error" role="alert">{{ error }}</p>
    <p v-if="notice" role="status">{{ notice }}</p>
  </section>
</template>

<style scoped>
.ai-import,
.import-form {
  display: grid;
  gap: 12px;
}

.import-form textarea,
.import-rules {
  box-sizing: border-box;
  width: 100%;
  padding: 12px;
  border: 1px solid var(--glass-border);
  border-radius: 8px;
  background: var(--glass-chip);
  color: inherit;
  font: inherit;
}

.import-form textarea {
  resize: vertical;
  font-family: monospace;
}

.import-rules {
  max-height: 340px;
  overflow: auto;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
