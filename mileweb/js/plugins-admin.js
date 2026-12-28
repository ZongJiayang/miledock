/* MileDock Admin — 组件插件化管理后台 */
(function (global) {
  const $ = s => document.querySelector(s);
  const $$ = s => [...document.querySelectorAll(s)];
  const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const api = global.MileApi;
  const state = global.MileStore.state;
  const save = global.MileStore.save;
  const W = () => global.MileWidgets;
  const STYLE = `
    .pm-wrap{padding:0 0 40px}
    .pm-head{display:flex;align-items:center;justify-content:space-between;gap:16px;margin-bottom:20px}
    .pm-head h1{font-size:26px;letter-spacing:-.6px;margin:0 0 4px;font-weight:750}
    .pm-head p{margin:0;color:#8b8fa1;font-size:12px}
    .pm-tabs{display:flex;gap:6px;margin-bottom:18px;border-bottom:1px solid #eaeaf1}
    .pm-tab{border:0;background:transparent;padding:10px 16px;font-size:12px;color:#7b8194;cursor:pointer;border-bottom:2px solid transparent}
    .pm-tab.active{color:#34745f;font-weight:650;border-bottom-color:#34745f}
    .pm-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(280px,1fr));gap:14px}
    .pm-card{background:#fff;border:1px solid #e9ebf2;border-radius:14px;padding:16px;box-shadow:0 4px 16px rgba(32,42,68,.035);display:flex;flex-direction:column;gap:10px}
    .pm-card.disabled{opacity:.58}
    .pm-card-top{display:flex;align-items:center;gap:11px}
    .pm-logo{width:38px;height:38px;border-radius:11px;display:grid;place-items:center;background:linear-gradient(145deg,#eaf3ee,#e8efff);color:#34745f;font-size:17px;font-weight:700;flex-shrink:0}
    .pm-card-top h3{margin:0;font-size:14px;font-weight:700;color:#242c3f}
    .pm-card-top small{font-size:10px;color:#9aa0b2}
    .pm-desc{font-size:11px;color:#7d8598;min-height:32px;line-height:1.55;margin:0}
    .pm-actions{display:flex;align-items:center;gap:6px;flex-wrap:wrap;border-top:1px solid #f1f2f7;padding-top:10px;margin-top:auto}
    .pm-btn{border:1px solid #e4e7f0;background:#fff;color:#5a6376;border-radius:8px;padding:5px 10px;font-size:11px;cursor:pointer}
    .pm-btn:hover{border-color:#bcd2c4;color:#34745f}
    .pm-btn.primary{background:#34745f;color:#fff;border-color:#34745f}
    .pm-btn.danger{color:#c65b55;border-color:#f2dede}
    .pm-switch{margin-left:auto;width:34px;height:19px;border-radius:99px;border:0;background:#d6dae4;position:relative;cursor:pointer;transition:.2s}
    .pm-switch:after{content:"";position:absolute;top:2px;left:2px;width:15px;height:15px;border-radius:50%;background:#fff;transition:.2s;box-shadow:0 1px 3px #0002}
    .pm-switch.on{background:#34745f}
    .pm-switch.on:after{transform:translateX(15px)}
    .pm-badge{font-size:9px;padding:2px 6px;border-radius:5px;background:#eef4f0;color:#34745f;font-weight:650}
    .pm-badge.custom{background:#eef1ff;color:#5c63cf}
    .pm-code{width:100%;min-height:190px;border:1px solid #e2e6ef;border-radius:10px;padding:12px;font:12px/1.6 ui-monospace,SFMono-Regular,Menlo,Consolas,monospace;background:#f8f9fc;color:#263048;resize:vertical;outline:none}
    .pm-code:focus{border-color:#8fb9a3;box-shadow:0 0 0 3px rgba(52,116,95,.08)}
    .pm-form{display:grid;gap:12px}
    .pm-field{display:grid;gap:5px}
    .pm-field label{font-size:11px;color:#616a7e;font-weight:600}
    .pm-field input,.pm-field select,.pm-field textarea{border:1px solid #e2e6ef;border-radius:9px;padding:9px 11px;font-size:12px;outline:none;background:#fff;color:#263048}
    .pm-field input:focus,.pm-field select:focus,.pm-field textarea:focus{border-color:#8fb9a3}
    .pm-modal{position:fixed;inset:0;z-index:70;background:rgba(20,28,42,.42);backdrop-filter:blur(4px);display:none;align-items:center;justify-content:center;padding:20px}
    .pm-modal.show{display:flex}
    .pm-dialog{width:min(640px,94vw);max-height:90vh;overflow:auto;background:#fff;border-radius:16px;box-shadow:0 24px 60px rgba(20,28,42,.24);padding:22px}
    .pm-dialog h2{margin:0 0 4px;font-size:17px}
    .pm-dialog .sub{margin:0 0 16px;font-size:11px;color:#8b8fa1}
    .pm-dialog-foot{display:flex;justify-content:flex-end;gap:8px;margin-top:16px}
    .pm-preview{padding:10px;border-radius:10px;background:#1e2d3a;height:132px;overflow:hidden}
    .pm-preview iframe{width:100%;height:100%;border:0;border-radius:7px;background:transparent}
    .pm-sample{font-size:11px;color:#7d8598;line-height:1.6}
    .pm-sample code{background:#f2f4f8;padding:2px 5px;border-radius:4px;font-size:10px}
  `;

  let activeTab = 'widgets';
  let editTarget = null;
  let modalEl = null;

  function injectStyle() {
    if ($('#pmStyle')) return;
    const s = document.createElement('style'); s.id = 'pmStyle'; s.textContent = STYLE; document.head.appendChild(s);
  }

  function t(msg) {
    if (global.MileDesktop) global.MileDesktop.toast(msg);
    else if (global.MilePlatform && document.querySelector('#platformRoot .pf-shell')) global.MilePlatform.toast(msg);
  }
  function fail(res) {
    if (!res.ok) { t(res.status === 401 ? '登录已过期，请重新登录' : (res.error || '操作失败')); return true; }
    return false;
  }

  function mount(tab) {
    injectStyle();
    activeTab = tab || activeTab;
    $('#appCenterRoot').style.display = '';
    $('#platformRoot').style.display = 'none';
    $('#appCenterPage').classList.add('show');
    if (global.MileAppCenter) global.MileAppCenter.mount('admin');
    render();
  }

  function render() {
    const root = $('#appCenterRoot');
    if (!root) return;
    root.innerHTML = `<div class="ac-main" style="padding:0"><div class="ac-topbar"><div class="ac-crumb">后台管理&nbsp; / &nbsp;<b>组件插件</b></div><div class="ac-top-actions"><button class="ac-btn ac-btn-primary" id="pmAdd">＋ 添加插件</button></div></div>
      <div class="ac-content" style="padding:28px 36px 60px"><div class="pm-wrap">
        <div class="pm-head"><div><h1>组件插件</h1><p>桌面小组件以插件形式管理，内置组件可开关/排序，也可添加自定义 HTML/CSS/JS 插件；插件运行在沙箱中。</p></div><button class="ac-btn" data-pf="home">← 返回桌面</button></div>
        <div class="pm-tabs"><button class="pm-tab active" data-tab="widgets">已安装组件</button><button class="pm-tab" data-tab="market">插件模板 / 扩展</button></div>
        <div id="pmBody"></div>
      </div></div></div>`;
    $('#pmAdd').onclick = () => openEditor(null);
    root.querySelector('[data-pf=home]').onclick = () => global.MileDesktop.closeAppCenter();
    $$('.pm-tab').forEach(b => b.onclick = () => { activeTab = b.dataset.tab; $$('.pm-tab').forEach(x => x.classList.toggle('active', x === b)); renderBody(); });
    renderBody();
  }

  async function loadConfig() {
    if (api.authUser()) {
      const res = await api.get('/api/plugins');
      if (res.ok) {
        state.plugins = res.data.items;
        save();
      }
    }
    return W().effectiveConfig();
  }

  async function renderBody() {
    const body = $('#pmBody');
    if (!body) return;
    const list = await loadConfig();
    if (activeTab === 'widgets') {
      body.innerHTML = `<div class="pm-grid">${list.map((p, i) => `<article class="pm-card ${p.enabled === false ? 'disabled' : ''}" data-id="${esc(p.id)}">
        <div class="pm-card-top"><div class="pm-logo">${esc(p.icon || '◈')}</div><div style="flex:1;min-width:0"><h3>${esc(p.name)}</h3><small>${esc(p.desc || (p.builtin ? '内置组件' : '自定义插件'))}</small></div><span class="pm-badge ${p.builtin ? '' : 'custom'}">${p.builtin ? '内置' : '自定义'}</span></div>
        <div class="pm-actions">
          <button class="pm-btn" data-act="up" data-id="${esc(p.id)}" ${i === 0 ? 'disabled' : ''}>↑</button>
          <button class="pm-btn" data-act="down" data-id="${esc(p.id)}" ${i === list.length - 1 ? 'disabled' : ''}>↓</button>
          <button class="pm-btn" data-act="edit" data-id="${esc(p.id)}">编辑</button>
          ${p.builtin ? '' : `<button class="pm-btn danger" data-act="del" data-id="${esc(p.id)}">删除</button>`}
          <button class="pm-switch ${p.enabled === false ? '' : 'on'}" data-act="toggle" data-id="${esc(p.id)}" aria-label="启用/禁用"></button>
        </div></article>`).join('') || '<div class="ac-empty" style="display:block">暂无组件</div>'}</div>`;
    } else {
      body.innerHTML = `<div class="ac-panel" style="padding:20px"><h3 style="margin:0 0 6px;font-size:15px">插件扩展示例</h3>
        <p class="pm-sample">添加插件时可直接粘贴 HTML / CSS / JS 片段，组件会在独立 iframe 沙箱中运行。可用变量：<code>{{time}}</code> <code>{{date}}</code> <code>{{count}}</code>，或写完整的 <code>&lt;script&gt;</code> 定时刷新逻辑。</p>
        <div class="pm-grid" style="margin-top:16px">
          ${TEMPLATES.map((tpl, i) => `<article class="pm-card"><div class="pm-card-top"><div class="pm-logo">${esc(tpl.icon)}</div><div><h3>${esc(tpl.name)}</h3><small>${esc(tpl.desc)}</small></div></div><p class="pm-desc">${esc(tpl.code.slice(0, 90))}…</p><div class="pm-actions"><button class="pm-btn primary" data-act="template" data-tpl="${i}">使用此模板</button></div></article>`).join('')}
        </div></div>`;
    }
    bindBody(list);
  }

  const TEMPLATES = [
    { name: '实时时钟', desc: '显示当前时间，每秒刷新', icon: '◷', code: `<div style="font-size:34px;font-weight:300;letter-spacing:-1px" id="t"></div><div style="font-size:10px;opacity:.8;margin-top:6px">本地时间 · 每秒同步</div><script>function f(){const d=new Date();document.getElementById('t').textContent=d.toLocaleTimeString('zh-CN',{hour12:false})}f();setInterval(f,1000)<\/script>` },
    { name: '今日待办计数', desc: '从个人空间读取应用总数', icon: '▤', code: `<div style="font-size:36px;font-weight:300" id="n">--</div><div style="font-size:11px;opacity:.85">我的空间应用总数</div><script>const p=window.parent.MileStore.state;document.getElementById('n').textContent=(p.apps||[]).length;<\/script>` },
    { name: '鼓励语', desc: '每天一句轻文案', icon: '✦', code: `<div style="font-size:28px;font-weight:300">保持热爱 ✦</div><div style="font-size:11px;opacity:.82;margin-top:8px">把每一个想法，做成一个能用起来的工具。</div>` }
  ];

  function bindBody(list) {
    const body = $('#pmBody');
    body.onclick = async e => {
      const btn = e.target.closest('[data-act]');
      if (!btn) return;
      const act = btn.dataset.act;
      const id = btn.dataset.id;
      if (act === 'template') { openEditor(null, TEMPLATES[+btn.dataset.tpl]); return; }
      const idx = list.findIndex(p => p.id === id);
      if (idx < 0) return;
      const item = list[idx];
      if (act === 'toggle') {
        const enabled = item.enabled === false;
        const res = item.builtin
          ? api.patch('/api/plugins/' + encodeURIComponent(item.id), { enabled })
          : api.post('/api/plugins/' + encodeURIComponent(item.id) + '/toggle', { enabled });
        if (fail(res)) return;
        state.plugins = W().effectiveConfig().map(x => x.id === id ? { ...x, enabled } : x);
        persistConfig(state.plugins, false);
        save(); W().refresh(); await renderBody(); t(enabled ? '已启用组件' : '已停用组件'); return;
      }
      if (act === 'up' || act === 'down') {
        const target = act === 'up' ? idx - 1 : idx + 1;
        if (target < 0 || target >= list.length) return;
        const ordered = [...list];
        [ordered[idx], ordered[target]] = [ordered[target], ordered[idx]];
        persistConfig(ordered);
        await renderBody(); t('组件顺序已保存'); return;
      }
      if (act === 'edit') { openEditor(item); return; }
      if (act === 'del') {
        if (!confirm(`确定删除插件「${item.name}」吗？`)) return;
        const res = await api.del('/api/plugins/' + encodeURIComponent(item.id));
        if (fail(res)) return;
        state.plugins = state.plugins.filter(p => p.id !== id);
        save(); W().refresh(); await renderBody(); t('插件已删除'); return;
      }
    };
  }

  async function persistConfig(list, syncBackend = true) {
    state.plugins = list.map(p => ({ id: p.id, slug: p.slug, code: p.code, name: p.name, desc: p.desc, icon: p.icon, span: p.span, enabled: p.enabled !== false, builtin: !!p.builtin }));
    save();
    W().refresh();
    if (syncBackend && api.authUser()) {
      for (let i = 0; i < list.length; i++) {
        await api.patch('/api/plugins/' + encodeURIComponent(list[i].id), { order: i, enabled: list[i].enabled !== false });
      }
    }
  }

  function openEditor(plugin, template) {
    editTarget = plugin;
    const isNew = !plugin;
    const d = plugin || template || { name: '', desc: '', icon: '◈', span: 1, code: '' };
    if (!modalEl) {
      modalEl = document.createElement('div'); modalEl.className = 'pm-modal'; modalEl.id = 'pmModal';
      document.body.appendChild(modalEl);
    }
    modalEl.classList.add('show');
    modalEl.innerHTML = `<div class="pm-dialog"><h2>${isNew ? '添加桌面插件' : '编辑插件 · ' + esc(d.name)}</h2>
      <p class="sub">插件运行在独立 iframe 沙箱，仅可渲染自身内容；支持 HTML、CSS 与脚本。</p>
      <div class="pm-form">
        <div class="pm-field"><label>组件名称</label><input id="pmName" value="${esc(d.name)}" placeholder="例如：今日专注"></div>
        <div class="pm-field"><label>图标</label><input id="pmIcon" value="${esc(d.icon)}" maxlength="4" style="width:90px"></div>
        <div class="pm-field"><label>描述</label><input id="pmDesc" value="${esc(d.desc || '')}" placeholder="一句话描述用途"></div>
        <div class="pm-field"><label>宽度</label><select id="pmSpan"><option value="1">标准（1 格）</option><option value="2" ${d.span === 2 ? 'selected' : ''}>加宽（2 格）</option></select></div>
        <div class="pm-field"><label>组件代码（HTML / CSS / JS）</label><textarea class="pm-code" id="pmCode" spellcheck="false" placeholder="<div style='font-size:32px'>Hello MileDock</div>">${esc(d.code)}</textarea></div>
        <div class="pm-field"><label>实时预览</label><div class="pm-preview"><iframe id="pmPreviewFrame" sandbox="allow-scripts" title="插件预览"></iframe></div></div>
      </div>
      <div class="pm-dialog-foot"><button class="pm-btn" id="pmCancel">取消</button><button class="pm-btn primary" id="pmSave">${isNew ? '创建插件' : '保存修改'}</button></div>
    </div>`;
    const updatePreview = () => {
      const fake = { name: $('#pmName').value || '新组件', icon: $('#pmIcon').value || '◈', code: $('#pmCode').value };
      $('#pmPreviewFrame').srcdoc = W().buildSandboxHtml(fake);
    };
    $('#pmCode').addEventListener('input', updatePreview);
    $('#pmName').addEventListener('input', updatePreview);
    updatePreview();
    $('#pmCancel').onclick = () => modalEl.classList.remove('show');
    $('#pmSave').onclick = async () => {
      const payload = {
        name: $('#pmName').value.trim(), icon: $('#pmIcon').value.trim() || '◈',
        desc: $('#pmDesc').value.trim(), span: +$('#pmSpan').value,
        code: $('#pmCode').value
      };
      if (!payload.name) { t('请填写组件名称'); return; }
      if (!payload.code.trim()) { t('请填写组件代码'); return; }
      if (isNew) {
        const res = await api.post('/api/plugins', payload);
        if (fail(res)) return;
        state.plugins = [...W().effectiveConfig(), res.data.plugin];
      } else {
        const res = await api.patch('/api/plugins/' + encodeURIComponent(plugin.id), payload);
        if (fail(res)) return;
        state.plugins = W().effectiveConfig().map(x => x.id === plugin.id ? { ...x, ...payload } : x);
      }
      save(); modalEl.classList.remove('show'); W().refresh(); await renderBody(); t(isNew ? '插件已添加到桌面' : '插件已更新');
    };
  }

  global.MilePluginsAdmin = { mount, render, renderBody, openEditor };
})(window);
