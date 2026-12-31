import { Script, createContext } from 'node:vm'

async function execute({ source, event }) {
  // 容器提供安全边界。上下文只提供 JS 标准对象，便于限定函数的开发方式。
  const context = createContext(Object.create(null), {
    codeGeneration: { strings: false, wasm: false },
  })
  const program = new Script(`
    (async () => {
      'use strict';
      const input = JSON.parse(${JSON.stringify(JSON.stringify(event))});
      const execute = async () => {
        ${source}
        if (typeof handler !== 'function') throw new Error('请定义 handler(event)');
        return handler(input);
      };
      const result = await execute();
      if (result === undefined) throw new Error('函数需要返回 JSON 值');
      const output = JSON.stringify({ success: true, result });
      if (!Object.hasOwn(JSON.parse(output), 'result')) throw new Error('函数需要返回 JSON 值');
      return output;
    })()
  `, { filename: 'function.js' })
  return await program.runInContext(context, { timeout: 2000 })
}

try {
  const chunks = []
  for await (const chunk of process.stdin) chunks.push(chunk)
  const input = JSON.parse(Buffer.concat(chunks).toString('utf8'))
  const output = await execute(input)
  if (Buffer.byteLength(output) > 64 * 1024) throw new Error('函数返回结果超过 64 KiB')
  process.stdout.write(output)
} catch (error) {
  const message = typeof error?.message === 'string' ? error.message : 'JavaScript 执行失败'
  process.stdout.write(JSON.stringify({ success: false, error: message.slice(0, 500) }))
}
