<script setup lang="ts">
import { useUi } from '@/stores/ui'
import { defineAsyncComponent } from 'vue'
import SettingsDrawer from './SettingsDrawer.vue'
import DesktopManager from './DesktopManager.vue'
import GroupManager from './GroupManager.vue'
import MoveGroup from './MoveGroup.vue'
import AddIconDialog from './AddIconDialog.vue'

// 壁纸库可从多个入口打开，首次打开时才加载图库和图片处理代码。
const WallpaperLibrary = defineAsyncComponent(() => import('./WallpaperLibrary.vue'))
const ui = useUi()
</script>

<template>
  <SettingsDrawer v-if="ui.dialog === 'settings'" />
  <WallpaperLibrary v-else-if="ui.dialog === 'wallpaper'" />
  <DesktopManager v-else-if="ui.dialog === 'manage'" />
  <GroupManager v-else-if="ui.dialog === 'groups'" />
  <MoveGroup
    v-else-if="ui.dialog === 'moveGroup'" :ids="[ui.id]"
    @done="ui.toast($event); ui.close()" @cancel="ui.close()"
  />
  <AddIconDialog v-else-if="ui.dialog === 'addIcon'" />
</template>
