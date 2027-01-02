<script setup lang="ts">
import { computed, nextTick, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import UserAvatar from './UserAvatar.vue'
import ProfileCover from './ProfileCover.vue'
import type { Profile } from '@/api/types'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

const router = useRouter()
const store = useWorkspace()
const ui = useUi()
const paints = ['#bcecd5', '#ffd6b0', '#c5e2ff', '#ffd0de', '#e1f1ea']

// 修改先写入表单副本，右侧实时预览；保存或取消前不影响账号资料。
const draft = reactive<Profile>({ ...store.me, show: [...store.me.show] })
const picker = ref<HTMLInputElement>()
const validHandle = computed(() => /^[a-zA-Z0-9_]{3,20}$/.test(draft.handle))

function reset() {
  Object.assign(draft, store.me, { show: [...store.me.show] })
}

function pickTone(index: number) {
  draft.picture = ''
  draft.tone = index
}

// 头像统一裁成正方形 JPEG，限制体积后再写入本地资料。
async function pick(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  try {
    if (!/^image\/(jpeg|png|webp)$/.test(file.type) || file.size > 5 * 1024 ** 2) throw new Error()
    const image = await createImageBitmap(file)
    const side = Math.min(image.width, image.height)
    const canvas = document.createElement('canvas')
    canvas.width = canvas.height = 240
    canvas.getContext('2d')!.drawImage(
      image,
      (image.width - side) / 2,
      (image.height - side) / 2,
      side,
      side,
      0,
      0,
      240,
      240,
    )
    image.close()
    draft.picture = canvas.toDataURL('image/jpeg', 0.88)
  } catch {
    ui.toast('请使用 5 MB 内的 JPG、PNG 或 WebP 图片')
  }
}

async function save() {
  draft.name = draft.name.trim()
  draft.handle = draft.handle.trim()
  draft.bio = draft.bio.trim()
  if (!draft.name) return ui.toast('请填写昵称')
  if (!validHandle.value) return ui.toast('主页标识需为 3–20 位字母、数字或下划线')
  Object.assign(store.me, draft)
  // 等本地写入完成后再提示结果。
  await nextTick()
  ui.toast(store.saved ? '个人资料已保存' : '资料仅本次有效，本地存储不可用')
}

function toggleTheme() {
  store.theme = store.theme === 'dark' ? 'light' : 'dark'
}
</script>

<template>
  <div class="row spread">
    <h1>个人信息</h1>
    <button class="ghost" @click="router.push('/space')">查看作品主页 ↗</button>
  </div>
  <div class="memberGrid">
    <form class="panel" @submit.prevent="save">
      <h3>基本资料</h3>
      <div class="row avatarEdit">
        <UserAvatar :user="draft" :size="76" />
        <div>
          <input
            ref="picker" type="file" hidden accept="image/jpeg,image/png,image/webp"
            aria-label="选择头像" @change="pick"
          >
          <button type="button" class="ghost" @click="picker?.click()">更换头像</button>
          <button type="button" class="subtle" @click="draft.picture = ''">用首字头像</button>
          <div class="sample">
            <button
              v-for="(paint, index) in paints" :key="paint" type="button"
              :aria-label="'头像底色 ' + (index + 1)" :class="{ selected: draft.tone === index && !draft.picture }"
              :style="{ background: paint }" @click="pickTone(index)"
            />
          </div>
        </div>
      </div>
      <label>昵称<input v-model="draft.name" required maxlength="16"></label>
      <label>作品主页标识
        <input
          v-model="draft.handle" required pattern="[a-zA-Z0-9_]{3,20}" maxlength="20"
          title="3 至 20 位字母、数字或下划线"
        >
      </label>
      <small>可使用 3–20 位字母、数字或下划线</small>
      <label>个人简介
        <textarea v-model="draft.bio" maxlength="100" rows="3" placeholder="介绍一下自己和你的作品" />
      </label>
      <div class="row spread">
        <small>以上资料会展示在作品主页</small>
        <small>{{ draft.bio.length }} / 100</small>
      </div>
      <hr>
      <div class="row spread">
        <button type="button" class="ghost" @click="reset">取消修改</button>
        <button class="primary">保存修改</button>
      </div>
    </form>
    <div>
      <div class="panel previewCard">
        <ProfileCover />
        <div class="previewBody">
          <UserAvatar :user="draft" :size="90" />
          <h2>{{ draft.name || '你的昵称' }}</h2>
          <small>@{{ draft.handle }}</small>
          <p>{{ draft.bio }}</p>
          <br>
          <span class="mini">作品主页预览</span>
        </div>
      </div>
      <div class="panel">
        <h3>账号与偏好</h3>
        <p class="sub">mile@example.com · 演示账号</p>
        <hr>
        <div class="row spread">
          外观
          <button class="ghost" type="button" @click="toggleTheme">
            <Icon name="moon" :size="15" />切换深浅色
          </button>
        </div>
        <hr>
        <div class="row spread">
          本地数据
          <button class="ghost" @click="router.push('/data')">数据与备份</button>
        </div>
        <hr>
        <button class="danger" @click="store.logout()">退出登录</button>
      </div>
    </div>
  </div>
</template>
