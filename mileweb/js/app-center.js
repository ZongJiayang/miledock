/* MileDock · 应用中心（对接 MileApi Mock 后端接口） */
(function (global) {
  const state = global.MileStore.state;
  const save = global.MileStore.save;
  const api = global.MileApi;
  const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  let root = null, $ = s => document.querySelector(s), $$ = s => [...document.querySelectorAll(s)];
  let current = null, loginMode = 'login', activeDetailTab = 'overview', activeAccountTab = 'profile';
  let detailResources = [], detailActivities = [], pendingRefresh = false, loginSeq = 0;

  function acToast(msg) {
    const t = $('#acToast');
    if (!t) return;
    t.textContent = msg;
    t.classList.add('show');
    clearTimeout(window.__acToast);
    window.__acToast = setTimeout(() => t.classList.remove('show'), 2300);
  }

  async function handleResult(res, onSuccess, opts) {
    if (res.ok) return onSuccess(res.data);
    const isAuthRequest = opts && opts.auth;
    if (res.status === 401 && !isAuthRequest) {
      state.user = null; save();
      setAuthUI();
      if (opts && opts.forceLogin) openLogin();
      else acToast('登录已过期，请重新登录');
    } else {
      acToast(res.error || '请求失败，请稍后重试');
    }
    return null;
  }

  function setBusy(busy, label) {
    const el = $('#acLoading');
    if (!el) return;
    el.textContent = label || '加载中…';
    el.classList.toggle('show', !!busy);
  }

  function renderShell() {
    root.innerHTML = `
      <div class="ac-app">
        <aside class="ac-sidebar">
          <button class="ac-brand" type="button" data-act="home" title="返回个人桌面"><span class="ac-brand-mark">M</span><span class="brand-copy"><span class="ac-brand-name">MileDock</span><span class="ac-brand-sub">← 返回个人桌面</span></span><span class="ac-brand-arrow">↗</span></button>
          <div class="ac-workspace"><div class="ac-workspace-avatar">✦</div><div class="ac-workspace-info"><strong>个人工作区</strong><span>我的创作空间</span></div><span style="color:#9aa2b2">⌄</span></div>
          <div class="ac-nav-label">探索与创造</div>
          <a class="ac-nav-item active" href="#" data-route="apps"><span class="ac-nav-icon">▦</span><span>我的应用</span><span class="ac-nav-count" id="navCount">06</span></a>
          <a class="ac-nav-item" href="#" data-route="discover"><span class="ac-nav-icon">◫</span><span>发现灵感</span></a>
          <div class="ac-nav-label">工作台管理</div>
          <a class="ac-nav-item" href="#" data-route="appConfig"><span class="ac-nav-icon">⚙</span><span>应用配置</span></a>
          <div class="ac-nav-label">个人设置</div>
          <a class="ac-nav-item" href="#" data-route="account"><span class="ac-nav-icon">♙</span><span>账号与安全</span></a>
          <a class="ac-nav-item" href="#" data-route="preferences"><span class="ac-nav-icon">⚙</span><span>偏好设置</span></a>
          <div class="ac-sidebar-bottom">
            <div class="ac-help-card"><strong>不知道从哪开始？ ✨</strong><p>从一个小点子开始，试着做出你的第一个 AI 小应用。</p><a href="#" data-act="discover">看看新手灵感 →</a></div>
            <button class="ac-profile" id="sideProfileBtn" type="button"><span class="ac-profile-avatar" id="sideAvatar">访</span><span class="ac-profile-meta"><strong id="sideUserName">访客账号</strong><span id="sideUserHint">点击登录 / 个人设置</span></span><span style="color:#9aa2b2">⌄</span></button>
          </div>
        </aside>
        <main class="ac-main">
          <header class="ac-topbar">
            <div class="ac-crumb" id="pageCrumb">应用中心&nbsp; / &nbsp;<b>我的应用</b></div>
            <div class="ac-top-actions">
              <button class="ac-top-action-btn" data-act="help">帮助中心</button>
              <button class="ac-top-login" id="topLoginBtn">登录 / 注册</button>
              <button class="ac-top-user" id="topUserBtn" hidden><span class="ac-profile-avatar" id="topAvatar">Z</span><span id="topUserName">我的账号</span><span>⌄</span></button>
            </div>
          </header>

          <div class="ac-content" id="appsView">
            <div class="ac-page-head"><div><div class="ac-eyebrow">YOUR CREATIVE SPACE ✦</div><h1>把灵感，变成自己的小应用。</h1><p>学习、创作、实验，想做什么就从这里开始。</p></div><button class="ac-btn ac-btn-primary" id="createBtn"><span style="font-size:16px">＋</span> 创建应用</button></div>
            <section class="ac-stats">
              <div class="ac-stat"><div class="ac-stat-icon">▦</div><div><div class="ac-stat-label">我的应用</div><div class="ac-stat-value" id="totalCount">—</div></div></div>
              <div class="ac-stat"><div class="ac-stat-icon">◉</div><div><div class="ac-stat-label">正在使用</div><div class="ac-stat-value" id="activeCount">—</div></div></div>
              <div class="ac-stat"><div class="ac-stat-icon">✦</div><div><div class="ac-stat-label">我的创作</div><div class="ac-stat-value" id="creationCount">—</div></div></div>
              <div class="ac-stat"><div class="ac-stat-icon">⇧</div><div><div class="ac-stat-label">本月 AI 使用</div><div class="ac-stat-value" id="aiCount">—</div></div></div>
            </section>
            <section class="ac-panel">
              <div class="ac-panel-head"><div><div class="ac-panel-title">我的应用</div><div class="ac-panel-sub">每个应用，都是一个可以继续长大的小作品。</div></div><button class="ac-btn" id="sortBtn">最近打开&nbsp;⌄</button></div>
              <div class="ac-toolbar">
                <div class="ac-search"><span>⌕</span><input id="searchInput" placeholder="找找你的应用..."></div>
                <select class="ac-filter" id="statusFilter"><option value="ALL">全部状态</option><option value="ENABLED">运行中</option><option value="DISABLED">已停用</option></select>
                <div class="ac-view-toggle"><button class="selected" data-view="card" title="卡片视图">▦</button><button data-view="list" title="列表视图">☷</button></div>
              </div>
              <div class="ac-app-grid" id="appGrid"></div>
              <div class="ac-app-footer"><span id="resultCount">共 0 个应用</span><div class="ac-pagination"><button>‹</button><button class="current">1</button><button>›</button></div></div>
            </section>
          </div>

          <div class="ac-page-view" id="accountPage">
            <div class="ac-settings-heading"><div class="ac-eyebrow">ACCOUNT & SECURITY</div><h1>账号与安全</h1><p>管理你的个人资料、登录方式与账号安全。</p></div>
            <div class="ac-settings-layout"><nav class="ac-settings-nav" id="accountNav"><button data-tab="profile">个人资料</button><button data-tab="security">登录与安全</button><button data-tab="sessions">登录设备</button></nav><section class="ac-settings-panel-card" id="accountSettingsContent"></section></div>
          </div>
          <div class="ac-page-view" id="preferencesPage">
            <div class="ac-settings-heading"><div class="ac-eyebrow">PREFERENCES</div><h1>偏好设置</h1><p>调整 MileDock 的使用体验，让工作区更符合你的习惯。</p></div>
            <section class="ac-settings-panel-card"><h2>界面偏好</h2><p class="sub">这些设置会同步到你的个人空间。</p>
              <div class="ac-toggle-line"><div><b>桌面启动提示</b><div style="color:#8b94a3;margin-top:4px">进入个人桌面时显示欢迎提示</div></div><input class="ac-toggle" type="checkbox" data-pref="welcome"></div>
              <div class="ac-toggle-line"><div><b>应用操作确认</b><div style="color:#8b94a3;margin-top:4px">删除、停用等操作前进行二次确认</div></div><input class="ac-toggle" type="checkbox" data-pref="confirm"></div>
              <div class="ac-toggle-line"><div><b>自动保存编辑内容</b><div style="color:#8b94a3;margin-top:4px">编辑应用信息时自动保存草稿</div></div><input class="ac-toggle" type="checkbox" data-pref="autosave"></div>
              <div class="ac-setting-form-row"><label>默认应用视图</label><select class="ac-setting-input" data-pref="defaultView"><option value="card">卡片视图</option><option value="list">列表视图</option></select></div>
              <div class="ac-setting-form-row"><label>语言</label><select class="ac-setting-input" data-pref="language"><option value="zh-CN">简体中文</option><option value="en">English</option></select></div>
              <div class="ac-settings-actions"><button class="ac-btn ac-btn-primary" data-act="savePrefs">保存设置</button></div>
            </section>
          </div>
          <div class="ac-page-view" id="discoverPage">
            <div class="ac-settings-heading"><div class="ac-eyebrow">DISCOVER & CREATE</div><h1>发现灵感</h1><p>从一些小而有趣的方向开始，找到下一个想做的应用。</p></div>
            <section class="ac-settings-panel-card"><h2>灵感正在生长</h2><p class="sub">这里收录应用模板、创作案例与入门指南。</p>
              <div class="ac-detail-grid">
                <div class="ac-detail-card"><h3>学习助手</h3><p>把资料整理成可以随时提问的知识伙伴。</p><div class="ac-detail-actions"><button class="ac-btn" data-act="useTemplate" data-name="学习助手" data-desc="把资料整理成可以随时提问的知识伙伴。">以此创建</button></div></div>
                <div class="ac-detail-card"><h3>个人效率工具</h3><p>把日常重复的小任务变成自己的小工具。</p><div class="ac-detail-actions"><button class="ac-btn" data-act="useTemplate" data-name="个人效率工具" data-desc="把日常重复的小任务变成自己的小工具。">以此创建</button></div></div>
                <div class="ac-detail-card"><h3>灵感收藏夹</h3><p>随手收集零散想法，让好点子不再溜走。</p><div class="ac-detail-actions"><button class="ac-btn" data-act="useTemplate" data-name="灵感收藏夹" data-desc="随手收集零散想法，让好点子不再溜走。">以此创建</button></div></div>
                <div class="ac-detail-card"><h3>家庭账本</h3><p>轻松记录收支，看见每月的现金流变化。</p><div class="ac-detail-actions"><button class="ac-btn" data-act="useTemplate" data-name="家庭账本" data-desc="轻松记录收支，看见每月的现金流变化。">以此创建</button></div></div>
              </div>
            </section>
          </div>
          <div class="ac-page-view" id="appConfigPage">
            <div class="ac-settings-heading"><div class="ac-eyebrow">APP CONFIGURATION</div><h1>应用配置</h1><p>登记接入应用、启停状态与登录策略；仅超级管理员可修改。</p></div>
            <section class="ac-settings-panel-card">
              <div class="ac-panel-head" style="padding:0 0 14px"><div><div class="ac-panel-title">接入应用</div><div class="ac-panel-sub">对应后端 /admin-api/auth/app 管理接口</div></div><button class="ac-btn ac-btn-primary" data-act="appConfigCreate">＋ 登记应用</button></div>
              <div id="appConfigList"></div>
            </section>
            <section class="ac-settings-panel-card" style="margin-top:15px">
              <div class="ac-panel-head" style="padding:0 0 14px"><div><div class="ac-panel-title">登录策略</div><div class="ac-panel-sub">选择应用查看其登录策略与认证方式</div></div><select class="ac-setting-input" id="appConfigAppSelect" style="width:auto;min-width:180px"></select></div>
              <div id="appConfigPolicies"></div>
            </section>
          </div>
        </main>
      </div>

      <div class="ac-modal-backdrop" id="appConfigModal"><div class="ac-modal"><div class="ac-modal-head"><h2 id="appConfigModalTitle">登记应用</h2><button class="ac-close" data-act="appConfigClose">×</button></div><div class="ac-modal-body" id="appConfigModalBody"></div><div class="ac-modal-actions"><button class="ac-btn" data-act="appConfigClose">取消</button><button class="ac-btn ac-btn-primary" data-act="appConfigSubmit">保存</button></div></div></div>

      <div class="ac-modal-backdrop" id="createModal"><div class="ac-modal"><div class="ac-modal-head"><h2>创建应用</h2><button class="ac-close" data-act="closeModal">×</button></div><div class="ac-modal-body"><div class="ac-field"><label>应用名称 <span style="color:#e05c68">*</span></label><input id="appName" placeholder="例如：我的学习搭子" maxlength="64"><div class="ac-hint">给你的新应用起一个喜欢的名字。</div></div><div class="ac-field"><label>应用描述</label><textarea id="appDesc" placeholder="它可以帮你做什么？写下一点想法吧（选填）" maxlength="512"></textarea></div></div><div class="ac-modal-actions"><button class="ac-btn" data-act="closeModal">取消</button><button class="ac-btn ac-btn-primary" data-act="confirmCreate">创建应用</button></div></div></div>

      <div class="ac-drawer-mask" id="drawerMask"></div>
      <aside class="ac-drawer" id="detailDrawer">
        <div class="ac-drawer-top"><div class="ac-drawer-back" data-act="closeDetail">← 返回我的应用</div><div class="ac-drawer-app"><div class="ac-app-logo" id="detailLogo">✧</div><div style="flex:1"><h2 id="detailName"></h2><p id="detailCode"></p></div><span class="ac-status on" id="detailStatus">运行中</span><button class="ac-btn" data-act="detailMore">···</button></div><div class="ac-drawer-tabs" id="drawerTabs"><button data-tab="overview">概览</button><button data-tab="resources">资料与文件</button><button data-tab="access">AI 连接</button><button data-tab="settings">设置</button></div></div>
        <div class="ac-drawer-content" id="drawerContent"></div>
      </aside>

      <div class="ac-login-backdrop" id="loginBackdrop"><section class="ac-login-card" role="dialog" aria-modal="true"><button class="ac-login-close" data-act="closeLogin" aria-label="关闭">×</button><div class="ac-login-brand"><span class="ac-login-brand-mark">M</span><div><strong>MileDock</strong><div style="font-size:10px;color:#9aa2b2;letter-spacing:1px">MAKE · PLAY · CREATE</div></div></div><h2 id="loginTitle">欢迎回来</h2><p id="loginSubtitle">登录后继续管理你的应用与创作。</p><div class="ac-login-field"><label>用户名</label><input id="loginAccount" placeholder="请输入用户名" autocomplete="username"></div><div class="ac-login-field" id="loginPasswordRow"><label>密码</label><input id="loginPassword" type="password" placeholder="请输入密码" autocomplete="current-password"></div><div class="ac-login-field" id="loginConfirmRow" hidden><label>确认密码</label><input id="loginConfirm" type="password" placeholder="请再次输入密码"></div><div class="ac-login-field" id="loginModeRow"><label>接入模式</label><select id="loginModeSelect"><option value="server">真实后端（Sa-Token）</option><option value="mock">本地 Mock 演示</option></select></div><button class="ac-login-submit" id="loginSubmit">登录</button><div class="ac-login-links"><button data-act="switchRegister" id="loginModeToggle">注册账号</button><button data-act="switchForgot" id="forgotLink">忘记密码？</button></div><div class="ac-login-notice" id="loginNotice">真实后端对接 /client-api/auth/login，令牌通过请求头 miledock-token 传递。</div></section></div>

      <div class="ac-profile-menu" id="profileMenu"><button data-act="goAccount">♙　个人资料与账号安全</button><button data-act="goPrefs">⚙　偏好设置</button><button data-act="logout">↪　退出登录</button></div>
      <div class="ac-toast" id="acToast"></div>
      <div class="ac-loading" id="acLoading">加载中…</div>
    `;
    $ = s => root.querySelector(s);
    $$ = s => [...root.querySelectorAll(s)];
  }

  // ---- Data loading from Mock API ----
  async function refreshWorkspace() {
    const res = await api.get('/api/workspace');
    return handleResult(res, d => {
      Object.assign(state, {
        iconOrder: d.workspace.iconOrder,
        wallpaper: d.workspace.wallpaper,
        notes: d.workspace.notes,
        cash: d.workspace.cash,
        stars: d.workspace.stars,
        prefs: d.workspace.prefs,
        stats: d.stats
      });
      save();
      if (global.MileDesktop && global.MileDesktop.syncFromApi) global.MileDesktop.syncFromApi();
      return true;
    });
  }

  async function refreshApps() {
    const res = await api.get('/api/apps', { sort: byId('appGrid')?.dataset.sort || 'recent' });
    return handleResult(res, d => {
      state.apps = d.items;
      Object.assign(state.stats, { apps: d.total, active: d.active, creations: 10 + d.total });
      save();
      renderApps();
      return true;
    });
  }

  async function loadAll() {
    const user = api.getAccessMode() === 'server' ? (state.user || await api.backendUserInfo().catch(() => null)) : api.authUser();
    state.user = user;
    save();
    setAuthUI();
    if (api.getAccessMode() === 'server') {
      renderAppConfig();
      return;
    }
    setBusy(true, '正在同步个人空间…');
    const ok = await refreshWorkspace();
    if (ok !== false) await refreshApps();
    setBusy(false);
    renderAccountTab();
    syncPrefs();
  }

  function renderApps() {
    const grid = $('#appGrid');
    if (!grid) return;
    grid.innerHTML = state.apps.map((app, idx) => `<article class="ac-app-card" data-idx="${idx}" data-code="${esc(app.code)}"><div class="ac-app-card-top"><div class="ac-app-logo ${esc(app.logo || 'logo-green')}">${esc(app.icon || '✧')}</div><div class="ac-app-main"><h3>${esc(app.name)}</h3><div class="ac-app-code">${esc(app.code)}</div></div><button class="ac-more" title="更多操作">···</button></div><div class="ac-app-desc">${esc(app.desc || '暂无应用描述')}</div><div class="ac-app-meta"><span class="ac-status ${app.status === 'ENABLED' ? 'on' : 'off'}">${app.status === 'ENABLED' ? '运行中' : '已停用'}</span><div class="ac-app-meta-right"><span>◷ ${esc(app.time || '刚刚')}</span></div></div></article>`).join('') + '<div class="ac-empty" id="emptyState"><strong>没有找到匹配的应用</strong>试试更换关键词或筛选条件。</div>';
    grid.classList.toggle('list', state.prefs.defaultView === 'list');
    $$('.ac-view-toggle button').forEach(b => b.classList.toggle('selected', b.dataset.view === state.prefs.defaultView));
    $('#navCount').textContent = String(state.apps.length).padStart(2, '0');
    $('#totalCount').innerHTML = `${state.stats.apps}<span class="ac-stat-note">个应用</span>`;
    $('#activeCount').innerHTML = `${state.stats.active}<span class="ac-stat-note">个正常运行</span>`;
    $('#creationCount').innerHTML = `${state.stats.creations}<span class="ac-stat-note">次灵感实现</span>`;
    $('#aiCount').innerHTML = `${state.stats.aiCallsMonth.toLocaleString('zh-CN')}<span class="ac-stat-note">次调用</span>`;
    filterApps();
  }

  function filterApps() {
    if (!$('#searchInput')) return;
    const q = $('#searchInput').value.trim().toLowerCase();
    const st = $('#statusFilter').value;
    let n = 0;
    $$('.ac-app-card').forEach(c => {
      const app = state.apps[Number(c.dataset.idx)];
      const ok = (!q || (app.name + app.code + (app.desc || '')).toLowerCase().includes(q)) && (st === 'ALL' || app.status === st);
      c.style.display = ok ? '' : 'none';
      if (ok) n++;
    });
    const empty = $('#emptyState');
    if (empty) empty.style.display = n ? 'none' : 'block';
    $('#resultCount').textContent = `共 ${n} 个应用`;
  }

  // ---- Detail drawer (API backed) ----
  async function openDetail(app) {
    current = app;
    activeDetailTab = 'overview';
    detailResources = [];
    detailActivities = [];
    renderDetail();
    $('#drawerMask').classList.add('show');
    $('#detailDrawer').classList.add('show');
    const code = encodeURIComponent(app.code);
    const [res, act] = await Promise.all([api.get(`/api/apps/${code}/resources`), api.get(`/api/apps/${code}/activities`)]);
    handleResult(res, d => { detailResources = d.items; if (activeDetailTab === 'resources') renderDetail(); });
    handleResult(act, d => { detailActivities = d.items; });
  }
  function closeDetail() {
    $('#drawerMask').classList.remove('show');
    $('#detailDrawer').classList.remove('show');
  }

  function renderDetail() {
    if (!current) return;
    $('#detailLogo').className = 'ac-app-logo ' + (current.logo || 'logo-purple');
    $('#detailLogo').textContent = current.icon || '✧';
    $('#detailName').textContent = current.name;
    $('#detailCode').textContent = current.code + ' · 我的应用';
    const st = $('#detailStatus');
    st.className = 'ac-status ' + (current.status === 'ENABLED' ? 'on' : 'off');
    st.textContent = current.status === 'ENABLED' ? '运行中' : '已停用';
    $$('#drawerTabs button').forEach(b => b.classList.toggle('active', b.dataset.tab === activeDetailTab));
    $('#drawerContent').innerHTML = detailTabs[activeDetailTab]();
  }

  const detailTabs = {
    overview: () => {
      const files = current.files || 28, calls = (current.aiCalls || 1286).toLocaleString('zh-CN');
      const mb = current.storageMB || 180, pct = Math.min(100, Math.round(mb / 1024 * 100));
      const acts = detailActivities.slice(0, 4).map(a => `<div class="ac-resource-row"><div class="ac-resource-icon">◷</div><div class="ac-member-info"><b>${esc(a.detail)}</b><span>${esc(a.at.replace('T', ' ').slice(0, 19))}</span></div></div>`).join('');
      return `<div class="ac-detail-grid"><div class="ac-detail-card"><div class="ac-section-kicker">ABOUT THIS APP</div><h3>应用介绍</h3><div class="ac-kv"><span>应用名称</span><b>${esc(current.name)}</b></div><div class="ac-kv"><span>专属 ID</span><b>${esc(current.code)}</b></div><div class="ac-kv"><span>当前状态</span><b style="color:#229b79">${current.status === 'ENABLED' ? '正常' : '已停用'}</b></div><div class="ac-kv"><span>创建时间</span><b>${esc(current.created || '—')}</b></div><div class="ac-kv"><span>我的想法</span><b>${esc(current.desc || '还没有写下介绍，给它一个目标吧。')}</b></div><div class="ac-detail-actions"><button class="ac-btn" data-act="editApp">编辑应用信息</button><button class="ac-btn" data-act="activity">查看活动记录</button></div></div><div class="ac-detail-card"><div class="ac-section-kicker">YOUR USAGE</div><h3>应用小数据</h3><div class="ac-mini-stats"><div class="ac-mini-stat"><span>资料与文件</span><b>${files}</b></div><div class="ac-mini-stat"><span>AI 调用</span><b>${calls}</b></div><div class="ac-mini-stat"><span>最近活跃</span><b>${esc(current.time || '今天')}</b></div></div><p style="margin-top:17px">空间使用</p><div style="height:7px;background:#edf0f5;border-radius:9px;overflow:hidden"><div style="height:100%;width:${pct}%;background:linear-gradient(90deg,#6f9b7e,#9bbba3);border-radius:9px"></div></div><div style="display:flex;justify-content:space-between;font-size:10px;color:#9aa2b2;margin-top:7px"><span>${mb} MB 已使用</span><span>1 GB</span></div></div></div>${acts ? `<div class="ac-detail-card" style="margin-top:15px"><h3>最近活动</h3>${acts}</div>` : ''}<div class="ac-detail-card ac-idea-card" style="margin-top:15px"><div><div class="ac-section-kicker">NEXT STEP</div><h3>接下来可以做什么？</h3><p>给应用添加资料，让 AI 更懂你的内容；也可以连接 MCP，让常用 AI 工具使用它的能力。</p></div><div class="ac-idea-actions"><button class="ac-btn" data-act="tab" data-tab="resources">＋ 添加资料</button><button class="ac-btn ac-btn-primary" data-act="tab" data-tab="access">连接 AI 工具 ↗</button></div></div>`;
    },
    resources: () => {
      const rows = detailResources.map(r => `<div class="ac-resource-row"><div class="ac-resource-icon">${r.type === 'folder' ? '▰' : '▤'}</div><div class="ac-member-info"><b>${esc(r.name)}</b><span>${esc(r.status)} · ${esc(r.date)}</span></div><span class="ac-resource-size">${esc(r.size || '—')}</span></div>`).join('') || '<p style="margin:12px 0">暂无资料，点击右上角添加。</p>';
      return `<div class="ac-detail-card"><div class="ac-panel-head" style="padding:0 0 14px"><div><div class="ac-panel-title">应用资源</div><div class="ac-panel-sub">应用内文件和文件夹统一管理</div></div><button class="ac-btn ac-btn-primary" data-act="upload">＋ 上传文件</button></div><div style="display:flex;gap:8px;margin:5px 0 12px"><button class="ac-btn" data-act="newFolder">新建文件夹</button><button class="ac-btn" data-act="batch">批量操作</button></div>${rows}</div><p style="font-size:11px;color:#9aa2b2;margin:12px 2px">资源列表来自 /api/apps/:code/resources；文件上传与解析服务可在正式后端接入。</p>`;
    },
    access: () => `<div class="ac-detail-card"><div style="display:flex;justify-content:space-between;align-items:center"><h3>连接 AI 工具</h3><span class="ac-status off">尚未配置</span></div><p>连接你常用的 AI Agent，让它在你允许的范围内读取资料、调用应用能力。</p><div class="ac-kv"><span>MCP 服务</span><b>用于 AI Agent 发现并调用应用工具</b></div><div class="ac-kv"><span>开放 API</span><b>提供标准 HTTP 接口供外部系统调用</b></div><div class="ac-detail-actions"><button class="ac-btn ac-btn-primary" data-act="mcp">配置 MCP</button><button class="ac-btn" data-act="api">管理开放 API</button></div></div><div class="ac-detail-card" style="margin-top:15px"><h3>访问凭证</h3><p>建议按用途创建不同凭证，并在不再使用时及时禁用或轮换。</p><div class="ac-kv"><span>当前凭证</span><b>暂无访问凭证</b></div><button class="ac-btn" style="margin-top:12px" data-act="token">＋ 创建访问凭证</button></div>`,
    settings: () => `<div class="ac-detail-card"><h3>基本设置</h3><div class="ac-field"><label>应用名称</label><input id="editName" value="${esc(current.name)}"></div><div class="ac-field"><label>应用编码</label><input value="${esc(current.code)}" disabled style="background:#f6f7fa;color:#9aa2b2"></div><div class="ac-field"><label>应用描述</label><textarea id="editDesc">${esc(current.desc || '')}</textarea></div><button class="ac-btn ac-btn-primary" data-act="saveApp">保存修改</button></div><div class="ac-detail-card" style="margin-top:15px;border-color:#f1dede"><h3 style="color:#c64d58">危险操作</h3><div style="display:flex;align-items:center;justify-content:space-between;gap:15px"><div><b style="font-size:12px">${current.status === 'ENABLED' ? '停用应用' : '启用应用'}</b><p style="margin:4px 0 0">${current.status === 'ENABLED' ? '停用后，应用相关的外部访问将不可用。' : '启用后，应用恢复正常运行。'}</p></div><button class="ac-btn" data-act="toggleStatus">${current.status === 'ENABLED' ? '停用应用' : '启用应用'}</button></div><div style="border-top:1px solid #f3e7e7;margin-top:15px;padding-top:15px;display:flex;align-items:center;justify-content:space-between;gap:15px"><div><b style="font-size:12px;color:#c64d58">删除应用</b><p style="margin:4px 0 0">删除操作可能影响应用下的资源和配置。</p></div><button class="ac-btn" data-act="deleteApp">删除应用</button></div></div>`
  };

  // ---- Auth UI ----
  function setAuthUI() {
    const logged = !!state.user;
    $('#topLoginBtn').hidden = logged;
    $('#topUserBtn').hidden = !logged;
    $('#sideUserName').textContent = logged ? state.user.name : '访客账号';
    $('#sideUserHint').textContent = logged ? '个人创作者' : '点击登录 / 个人设置';
    $('#sideAvatar').textContent = logged ? state.user.name.slice(0, 1).toUpperCase() : '访';
    $('#topAvatar').textContent = logged ? state.user.name.slice(0, 1).toUpperCase() : 'Z';
    $('#topUserName').textContent = logged ? state.user.name : '我的账号';
  }

  function renderLoginMode() {
    const server = byId('loginModeSelect').value === 'server';
    const d = {
      login: ['欢迎回来', '登录后继续管理你的应用与创作。', '登录'],
      register: ['创建你的 MileDock 账号', '开启个人创作空间，管理自己的应用。', '注册账号'],
      forgot: ['找回密码', '输入注册邮箱或手机号，我们将帮助你找回账号。', '发送重置指引']
    }[loginMode];
    $('#loginTitle').textContent = d[0];
    $('#loginSubtitle').textContent = d[1];
    $('#loginSubmit').textContent = d[2];
    $('#loginPasswordRow').hidden = loginMode === 'forgot';
    $('#loginConfirmRow').hidden = loginMode !== 'register';
    $('#loginModeRow').hidden = loginMode !== 'login';
    $('#loginModeToggle').hidden = server && loginMode === 'login';
    $('#forgotLink').hidden = loginMode !== 'login';
    $('#loginNotice').textContent = server
      ? '真实后端对接 /client-api/auth/login，令牌通过请求头 miledock-token 传递。'
      : '演示环境：接口由 MileApi Mock 提供，令牌保存在 localStorage；可切换真实后端模式。';
  }

  function openLogin(force) {
    $('#profileMenu').classList.remove('show');
    closeDetail();
    loginMode = 'login';
    byId('loginModeSelect').value = api.getAccessMode();
    renderLoginMode();
    $('#loginBackdrop').classList.add('show');
    if (force) acToast('请先登录以访问你的个人空间');
    setTimeout(() => $('#loginAccount').focus(), 50);
  }
  function closeLogin() { $('#loginBackdrop').classList.remove('show'); }

  // ---- 应用配置（对接 /admin-api/auth/app） ----
  let appConfigApps = [];
  let appConfigEditing = null;

  async function renderAppConfig() {
    if (!$('#appConfigList')) return;
    if (api.getAccessMode() !== 'server') {
      $('#appConfigList').innerHTML = '<p style="font-size:12px;color:#9aa2b2">应用配置需对接真实后端；请在「登录 / 注册」中切换到真实后端模式并登录。</p>';
      $('#appConfigPolicies').innerHTML = '';
      $('#appConfigAppSelect').innerHTML = '';
      return;
    }
    $('#appConfigList').innerHTML = '<p style="font-size:12px;color:#9aa2b2">正在加载应用…</p>';
    const res = await api.get('/admin-api/auth/app/page', { pageNo: 1, pageSize: 100 });
    handleResult(res, d => {
      const items = Array.isArray(d) ? d : (d.list || d.items || []);
      appConfigApps = items;
      $('#appConfigList').innerHTML = items.map(a => `<div class="ac-resource-row"><div class="ac-resource-icon">▦</div><div class="ac-member-info"><b>${esc(a.name)}</b><span>${esc(a.appCode)}${a.builtin ? ' · 内置' : ''}${a.bound ? ' · 已绑定路由' : ''}</span></div><span class="ac-status ${a.status === 'ENABLED' ? 'on' : 'off'}">${a.status === 'ENABLED' ? '启用' : '停用'}</span><button class="ac-btn" data-act="appConfigEdit" data-id="${a.id}">编辑</button><button class="ac-btn" data-act="appConfigToggle" data-id="${a.id}">${a.status === 'ENABLED' ? '停用' : '启用'}</button></div>`).join('') || '<p style="font-size:12px;color:#9aa2b2">暂无登记应用。</p>';
      const sel = $('#appConfigAppSelect');
      sel.innerHTML = items.map(a => `<option value="${a.id}">${esc(a.name)} (${esc(a.appCode)})</option>`).join('');
      renderAppConfigPolicies();
    });
  }

  async function renderAppConfigPolicies() {
    const appId = Number($('#appConfigAppSelect').value);
    if (!appId) { $('#appConfigPolicies').innerHTML = ''; return; }
    const res = await api.get('/admin-api/auth/app/loginPolicies', { appId });
    handleResult(res, list => {
      $('#appConfigPolicies').innerHTML = (list || []).map(p => `<div class="ac-resource-row"><div class="ac-resource-icon">⌘</div><div class="ac-member-info"><b>${esc(p.name)}</b><span>${esc(p.code)} · ${esc(p.authType)} / ${esc(p.identityType)} · 访问 ${p.accessTokenTtl}s · 刷新 ${p.refreshTokenTtl}s</span></div><span class="ac-status ${p.status === 'ENABLED' ? 'on' : 'off'}">${p.status === 'ENABLED' ? '启用' : '停用'}</span></div>`).join('') || '<p style="font-size:12px;color:#9aa2b2">该应用暂无登录策略。</p>';
    });
  }

  function openAppConfigModal(app) {
    appConfigEditing = app || null;
    byId('appConfigModalTitle').textContent = app ? '编辑应用' : '登记应用';
    byId('appConfigModalBody').innerHTML = app
      ? `<div class="ac-field"><label>应用编码</label><input value="${esc(app.appCode)}" disabled style="background:#f6f7fa;color:#9aa2b2"></div><div class="ac-field"><label>应用名称 <span style="color:#e05c68">*</span></label><input id="appCfgName" maxlength="128" value="${esc(app.name)}"></div><div class="ac-field"><label>应用说明</label><textarea id="appCfgDesc" maxlength="500">${esc(app.description || '')}</textarea></div>`
      : `<div class="ac-field"><label>应用编码 <span style="color:#e05c68">*</span></label><input id="appCfgCode" placeholder="小写字母、数字和连字符，如 my-app" maxlength="64"></div><div class="ac-field"><label>应用名称 <span style="color:#e05c68">*</span></label><input id="appCfgName" placeholder="例如：我的应用" maxlength="128"></div><div class="ac-field"><label>应用说明</label><textarea id="appCfgDesc" placeholder="选填" maxlength="500"></textarea></div>`;
    byId('appConfigModal').classList.add('show');
  }
  function closeAppConfigModal() { byId('appConfigModal').classList.remove('show'); }

  async function submitAppConfig() {
    const name = byId('appCfgName').value.trim();
    const description = byId('appCfgDesc').value.trim();
    if (!name) { acToast('请填写应用名称'); return; }
    let res;
    if (appConfigEditing) res = await api.post('/admin-api/auth/app/update', { id: appConfigEditing.id, name, description });
    else res = await api.post('/admin-api/auth/app/create', { appCode: byId('appCfgCode').value.trim(), name, description });
    handleResult(res, () => { closeAppConfigModal(); acToast('应用配置已保存'); renderAppConfig(); });
  }

  async function toggleAppConfig(id) {
    const app = appConfigApps.find(a => a.id === Number(id));
    if (!app) return;
    const status = app.status === 'ENABLED' ? 'DISABLED' : 'ENABLED';
    const res = await api.post('/admin-api/auth/app/updateStatus', { id: app.id, status });
    handleResult(res, () => { acToast('应用状态已更新'); renderAppConfig(); });
  }

  async function submitLogin() {
    const seq = ++loginSeq;
    const account = $('#loginAccount').value.trim();
    const password = $('#loginPassword').value;
    if (!account) { acToast('请填写账号'); $('#loginAccount').focus(); return; }
    if (loginMode === 'forgot') { acToast('如果账号存在，重置指引将发送至对应联系方式（演示）'); closeLogin(); return; }
    if (password.length < 6) { acToast('密码至少需要 6 位'); $('#loginPassword').focus(); return; }
    if (loginMode === 'register' && password !== $('#loginConfirm').value) { acToast('两次输入的密码不一致'); return; }
    const btn = $('#loginSubmit');
    btn.disabled = true; btn.textContent = '请求中…';
    try {
      if (byId('loginModeSelect').value === 'server') {
        const d = await api.backendLogin({ username: account, password });
        if (seq !== loginSeq) return;
        const info = await api.backendUserInfo().catch(() => ({
          id: 0, name: account, account, subjectId: account, subjectSource: 'MILEDOCK', subjectScope: 'DEFAULT', subjectType: 'ACCOUNT'
        }));
        state.user = info;
        save();
        setAuthUI();
        closeLogin();
        acToast('登录成功，欢迎回来');
        await loadAll();
        return;
      }
      api.setAccessMode('mock');
      const path = loginMode === 'register' ? '/api/auth/register' : '/api/auth/login';
      const res = await api.post(path, { account, password });
      if (seq !== loginSeq) return;
      handleResult(res, async d => {
        state.user = d.user;
        save();
        setAuthUI();
        closeLogin();
        acToast(loginMode === 'register' ? '账号创建成功，欢迎来到 MileDock' : '登录成功，欢迎回来');
        await loadAll();
      }, { auth: true });
    } catch (e) {
      if (seq === loginSeq) acToast(e.message || '登录失败，请检查账号密码或后端服务');
    } finally {
      btn.disabled = false;
      renderLoginMode();
    }
  }

  function navigate(page) {
    $('#profileMenu').classList.remove('show');
    closeDetail();
    $$('.ac-nav-item').forEach(x => x.classList.toggle('active', x.dataset.route === page));
    $('#appsView').style.display = page === 'apps' ? '' : 'none';
    $('#accountPage').classList.toggle('active', page === 'account');
    $('#preferencesPage').classList.toggle('active', page === 'preferences');
    $('#discoverPage').classList.toggle('active', page === 'discover');
    const labels = { apps: '我的应用', account: '账号与安全', preferences: '偏好设置', discover: '发现灵感', appConfig: '应用配置' };
    $('#pageCrumb').innerHTML = '应用中心&nbsp; / &nbsp;<b>' + labels[page] + '</b>';
    if (page === 'account') loadAccountData();
    if (page === 'preferences') syncPrefs();
    if (page === 'appConfig') renderAppConfig();
  }

  let accountSessions = [];
  async function loadAccountData() {
    renderAccountTab();
    const res = await api.get('/api/auth/me');
    handleResult(res, d => {
      state.user = d.user; save(); setAuthUI();
      accountSessions = d.sessions || [];
      renderAccountTab();
    });
  }

  function syncPrefs() {
    $$('[data-pref]').forEach(el => {
      if (el.type === 'checkbox') el.checked = !!state.prefs[el.dataset.pref];
      else el.value = state.prefs[el.dataset.pref];
    });
  }

  function renderAccountTab() {
    if (!$('#accountSettingsContent')) return;
    $$('#accountNav button').forEach(b => b.classList.toggle('active', b.dataset.tab === activeAccountTab));
    const tab = activeAccountTab;
    const account = state.user ? state.user.account : '尚未登录';
    const name = state.user ? state.user.name : '访客';
    let body = '';
    if (tab === 'profile') body = `<h2>个人资料</h2><p class="sub">完善你的公开资料，让个人工作区更有辨识度。</p><div class="ac-account-hero"><div class="ac-account-big-avatar">${esc(name.slice(0, 1))}</div><div><strong>${esc(name)}</strong><p>${state.user ? '个人创作者 · ' + esc(account) : '访客模式 · 登录后可编辑资料'}</p></div><button class="ac-btn" style="margin-left:auto" data-act="openLogin">${state.user ? '切换账号' : '立即登录'}</button></div><div class="ac-setting-form-row"><label>昵称</label><input class="ac-setting-input" id="profileNick" value="${esc(name)}" ${state.user ? '' : 'disabled'}></div><div class="ac-setting-form-row"><label>账号</label><input class="ac-setting-input" value="${esc(account)}" disabled></div><div class="ac-setting-form-row"><label>个人简介</label><input class="ac-setting-input" id="profileBio" placeholder="介绍一下你自己" value="${esc(state.user && state.user.bio || '')}" ${state.user ? '' : 'disabled'}></div><div class="ac-settings-actions"><button class="ac-btn ac-btn-primary" data-act="saveProfile">保存资料</button></div>`;
    if (tab === 'security') body = `<h2>登录与安全</h2><p class="sub">保护账号安全，管理密码和验证方式。</p><div class="ac-setting-form-row"><label>登录账号</label><span>${esc(account)}</span></div><div class="ac-setting-form-row"><label>登录密码</label><span>${state.user ? '已设置' : '未登录'}</span><button class="ac-btn" data-act="coming" data-msg="密码修改流程将在正式接入账号服务后开放">修改密码</button></div><div class="ac-setting-form-row"><label>邮箱验证</label><span>未验证</span><button class="ac-btn" data-act="coming" data-msg="邮箱验证功能待接入">去验证</button></div><div class="ac-setting-form-row"><label>手机验证</label><span>未绑定</span><button class="ac-btn" data-act="coming" data-msg="手机绑定功能待接入">去绑定</button></div>`;
    if (tab === 'sessions') body = `<h2>登录设备</h2><p class="sub">查看当前账号登录过的设备和会话。</p>${accountSessions.map(s => `<div class="ac-resource-row"><div class="ac-resource-icon">⌘</div><div class="ac-member-info"><b>${s.current ? '当前浏览器' : '其他会话'}</b><span>令牌 ${esc(s.token)} · ${esc(s.createdAt.replace('T', ' ').slice(0, 19))}</span></div><span class="ac-status ${s.current ? 'on' : 'off'}">${s.current ? '当前在线' : '已登录'}</span></div>`).join('') || '<p style="font-size:11px;color:#9aa2b2">登录后显示会话信息。</p>'}<p style="font-size:11px;color:#9aa2b2;margin-top:16px">设备管理和远程退出将在正式接入会话服务后开放。</p>`;
    $('#accountSettingsContent').innerHTML = body;
  }

  // ---- Mutations via API ----
  function showModal(prefill) {
    if (!state.user) { openLogin(true); return; }
    $('#appName').value = (prefill && prefill.name) || '';
    $('#appDesc').value = (prefill && prefill.desc) || '';
    $('#createModal').classList.add('show');
    setTimeout(() => $('#appName').focus(), 50);
  }
  function hideModal() { $('#createModal').classList.remove('show'); }

  async function createApp() {
    const name = byId('appName').value.trim();
    if (!name) { acToast('请填写应用名称'); byId('appName').focus(); return; }
    const btn = document.querySelector('[data-act=confirmCreate]');
    btn.disabled = true; btn.textContent = '创建中…';
    const res = await api.post('/api/apps', { name, desc: byId('appDesc').value.trim() });
    btn.disabled = false; btn.textContent = '创建应用';
    handleResult(res, d => {
      hideModal();
      state.apps.unshift(d.app);
      state.stats.apps++; state.stats.active++; state.stats.creations++;
      save(); renderApps();
      acToast('新应用创建成功，开始你的创作吧！');
    });
  }

  async function saveAppSettings() {
    const n = byId('editName').value.trim();
    if (!n) { acToast('应用名称不能为空'); return; }
    const res = await api.patch(`/api/apps/${encodeURIComponent(current.code)}`, { name: n, desc: byId('editDesc').value.trim() });
    handleResult(res, d => {
      current = d.app;
      const idx = state.apps.findIndex(a => a.code === current.code);
      if (idx >= 0) state.apps[idx] = d.app;
      save(); renderApps(); renderDetail();
      acToast('设置已保存');
    });
  }

  async function toggleStatus() {
    if (state.prefs.confirm && current.status === 'ENABLED' && !confirm('确定停用「' + current.name + '」吗？')) return;
    const next = current.status === 'ENABLED' ? 'DISABLED' : 'ENABLED';
    const res = await api.patch(`/api/apps/${encodeURIComponent(current.code)}`, { status: next });
    handleResult(res, d => {
      current = d.app;
      const idx = state.apps.findIndex(a => a.code === current.code);
      if (idx >= 0) state.apps[idx] = d.app;
      state.stats.active += next === 'ENABLED' ? 1 : -1;
      save(); renderApps(); renderDetail();
      acToast(next === 'ENABLED' ? '应用已启用' : '应用已停用');
    });
  }

  async function deleteApp() {
    if (state.prefs.confirm && !confirm('确定删除「' + current.name + '」吗？此操作不可撤销。')) return;
    const res = await api.del(`/api/apps/${encodeURIComponent(current.code)}`);
    handleResult(res, () => {
      const idx = state.apps.findIndex(a => a.code === current.code);
      if (idx >= 0 && state.apps[idx].status === 'ENABLED') state.stats.active--;
      state.apps = state.apps.filter(a => a.code !== current.code);
      state.stats.apps = state.apps.length;
      state.stats.creations = 10 + state.apps.length;
      save(); renderApps(); closeDetail();
      acToast('应用已删除');
    });
  }

  async function addResource(name, type) {
    if (!current) return;
    const res = await api.post(`/api/apps/${encodeURIComponent(current.code)}/resources`, { name, type });
    handleResult(res, d => {
      detailResources.unshift(d.item);
      const idx = state.apps.findIndex(a => a.code === current.code);
      if (idx >= 0) { state.apps[idx].files = (state.apps[idx].files || 0) + 1; current.files = state.apps[idx].files; save(); }
      if (activeDetailTab === 'resources') renderDetail();
      acToast('已添加到应用资源');
    });
  }

  function byId(id) { return document.getElementById(id); }

  function bindEvents() {
    const back = byId('appCenterBack');
    if (back) back.onclick = () => global.MileDesktop.closeAppCenter();
    root.addEventListener('click', e => {
      const actEl = e.target.closest('[data-act]');
      if (actEl) {
        const act = actEl.dataset.act;
        if (act === 'home') { closeDetail(); global.MileDesktop.closeAppCenter(); return; }
        if (act === 'discover') { e.preventDefault(); navigate('discover'); return; }
        if (act === 'help') { acToast('帮助中心即将开放'); return; }
        if (act === 'closeModal' || act === 'cancelCreate') { hideModal(); return; }
        if (act === 'confirmCreate') { createApp(); return; }
        if (act === 'closeDetail') { closeDetail(); return; }
        if (act === 'detailMore') { acToast('更多操作即将开放'); return; }
        if (act === 'upload' || act === 'newFolder') {
          const name = prompt(act === 'upload' ? '输入资料名称（模拟上传）' : '输入文件夹名称', act === 'upload' ? '新资料.md' : '新文件夹');
          if (name && name.trim()) addResource(name.trim(), act === 'upload' ? 'file' : 'folder');
          return;
        }
        if (act === 'batch' || act === 'mcp' || act === 'api' || act === 'token' || act === 'activity') { acToast('该功能将在正式后端接入后开放'); return; }
        if (act === 'coming') { acToast(actEl.dataset.msg || '功能即将开放'); return; }
        if (act === 'tab') { activeDetailTab = actEl.dataset.tab; renderDetail(); return; }
        if (act === 'editApp') { activeDetailTab = 'settings'; renderDetail(); return; }
        if (act === 'saveApp') { saveAppSettings(); return; }
        if (act === 'toggleStatus') { toggleStatus(); return; }
        if (act === 'deleteApp') { deleteApp(); return; }
        if (act === 'closeLogin') { closeLogin(); return; }
        if (act === 'switchRegister' || act === 'switchLogin' || act === 'switchForgot') { loginMode = act.replace('switch', '').toLowerCase(); renderLoginMode(); return; }
        if (act === 'goAccount') { navigate('account'); return; }
        if (act === 'goPrefs') { navigate('preferences'); return; }
        if (act === 'logout') { logout(); return; }
        if (act === 'saveProfile') { saveProfile(); return; }
        if (act === 'openLogin') { openLogin(); return; }
        if (act === 'savePrefs') { savePrefs(); return; }
        if (act === 'appConfigCreate') { openAppConfigModal(null); return; }
        if (act === 'appConfigEdit') { openAppConfigModal(appConfigApps.find(a => a.id === Number(actEl.dataset.id))); return; }
        if (act === 'appConfigToggle') { toggleAppConfig(actEl.dataset.id); return; }
        if (act === 'appConfigClose') { closeAppConfigModal(); return; }
        if (act === 'appConfigSubmit') { submitAppConfig(); return; }
        if (act === 'useTemplate') { showModal({ name: actEl.dataset.name, desc: actEl.dataset.desc }); return; }
      }
      const nav = e.target.closest('.ac-nav-item');
      if (nav) { e.preventDefault(); navigate(nav.dataset.route); return; }
      const tab = e.target.closest('#drawerTabs button');
      if (tab) { activeDetailTab = tab.dataset.tab; renderDetail(); return; }
      const acctTab = e.target.closest('#accountNav button');
      if (acctTab) { activeAccountTab = acctTab.dataset.tab; renderAccountTab(); return; }
      const card = e.target.closest('.ac-app-card');
      if (card) {
        if (e.target.closest('.ac-more')) { acToast('更多操作即将开放'); return; }
        openDetail(state.apps[Number(card.dataset.idx)]);
        return;
      }
      const viewBtn = e.target.closest('.ac-view-toggle button');
      if (viewBtn) { state.prefs.defaultView = viewBtn.dataset.view; save(); renderApps(); savePrefs(true); return; }
      if (e.target === byId('createModal')) hideModal();
      if (e.target === byId('drawerMask')) closeDetail();
      if (e.target === byId('loginBackdrop')) closeLogin();
      if (e.target === byId('appConfigModal')) closeAppConfigModal();
      if (!e.target.closest('#profileMenu') && !e.target.closest('#topUserBtn')) byId('profileMenu').classList.remove('show');
    });
    byId('drawerMask').onclick = closeDetail;
    byId('createModal').addEventListener('click', e => { if (e.target === byId('createModal')) hideModal(); });
    byId('loginBackdrop').addEventListener('click', e => { if (e.target === byId('loginBackdrop')) closeLogin(); });
    byId('createBtn').onclick = () => showModal();
    byId('topLoginBtn').onclick = () => openLogin();
    byId('sideProfileBtn').onclick = () => { if (state.user) navigate('account'); else openLogin(); };
    byId('topUserBtn').onclick = () => byId('profileMenu').classList.toggle('show');
    byId('loginSubmit').onclick = submitLogin;
    byId('loginModeSelect').onchange = renderLoginMode;
    byId('appConfigAppSelect').onchange = renderAppConfigPolicies;
    byId('loginPassword').addEventListener('keydown', e => { if (e.key === 'Enter') submitLogin(); });
    byId('loginAccount').addEventListener('keydown', e => { if (e.key === 'Enter' && loginMode === 'forgot') submitLogin(); });
    byId('searchInput').addEventListener('input', filterApps);
    byId('statusFilter').addEventListener('change', filterApps);
    byId('sortBtn').onclick = () => {
      const grid = byId('appGrid');
      const modes = ['recent', 'name', 'status'];
      const labels = { recent: '最近打开', name: '按名称', status: '按状态' };
      const next = modes[(modes.indexOf(grid.dataset.sort || 'recent') + 1) % modes.length];
      grid.dataset.sort = next;
      byId('sortBtn').innerHTML = labels[next] + '&nbsp;⌄';
      refreshApps();
    };
  }

  async function saveProfile() {
    if (!state.user) { openLogin(true); return; }
    const n = byId('profileNick').value.trim();
    if (!n) { acToast('昵称不能为空'); return; }
    const res = await api.patch('/api/users/me', { nickname: n, bio: byId('profileBio').value.trim() });
    handleResult(res, d => {
      state.user = d.user; save(); setAuthUI(); renderAccountTab();
      acToast('个人资料已保存');
    });
  }

  async function savePrefs(silent) {
    if (!state.user) return;
    if (!silent) $$('[data-pref]').forEach(el => { state.prefs[el.dataset.pref] = el.type === 'checkbox' ? el.checked : el.value; });
    const res = await api.patch('/api/workspace', { prefs: state.prefs });
    handleResult(res, d => {
      state.prefs = d.workspace.prefs; save(); renderApps(); syncPrefs();
      if (!silent) acToast('偏好设置已保存');
    });
  }

  async function logout() {
    if (api.getAccessMode() === 'server') await api.backendLogout();
    else await api.post('/api/auth/logout', {});
    api.setAccessMode('mock');
    state.user = null;
    global.MileStore.reset();
    save();
    setAuthUI();
    byId('profileMenu').classList.remove('show');
    closeDetail();
    renderApps();
    acToast('已退出登录');
    openLogin();
  }

  async function mount(route) {
    if (!root || !$('#appCenterRoot .ac-app')) {
      root = $('#appCenterRoot');
      renderShell();
      bindEvents();
      setAuthUI();
      syncPrefs();
      await loadAll();
    }
    if (route) navigate(route);
    const logged = api.getAccessMode() === 'server' ? !!api.getToken() : !!state.user;
    if (root && !logged && $('#loginBackdrop') && !$('#loginBackdrop').classList.contains('show')) openLogin(true);
  }

  global.MileAppCenter = { mount, navigate, toast: acToast, refreshWorkspace, refreshApps, setAuthUI, openLogin };
})(window);
