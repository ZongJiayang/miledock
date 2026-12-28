<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import CardArt from '@/components/CardArt.vue'
import UserAvatar from './UserAvatar.vue'
import ProfileCover from './ProfileCover.vue'
import { releaseView } from '@/api/tools'
import { useWorkspace } from '@/stores/workspace'
import { useUi } from '@/stores/ui'

// 作品主页对外只展示勾选过的已发布作品。登录用户可切换到访客视角预览。
const route = useRoute()
const router = useRouter()
const store = useWorkspace()
const ui = useUi()
const owner = computed(() => store.isAccount && route.query.view !== 'visitor')
const shown = computed(() =>
  store.works
    .filter((work) => work.status === 'published' && store.me.show.includes(work.id))
    .map(releaseView),
)
</script>

<template>
  <div class="panel spaceCard">
    <ProfileCover />
    <div class="publicHead">
      <UserAvatar :user="store.me" :size="110" />
      <div class="bio">
        <h1>{{ store.me.name }} <span class="handle">@{{ store.me.handle }}</span></h1>
        <p>{{ store.me.bio }}</p>
      </div>
      <div class="actions">
        <template v-if="owner">
          <button class="ghost" @click="router.push({ path: '/space', query: { view: 'visitor' } })">访客视角</button>
          <button class="primary" @click="router.push('/profile')">编辑资料</button>
        </template>
        <button v-else-if="store.isAccount" class="ghost" @click="router.push('/space')">退出访客视角</button>
        <button v-else class="ghost" @click="ui.open('login')">{{ store.isGuest ? '账密登录' : '登录体验' }}</button>
      </div>
    </div>
  </div>
  <div class="row spread gallery">
    <h2>作品展示　<small>{{ shown.length }} 个作品</small></h2>
    <span v-if="!owner" class="mini">访客预览</span>
  </div>
  <div class="grid">
    <article
      v-for="work in shown" :key="work.id" class="card" tabindex="0" :aria-label="'打开 ' + work.name"
      @click="ui.run(work.id)" @keydown.enter="ui.run(work.id)"
    >
      <div class="thumb"><CardArt :id="work.id" /></div>
      <div class="info">
        <div class="row spread"><b class="cut">{{ work.name }}</b><Icon name="box" :size="17" /></div>
        <p class="muted cut">{{ work.desc }}</p>
      </div>
    </article>
  </div>
  <div v-if="!shown.length" class="panel empty">暂时还没有展示的已发布作品</div>
</template>
