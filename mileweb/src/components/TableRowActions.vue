<script lang="ts">
/** 表格行内操作项；超过 max 的项折叠进「更多」菜单。 */
export interface RowAction {
  key: string
  label: string
  onClick: () => void
  disabled?: boolean
  title?: string
  danger?: boolean
}
</script>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import Icon from '@/components/Icon.vue'

const props = withDefaults(defineProps<{ actions: RowAction[]; max?: number }>(), { max: 3 })
const emit = defineEmits<{ open: [] }>()

const inline = computed(() => props.actions.slice(0, props.max))
const overflow = computed(() => props.actions.slice(props.max))

const open = ref(false)
const trigger = ref<HTMLButtonElement>()
const menu = ref<HTMLElement>()
const menuStyle = ref<Record<string, string>>({})
const portalTarget = ref<Element | string>('body')

/** 菜单渲染在应用中心页面内，沿用页面毛玻璃主题变量；固定定位避免被表格滚动容器裁切。 */
function placeMenu() {
  const el = trigger.value
  if (!el) return
  portalTarget.value = el.closest('.app-center-page') ?? 'body'
  const rect = el.getBoundingClientRect()
  const menuHeight = overflow.value.length * 34 + 10
  const openUp = rect.bottom + menuHeight + 8 > window.innerHeight && rect.top > menuHeight + 8
  menuStyle.value = {
    top: `${Math.round(openUp ? rect.top - menuHeight - 4 : rect.bottom + 4)}px`,
    right: `${Math.round(Math.max(8, window.innerWidth - rect.right))}px`,
  }
}

function toggleMenu() {
  if (open.value) {
    open.value = false
    return
  }
  placeMenu()
  open.value = true
  emit('open')
}

function run(action: RowAction) {
  open.value = false
  if (!action.disabled) action.onClick()
}

function onPointerDown(event: PointerEvent) {
  const target = event.target as Node | null
  if (trigger.value?.contains(target) || menu.value?.contains(target)) return
  open.value = false
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') open.value = false
}

function closeMenu() {
  open.value = false
}

function removeListeners() {
  window.removeEventListener('pointerdown', onPointerDown, true)
  window.removeEventListener('keydown', onKeydown)
  window.removeEventListener('scroll', closeMenu, true)
  window.removeEventListener('resize', closeMenu)
}

watch(open, (value) => {
  if (value) {
    window.addEventListener('pointerdown', onPointerDown, true)
    window.addEventListener('keydown', onKeydown)
    window.addEventListener('scroll', closeMenu, true)
    window.addEventListener('resize', closeMenu)
  } else {
    removeListeners()
  }
})

onBeforeUnmount(removeListeners)
</script>

<template>
  <div class="sys-row-actions">
    <button
      v-for="action in inline"
      :key="action.key"
      type="button"
      class="btn"
      :class="{ 'btn-danger': action.danger }"
      :disabled="action.disabled"
      :title="action.title"
      @click="action.onClick()"
    >
      {{ action.label }}
    </button>
    <button
      v-if="overflow.length"
      ref="trigger"
      type="button"
      class="btn row-actions-more"
      :class="{ 'is-open': open }"
      aria-haspopup="menu"
      :aria-expanded="open"
      aria-label="更多操作"
      title="更多操作"
      @click="toggleMenu"
    >
      <Icon name="more" :size="15" />
    </button>
    <Teleport v-if="overflow.length" :to="portalTarget">
      <div
        v-if="open"
        ref="menu"
        class="row-actions-menu"
        role="menu"
        aria-label="更多操作"
        :style="menuStyle"
      >
        <button
          v-for="action in overflow"
          :key="action.key"
          type="button"
          role="menuitem"
          :class="{ danger: action.danger }"
          :disabled="action.disabled"
          :title="action.title"
          @click="run(action)"
        >
          {{ action.label }}
        </button>
      </div>
    </Teleport>
  </div>
</template>

<style scoped lang="scss">
.row-actions-more {
  padding-inline: 6px;

  &.is-open {
    border-color: var(--center-ring);
    color: var(--center-accent);
  }
}

.row-actions-menu {
  position: fixed;
  z-index: 90;
  display: grid;
  gap: 2px;
  min-width: 128px;
  padding: 4px;
  border: 1px solid var(--ui-border);
  border-radius: 10px;
  background: var(--ui-menu);
  box-shadow: var(--ui-menu-shadow);

  button {
    padding: 7px 10px;
    border: 0;
    border-radius: 7px;
    background: transparent;
    color: var(--ui-ink);
    font-size: 12px;
    font-weight: 550;
    text-align: left;
    white-space: nowrap;
    cursor: pointer;

    &:hover:not(:disabled) {
      background: var(--ui-control-hover);
    }

    &:disabled {
      opacity: 0.45;
      cursor: not-allowed;
    }

    &.danger {
      color: var(--ui-danger);
    }
  }
}
</style>
