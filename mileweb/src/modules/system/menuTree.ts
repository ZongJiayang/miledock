import { PLACEMENT_LABELS, type MenuItem, type MenuPlacement } from '@/api/menu'

const placements: MenuPlacement[] = ['TOP', 'ACCOUNT', 'APPCENTER']

/** 实际菜单保留后端父子关系，位置和分组只用于展示。 */
export interface MenuBranch {
  key: string
  label: string
  item?: MenuItem
  children: MenuBranch[]
}

export function buildMenuBranches(
  items: MenuItem[],
  placement: MenuPlacement | 'ALL',
  keyword: string,
): MenuBranch[] {
  const query = keyword.trim().toLowerCase()

  function branch(item: MenuItem): MenuBranch | undefined {
    const children = menuBranches(item.children ?? [])
    const text = [item.name, item.code, item.path, item.groupName, item.permissionCode].join(' ')
    if (query && !text.toLowerCase().includes(query) && !children.length) return
    return { key: `menu-${item.id}`, label: item.name, item, children }
  }

  function menuBranches(nodes: MenuItem[]): MenuBranch[] {
    return nodes
      .slice()
      .sort((left, right) => left.sort - right.sort || left.id - right.id)
      .flatMap((item) => branch(item) ?? [])
  }

  return placements.flatMap((position) => {
    if (placement !== 'ALL' && placement !== position) return []
    const groups = new Map<string, MenuBranch>()
    const children: MenuBranch[] = []
    for (const node of menuBranches(items.filter((item) => item.placement === position))) {
      const groupName = node.item?.groupName?.trim()
      if (!groupName) {
        children.push(node)
        continue
      }
      const existing = groups.get(groupName)
      if (existing) {
        existing.children.push(node)
        continue
      }
      const group = { key: `group-${position}-${groupName}`, label: groupName, children: [node] }
      groups.set(groupName, group)
      children.push(group)
    }
    return children.length ? [{ key: position, label: PLACEMENT_LABELS[position], children }] : []
  })
}
