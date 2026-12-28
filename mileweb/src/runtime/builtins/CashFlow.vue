<script setup lang="ts">
import { computed, reactive } from 'vue'

// 金额单位为元，输入框可填写高于滑杆上限的数额。月收入为零时不计算比例。
const entries = reactive([
  { label: '每月收入（元）', value: 18000 },
  { label: '每月支出（元）', value: 11000 },
])
const income = computed(() => Math.max(0, Number(entries[0].value)))
const cost = computed(() => Math.max(0, Number(entries[1].value)))
const balance = computed(() => income.value - cost.value)
const rate = computed(() => (income.value ? (balance.value / income.value) * 100 : 0))
const costPercent = computed(() =>
  income.value ? Math.min(100, (cost.value / income.value) * 100) : 0,
)
</script>

<template>
  <div class="row amounts">
    <label v-for="entry in entries" :key="entry.label">
      {{ entry.label }}
      <span class="row">
        <input v-model.number="entry.value" type="number" min="0" :aria-label="entry.label" />
        <input
          v-model.number="entry.value"
          type="range"
          min="0"
          max="60000"
          step="500"
          :aria-label="'调整' + entry.label"
        />
      </span>
    </label>
  </div>
  <div class="cfBar">
    <i class="cost" :style="{ width: costPercent + '%' }" />
    <i class="sur" :style="{ width: Math.max(0, rate) + '%' }" />
  </div>
  <div class="statRow" aria-live="polite">
    <div class="stat">
      <b class="figure" :class="{ danger: balance < 0 }">¥ {{ balance.toLocaleString() }}</b>
      <br /><small>每月结余</small>
    </div>
    <div class="stat">
      <b>¥ {{ (balance * 12).toLocaleString() }}</b>
      <br /><small>预计年度结余</small>
    </div>
    <div class="stat">
      <b class="figure" :class="{ danger: rate < 30 }">{{ rate.toFixed(0) }}%</b>
      <br /><small>结余率</small>
    </div>
  </div>
  <p class="note">结余率 = 月结余 ÷ 月收入，该指标为简单现金流估算，不包含投资收益。</p>
</template>

<style scoped lang="scss">
.amounts {
  gap: 14px;
  flex-wrap: wrap;
  label {
    flex: 1 1 240px;
    margin: 0;
  }
  input[type='number'] {
    min-width: 0;
    margin: 0;
  }
  input[type='range'] {
    width: 90px;
  }
}
.figure {
  color: var(--accent);
}
.statRow b {
  white-space: normal;
  overflow-wrap: anywhere;
}
@media (max-width: 540px) {
  .statRow {
    grid-template-columns: 1fr;
  }
  .stat br {
    display: none;
  }
}
</style>
