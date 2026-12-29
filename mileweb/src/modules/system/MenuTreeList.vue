<script setup lang="ts">
import type { MenuItem } from '@/api/menu'
import Icon from '@/components/Icon.vue'
import type { MenuBranch } from './menuTree'

/** 递归渲染位置、分组和真实菜单；展开状态由菜单管理页统一维护。 */
defineProps<{ nodes: MenuBranch[]; collapsed: ReadonlySet<string> }>()
defineSlots<{ default(props: { item: MenuItem }): unknown }>()
const emit = defineEmits<{ toggle: [key: string] }>()
</script>

<template>
  <ul class="sys-menu-branches" role="list">
    <li v-for="node in nodes" :key="node.key">
      <div class="sys-menu-row" :class="{ 'sys-menu-directory': !node.item }">
        <button
          v-if="node.children.length"
          type="button"
          class="sys-tree-toggle"
          :aria-label="`${collapsed.has(node.key) ? '展开' : '折叠'}${node.label}`"
          :aria-expanded="!collapsed.has(node.key)"
          @click="emit('toggle', node.key)"
        >
          <Icon name="chevronRight" :size="15" />
        </button>
        <span v-else class="sys-tree-spacer" aria-hidden="true" />
        <slot v-if="node.item" :item="node.item" />
        <span v-else class="sys-tree-name">
          <span class="sys-tree-icon"><Icon name="folder" :size="15" /></span>
          {{ node.label }}
        </span>
      </div>
      <MenuTreeList
        v-if="node.children.length && !collapsed.has(node.key)"
        :nodes="node.children"
        :collapsed="collapsed"
        @toggle="emit('toggle', $event)"
      >
        <template #default="{ item }"><slot :item="item" /></template>
      </MenuTreeList>
    </li>
  </ul>
</template>
