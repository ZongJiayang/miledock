import { spawn } from 'node:child_process'
import { randomUUID, timingSafeEqual } from 'node:crypto'
import { createServer } from 'node:http'

const token = process.env.MILEDOCK_FUNCTION_RUNTIME_TOKEN ?? ''
if (token.length < 32) {
  process.stderr.write('请设置至少 32 个字符的 MILEDOCK_FUNCTION_RUNTIME_TOKEN\n')
  process.exit(1)
}

const authorization = Buffer.from('Bearer ' + token)
const host = process.env.MILEDOCK_FUNCTION_RUNTIME_HOST || '127.0.0.1'
const port = Number(process.env.MILEDOCK_FUNCTION_RUNTIME_PORT || '8095')
const image = 'miledock/function-runtime:local'
const requestLimit = 256 * 1024
const outputLimit = 64 * 1024
const maxConcurrent = 2
let running = 0

function send(response, status, body) {
  response.writeHead(status, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' })
  response.end(JSON.stringify(body))
}

function authorized(value) {
  const actual = Buffer.from(value ?? '')
  return authorization.length === actual.length && timingSafeEqual(authorization, actual)
}

async function readInput(request) {
  const chunks = []
  let size = 0
  for await (const bytes of request.iterator({ destroyOnReturn: false })) {
    size += bytes.length
    if (size > requestLimit) return
    chunks.push(bytes)
  }
  const input = JSON.parse(Buffer.concat(chunks).toString('utf8'))
  if (typeof input?.source !== 'string' || !input.source.trim()
      || Buffer.byteLength(input.source) > 32 * 1024
      || !input.event || typeof input.event !== 'object' || Array.isArray(input.event)
      || Buffer.byteLength(JSON.stringify(input.event)) > 16 * 1024) return
  return { source: input.source, event: input.event }
}

function removeContainer(name) {
  return new Promise((resolve) => {
    const cleanup = spawn('docker', ['rm', '-f', name], { stdio: 'ignore', windowsHide: true })
    const limit = setTimeout(() => cleanup.kill(), 2000)
    cleanup.once('error', () => { clearTimeout(limit); resolve() })
    cleanup.once('close', () => { clearTimeout(limit); resolve() })
  })
}

async function run(input) {
  const name = 'miledock-js-' + randomUUID()
  const child = spawn('docker', [
    'run', '--rm', '--name', name, '--pull', 'never', '--network', 'none', '--read-only',
    '--cap-drop', 'ALL', '--security-opt', 'no-new-privileges', '--user', '10001:10001',
    '--pids-limit', '32', '--cpus', '0.5', '--memory', '128m', '--memory-swap', '128m',
    '--log-driver', 'none', '-i', image,
  ], { stdio: ['pipe', 'pipe', 'ignore'], windowsHide: true })

  let failure = ''
  let stopped = false
  const chunks = []
  let outputSize = 0

  async function stop(message) {
    if (stopped) return
    stopped = true
    failure = message
    child.stdin.destroy()
    await removeContainer(name)
    child.kill()
  }

  const deadline = setTimeout(() => { void stop('函数执行超时') }, 7000)
  try {
    const code = await new Promise((resolve) => {
      child.on('error', () => resolve(125))
      child.on('close', resolve)
      child.stdin.on('error', () => {})
      child.stdout.on('data', (chunk) => {
        if (stopped) return
        outputSize += chunk.length
        if (outputSize > outputLimit) void stop('函数返回结果超过 64 KiB')
        else chunks.push(chunk)
      })
      child.stdin.end(JSON.stringify(input))
    })
    if (failure) return { status: 200, body: { success: false, error: failure } }
    if (code >= 125 && code <= 127) return { status: 503, body: {} }
    if (code !== 0) {
      return { status: 200, body: { success: false, error: '函数超时、超出资源限制或异常退出' } }
    }
    try {
      const body = JSON.parse(Buffer.concat(chunks).toString('utf8'))
      if (body?.success === true && Object.hasOwn(body, 'result')) return { status: 200, body }
      if (body?.success === false && typeof body.error === 'string') return { status: 200, body }
    } catch {
      // 只转发约定格式的结果，容器原始输出不会返回给用户。
    }
    return { status: 200, body: { success: false, error: '函数未返回有效的 JSON 结果' } }
  } finally {
    clearTimeout(deadline)
  }
}

createServer({ requestTimeout: 10000, headersTimeout: 5000 }, async (request, response) => {
  if (request.method !== 'POST' || request.url !== '/run') return send(response, 404, {})
  if (!authorized(request.headers.authorization)) return send(response, 401, {})
  if (running >= maxConcurrent) return send(response, 429, {})

  running++
  try {
    let input
    try { input = await readInput(request) } catch { return send(response, 400, {}) }
    if (!input) return send(response, 400, {})
    const { status, body } = await run(input)
    send(response, status, body)
  } catch {
    send(response, 503, {})
  } finally {
    running--
  }
}).listen(port, host, () => {
  process.stdout.write('MileDock JavaScript 执行服务已启动\n')
})
