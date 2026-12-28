/* Personal Space · 标签分组导航 / 文件夹上传 / 预览 / MCP 工作台 */
(function (global) {
  const state = global.MileStore.state;
  const save = global.MileStore.save;
  const api = global.MileApi;
  const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  let root = null, $ = s => document.querySelector(s), $$ = s => [...document.querySelectorAll(s)], toastEl = null;
  let activeGroup = 'g-all', activeTag = '', communityItems = [], mcpInfo = null, previewApp = null, uploadFiles = {}, myInstalledCodes = new Set();

  function toast(msg) {
    const el = toastEl || byId('pfToast') || byId('acToast');
    if (!el) return;
    el.textContent = msg;
    el.classList.add('show');
    clearTimeout(window.__pfToast);
    window.__pfToast = setTimeout(() => el.classList.remove('show'), 2300);
  }
  function byId(id) { return document.getElementById(id); }
  function apiFail(res) {
    if (res.status === 401) { state.user = null; save(); global.MileAppCenter.setAuthUI(); global.MileAppCenter.openLogin(true); return true; }
    return false;
  }

  let editingApp = null, clickTimer = null, lastClickAt = 0, lastClickedCode = null;

  function renderShell() {
    const host = byId('platformRoot');
    if (!host) return;
    host.innerHTML = `
      <div class="ac-app pf-shell">
        <aside class="ac-sidebar pf-sidebar">
          <button class="ac-brand" type="button" data-pf="home"><span class="ac-brand-mark">M</span><span class="brand-copy"><span class="ac-brand-name">MileDock</span><span class="ac-brand-sub">← 返回个人桌面</span></span><span class="ac-brand-arrow">↗</span></button>
          <div class="ac-workspace"><div class="ac-workspace-avatar">✦</div><div class="ac-workspace-info"><strong>个人空间</strong><span>AI 应用汇总</span></div><span style="color:#9aa2b2">⌄</span></div>
          <div class="ac-nav-label">我的空间</div>
          <a class="ac-nav-item pf-nav active" href="#" data-pf="apps"><span class="ac-nav-icon">▦</span><span>标签应用</span><span class="ac-nav-count" id="pfAppCount">00</span></a>
          <a class="ac-nav-item pf-nav" href="#" data-pf="community"><span class="ac-nav-icon">◈</span><span>别人制作的应用</span></a>
          <a class="ac-nav-item pf-nav" href="#" data-pf="mcp"><span class="ac-nav-icon">⌘</span><span>MCP 工作台</span></a>
          <div class="ac-nav-label">分组标签 <button class="pf-add-group" data-pf="addGroup" title="新建标签分组">＋</button></div>
          <div class="pf-group-list" id="pfGroupList"></div>
          <div class="ac-sidebar-bottom">
            <div class="ac-help-card"><strong>AI 生成即发布 ✦</strong><p>让 AI Agent 连接 MCP，网页做完直接上传进「我的应用」。</p><a href="#" data-pf="mcp">配置 MCP 连接 →</a></div>
            <button class="ac-profile" data-pf="account"><span class="ac-profile-avatar" id="pfAvatar">访</span><span class="ac-profile-meta"><strong id="pfUserName">访客账号</strong><span id="pfUserHint">点击登录 / 个人设置</span></span><span style="color:#9aa2b2">⌄</span></button>
          </div>
        </aside>
        <main class="ac-main pf-main">
          <header class="ac-topbar"><div class="ac-crumb" id="pfCrumb">个人空间&nbsp; / &nbsp;<b>标签应用</b></div><div class="ac-top-actions"><button class="ac-top-action-btn" data-pf="mcp">MCP 接入</button><button class="ac-top-login" id="pfTopLogin">登录 / 注册</button><button class="ac-top-user" id="pfTopUser" hidden><span class="ac-profile-avatar" id="pfTopAvatar">Z</span><span id="pfTopName">我的账号</span><span>⌄</span></button></div></header>
          <div class="pf-view active" id="pfAppsView">
            <div class="ac-page-head"><div><div class="ac-eyebrow">MY SPACE · AI CREATIONS ✦</div><h1 id="pfGroupTitle">我的应用汇总</h1><p id="pfGroupDesc">按标签分组管理 AI 生成、手动上传与社区安装的所有网页产品。</p></div><div style="display:flex;gap:10px"><button class="ac-btn" data-pf="upload">⇪ 上传文件夹</button><button class="ac-btn ac-btn-primary" data-pf="create">＋ 创建应用</button></div></div>
            <div class="pf-tag-bar" id="pfTagBar"></div>
            <section class="ac-panel"><div class="ac-panel-head"><div><div class="ac-panel-title">应用卡片</div><div class="ac-panel-sub">单击打开应用，双击编辑应用；空白处右击可新增应用。</div></div><div class="pf-toolbar"><input class="pf-search" id="pfSearch" placeholder="搜索应用、标签..."><button class="ac-btn" id="pfSort">最近更新 ⌄</button></div></div><div class="pf-cards" id="pfCards"></div></section>
          </div>
          <div class="pf-view" id="pfCommunityView">
            <div class="ac-page-head"><div><div class="ac-eyebrow">COMMUNITY GALLERY ✦</div><h1>别人制作的应用</h1><p>浏览社区里由 AI 生成的网页产品，一键安装到自己的空间。</p></div><input class="pf-search" id="pfCommunitySearch" placeholder="搜索社区应用、标签..."></div>
            <div class="pf-community-grid" id="pfCommunityGrid"></div>
          </div>
          <div class="pf-view" id="pfMcpView"></div>
        </main>
      </div>
      <div class="pf-modal-backdrop" id="pfUploadModal"><div class="pf-modal"><div class="ac-modal-head"><h2>上传网页文件夹</h2><button class="ac-close" data-pf="closeUpload">×</button></div><div class="pf-modal-body"><div class="pf-drop" id="pfDrop"><div class="pf-drop-icon">⇪</div><b>拖拽文件夹 / 多个文件到这里</b><span>支持整个静态网站目录（含 html / css / js / 图片），或点击选择</span><input type="file" id="pfFileInput" multiple webkitdirectory directory hidden></div><div class="pf-upload-form"><div class="ac-field"><label>应用名称</label><input id="pfUploadName" placeholder="例如：我的 AI 作品"></div><div class="ac-field"><label>标签（逗号分隔）</label><input id="pfUploadTags" placeholder="工具, 学习, AI"></div><div class="ac-field"><label>归属分组</label><select id="pfUploadGroup"></select></div></div><div class="pf-file-list" id="pfFileList"></div></div><div class="ac-modal-actions"><button class="ac-btn" data-pf="closeUpload">取消</button><button class="ac-btn ac-btn-primary" data-pf="doUpload">上传并保存到我的应用</button></div></div></div>
      <div class="pf-modal-backdrop" id="pfGroupModal"><div class="pf-modal sm"><div class="ac-modal-head"><h2>新建标签分组</h2><button class="ac-close" data-pf="closeGroup">×</button></div><div class="pf-modal-body"><div class="ac-field"><label>分组名称</label><input id="pfGroupName" placeholder="例如：游戏娱乐"></div><div class="ac-field"><label>图标符号</label><input id="pfGroupIcon" value="◈" maxlength="2"></div></div><div class="ac-modal-actions"><button class="ac-btn" data-pf="closeGroup">取消</button><button class="ac-btn ac-btn-primary" data-pf="doAddGroup">创建分组</button></div></div></div>
      <div class="pf-modal-backdrop" id="pfEditModal"><div class="pf-modal"><div class="ac-modal-head"><h2 id="pfEditTitle">编辑应用</h2><button class="ac-close" data-pf="closeEdit">×</button></div><div class="pf-modal-body"><div class="ac-field"><label>应用名称</label><input id="pfEditName" maxlength="64"></div><div class="ac-field"><label>应用描述</label><textarea id="pfEditDesc" maxlength="512"></textarea></div><div class="pf-upload-form"><div class="ac-field"><label>标签（逗号分隔）</label><input id="pfEditTags" placeholder="工具, AI"></div><div class="ac-field"><label>归属分组</label><select id="pfEditGroup"></select></div><div class="ac-field"><label>可见性</label><select id="pfEditVisibility"><option value="private">仅自己可见</option><option value="public">公开到社区</option></select></div></div><div class="ac-kv" style="margin-top:14px"><span>应用编码</span><b id="pfEditCode"></b></div><div class="ac-kv"><span>当前状态</span><button class="pf-card-btn" id="pfEditStatus"></button></div></div><div class="ac-modal-actions" style="justify-content:space-between"><button class="pf-card-btn" style="color:#c64d58;border-color:#f1dede" data-pf="deleteEdit">删除应用</button><div style="display:flex;gap:8px"><button class="ac-btn" data-pf="closeEdit">取消</button><button class="ac-btn ac-btn-primary" data-pf="saveEdit">保存修改</button></div></div></div></div>
      <div class="pf-context" id="pfContext"><button data-ctx="newApp">＋ 新增应用</button><button data-ctx="upload">⇪ 上传文件夹</button><button data-ctx="newGroup">◈ 新建标签分组</button><button data-ctx="refresh">↻ 刷新列表</button></div>
      <div class="pf-preview-mask" id="pfPreviewMask"></div>
      <aside class="pf-preview" id="pfPreview"><div class="pf-preview-head"><div style="display:flex;align-items:center;gap:10px;min-width:0"><span class="ac-app-logo" id="pfPrevLogo">✦</span><div style="min-width:0"><strong id="pfPrevName"></strong><div style="font-size:11px;color:#9aa2b2" id="pfPrevMeta"></div></div></div><div style="display:flex;gap:8px"><button class="ac-btn" id="pfPrevOpen">新窗口打开</button><button class="ac-btn" data-pf="closePreview">关闭</button></div></div><iframe id="pfPreviewFrame" title="应用预览" sandbox="allow-scripts allow-forms allow-modals allow-popups"></iframe></aside>
      <div class="ac-toast" id="pfToast"></div>
    `;
    root = host;
    toastEl = byId('pfToast');
    $ = s => host.querySelector(s);
    $$ = s => [...host.querySelectorAll(s)];
    bind();
  }

  function setAuthUI() {
    const logged = !!state.user;
    if ($('#pfTopLogin')) $('#pfTopLogin').hidden = logged;
    if ($('#pfTopUser')) $('#pfTopUser').hidden = !logged;
    if ($('#pfUserName')) $('#pfUserName').textContent = logged ? state.user.name : '访客账号';
    if ($('#pfUserHint')) $('#pfUserHint').textContent = logged ? '个人创作者' : '点击登录 / 个人设置';
    if ($('#pfAvatar')) $('#pfAvatar').textContent = logged ? state.user.name.slice(0, 1).toUpperCase() : '访';
    if ($('#pfTopAvatar')) $('#pfTopAvatar').textContent = logged ? state.user.name.slice(0, 1).toUpperCase() : 'Z';
    if ($('#pfTopName')) $('#pfTopName').textContent = logged ? state.user.name : '我的账号';
  }

  function switchView(name) {
    if (!root) return;
    $$('.pf-nav').forEach(x => x.classList.toggle('active', x.dataset.pf === name));
    $$('.pf-view').forEach(v => v.classList.toggle('active', v.id === 'pf' + name[0].toUpperCase() + name.slice(1) + 'View'));
    const labels = { apps: '标签应用', community: '别人制作的应用', mcp: 'MCP 工作台' };
    $('#pfCrumb').innerHTML = '个人空间&nbsp; / &nbsp;<b>' + labels[name] + '</b>';
    if (name === 'apps') renderAppsData();
    if (name === 'community') loadCommunity();
    if (name === 'mcp') loadMcp();
  }

  async function mount(view) {
    if (!root) renderShell();
    if (!state.user) { global.MileAppCenter.openLogin(true); return; }
    setAuthUI();
    const res = await api.get('/api/workspace');
    if (!apiFail(res)) { state.groups = res.data.groups; save(); }
    renderGroups();
    renderTagBar();
    switchView(view || 'apps');
  }

  function renderGroups() {
    const groups = state.groups || [];
    $('#pfAppCount').textContent = String(state.apps.length).padStart(2, '0');
    $('#pfGroupList').innerHTML = groups.map(g => `<button class="pf-group-item ${activeGroup === g.id ? 'active' : ''}" data-group="${esc(g.id)}"><span style="color:${esc(g.color || '#6f9b7e')}">${esc(g.icon || '◈')}</span><span>${esc(g.name)}</span>${!g.builtin ? '<i data-delgroup="' + esc(g.id) + '" title="删除分组">×</i>' : ''}</button>`).join('');
  }

  function renderTagBar() {
    const tags = [...new Set(state.apps.flatMap(a => a.tags || []))];
    $('#pfTagBar').innerHTML = `<button class="pf-tag ${!activeTag ? 'active' : ''}" data-tag="">全部标签</button>` + tags.map(t => `<button class="pf-tag ${activeTag === t ? 'active' : ''}" data-tag="${esc(t)}"># ${esc(t)}</button>`).join('');
  }

  async function renderAppsData() {
    if (!state.user) return;
    const params = { groupId: activeGroup };
    if (activeTag) params.tags = activeTag;
    const res = await api.get('/api/apps', params);
    if (apiFail(res)) return;
    state.apps = res.data.items;
    myInstalledCodes = new Set(state.apps.map(a => a.originCode).filter(Boolean));
    save();
    renderGroups(); renderTagBar();
    const group = (state.groups || []).find(g => g.id === activeGroup);
    $('#pfGroupTitle').textContent = group ? `${group.icon} ${group.name}` : '我的应用';
    $('#pfGroupDesc').textContent = activeTag ? `标签筛选：# ${activeTag} · 共 ${res.data.items.length} 个应用` : '按标签分组管理 AI 生成、手动上传与社区安装的所有网页产品。';
    renderCards();
  }

  function renderCards() {
    const q = ($('#pfSearch').value || '').trim().toLowerCase();
    const list = state.apps.filter(a => !q || (a.name + a.desc + (a.tags || []).join(' ')).toLowerCase().includes(q));
    const sort = $('#pfSort').dataset.sort || 'recent';
    if (sort === 'name') list.sort((a, b) => a.name.localeCompare(b.name, 'zh-CN'));
    const srcLabel = { ai_mcp: 'AI · MCP 发布', manual_upload: '手动上传', community: '社区安装' };
    $('#pfCards').innerHTML = (list.length ? list.map(a => `<article class="pf-card" data-code="${esc(a.code)}"><div class="pf-card-top"><div class="ac-app-logo ${esc(a.logo || 'logo-green')}">${esc(a.icon || '✧')}</div><div style="flex:1;min-width:0"><h3>${esc(a.name)}</h3><div class="pf-card-sub">${esc(srcLabel[a.source] || '应用')} · ${esc(a.time || '刚刚')}</div></div><span class="ac-status ${a.status === 'ENABLED' ? 'on' : 'off'}">${a.status === 'ENABLED' ? '运行中' : '已停用'}</span></div><p class="pf-card-desc">${esc(a.desc || '暂无描述')}</p><div class="pf-card-tags">${(a.tags || []).map(t => `<span># ${esc(t)}</span>`).join('') || '<span class="pf-no-tag">无标签</span>'}</div><div class="pf-card-foot"><span>${a.files || 0} 文件 · ${a.storageMB || 0} MB</span><span class="pf-card-hint">单击打开 · 双击编辑</span></div></article>`).join('') : '<div class="ac-empty" style="display:block"><strong>这个分组还没有应用</strong>在空白处右击选择「新增应用」，或通过上传、MCP 发布添加。</div>');
  }

  async function openPreview(code) {
    const app = state.apps.find(a => a.code === code) || communityItems.find(a => a.code === code);
    if (!app) return;
    previewApp = app;
    $('#pfPrevLogo').className = 'ac-app-logo ' + (app.logo || 'logo-purple');
    $('#pfPrevLogo').textContent = app.icon || '✧';
    $('#pfPrevName').textContent = app.name;
    $('#pfPrevMeta').textContent = `${app.code} · ${app.entry || 'index.html'} · 本地预览（${app.ai ? app.ai.agent || 'AI' : '静态站点'}）`;
    $('#pfPreviewMask').classList.add('show');
    $('#pfPreview').classList.add('show');
    const res = await api.get(`/api/apps/${encodeURIComponent(code)}`);
    const site = res.ok ? res.data.site : null;
    let html = site ? api.buildPreviewSrcDoc(site) : null;
    if (!html && app.demoHtml) html = `<!doctype html><html lang="zh-CN"><meta charset="utf-8"><body style="margin:0;background:#fafbfc">${app.demoHtml}</body></html>`;
    if (!html) html = `<!doctype html><html lang="zh-CN"><meta charset="utf-8"><body style="font-family:system-ui;padding:48px;text-align:center"><h2>${esc(app.name)}</h2><p>该应用尚未关联静态站点文件。</p><p style="color:#9aa2b2">通过 MCP 发布或上传文件夹后即可在线预览。</p></body></html>`;
    $('#pfPreviewFrame').srcdoc = html;
  }
  function closePreview() { $('#pfPreviewMask').classList.remove('show'); $('#pfPreview').classList.remove('show'); }

  async function loadCommunity() {
    const q = $('#pfCommunitySearch').value.trim();
    const res = await api.get('/api/community/apps', q ? { q } : {});
    if (apiFail(res)) return;
    communityItems = res.data.items;
    $('#pfCommunityGrid').innerHTML = communityItems.map(a => `<article class="pf-card community-card"><div class="pf-card-top"><div class="ac-app-logo ${esc(a.logo)}">${esc(a.icon)}</div><div style="flex:1"><h3>${esc(a.name)}</h3><div class="pf-card-sub">by ${esc(a.author)} · ${esc(a.ai.agent)} + ${esc(a.ai.model)}</div></div><span class="pf-likes">♥ ${a.likes}</span></div><p class="pf-card-desc">${esc(a.desc)}</p><div class="pf-card-tags">${(a.tags || []).map(t => `<span># ${esc(t)}</span>`).join('')}</div><div class="pf-card-foot"><span>${a.installs} 次安装 · ${a.created}</span><div><button class="pf-card-btn" data-comm-preview="${esc(a.code)}">预览</button><button class="pf-card-btn primary" data-comm-install="${esc(a.code)}" ${myInstalledCodes.has(a.code) ? 'disabled style="opacity:.5;cursor:default"' : ''}>${myInstalledCodes.has(a.code) ? '已安装' : '安装到我的应用'}</button></div></div></article>`).join('');
  }

  async function installCommunity(code) {
    const res = await api.post(`/api/community/apps/${encodeURIComponent(code)}/install`, {});
    if (apiFail(res)) return;
    myInstalledCodes.add(code);
    toast(`「${res.data.app.name}」已安装到我的应用`);
    await renderAppsData();
  }

  // ---- Folder upload ----
  async function handleFiles(fileList) {
    uploadFiles = {};
    const files = [...fileList];
    for (const f of files) {
      const rel = (f.webkitRelativePath || f.name).replace(/^[^/]+\//, '');
      if (!rel || rel.startsWith('.')) continue;
      uploadFiles[rel] = /\.(png|jpe?g|gif|webp|svg|ico|woff2?|ttf|pdf)$/i.test(rel)
        ? await blobToBase64(f)
        : await f.text();
    }
    const names = Object.keys(uploadFiles);
    if (!$('#pfUploadName').value.trim() && names.length) {
      const firstPath = names.find(n => /\.html?$/i.test(n)) || names[0];
      const folder = (files[0].webkitRelativePath || '').split('/')[0];
      $('#pfUploadName').value = folder || firstPath.replace(/\.[^.]+$/, '');
    }
    $('#pfFileList').innerHTML = `<b>已读取 ${names.length} 个文件</b>` + names.slice(0, 12).map(n => `<div>${esc(n)}</div>`).join('') + (names.length > 12 ? `<div>… 还有 ${names.length - 12} 个文件</div>` : '');
  }
  function blobToBase64(blob) {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => resolve(String(reader.result));
      reader.onerror = reject;
      reader.readAsDataURL(blob);
    });
  }
  async function doUpload() {
    const names = Object.keys(uploadFiles);
    if (!names.length) { toast('请先选择要上传的文件夹或文件'); return; }
    const name = $('#pfUploadName').value.trim() || '上传应用';
    const btn = document.querySelector('[data-pf="doUpload"]');
    btn.disabled = true; btn.textContent = '上传中…';
    const res = await api.post('/api/apps/upload', {
      name, files: uploadFiles,
      tags: $('#pfUploadTags').value,
      groupId: $('#pfUploadGroup').value
    });
    btn.disabled = false; btn.textContent = '上传并保存到我的应用';
    if (apiFail(res)) return;
    $('#pfUploadModal').classList.remove('show');
    uploadFiles = {}; $('#pfFileList').innerHTML = ''; $('#pfFileInput').value = '';
    $('#pfUploadName').value = ''; $('#pfUploadTags').value = '';
    toast(`「${res.data.app.name}」已保存，可立即预览`);
    await renderAppsData();
    openPreview(res.data.app.code);
  }

  // ---- MCP workbench ----
  async function loadMcp() {
    const res = await api.get('/api/mcp/info');
    if (apiFail(res)) return;
    mcpInfo = res.data;
    const t = mcpInfo;
    $('#pfMcpView').innerHTML = `
      <div class="ac-page-head"><div><div class="ac-eyebrow">MCP SERVER · WORKBENCH ⌘</div><h1>让 AI Agent 直接发布到我的空间</h1><p>AI 生成完网页产品，调用 <code>publish_app</code> 即可上传静态文件、归档到标签分组并生成预览。</p></div><button class="ac-btn ac-btn-primary" data-pf="simMcp">▶ 模拟 AI 通过 MCP 发布</button></div>
      <section class="pf-mcp-grid">
        <div class="ac-detail-card"><div class="ac-section-kicker">SERVER ENDPOINT</div><h3>MCP 服务配置</h3><div class="ac-kv"><span>服务名称</span><b>${esc(t.server.name)} v${esc(t.server.version)}</b></div><div class="ac-kv"><span>传输协议</span><b>${esc(t.server.transport)}</b></div><div class="ac-kv"><span>接入地址</span><b style="font-family:monospace;font-size:11px">${esc(t.server.endpoint)}</b></div><p style="margin-top:14px">在 Cursor / Grok Build 的 MCP 配置中加入：</p><pre class="pf-code">${esc(JSON.stringify(t.config.mcpServers, null, 2))}</pre></div>
        <div class="ac-detail-card"><div class="ac-section-kicker">TOOLS</div><h3>AI 可调用的能力</h3>${t.tools.map(x => `<div class="pf-tool-row"><b>${esc(x.name)}</b><span>${esc(x.description)}</span></div>`).join('')}</div>
      </section>
      <section class="ac-detail-card" style="margin-top:16px"><div class="ac-panel-head" style="padding:0 0 12px"><div><div class="ac-panel-title">访问凭证</div><div class="ac-panel-sub">AI Agent 连接 MCP 时使用，建议按工具分别创建并及时轮换。</div></div><button class="ac-btn ac-btn-primary" data-pf="newToken">＋ 创建凭证</button></div>${t.tokens.map(k => `<div class="ac-resource-row"><div class="ac-resource-icon">⌘</div><div class="ac-member-info"><b>${esc(k.name)}</b><span style="font-family:monospace;font-size:10px">${esc(k.token)}</span></div><span style="font-size:11px;color:#9aa2b2">最近使用：${esc(k.lastUsed)}</span><button class="pf-card-btn" data-deltoken="${esc(k.id)}">禁用</button></div>`).join('')}</section>
      <section class="ac-detail-card" style="margin-top:16px"><div class="ac-panel-title">MCP 调用日志</div><div style="margin-top:10px">${(t.calls.length ? t.calls : [{ tool: 'publish_app', app: '知识库助手', agent: 'Cursor', at: '2026-12-27 14:20:00', status: 'ok' }]).map(c => `<div class="ac-resource-row"><div class="ac-resource-icon">✦</div><div class="ac-member-info"><b>${esc(c.tool)} → ${esc(c.app)}</b><span>${esc(c.agent)} · ${esc(c.at)}</span></div><span class="ac-status on">${esc(c.status)}</span></div>`).join('')}</div></section>
    `;
  }

  async function simulateMcpPublish() {
    const demoFiles = {
      'index.html': `<!doctype html><html lang="zh-CN"><meta charset="utf-8"><title>AI 灵感日历</title><link rel="stylesheet" href="style.css"><body><div class="wrap"><div class="badge">✦ 由 AI Agent 通过 MCP 直接发布</div><h1>AI 灵感日历</h1><p>每天一个可执行的创作小提示。</p><div class="card" id="card">今天：用三句话描述你想做的工具，然后让 AI 生成第一版。</div><button onclick="document.getElementById('card').textContent='明天：给昨天的小工具加一个标签分组，方便归档。'">换一条灵感</button></div><script src="app.js"></script></body></html>`,
      'style.css': `body{margin:0;font-family:system-ui;background:linear-gradient(135deg,#f5f0ff,#eef8f2);color:#2d3748;min-height:100vh;display:grid;place-items:center}.wrap{max-width:520px;padding:40px;text-align:center;background:#fff;border-radius:20px;box-shadow:0 16px 50px rgba(60,70,90,.1)}.badge{display:inline-block;padding:5px 12px;border-radius:99px;background:#f0eaff;color:#7b61c9;font-size:12px}h1{margin:18px 0 8px}p{color:#7b8494}.card{margin:24px 0;padding:22px;border-radius:14px;background:#f8f9fc;line-height:1.7}button{padding:10px 22px;border:0;border-radius:10px;background:#6f9b7e;color:#fff;cursor:pointer}`,
      'app.js': `console.log('MileDock MCP published app ready');`
    };
    const btn = document.querySelector('[data-pf="simMcp"]');
    btn.disabled = true; btn.textContent = 'MCP 调用中…';
    const res = await api.post('/api/mcp/publish', {
      name: 'AI 灵感日历', desc: 'AI Agent 生成后被 publish_app 直接发布到个人空间',
      tags: ['灵感', 'AI'], groupId: 'g-mine', files: demoFiles,
      agent: 'Cursor', model: 'Claude', prompt: '做一个每天给一条创作灵感的轻量网页'
    });
    btn.disabled = false; btn.textContent = '▶ 模拟 AI 通过 MCP 发布';
    if (apiFail(res)) return;
    toast('publish_app 调用成功，应用已发布到「我的应用」');
    await loadMcp();
    switchView('apps');
    await renderAppsData();
    openPreview(res.data.app.code);
  }

  function openUploadModal() {
    if (!state.user) { global.MileAppCenter.openLogin(true); return; }
    $('#pfUploadGroup').innerHTML = (state.groups || []).map(g => `<option value="${esc(g.id)}">${esc(g.name)}</option>`).join('');
    $('#pfUploadModal').classList.add('show');
  }

  // ---- Create / Edit app modal ----
  function fillGroupOptions(selected) {
    $('#pfEditGroup').innerHTML = (state.groups || []).map(g => `<option value="${esc(g.id)}" ${g.id === selected ? 'selected' : ''}>${esc(g.name)}</option>`).join('');
  }
  function openCreateModal() {
    if (!state.user) { global.MileAppCenter.openLogin(true); return; }
    editingApp = null;
    $('#pfEditTitle').textContent = '新增应用';
    $('#pfEditName').value = '';
    $('#pfEditDesc').value = '';
    $('#pfEditTags').value = '';
    fillGroupOptions(activeGroup === 'g-all' ? 'g-mine' : activeGroup);
    $('#pfEditVisibility').value = 'private';
    $('#pfEditCode').textContent = '创建后自动生成';
    $('#pfEditStatus').hidden = true;
    document.querySelector('[data-pf="deleteEdit"]').hidden = true;
    $('#pfEditModal').classList.add('show');
    setTimeout(() => $('#pfEditName').focus(), 50);
  }
  function openEditModal(code) {
    const app = state.apps.find(a => a.code === code);
    if (!app) return;
    editingApp = app;
    $('#pfEditTitle').textContent = '编辑应用';
    $('#pfEditName').value = app.name || '';
    $('#pfEditDesc').value = app.desc || '';
    $('#pfEditTags').value = (app.tags || []).join(', ');
    fillGroupOptions(app.groupId || 'g-mine');
    $('#pfEditVisibility').value = app.visibility || 'private';
    $('#pfEditCode').textContent = app.code;
    const sb = $('#pfEditStatus');
    sb.hidden = false;
    sb.textContent = app.status === 'ENABLED' ? '运行中 · 点击停用' : '已停用 · 点击启用';
    document.querySelector('[data-pf="deleteEdit"]').hidden = false;
    $('#pfEditModal').classList.add('show');
  }
  function closeEditModal() { $('#pfEditModal').classList.remove('show'); editingApp = null; }

  async function saveEdit() {
    const name = $('#pfEditName').value.trim();
    if (!name) { toast('应用名称不能为空'); $('#pfEditName').focus(); return; }
    const payload = {
      name, desc: $('#pfEditDesc').value.trim(),
      tags: $('#pfEditTags').value,
      groupId: $('#pfEditGroup').value,
      visibility: $('#pfEditVisibility').value
    };
    const btn = document.querySelector('[data-pf="saveEdit"]');
    btn.disabled = true; btn.textContent = '保存中…';
    const res = editingApp
      ? await api.patch(`/api/apps/${encodeURIComponent(editingApp.code)}`, payload)
      : await api.post('/api/apps', payload);
    btn.disabled = false; btn.textContent = '保存修改';
    if (apiFail(res)) return;
    closeEditModal();
    toast(editingApp ? '应用信息已保存' : '新增应用成功');
    await renderAppsData();
  }

  async function toggleEditStatus() {
    if (!editingApp) return;
    const next = editingApp.status === 'ENABLED' ? 'DISABLED' : 'ENABLED';
    const res = await api.patch(`/api/apps/${encodeURIComponent(editingApp.code)}`, { status: next });
    if (apiFail(res)) return;
    editingApp.status = next;
    $('#pfEditStatus').textContent = next === 'ENABLED' ? '运行中 · 点击停用' : '已停用 · 点击启用';
    global.MileAppCenter.refreshApps && global.MileAppCenter.refreshApps();
    await renderAppsData();
    toast(next === 'ENABLED' ? '应用已启用' : '应用已停用');
  }

  async function deleteEditApp() {
    if (!editingApp) return;
    if (!confirm(`确定删除「${editingApp.name}」吗？此操作不可撤销。`)) return;
    const res = await api.del(`/api/apps/${encodeURIComponent(editingApp.code)}`);
    if (apiFail(res)) return;
    closeEditModal();
    toast('应用已删除');
    await renderAppsData();
  }

  function hideContextMenu() { const m = $('#pfContext'); if (m) m.classList.remove('show'); }

  function bind() {
    root.addEventListener('contextmenu', e => {
      if (e.target.closest('.pf-card') || e.target.closest('.pf-modal') || e.target.closest('.pf-preview')) return;
      e.preventDefault();
      const m = $('#pfContext');
      m.style.left = Math.min(e.clientX, innerWidth - 210) + 'px';
      m.style.top = Math.min(e.clientY, innerHeight - 180) + 'px';
      m.classList.add('show');
    });
    root.addEventListener('click', async e => {
      const ctxItem = e.target.closest('[data-ctx]');
      if (ctxItem) {
        const c = ctxItem.dataset.ctx;
        hideContextMenu();
        if (c === 'newApp') { openCreateModal(); return; }
        if (c === 'upload') { openUploadModal(); return; }
        if (c === 'newGroup') { $('#pfGroupModal').classList.add('show'); return; }
        if (c === 'refresh') { await renderAppsData(); toast('列表已刷新'); return; }
      }
      const df = e.target.closest('[data-delgroup]');
      if (df) {
        e.stopPropagation();
        if (!confirm('确定删除该分组吗？组内应用将移回「我的创作」')) return;
        const res = await api.del('/api/groups/' + encodeURIComponent(df.dataset.delgroup));
        if (apiFail(res)) return;
        toast('分组已删除'); await mount('apps'); return;
      }
      const dt = e.target.closest('[data-deltoken]');
      if (dt) {
        const res = await api.del('/api/mcp/tokens/' + encodeURIComponent(dt.dataset.deltoken));
        if (apiFail(res)) return;
        toast('凭证已禁用'); await loadMcp(); return;
      }
      const act = e.target.closest('[data-pf]');
      if (act) {
        const k = act.dataset.pf;
        if (k === 'home') { global.MileDesktop.closeAppCenter(); return; }
        if (k === 'apps' || k === 'community' || k === 'mcp') {
          e.preventDefault();
          $('#appCenterRoot').style.display = 'none';
          $('#platformRoot').style.display = '';
          switchView(k);
          return;
        }
        if (k === 'account') {
          $('#appCenterRoot').style.display = '';
          $('#platformRoot').style.display = 'none';
          global.MileAppCenter.mount('account');
          return;
        }
        if (k === 'upload') { openUploadModal(); return; }
        if (k === 'closeUpload') { $('#pfUploadModal').classList.remove('show'); return; }
        if (k === 'doUpload') { doUpload(); return; }
        if (k === 'create') { openCreateModal(); return; }
        if (k === 'addGroup') { $('#pfGroupModal').classList.add('show'); return; }
        if (k === 'closeGroup') { $('#pfGroupModal').classList.remove('show'); return; }
        if (k === 'doAddGroup') {
          const name = $('#pfGroupName').value.trim();
          if (!name) { toast('请填写分组名称'); return; }
          const res = await api.post('/api/groups', { name, icon: $('#pfGroupIcon').value.trim() || '◈' });
          if (apiFail(res)) return;
          $('#pfGroupModal').classList.remove('show'); $('#pfGroupName').value = '';
          activeGroup = res.data.group.id; toast('标签分组已创建'); await mount('apps'); return;
        }
        if (k === 'closePreview') { closePreview(); return; }
        if (k === 'closeEdit') { closeEditModal(); return; }
        if (k === 'saveEdit') { saveEdit(); return; }
        if (k === 'deleteEdit') { deleteEditApp(); return; }
        if (k === 'simMcp') { simulateMcpPublish(); return; }
        if (k === 'newToken') {
          const name = prompt('凭证名称', 'Claude Code 凭证');
          if (!name) return;
          const res = await api.post('/api/mcp/tokens', { name });
          if (apiFail(res)) return;
          toast('MCP 凭证已创建'); await loadMcp(); return;
        }
      }
      const group = e.target.closest('[data-group]');
      if (group) { activeGroup = group.dataset.group; activeTag = ''; renderGroups(); renderAppsData(); return; }
      const tag = e.target.closest('[data-tag]');
      if (tag) { activeTag = tag.dataset.tag; renderTagBar(); renderAppsData(); return; }
      const pinstall = e.target.closest('[data-comm-install]');
      if (pinstall) { installCommunity(pinstall.dataset.commInstall); return; }
      const pprev = e.target.closest('[data-comm-preview]');
      if (pprev) { openPreview(pprev.dataset.commPreview); return; }
      const card = e.target.closest('.pf-card[data-code]');
      if (card && root.contains(card)) {
        const code = card.dataset.code;
        const now = Date.now();
        if (lastClickedCode === code && now - lastClickAt < 320) {
          clearTimeout(clickTimer); clickTimer = null; lastClickedCode = null; lastClickAt = 0;
          openEditModal(code);
        } else {
          lastClickedCode = code; lastClickAt = now;
          clearTimeout(clickTimer);
          clickTimer = setTimeout(() => { openPreview(code); clickTimer = null; }, 240);
        }
        return;
      }
      hideContextMenu();
      if (e.target === $('#pfUploadModal')) $('#pfUploadModal').classList.remove('show');
      if (e.target === $('#pfGroupModal')) $('#pfGroupModal').classList.remove('show');
      if (e.target === $('#pfEditModal')) closeEditModal();
      if (e.target === $('#pfPreviewMask')) closePreview();
    });
    $('#pfEditStatus').onclick = toggleEditStatus;
    $('#pfCards').addEventListener('dblclick', e => {
      const card = e.target.closest('.pf-card[data-code]');
      if (!card) return;
      clearTimeout(clickTimer); clickTimer = null; lastClickedCode = null; lastClickAt = 0;
      closePreview();
      openEditModal(card.dataset.code);
    });
    byId('pfTopLogin').onclick = () => global.MileAppCenter.openLogin();
    $('#pfSearch').addEventListener('input', renderCards);
    $('#pfSort').onclick = () => {
      const modes = ['recent', 'name'], labels = { recent: '最近更新', name: '按名称' };
      const next = modes[(modes.indexOf($('#pfSort').dataset.sort || 'recent') + 1) % modes.length];
      $('#pfSort').dataset.sort = next; $('#pfSort').textContent = labels[next] + ' ⌄'; renderCards();
    };
    $('#pfCommunitySearch').addEventListener('input', loadCommunity);
    $('#pfPrevOpen').onclick = () => { if ($('#pfPreviewFrame').srcdoc) window.open().document.write($('#pfPreviewFrame').srcdoc); };
    const drop = $('#pfDrop'), input = $('#pfFileInput');
    drop.onclick = () => input.click();
    drop.ondragover = e => { e.preventDefault(); drop.classList.add('over'); };
    drop.ondragleave = () => drop.classList.remove('over');
    drop.ondrop = e => { e.preventDefault(); drop.classList.remove('over'); if (e.dataTransfer.files.length) handleFiles(e.dataTransfer.files); };
    input.addEventListener('change', () => { if (input.files.length) handleFiles(input.files); });
  }

  global.MilePlatform = { mount, switchView, toast, setAuthUI, openPreview, openCreateModal, openEditModal, renderAppsData, openUploadModal };
})(window);
