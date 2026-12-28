/** 前四个颜色决定天空渐变，其余是远山、湖面和两侧树林的色板。 */
const palettes = [
  ['#243979', '#8374c3', '#f4a4a4', '#ffce96', '#825f99', '#554c8b', '#363a71', '#182853', '#101d40'],
  ['#112447', '#20567a', '#3d9c9c', '#f2cc99', '#4f9596', '#346d82', '#1b516a', '#112f50', '#0c2035'],
  ['#100f30', '#30245e', '#6a509a', '#bd89b9', '#513e74', '#392d64', '#292453', '#191c40', '#11142e'],
]

export const wallpapers = ['暮色湖畔', '青山薄雾', '紫夜星河'].map((name, index) => ({
  name,
  background: 'linear-gradient(' + palettes[index].slice(0, 4).join(',') + ')',
}))

/** 复用 V9 的分层场景与固定随机种子，相同尺寸下重绘时星星、云和树木保持不动。 */
export function drawLandscape(canvas: HTMLCanvasElement, wallpaper: number) {
  const ctx = canvas.getContext('2d')
  const w = canvas.clientWidth
  const h = canvas.clientHeight
  if (!ctx || !w || !h) return
  const palette = palettes[wallpaper] ?? palettes[0]
  const ratio = Math.min(2, window.devicePixelRatio || 1)
  canvas.width = w * ratio
  canvas.height = h * ratio
  ctx.scale(ratio, ratio)

  let seed = 421
  const rand = () => ((seed = (seed * 16807) % 2147483647) / 2147483647)
  const gradient = (top: number, bottom: number, colors: string[]) => {
    const fill = ctx.createLinearGradient(0, top, 0, bottom)
    colors.forEach((color, i) => fill.addColorStop(i / (colors.length - 1), color))
    return fill
  }

  const horizon = h * 0.676
  const sx = w * 0.78
  const sy = h * 0.526
  const radius = Math.min(w * 0.054, h * 0.07)
  ctx.fillStyle = gradient(0, horizon, palette.slice(0, 4))
  ctx.fillRect(0, 0, w, h)
  for (let n = 0; n < 185; n++) {
    const x = rand() * w
    const y = rand() * h * 0.45
    ctx.fillStyle = 'rgba(255,255,255,' + rand() * 0.66 + ')'
    ctx.fillRect(x, y, 1.6, 1.6)
  }
  const glow = ctx.createRadialGradient(sx, sy, radius, sx, sy, radius * 5)
  glow.addColorStop(0, '#fff7bd7a')
  glow.addColorStop(1, '#ffdba000')
  ctx.fillStyle = glow
  ctx.fillRect(0, 0, w, horizon)
  ctx.fillStyle = '#fff1c9'
  ctx.beginPath()
  ctx.arc(sx, sy, radius, 0, Math.PI * 2)
  ctx.fill()
  for (let n = 0; n < 43; n++) {
    const x = rand() * w
    const y = (0.33 + rand() * 0.27) * h
    ctx.fillStyle = '#ffe0db28'
    ctx.beginPath()
    ctx.ellipse(x, y, w * rand() * 0.13, rand() * h * 0.004, -0.025, 0, Math.PI * 2)
    ctx.fill()
  }

  // 三层山体依次覆盖，湖面高光围绕太阳的水平坐标展开。
  for (let i = 0; i < 3; i++) {
    ctx.beginPath()
    ctx.moveTo(0, horizon)
    for (let x = 0; x <= w + 2; x += 2) {
      const t = x / w
      const y = 0.57 + i * 0.043 - 0.15 * Math.abs(t - 0.62)
        + 0.037 * Math.sin(t * 13 + i * 4) + 0.021 * Math.sin(t * 29 + i * 5)
        + 0.009 * Math.sin(t * 53 + i) + 0.004 * Math.sin(t * 120) + rand() * 0.003
      ctx.lineTo(x, y * h)
    }
    ctx.lineTo(w, horizon)
    ctx.fillStyle = palette[i + 4]
    ctx.fill()
  }
  ctx.fillStyle = gradient(horizon, h, [palette[5], palette[6], palette[8]])
  ctx.fillRect(0, horizon, w, h - horizon)
  for (let i = 0; i < 1100; i++) {
    const x = rand() * w
    const y = rand() * (h - horizon)
    ctx.fillStyle = Math.abs(x - sx) < rand() * (radius + y * 0.7) ? '#ffc99e52' : '#ded7ff19'
    ctx.fillRect(x, horizon + y, rand() * w * 0.034, rand() * 1.8)
  }

  // 向中间逐层收窄的树林，右侧通过镜像画布绘制。
  for (const side of [0, 1]) {
    ctx.save()
    if (side) {
      ctx.translate(w, 0)
      ctx.scale(-1, 1)
    }
    for (let n = 0; n < 3; n++) {
      ctx.fillStyle = palette[6 + n]
      const length = w * (0.48 - n * 0.106 - side * 0.056)
      for (let x = 0; x < length; x++) {
        const t = x / length
        const y = h * (0.54 + 0.092 * n + 0.2 * t + 0.29 * t ** 5 + 0.017 * Math.sin(t * 10 + n + side))
        ctx.fillRect(x, y, 1.4, h - y)
        if (rand() >= 0.16) continue
        const size = h * (0.035 + rand() * 0.13) * (1 - t) * (n + 1) * 0.61
        ctx.beginPath()
        ctx.moveTo(x, y - size)
        for (let k = 1; k <= 7; k++) {
          const a = k * size * 0.024
          const b = y - size + (size * k) / 6
          ctx.lineTo(x - a, b)
          ctx.lineTo(x + a, b)
          ctx.lineTo(x, b - size * 0.32)
        }
        ctx.fill()
      }
    }
    ctx.restore()
  }
  ctx.strokeStyle = palette[6]
  ctx.lineWidth = 1.6
  for (let i = 0; i < 6; i++) {
    const x = w * (0.104 + rand() * 0.15)
    const y = h * (0.32 + rand() * 0.105)
    const z = 3 + rand() * 6
    ctx.beginPath()
    ctx.moveTo(x - z, y)
    ctx.quadraticCurveTo(x - z * 0.4, y - 1, x, y + 3)
    ctx.quadraticCurveTo(x + z * 0.5, y - 2, x + z, y - 2)
    ctx.stroke()
  }
}
