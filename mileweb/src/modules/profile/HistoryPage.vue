<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import MetricCard from '@/components/MetricCard.vue'
import { palette, releaseView } from '@/api/tools'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

const router = useRouter()
const store = useWorkspace()
const ui = useUi()
const rows = computed(() =>
  store.recent.map((id) => store.apps[id]).filter((a) => a && !a.deleted && a.lastUsed).map(releaseView),
)
const total = computed(() => store.live.reduce((sum, a) => sum + (a.uses || 0), 0))
const favorites = computed(() => store.live.filter((a) => a.fav).length)

function clear() {
  ui.confirm('清空使用记录？', '将清空最近打开记录及本地累计使用次数，不删除工具和收藏。', '清空', () => {
    store.recent = []
    store.live.forEach((a) => {
      a.uses = 0
      a.lastUsed = 0
    })
    ui.toast('已清空使用记录')
  })
}

function when(stamp: number) {
  return new Date(stamp).toLocaleString('zh-CN', { hour12: false })
}
</script>

<template>
  <div class="profile-section-head">
    <div>
      <h1>使用记录</h1>
      <p>最近打开过的工具与本地累计使用次数。</p>
    </div>
    <button class="ghost" @click="router.push('/home')">返回个人空间</button>
  </div>
  <div class="metrics8 historyMetrics">
    <MetricCard label="累计打开" :value="total" icon="clock" />
    <MetricCard label="最近使用" :value="rows.length" icon="list" />
    <MetricCard label="已收藏" :value="favorites" icon="heart" />
  </div>
  <div class="head8">
    <h2>最近记录</h2>
    <button class="ghost danger" @click="clear">清空记录</button>
  </div>
  <div class="history-table-wrap">
    <table class="work8">
      <thead>
        <tr><th>工具</th><th>最近打开</th><th>累计次数</th><th>操作</th></tr>
      </thead>
      <tbody>
        <tr v-for="tool in rows" :key="tool.id">
          <td>
            <div class="appcell8">
              <span class="mini8" :style="{ background: palette[tool.id % palette.length] }">
                <Icon :name="tool.icon" :size="21" />
              </span>
              <b>{{ tool.name }}</b>
            </div>
          </td>
          <td>{{ when(tool.lastUsed) }}</td>
          <td>{{ tool.uses }}</td>
          <td><button class="ghost" @click="ui.run(tool.id)">打开工具</button></td>
        </tr>
      </tbody>
    </table>
    <div v-if="!rows.length" class="empty">还没有使用记录。</div>
  </div>
</template>

<style scoped lang="scss">
.historyMetrics {
  grid-template-columns: repeat(3, 1fr);
  @media (max-width: 810px) {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
