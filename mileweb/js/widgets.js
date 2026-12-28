/* MileDock Widget Plugin System
 * A small plugin kernel for desktop components:
 *   - Builtin plugins are registered in code via MileWidgets.register()
 *   - User plugins are stored per-user via /api/plugins and rendered inside
 *     sandboxed iframes (safe custom HTML/CSS/JS, no parent DOM access)
 *   - Order / enable state / span are persisted through the mock backend
 */
(function (global) {
  const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const WEEK = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六'];
  const registry = new Map();
  const instances = new Map();
  let config = [];
  let tickHandle = null;
  let hostEl = null;
  let ctx = {};

  const DEFAULT_CONFIG = [
    { id: 'builtin-weather', code: 'builtin-weather', name: '天气', desc: '城市天气与未来天气', icon: '☀', span: 1, enabled: true, builtin: true },
    { id: 'builtin-countdown', code: 'builtin-countdown', name: '下班倒计时', desc: '距离 18:00 的实时倒计时', icon: '◷', span: 1, enabled: true, builtin: true },
    { id: 'builtin-anniversary', code: 'builtin-anniversary', name: '纪念日', desc: '出生 / 纪念日累计天数', icon: '✦', span: 1, enabled: true, builtin: true },
    { id: 'builtin-calendar', code: 'builtin-calendar', name: '日历', desc: '当月日历与今日高亮', icon: '▦', span: 1, enabled: true, builtin: true }
  ];

  function register(def) {
    if (!def || !def.code) throw new Error('插件缺少 code');
    registry.set(def.code, def);
  }
  function get(code) { return registry.get(code); }
  function listBuiltins() { return [...registry.values()]; }

  function helpers() {
    return {
      esc,
      openTool: id => ctx.openTool && ctx.openTool(id),
      toast: msg => ctx.toast && ctx.toast(msg),
      saveWorkspace: payload => ctx.saveWorkspace && ctx.saveWorkspace(payload),
      state: global.MileStore.state,
      api: global.MileApi
    };
  }

  // ---- Builtin widget plugin implementations ----

  register({
    code: 'builtin-weather', name: '天气', icon: '☀', builtin: true,
    render(root) {
      const days = ['明天', '周三', '周四', '周五', '周六', '周日'];
      const conds = ['☀', '☁', '☁', '☀', '☀', '☁'];
      const temps = ['0~12°', '0~11°', '0~11°', '2~13°', '4~13°', '3~7°'];
      root.innerHTML = `<div class="w-head"><span class="w-title">济南 <i>◎</i></span><span class="w-tag">°C</span></div>
        <div class="w-body"><span class="w-temp">11°</span><div class="w-cond"><b>晴</b><span>最高 13° 最低 0°</span></div></div>
        <div class="w-forecast">${days.map((d, i) => `<div><span>${d}</span><span>${conds[i]} ${temps[i]}</span></div>`).join('')}</div>`;
    }
  });

  register({
    code: 'builtin-countdown', name: '下班倒计时', icon: '◷', builtin: true,
    render(root) {
      root.dataset.open = 'timer';
      root.innerHTML = `<div class="w-head"><span class="w-title">下班倒计时</span><span class="w-tag">◷</span></div>
        <div class="w-body"><span class="w-countdown" data-role="time">--:--:--</span><div class="w-countdown-sub" data-role="sub"></div></div>
        <div class="w-strip" data-role="days"></div>`;
      root.onclick = () => helpers().openTool('timer');
      this.tick(root);
    },
    tick(root) {
      const d = new Date();
      const end = new Date(d); end.setHours(18, 0, 0, 0);
      const diff = Math.max(0, Math.floor((end - d) / 1000));
      const hh = String(Math.floor(diff / 3600)).padStart(2, '0');
      const mm = String(Math.floor(diff % 3600 / 60)).padStart(2, '0');
      const ss = String(diff % 60).padStart(2, '0');
      const timer = root.querySelector('[data-role=time]');
      if (timer) timer.textContent = `${hh}:${mm}:${ss}`;
      const sub = root.querySelector('[data-role=sub]');
      if (sub) sub.textContent = diff > 0 ? '距离 18:00 下班' : '已下班，好好休息 ✦';
      const strip = root.querySelector('[data-role=days]');
      if (strip) {
        const days = ['周一', '周二', '周三', '周四', '周五', '周六', '周日'];
        const idx = (d.getDay() + 6) % 7;
        strip.innerHTML = days.map((x, i) => `<span style="${i === idx ? 'color:#ffe29a;font-weight:700' : ''}">${x}</span>`).join('');
      }
    }
  });

  register({
    code: 'builtin-anniversary', name: '纪念日', icon: '✦', builtin: true,
    render(root) {
      root.innerHTML = `<div class="w-head"><span class="w-title">宝宝 · 出生已经</span><span class="w-tag">✦</span></div>
        <div class="w-body"><span class="w-days" data-role="days">--</span><span class="w-unit">天</span></div>
        <div class="w-foot" data-role="since"></div>`;
      this.tick(root);
    },
    tick(root) {
      const birth = global.MileStore.state.babyBirthday || '2021-10-09';
      const days = Math.max(0, Math.floor((Date.now() - new Date(birth).getTime()) / 86400000));
      const el = root.querySelector('[data-role=days]');
      if (el) el.textContent = days.toLocaleString('zh-CN');
      const since = root.querySelector('[data-role=since]');
      if (since) since.textContent = birth.replace(/-/g, '/');
    }
  });

  register({
    code: 'builtin-calendar', name: '日历', icon: '▦', builtin: true,
    render(root) {
      root.innerHTML = `<div class="w-head"><span class="w-title" data-role="title"></span><span class="w-tag">农历</span></div>
        <div class="cal-week"><span>一</span><span>二</span><span>三</span><span>四</span><span>五</span><span>六</span><span>日</span></div>
        <div class="cal-days" data-role="cells"></div><div class="cal-foot" data-role="foot"></div>`;
      this.tick(root);
    },
    tick(root) {
      const now = new Date();
      const title = root.querySelector('[data-role=title]');
      if (title) title.textContent = `${now.getFullYear()}年${now.getMonth() + 1}月`;
      const first = new Date(now.getFullYear(), now.getMonth(), 1);
      const start = (first.getDay() + 6) % 7;
      const total = new Date(now.getFullYear(), now.getMonth() + 1, 0).getDate();
      const prevTotal = new Date(now.getFullYear(), now.getMonth(), 0).getDate();
      let cells = '';
      for (let i = start - 1; i >= 0; i--) cells += `<span class="dim">${prevTotal - i}</span>`;
      for (let d = 1; d <= total; d++) cells += `<span class="${d === now.getDate() ? 'today' : ''}">${d}</span>`;
      const rest = (7 - (start + total) % 7) % 7;
      for (let i = 1; i <= rest; i++) cells += `<span class="dim">${i}</span>`;
      const box = root.querySelector('[data-role=cells]');
      if (box) box.innerHTML = cells;
      const foot = root.querySelector('[data-role=foot]');
      if (foot) foot.textContent = `今天 · ${now.getMonth() + 1}月${now.getDate()}日 ${WEEK[now.getDay()]}`;
    }
  });

  // ---- Custom plugin sandbox ----
  const SANDBOX_CSS = `
    *{box-sizing:border-box}html,body{margin:0;width:100%;height:100%;overflow:hidden;color:#fff;font:13px/1.5 Inter,-apple-system,"PingFang SC","Microsoft YaHei",sans-serif;text-shadow:0 1px 4px rgba(0,0,0,.18)}
    .w-head{display:flex;align-items:center;justify-content:space-between;font-size:11px;opacity:.92}
    .w-title{font-weight:600;letter-spacing:.2px}.w-tag{font-size:10px;opacity:.75}
    .cw-main{flex:1;display:flex;flex-direction:column;justify-content:center;min-height:0}
    body{display:flex;flex-direction:column;padding:13px 15px}
    button{font:inherit;cursor:pointer;color:#fff;border:1px solid rgba(255,255,255,.3);background:rgba(255,255,255,.16);border-radius:8px;padding:4px 10px}
    button:hover{background:rgba(255,255,255,.3)}
    input{font:inherit;color:#fff;background:rgba(255,255,255,.14);border:1px solid rgba(255,255,255,.28);border-radius:8px;padding:5px 9px;outline:none}
    input::placeholder{color:rgba(255,255,255,.6)}
    a{color:inherit}
  `;
  function buildSandboxHtml(plugin) {
    const code = String(plugin.code || '');
    const isFull = /<!doctype|<html[\s>]/i.test(code);
    const body = isFull ? code : `<div class="w-head"><span class="w-title">${esc(plugin.icon || '◈')} ${esc(plugin.name)}</span><span class="w-tag">PLUGIN</span></div><div class="cw-main">${code}</div>`;
    return `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><style>${SANDBOX_CSS}</style></head><body>${body}</body></html>`;
  }

  function effectiveConfig() {
    const state = global.MileStore.state;
    const list = Array.isArray(state.plugins) ? state.plugins : [];
    const keyOf = p => p.slug || p.code;
    const byKey = new Map(list.map(p => [keyOf(p), p]));
    const merged = DEFAULT_CONFIG.map(def => {
      const saved = byKey.get(def.code);
      if (saved) byKey.delete(def.code);
      return { ...def, ...saved, id: def.id, builtin: true, code: def.code };
    });
    list.filter(p => !p.builtin && byKey.has(keyOf(p))).forEach(p => merged.push({ ...p, builtin: false }));
    return merged;
  }

  function destroy() {
    if (tickHandle) { clearInterval(tickHandle); tickHandle = null; }
    instances.forEach(inst => { if (inst && typeof inst.destroy === 'function') inst.destroy(); });
    instances.clear();
  }

  function renderAll(host) {
    if (!host) return;
    destroy();
    hostEl = host;
    const list = effectiveConfig().filter(p => p.enabled !== false);
    host.innerHTML = list.map(p => `<section class="glass-widget ${p.builtin ? 'widget-' + esc(p.code.replace('builtin-', '')) : 'widget-custom'}" data-widget="${esc(p.id || p.code)}"${p.span === 2 ? ' style="grid-column:span 2"' : ''}></section>`).join('') ||
      '<div class="glass-widget widget-empty" style="grid-column:1/-1;align-items:center;justify-content:center;font-size:12px;opacity:.8">暂无启用的组件 · 在「后台管理 → 组件插件」中开启或添加</div>';
    host.style.gridTemplateColumns = list.length > 4 ? 'repeat(4,minmax(0,1fr))' : (list.length === 2 || list.length === 1 ? `repeat(${list.length},1fr)` : 'repeat(4,minmax(0,1fr))');
    list.forEach(p => {
      const el = host.querySelector(`[data-widget="${CSS.escape(p.id || p.code)}"]`);
      if (!el) return;
      const def = p.builtin ? registry.get(p.code) : null;
      if (def) {
        const inst = def.render.call(def, el, helpers()) || {};
        instances.set(p.code, inst);
      } else {
        el.innerHTML = `<iframe class="cw-frame" title="${esc(p.name)}" sandbox="allow-scripts" srcdoc="${esc(buildSandboxHtml(p))}"></iframe>`;
      }
      if (p.span === 2) el.style.gridColumn = 'span 2';
    });
    tickHandle = setInterval(() => {
      instances.forEach((inst, code) => {
        const def = registry.get(code);
        const el = host && host.querySelector(`[data-widget="${CSS.escape((effectiveConfig().find(x => x.code === code) || {}).id || code)}"]`);
        if (def && def.tick && el) def.tick.call(def, el, helpers());
      });
    }, 1000);
  }

  function refresh() { renderAll(hostEl); }

  async function syncFromApi() {
    config = effectiveConfig();
    renderAll(hostEl);
    const api = global.MileApi;
    if (!api || !api.authUser()) return config;
    const res = await api.get('/api/plugins');
    if (res.ok && Array.isArray(res.data.items)) {
      global.MileStore.state.plugins = res.data.items;
      global.MileStore.save();
      config = res.data.items;
      renderAll(hostEl);
    }
    return config;
  }

  function init(options) {
    ctx = options || {};
    renderAll(document.getElementById('widgetRow'));
    syncFromApi();
  }

  global.MileWidgets = {
    register, get, listBuiltins, effectiveConfig, renderAll, refresh, destroy, syncFromApi, init,
    buildSandboxHtml, DEFAULT_CONFIG,
    get config() { return config.length ? config : effectiveConfig(); }
  };
})(window);
