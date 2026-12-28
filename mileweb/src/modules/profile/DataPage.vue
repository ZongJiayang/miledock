<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import { saveJson } from '@/api/tools'
import { restore } from '@/api/storage'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

const router = useRouter()
const store = useWorkspace()
const ui = useUi()
const picker = ref<HTMLInputElement>()
const error = ref('')

const size = computed(
  () => new Blob([JSON.stringify({ apps: store.apps, groups: store.groups, cats: store.cats, me: store.me })]).size,
)
const owned = computed(() => store.live.filter((a) => a.owned).length)

function exportBackup() {
  saveJson('MileDock-V9-备份.json', store.snapshot())
  ui.toast('备份已生成')
}

// 先完整校验备份，再让用户确认覆盖；校验失败时保留当前数据并提示原因。
async function importBackup(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  error.value = ''
  let data
  try {
    if (file.size > 5_000_000) throw new Error('请选择 5 MB 以内的文件')
    data = restore(JSON.parse(await file.text()))
  } catch (cause) {
    error.value = cause instanceof SyntaxError ? '文件内容不是有效的 JSON' : (cause as Error).message
    return
  }
  ui.confirm(
    '覆盖当前数据？',
    '恢复备份将覆盖当前本地桌面、创作、收藏与个人资料，请确认已保存需要的内容。',
    '确认恢复',
    () => {
      store.replace(data)
      ui.toast(store.saved ? '备份恢复完成' : '恢复到本次会话，浏览器存储不足')
    },
  )
}

function reset() {
  ui.confirm('重置示例数据？', '此操作会清除本地创作与个性化设置，并退出演示登录。建议先导出备份。', '确认重置', () => {
    store.reset()
    ui.toast('已重置示例数据')
  })
}
</script>

<template>
  <div class="profile-section-head">
    <div>
      <h1>数据与备份</h1>
      <p>当前浏览器的本地数据与个人设置。</p>
    </div>
    <button class="ghost" @click="router.push('/home')">返回个人空间</button>
  </div>
  <div class="data8">
    <div class="panel">
      <h3>本地数据</h3>
      <div class="detailFacts8">
        <div><small>桌面工具</small><b>{{ owned }}</b></div>
        <div><small>我的创作</small><b>{{ store.works.length }}</b></div>
        <div><small>数据大小</small><b>{{ (size / 1024).toFixed(1) }} KB</b></div>
      </div>
      <p class="note">
        导出包含工具源码、版本信息、收藏、分组及个人资料的备份。请妥善保存，备份可能包含个人内容。
      </p>
      <button class="item" @click="exportBackup"><Icon name="box" /> 导出全部数据<span>JSON</span></button>
      <input ref="picker" type="file" hidden accept=".json,application/json" aria-label="选择备份文件" @change="importBackup">
      <button class="item" @click="picker?.click()"><Icon name="undo" /> 从备份恢复<span>JSON</span></button>
      <p v-if="error" class="danger" role="alert">{{ error }}</p>
    </div>
    <div class="panel">
      <h3>体验设置</h3>
      <p class="note settingsNote">所有数据仅存于当前浏览器，第一阶段不进行真实认证与云同步。</p>
      <div class="row spread">
        深浅外观
        <button class="ghost" @click="store.theme = store.theme === 'dark' ? 'light' : 'dark'">切换主题</button>
      </div>
      <button class="item" @click="ui.open('wallpaper')"><Icon name="pic" /> 桌面壁纸</button>
      <button class="item danger" @click="reset"><Icon name="trash" /> 重置示例数据</button>
    </div>
  </div>
</template>

<style scoped lang="scss">
.settingsNote {
  margin: 10px 0;
}
</style>
