import { nextTick, shallowRef } from 'vue'
import { defineStore } from 'pinia'
import alpineImage from '@/assets/desktop-alpine-lake.jpg'
import { useWorkspace } from './workspace'

const asset = (path: string) => import.meta.env.BASE_URL + 'wallpapers/' + path

/** 内置壁纸的缩略图与高清图分开发布，列表只引用缩略图。 */
export const presets = [
  { id: 'alpine', name: '暮色山湖', thumbnail: asset('alpine-thumb.jpg'), src: alpineImage },
  { id: 'coast', name: '雾色海岸', thumbnail: asset('coast-thumb.jpg'), src: asset('coast.jpg') },
  { id: 'desert', name: '晚霞峡谷', thumbnail: asset('desert-thumb.jpg'), src: asset('desert.jpg') },
]

export const defaultWallpaper = { kind: 'color', color: '#163b3c' } as const
// 与入口页首屏脚本共用此键，只保存纯色标记，图片及其选择仍由 IndexedDB 管理。
const startupColorKey = 'miledock.wallpaper.startup-color'
const hexColor = /^#[0-9a-f]{6}$/i

function readStartupColor() {
  try {
    const color = localStorage.getItem(startupColorKey)
    if (color && hexColor.test(color)) return color
  } catch {
    // 浏览器未开放存储时使用默认纯色。
  }
  return defaultWallpaper.color
}

function saveStartupColor(choice: WallpaperChoice) {
  try {
    if (choice.kind === 'color') localStorage.setItem(startupColorKey, choice.color)
    else localStorage.removeItem(startupColorKey)
  } catch {
    // IndexedDB 已保存选择，首屏镜像写入失败不影响应用壁纸。
  }
}
const oldThemes = [
  { id: 'dawn', name: '清晨薄雾', filter: 'hue-rotate(24deg) saturate(.78) brightness(1.08)' },
  { id: 'night', name: '深蓝夜色', filter: 'hue-rotate(35deg) brightness(.62) saturate(.9)' },
]

/** 应用后只保留当前选择，本地图像与选择在同一个事务中保存。 */
export type WallpaperChoice =
  | { kind: 'preset'; id: string }
  | { kind: 'color'; color: string }
  | { kind: 'local'; name: string; image: Blob }
  // 图库壁纸同时保存素材 ID 与图片副本：断网或退出登录时仍可恢复，素材 ID 用于登记使用引用。
  | { kind: 'gallery'; assetId: number; name: string; image: Blob }

interface WallpaperView {
  name: string
  src?: string
  color: string
  filter?: string
}

function describeWallpaper(choice: WallpaperChoice): WallpaperView {
  switch (choice.kind) {
    case 'color':
      return {
        name: choice.color === defaultWallpaper.color ? '墨青' : choice.color,
        color: choice.color,
      }
    case 'local':
      return { name: choice.name, src: URL.createObjectURL(choice.image), color: defaultWallpaper.color }
    case 'gallery':
      return { name: choice.name, src: URL.createObjectURL(choice.image), color: defaultWallpaper.color }
    case 'preset': {
      const legacy = oldThemes.find((entry) => entry.id === choice.id)
      const preset = presets.find((entry) => entry.id === choice.id)
      if (legacy) return { ...legacy, src: alpineImage, color: defaultWallpaper.color }
      if (preset) return { name: preset.name, src: preset.src, color: defaultWallpaper.color }
      return describeWallpaper(defaultWallpaper)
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

function releaseView(choice: WallpaperChoice, view: WallpaperView) {
  if ((choice.kind === 'local' || choice.kind === 'gallery') && view.src) URL.revokeObjectURL(view.src)
}

async function prepareView(choice: WallpaperChoice) {
  const view = describeWallpaper(choice)
  try {
    if (view.src) await loadWallpaperImage(view.src)
    return view
  } catch (cause) {
    releaseView(choice, view)
    throw cause
  }
}

/** 桌面与工作台共用已应用的壁纸。图片解码完毕后才替换当前背景。 */
export const useWallpaper = defineStore('wallpaper', () => {
  const workspace = useWorkspace()
  const choice = shallowRef<WallpaperChoice>({ kind: 'color', color: readStartupColor() })
  const view = shallowRef(describeWallpaper(choice.value))
  const restoring = shallowRef(true)
  let applied = false

  function show(next: WallpaperChoice, nextView: WallpaperView) {
    const previousChoice = choice.value
    const previousView = view.value
    view.value = nextView
    choice.value = next
    void nextTick(() => releaseView(previousChoice, previousView))
  }

  async function restore() {
    try {
      const legacy = oldThemes[workspace.wall - 1]
      const saved = await readChoice() ??
        (legacy ? { kind: 'preset', id: legacy.id } : defaultWallpaper)
      const restoredView = await prepareView(saved)
      // 网络较慢时用户仍可应用其他壁纸，旧恢复任务不能覆盖新选择。
      if (applied) {
        releaseView(saved, restoredView)
        return
      }
      show(saved, restoredView)
      saveStartupColor(saved)
    } catch {
      // 已选图片暂不可用时，保留首屏纯色。
    } finally {
      restoring.value = false
    }
  }

  const restored = restore()

  async function apply(next: WallpaperChoice) {
    const nextView = await prepareView(next)
    try {
      await saveChoice(next)
    } catch (cause) {
      releaseView(next, nextView)
      throw cause
    }
    applied = true
    restoring.value = false
    show(next, nextView)
    saveStartupColor(next)
  }

  return { choice, view, restoring, apply, whenRestored: () => restored }
})
