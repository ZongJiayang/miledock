import type { Workspace } from '@/api/types'

/** 桌面分组只影响个人空间的归类，与工具集的分类相互独立。 */
export function countInGroup(state: Workspace, id: string) {
  return state.apps.filter((a) => !a.deleted && a.owned && a.group === id).length
}

function usable(state: Workspace, name: string, except = '') {
  const value = name.trim()
  return (
    !!value && value.length <= 16 && !state.groups.some((g) => g.name === value && g.id !== except)
  )
}

export function addGroup(state: Workspace, name: string) {
  if (!usable(state, name)) throw new Error('分组名不能为空或重复')
  const group = { id: 'g' + Date.now(), name: name.trim() }
  state.groups.push(group)
  return group
}

export function renameGroup(state: Workspace, id: string, name: string) {
  if (!usable(state, name, id)) throw new Error('分组名不能为空或重复')
  const group = state.groups.find((g) => g.id === id)
  if (group) group.name = name.trim()
}

/** 删除分组只把其中的工具归为未分组，不删除工具。 */
export function deleteGroup(state: Workspace, id: string) {
  state.groups = state.groups.filter((g) => g.id !== id)
  state.apps.forEach((a) => {
    if (a.group === id) a.group = ''
  })
}

export function moveTools(state: Workspace, ids: number[], group: string) {
  for (const id of ids) {
    const tool = state.apps[id]
    if (tool && !tool.deleted) tool.group = group
  }
}
