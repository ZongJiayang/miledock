import { request } from './auth'
import type { DeskTag } from './types'

/** 默认标签：管理端维护，未登录或首次登录进入我的空间时按「已启用且展示」下发。 */
export interface DefaultTag {
  id: number
  name: string
  url: string
  icon: string | null
  color: string | null
  /** 分组名称，首次进入桌面时作为同名文件夹，空表示不放入文件夹。 */
  groupName: string | null
  /** 启停状态，停用的标签不会下发到桌面。 */
  status: 'ENABLED' | 'DISABLED'
  /** 是否展示：为 true 时在未登录或首次登录进入我的空间时展示。 */
  visible?: boolean
  sort: number
  createTime?: string | null
  updateTime?: string | null
}

/** 新增、编辑与批量导入共用的标签字段。 */
export interface DefaultTagInput {
  name: string
  url: string
  icon?: string | null
  color?: string | null
  groupName?: string | null
  sort?: number
  /** 未传时新建默认展示，编辑时保持原值。 */
  visible?: boolean
}

export interface DefaultTagUpdateInput extends DefaultTagInput {
  id: number
}

export interface DefaultTagImportResult {
  created: number
  skipped: number
}

/** 默认标签底色缺省时循环使用的浅色底，与内置默认标签色板保持一致。 */
const fallbackSurfaces = [
  '#e2e8ef',
  '#fbdfe9',
  '#fce4dc',
  '#f3eadc',
  '#e8e0fb',
  '#f8dede',
  '#dceafa',
  '#d9f0e1',
  '#e1ede2',
  '#e3e7ff',
  '#fce6d7',
  '#e8e9ed',
]

/** 默认标签管理下发的桌面标签编号为 tag-{主键}；用户自建书签带随机后缀，不会命中。 */
export function isManagedDefaultTagId(id: string): boolean {
  return /^tag-\d+$/.test(id)
}

/** 将后端默认标签映射为桌面标签，保持编号规则与桌面默认文件夹分组一致。 */
export function defaultTagsToDeskTags(list: DefaultTag[]): DeskTag[] {
  return list
    // flatMap 保留原列表下标，隐藏或停用的标签不会改变其他标签的兜底底色顺序。
    .flatMap((tag, index) => {
      if (tag.status === 'DISABLED') return []
      if (tag.visible === false) return []
      const name = String(tag.name ?? '').trim().slice(0, 40)
      if (!name || !tag.url) return []
      return [{
        id: `tag-${tag.id}`,
        name,
        url: String(tag.url ?? ''),
        text: name.slice(0, 1).toUpperCase(),
        color: tag.color || fallbackSurfaces[index % fallbackSurfaces.length],
        icon: tag.icon ?? '',
      }]
    })
}

/**
 * 无登录态下用默认标签管理下发的标签刷新空间默认标签：
 * 默认标签以管理端「已启用且展示」的列表为准，用户自建的标签原样保留在末尾。
 */
export function mergeDefaultDeskTags(current: DeskTag[], list: DefaultTag[]): DeskTag[] {
  const defaults = defaultTagsToDeskTags(list)
  const custom = current.filter((tag) => !isManagedDefaultTagId(tag.id))
  return [...defaults, ...custom]
}

/** 系统管理中的默认标签管理接口。 */
export const defaultTagApi = {
  list: () => request<DefaultTag[]>({ scope: 'adminApi', path: '/app/defaultTag/list' }),
  create: (input: DefaultTagInput) =>
    request<DefaultTag>({ scope: 'adminApi', method: 'POST', path: '/app/defaultTag/create', body: input }),
  update: (input: DefaultTagUpdateInput) =>
    request<boolean>({ scope: 'adminApi', method: 'POST', path: '/app/defaultTag/update', body: input }),
  delete: (id: number) =>
    request<boolean>({ scope: 'adminApi', method: 'POST', path: '/app/defaultTag/delete', body: { id } }),
  updateStatus: (id: number, status: DefaultTag['status']) =>
    request<boolean>({
      scope: 'adminApi',
      method: 'POST',
      path: '/app/defaultTag/updateStatus',
      body: { id, status },
    }),
  import: (tags: DefaultTagInput[]) =>
    request<DefaultTagImportResult>({
      scope: 'adminApi',
      method: 'POST',
      path: '/app/defaultTag/import',
      body: { tags },
    }),
}

/** 公开只读接口：未登录与游客进入桌面时同样可读取已启用且展示的默认标签。 */
export const defaultTagPublicApi = {
  list: () => request<DefaultTag[]>({ path: '/defaultTag/list' }),
}
