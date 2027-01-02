import type { GalleryAsset } from '@/api/gallery'

export interface GalleryCategory {
  code: string
  name: string
  icon: string
}

/** 左侧分类导航与素材选择器共用的分类定义；素材可同时属于多个分类，未归类素材不在任何业务分类内。 */
export const GALLERY_CATEGORIES: GalleryCategory[] = [
  { code: 'all', name: '全部素材', icon: 'grid' },
  { code: 'space', name: '我的空间', icon: 'pic' },
  { code: 'storybook', name: '安静书', icon: 'layers' },
  { code: 'app', name: '应用素材', icon: 'box' },
  { code: 'icon', name: '自定义图标', icon: 'star' },
  { code: 'uncategorized', name: '未分类', icon: 'folder' },
]

/** 新建/编辑素材时可勾选的业务分类，不包含「全部」「未分类」两个筛选项。 */
export const GALLERY_ASSIGNABLE_CATEGORIES = GALLERY_CATEGORIES.filter(
  (item) => item.code !== 'all' && item.code !== 'uncategorized',
)

export const GALLERY_FILE_TYPES = ['PNG', 'JPEG', 'WEBP', 'GIF', 'SVG'] as const

export function galleryCategoryName(code: string): string {
  return GALLERY_CATEGORIES.find((item) => item.code === code)?.name ?? code
}

export function formatGallerySize(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes < 0) return '—'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 ** 2) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 ** 2).toFixed(2)} MB`
}

export function formatGalleryDimensions(asset: Pick<GalleryAsset, 'width' | 'height' | 'fileType'>): string {
  if (!asset.width || !asset.height) return asset.fileType === 'SVG' ? '矢量图' : '—'
  return `${asset.width} × ${asset.height}`
}

const galleryDate = new Intl.DateTimeFormat('zh-CN', { dateStyle: 'medium', timeStyle: 'short' })

export function formatGalleryDate(value: string | null | undefined): string {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : galleryDate.format(date)
}
