import { reactive } from 'vue'
import type { GalleryAsset } from '@/api/gallery'

export interface GalleryPickerOptions {
  /** 选择器标题，默认「选择图片素材」。 */
  title?: string
  /** 是否可多选，默认单选。 */
  multiple?: boolean
  /** 打开时默认选中的分类，默认 all。 */
  category?: string
  /** 已有素材 ID 打开时预先选中。 */
  initialIds?: number[]
}

interface PickerState {
  open: boolean
  title: string
  multiple: boolean
  category: string
  initialIds: number[]
  resolver: ((assets: GalleryAsset[]) => void) | null
}

const state = reactive<PickerState>({
  open: false,
  title: '选择图片素材',
  multiple: false,
  category: 'all',
  initialIds: [],
  resolver: null,
})

/**
 * 打开全局统一素材选择器。
 * 选择完成返回素材对象（业务侧保存素材 ID 登记引用），取消返回空数组；
 * 选择器只负责挑选素材，不返回图片二进制内容。
 */
export function openGalleryPicker(options: GalleryPickerOptions = {}): Promise<GalleryAsset[]> {
  // 已有未完成的选择器时先按取消处理，避免 Promise 永久挂起。
  if (state.resolver) finishGalleryPicker([])
  state.title = options.title ?? '选择图片素材'
  state.multiple = options.multiple ?? false
  state.category = options.category ?? 'all'
  state.initialIds = [...(options.initialIds ?? [])]
  state.open = true
  return new Promise<GalleryAsset[]>((resolve) => {
    state.resolver = resolve
  })
}

export function finishGalleryPicker(assets: GalleryAsset[]) {
  const resolver = state.resolver
  state.open = false
  state.resolver = null
  state.initialIds = []
  resolver?.(assets)
}

export function useGalleryPickerState() {
  return state
}
