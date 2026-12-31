/** 沙箱数据调用桥接协议：仅暴露 MileDock.invoke，不泄露 Token、内部地址或数据库信息。 */
export const BRIDGE_CHANNEL = 'miledock-appdata'
export const INVOKE_TYPE = 'invoke'
export const RESULT_TYPE = 'invokeResult'
export const MAX_INVOKE_BYTES = 1024 * 1024
const ENDPOINT_CODE = /^[a-z][A-Za-z0-9]{0,47}$/

export interface BridgeInvokeMessage {
  channel: typeof BRIDGE_CHANNEL
  type: typeof INVOKE_TYPE
  nonce: string
  requestId: number
  endpointCode: string
  data: Record<string, unknown>
}

/** 生成每个运行实例独立的随机 nonce。 */
export function createNonce() {
  const bytes = new Uint8Array(16)
  crypto.getRandomValues(bytes)
  return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('')
}

/** 生成注入到隔离文档中的 SDK 脚本，nonce 随实例绑定。 */
export function buildBridgeScript(nonce: string) {
  const source = `(function () {
  var CHANNEL = '${BRIDGE_CHANNEL}';
  var INVOKE_TYPE = '${INVOKE_TYPE}';
  var RESULT_TYPE = '${RESULT_TYPE}';
  var NONCE = ${JSON.stringify(nonce)};
  var TIMEOUT = 15000;
  var pending = {};
  var seq = 0;
  var closed = false;
  function cleanup() {
    closed = true;
    for (var key in pending) {
      if (Object.prototype.hasOwnProperty.call(pending, key)) {
        var item = pending[key];
        clearTimeout(item.timer);
        item.reject(new Error('运行实例已停止'));
      }
    }
    pending = {};
  }
  function invoke(endpointCode, data) {
    return new Promise(function (resolve, reject) {
      if (closed) { reject(new Error('运行实例已停止')); return; }
      if (typeof endpointCode !== 'string' || !/^[a-z][A-Za-z0-9]{0,47}$/.test(endpointCode)) {
        reject(new Error('接口标识格式不合法')); return;
      }
      if (data !== undefined && data !== null && (typeof data !== 'object' || Array.isArray(data))) {
        reject(new Error('调用参数必须是 JSON 对象')); return;
      }
      var payload = data === undefined || data === null ? {} : data;
      var id = ++seq;
      var timer = setTimeout(function () {
        if (pending[id]) { delete pending[id]; reject(new Error('调用超时，请稍后重试')); }
      }, TIMEOUT);
      pending[id] = { resolve: resolve, reject: reject, timer: timer };
      try {
        window.parent.postMessage({ channel: CHANNEL, type: INVOKE_TYPE, nonce: NONCE, requestId: id,
          endpointCode: endpointCode, data: payload }, '*');
      } catch (error) {
        delete pending[id];
        clearTimeout(timer);
        reject(new Error('无法发送调用请求'));
      }
    });
  }
  window.addEventListener('message', function (event) {
    if (event.source !== window.parent) return;
    var message = event.data;
    if (!message || typeof message !== 'object') return;
    if (message.channel !== CHANNEL || message.type !== RESULT_TYPE || message.nonce !== NONCE) return;
    var id = message.requestId;
    if (typeof id !== 'number' || !pending[id]) return;
    var item = pending[id];
    delete pending[id];
    clearTimeout(item.timer);
    if (message.ok) {
      item.resolve(message.data);
    } else {
      var detail = message.error || {};
      var error = new Error(typeof detail.message === 'string' ? detail.message : '调用失败');
      if (detail.code !== undefined && detail.code !== null) error.code = detail.code;
      item.reject(error);
    }
  });
  window.addEventListener('pagehide', cleanup);
  window.addEventListener('unload', cleanup);
  window.MileDock = Object.freeze({ invoke: invoke });
})();`
  // 避免源码中的结束标签提前闭合脚本块。
  return '<script>' + source.replaceAll('</script', '<\\/script') + '</' + 'script>'
}

/** 校验来自 iframe 的调用消息，任何字段不符合协议或体积超限都丢弃。 */
export function parseInvokeMessage(raw: unknown, expectedNonce: string): BridgeInvokeMessage | null {
  if (!expectedNonce || !raw || typeof raw !== 'object' || Array.isArray(raw)) return null
  const message = raw as Record<string, unknown>
  if (message.channel !== BRIDGE_CHANNEL || message.type !== INVOKE_TYPE) return null
  if (typeof message.nonce !== 'string' || message.nonce !== expectedNonce) return null
  const requestId = message.requestId
  if (typeof requestId !== 'number' || !Number.isInteger(requestId) || requestId < 1 || requestId > 2147483647) {
    return null
  }
  const endpointCode = message.endpointCode
  if (typeof endpointCode !== 'string' || !ENDPOINT_CODE.test(endpointCode)) return null
  const data = message.data === undefined || message.data === null ? {} : message.data
  if (typeof data !== 'object' || Array.isArray(data)) return null
  try {
    if (new TextEncoder().encode(JSON.stringify(data)).length > MAX_INVOKE_BYTES) return null
  } catch {
    return null
  }
  return {
    channel: BRIDGE_CHANNEL,
    type: INVOKE_TYPE,
    nonce: expectedNonce,
    requestId,
    endpointCode,
    data: data as Record<string, unknown>,
  }
}
