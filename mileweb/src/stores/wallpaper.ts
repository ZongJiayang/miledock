import { nextTick, shallowRef } from 'vue'
import { defineStore } from 'pinia'
import defaultImage from '@/assets/desktop-alpine-lake.jpg'
import { useWorkspace } from './workspace'

const asset = (path: string) => import.meta.env.BASE_URL + 'wallpapers/' + path

/** 内置壁纸的缩略图与高清图分开发布，列表只引用缩略图。 */
export const presets = [
  { id: 'alpine', name: '暮色山湖', thumbnail: asset('alpine-thumb.jpg'), src: defaultImage },
  { id: 'coast', name: '雾色海岸', thumbnail: asset('coast-thumb.jpg'), src: asset('coast.jpg') },
  { id: 'desert', name: '晚霞峡谷', thumbnail: asset('desert-thumb.jpg'), src: asset('desert.jpg') },
]

export const defaultWallpaper = { kind: 'preset', id: presets[0].id } as const
const oldThemes = [
  { id: 'dawn', name: '清晨薄雾', filter: 'hue-rotate(24deg) saturate(.78) brightness(1.08)' },
  { id: 'night', name: '深蓝夜色', filter: 'hue-rotate(35deg) brightness(.62) saturate(.9)' },
]

/** 应用后只保留当前选择，本地图像与选择在同一个事务中保存。 */
export type WallpaperChoice =
  | { kind: 'preset'; id: string }
  | { kind: 'color'; color: string }
  | { kind: 'local'; name: string; image: Blob }

interface WallpaperView {
  name: string
  src?: string
  color?: string
  filter?: string
}

function describeWallpaper(choice: WallpaperChoice): WallpaperView {
  switch (choice.kind) {
    case 'color':
      return { name: choice.color, color: choice.color }
    case 'local':
      return { name: choice.name, src: URL.createObjectURL(choice.image) }
    case 'preset': {
      const legacy = oldThemes.find((entry) => entry.id === choice.id)
      const preset = presets.find((entry) => entry.id === choice.id) ?? presets[0]
      return legacy ? { ...legacy, src: defaultImage } : { name: preset.name, src: preset.src }
    }
  }
}

export async function loadWallpaperImage(src: string) {
  const image = new Image()
  image.src = src
  await image.decode()
  return image
}

// 使用独立数据库保存 Blob，避免把大图编码进工作区的同步备份。
function openWallpaperDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open('miledock-wallpaper', 1)
    request.onupgradeneeded = () => request.result.createObjectStore('preferences')
    request.onsuccess = () => resolve(request.result)
    request.onerror = () => reject(request.error)
  })
}

async function readChoice(): Promise<WallpaperChoice | undefined> {
  const db = await openWallpaperDb()
  try {
    return await new Promise((resolve, reject) => {
      const request = db.transaction('preferences').objectStore('preferences').get('current')
      request.onsuccess = () => resolve(request.result)
      request.onerror = () => reject(request.error)
    })
  } finally {
    db.close()
  }
}

async function saveChoice(choice: WallpaperChoice) {
  const db = await openWallpaperDb()
  try {
    await new Promise<void>((resolve, reject) => {
      const transaction = db.transaction('preferences', 'readwrite')
      transaction.oncomplete = () => resolve()
      transaction.onabort = () => reject(transaction.error)
      transaction.objectStore('preferences').put(choice, 'current')
    })
  } finally {
    db.close()
  }
}

/** 桌面与工作台共用已应用的壁纸，预览图由壁纸库单独管理。 */
export const useWallpaper = defineStore('wallpaper', () => {
  const workspace = useWorkspace()
  const legacy = oldThemes[workspace.wall - 1]
  const initial: WallpaperChoice = legacy ? { kind: 'preset', id: legacy.id } : defaultWallpaper
  const choice = shallowRef<WallpaperChoice>(initial)
  const view = shallowRef(describeWallpaper(initial))
  const ready = shallowRef(false)

  async function show(next: WallpaperChoice) {
    const previous = choice.value.kind === 'local' ? view.value.src : undefined
    view.value = describeWallpaper(next)
    choice.value = next
    if (previous) {
      await nextTick()
      URL.revokeObjectURL(previous)
    }
  }

  async function restore() {
    try {
      const saved = await readChoice()
      // 刷新时先等已选高清图解码，图像暂时不可用时保留默认背景。
      const src = saved?.kind === 'preset' ? describeWallpaper(saved).src : undefined
      if (src && src !== view.value.src) await loadWallpaperImage(src)
      if (saved) await show(saved)
    } catch {
      // 浏览器禁用本地存储时仍可展示原有壁纸并打开壁纸库。
    } finally {
      ready.value = true
    }
  }

  const restored = restore()

  async function apply(next: WallpaperChoice) {
    await restored
    await saveChoice(next)
    await show(next)
  }

  return { choice, view, ready, apply }
})
