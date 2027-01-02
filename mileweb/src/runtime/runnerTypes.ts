/** 运行器窗口共享类型：满屏 / 窗口模式与窗口矩形、贴边分屏区域。 */
export type RunnerMode = 'fullscreen' | 'window'
/** free 为自由窗口，其余为贴边分屏与最大化（与 Windows 贴靠一致）。 */
export type WinPlace = 'free' | 'max' | 'left' | 'right' | 'tl' | 'tr' | 'bl' | 'br'
export type SnapZone = Exclude<WinPlace, 'free'>
export interface WinRect {
  x: number
  y: number
  w: number
  h: number
}
