<script setup lang="ts">
import AppDialog from '@/components/AppDialog.vue'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'
import { wallpapers } from './landscape'
import SettingsDrawer from './SettingsDrawer.vue'
import DesktopManager from './DesktopManager.vue'
import GroupManager from './GroupManager.vue'
import MoveGroup from './MoveGroup.vue'
import AddIconDialog from './AddIconDialog.vue'

// 壁纸选择同时由桌面设置和数据页唤起，弹窗的生命周期独立于桌面路由。
const store = useWorkspace()
const ui = useUi()
function selectWallpaper(index: number) {
  store.wall = index
  ui.close()
}
</script>

<template>
  <SettingsDrawer v-if="ui.dialog === 'settings'" />
  <AppDialog v-else-if="ui.dialog === 'wallpaper'" title="更换壁纸">
    <div class="wall7">
      <button v-for="({ name, background }, index) in wallpapers" :key="name"
        :class="{ active7: store.wall === index }" :style="{ background }" @click="selectWallpaper(index)">
        {{ name }}
      </button>
    </div>
  </AppDialog>
  <DesktopManager v-else-if="ui.dialog === 'manage'" />
  <GroupManager v-else-if="ui.dialog === 'groups'" />
  <MoveGroup
    v-else-if="ui.dialog === 'moveGroup'" :ids="[ui.id]"
    @done="ui.toast($event); ui.close()" @cancel="ui.close()"
  />
  <AddIconDialog v-else-if="ui.dialog === 'addIcon'" />
</template>

<style scoped lang="scss">
.wall7 button {
  padding-inline: 4px;
}
</style>
