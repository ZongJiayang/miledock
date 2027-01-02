<script setup lang="ts">
import { ref } from 'vue'
import { useUi } from '@/stores/ui'

const ui = useUi()
const weather = ref('')
const loading = ref(false)

function condition(code: number) {
  if (code === 0) return '晴'
  if (code <= 3) return '多云'
  if (code <= 48) return '雾'
  if (code >= 95) return '雷雨'
  if ((code >= 71 && code <= 77) || code >= 85) return '雪'
  return '雨'
}

/** 仅在用户点击后获取位置，天气服务只接收约十公里精度的坐标。 */
async function refresh() {
  if (loading.value) return
  if (!navigator.geolocation) {
    ui.toast('当前浏览器无法获取所在地天气')
    return
  }
  loading.value = true
  try {
    const location = await new Promise<GeolocationPosition>((resolve, reject) => {
      navigator.geolocation.getCurrentPosition(resolve, reject, { timeout: 8000, maximumAge: 900_000 })
    })
    const { latitude, longitude } = location.coords
    const endpoint = new URL('https://api.open-meteo.com/v1/forecast')
    endpoint.search = new URLSearchParams({
      latitude: latitude.toFixed(1),
      longitude: longitude.toFixed(1),
      current: 'temperature_2m,weather_code',
    }).toString()
    const response = await fetch(endpoint, { signal: AbortSignal.timeout(8000) })
    if (!response.ok) throw new Error('天气请求失败')
    const { current } = await response.json()
    if (!Number.isFinite(current?.temperature_2m) || !Number.isFinite(current?.weather_code)) {
      throw new Error('缺少当前天气')
    }
    weather.value = condition(current.weather_code) + ' ' + Math.round(current.temperature_2m) + '°C'
  } catch {
    ui.toast('暂时无法获取天气，请检查定位权限后重试')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <button
    type="button"
    class="desktop-weather"
    :title="weather ? '刷新所在地天气 · Open-Meteo' : '授权定位后查询所在地天气 · Open-Meteo'"
    :disabled="loading"
    @click="refresh"
  >{{ loading ? '查询中…' : weather || '查看天气' }}</button>
</template>
