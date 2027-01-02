import { request } from './auth'

/** 工作区快照：桌面布局、应用分组与书签等，格式与本地备份一致。 */
export interface WorkspaceSnapshot {
  /** 快照 JSON 内容；账号从未保存时为 null。 */
  payload: string | null
  /** 取自最后更新时间的版本，仅用于展示，不做冲突合并。 */
  version: string | null
}

/** 当前登录账号的工作区快照接口。 */
export const workspaceApi = {
  get: () => request<WorkspaceSnapshot>({ path: '/workspace/get' }),
  save: (payload: string) =>
    request<boolean>({ method: 'POST', path: '/workspace/save', body: { payload } }),
}
