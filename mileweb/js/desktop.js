/* MileDock personal desktop shell — iTab-style apps home */
(function (global) {  const $ = (s) => document.querySelector(s);
  const $$ = (s) => [...document.querySelectorAll(s)];
  const state = global.MileStore.state;
  const save = global.MileStore.save;
  const api = global.MileApi;
  const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

  const TOOLS = {
    json: { name: 'JSON 格式化', keywords: 'json 格式化 美化 压缩', tile: '{ }', cls: 'tile-violet' },
    base64: { name: 'Base64 转图片', keywords: 'base64 图片 转换 解码', tile: '▧', cls: 'tile-teal' },
    star: { name: '星夜漫游', keywords: '星夜漫游 小游戏 游戏', tile: '♧', cls: 'tile-blue' },
    cash: { name: '家庭现金流', keywords: '家庭 现金流 收支 记账', tile: '⌁', cls: 'tile-amber' },
    timer: { name: '番茄专注钟', keywords: '番茄 专注 计时器', tile: '◷', cls: 'tile-coral' },
    unix: { name: '时间戳转换', keywords: 'unix 时间戳 时间转换', tile: 'Unix', cls: 'tile-sky', style: 'font-size:14px;font-weight:700' },
    compress: { name: '图片压缩', keywords: '图片 压缩 image', tile: '▧', cls: 'tile-purple' },
    notes: { name: '灵感便签', keywords: '便签 备忘录 笔记', tile: '✎', cls: 'tile-yellow' }
  };
  const LOGO_CLASSES = { 'logo-purple': 'tile-violet', 'logo-blue': 'tile-blue', 'logo-green': 'tile-teal', 'logo-orange': 'tile-amber', 'logo-pink': 'tile-coral', 'logo-cyan': 'tile-sky' };
  const WEEK = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六'];
  const WALLPAPERS = { lake: "url('assets/wall-lake.jpg') center/cover no-repeat", forest: "url('assets/wall-forest.jpg') center/cover no-repeat", dawn: "url('assets/wall-dawn.jpg') center/cover no-repeat" };

  let selected = null, dragged = null, organizing = false, toastTimer = null;
  let activeGroup = 'g-all', clickTimer = null, lastClickAt = 0, lastClickedKey = null;

  function toast(msg) {
    const t = $('#toast');
    t.textContent = msg;
    t.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => t.classList.remove('show'), 2200);
  }

  function updateClock() {
    const d = new Date();
    $('#clock').textContent = d.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit', hour12: false });
    $('#date').textContent = `${d.getMonth() + 1}月${d.getDate()}日 ${WEEK[d.getDay()]}`;
  }

  function allItems() {
    const items = [];
    (state.apps || []).forEach(a => items.push({
      key: 'app:' + a.code, kind: 'app', code: a.code, name: a.name,
      icon: a.icon || '✧', tileClass: LOGO_CLASSES[a.logo] || 'tile-blue',
      keywords: (a.tags || []).join(' ') + ' ' + (a.desc || '') + ' ' + a.source, groupId: a.groupId || 'g-mine'
    }));
    Object.keys(TOOLS).forEach(k => items.push({
      key: 'tool:' + k, kind: 'tool', tool: k, name: TOOLS[k].name,
      icon: TOOLS[k].tile, tileClass: TOOLS[k].cls, style: TOOLS[k].style,
      keywords: TOOLS[k].keywords, groupId: '__tools'
    }));
    return items;
  }

  function visibleItems() {
    const items = allItems();
    if (activeGroup === 'g-all') return items;
    if (activeGroup === 'g-tool') return items.filter(i => i.kind === 'tool');
    return items.filter(i => i.groupId === activeGroup);
  }

  function renderTabs() {
    const groups = state.groups || [];
    $('#deskTabs').innerHTML = groups.map(g => `<button class="desk-tab ${activeGroup === g.id ? 'active' : ''}" data-group="${esc(g.id)}">${esc(g.icon || '◈')} ${esc(g.name)}</button>`).join('') +
      `<button class="desk-tab ${activeGroup === 'g-tool' ? 'active' : ''}" data-group="g-tool">✧ 工具箱</button>`;
  }

  function renderGrid(filter) {
    const grid = $('#desktopGrid');
    let items = visibleItems();
    const q = (filter || '').trim().toLowerCase();
    if (q) items = allItems().filter(i => (i.name + i.keywords).toLowerCase().includes(q));
    grid.innerHTML = items.map(it => `<button class="desk-icon" data-key="${esc(it.key)}" data-kind="${it.kind}" data-name="${esc(it.name)}" data-keywords="${esc(it.keywords)}" draggable="true" title="${esc(it.name)}"><span class="icon-tile ${esc(it.tileClass)}"${it.style ? ` style="${esc(it.style)}"` : ''}>${esc(it.icon)}</span><span class="icon-label">${esc(it.name)}</span></button>`).join('') +
      (!items.length ? '<div style="grid-column:1/-1;text-align:center;font-size:12px;opacity:.75;padding:26px 0">这里还没有应用 · 在空白处右击「新增应用」或上传文件夹</div>' : '');
    bindIcons();
  }

  function selectIcon(el) {
    $$('.desk-icon').forEach(x => x.classList.toggle('selected', x === el));
    selected = el;
  }

  function bindIcons() {
    $$('.desk-icon').forEach(el => {
      el.addEventListener('click', () => {
        selectIcon(el);
        const key = el.dataset.key;
        const now = Date.now();
        if (lastClickedKey === key && now - lastClickAt < 320) {
          clearTimeout(clickTimer); clickTimer = null; lastClickedKey = null; lastClickAt = 0;
          if (el.dataset.kind === 'app') openEditApp(el.dataset.key.slice(4));
          else openTool(el.dataset.key.slice(5));
        } else {
          lastClickedKey = key; lastClickAt = now;
          clearTimeout(clickTimer);
          clickTimer = setTimeout(() => {
            if (el.dataset.kind === 'app') openAppPreview(el.dataset.key.slice(4));
            else openTool(el.dataset.key.slice(5));
            clickTimer = null;
          }, 240);
        }
      });
      el.addEventListener('dblclick', e => {
        e.preventDefault();
        clearTimeout(clickTimer); clickTimer = null; lastClickedKey = null; lastClickAt = 0;
        if (el.dataset.kind === 'app') openEditApp(el.dataset.key.slice(4));
        else openTool(el.dataset.key.slice(5));
      });
      el.addEventListener('dragstart', e => {
        dragged = el;
        el.classList.add('dragging');
        e.dataTransfer.effectAllowed = 'move';
        try { e.dataTransfer.setData('text/plain', el.dataset.key); } catch (err) {}
      });
      el.addEventListener('dragend', () => {
        el.classList.remove('dragging');
        $$('.desk-icon').forEach(x => x.classList.remove('drop-target'));
        dragged = null;
      });
      el.addEventListener('dragover', e => { e.preventDefault(); if (el !== dragged) el.classList.add('drop-target'); });
      el.addEventListener('dragleave', () => el.classList.remove('drop-target'));
      el.addEventListener('drop', e => {
        e.preventDefault();
        el.classList.remove('drop-target');
        if (dragged && dragged !== el && dragged.dataset.kind === 'app' && el.dataset.kind === 'app' && activeGroup === 'g-all') {
          const grid = $('#desktopGrid');
          const r = el.compareDocumentPosition(dragged);
          grid.insertBefore(dragged, r & Node.DOCUMENT_POSITION_PRECEDING ? el : el.nextSibling);
          state.appOrder = $$('.desk-icon[data-kind=app]').map(x => x.dataset.key.slice(4));
          save();
          if (api.authUser()) api.patch('/api/workspace', { appOrder: state.appOrder });
          toast(organizing ? '桌面布局已调整' : '应用顺序已保存');
        }
      });
      el.addEventListener('contextmenu', e => {
        e.preventDefault(); e.stopPropagation();
        selectIcon(el);
        const m = $('#contextMenu');
        m.style.left = Math.min(e.clientX, innerWidth - 180) + 'px';
        m.style.top = Math.min(e.clientY, innerHeight - 160) + 'px';
        m.classList.add('show');
      });
    });
  }

  function applyWallpaper(w, persist) {
    const wp = $('#wallpaper');
    wp.style.backgroundImage = WALLPAPERS[w] || WALLPAPERS.lake;
    $$('.wallpaper-choice').forEach(x => x.classList.toggle('active', x.dataset.wall === w));
    state.wallpaper = w;
    save();
    if (persist && api.authUser()) api.patch('/api/workspace', { wallpaper: w });
  }

  function saveWorkspace(payload) {
    if (!api.authUser()) return;
    api.patch('/api/workspace', payload).then(res => {
      if (!res.ok) toast(res.status === 401 ? '登录已过期，请重新登录' : (res.error || '保存失败'));
    });
  }

  function syncFromApi() {
    applyWallpaper(state.wallpaper || 'lake', false);
    if (Array.isArray(state.groups)) renderTabs();
    renderGrid($('#desktopSearch').value);
    if (global.MileWidgets) global.MileWidgets.syncFromApi();
  }

  function openWindow(title, body, mount) {
    cleanupWindow();
    $('#windowTitle').textContent = title;
    $('#windowContent').innerHTML = body;
    $('#appWindow').classList.remove('minimized', 'maximized');
    $('#windowMask').classList.add('show');
    $('#contextMenu').classList.remove('show');
    $('#settingsPanel').classList.remove('show');
    if (typeof mount === 'function') mount();
  }
  function cleanupWindow() {
    if (global.MileTools) global.MileTools.cleanupTimer();
    if (global.MileTools && global.MileTools.TOOLS.star.cleanup) global.MileTools.TOOLS.star.cleanup();
  }
  function closeWindow() {
    $('#windowMask').classList.remove('show');
    $('#windowContent').innerHTML = '';
    $('#appWindow').classList.remove('minimized', 'maximized');
    cleanupWindow();
  }
  function openTool(id) {
    const tool = global.MileTools.TOOLS[id];
    if (!tool) { toast('应用暂未开放'); return; }
    openWindow(tool.title, tool.html, tool.mount);
  }

  function openAppCenter(route) {
    closeWindow(); closePreview();
    $('#settingsPanel').classList.remove('show');
    $('#contextMenu').classList.remove('show');
    $('#appCenterPage').classList.add('show');
    if (['apps', 'community', 'mcp'].includes(route)) {
      $('#appCenterRoot').style.display = 'none';
      $('#platformRoot').style.display = '';
      if (global.MilePlatform) global.MilePlatform.mount(route);
    } else {
      $('#platformRoot').style.display = 'none';
      $('#appCenterRoot').style.display = '';
      if (global.MileAppCenter) global.MileAppCenter.mount(route);
    }
  }
  function closeAppCenter() { $('#appCenterPage').classList.remove('show'); }

  function openAppPreview(code) {
    if (global.MilePlatform) {
      $('#appCenterRoot').style.display = 'none';
      $('#platformRoot').style.display = '';
      if (!$('#platformRoot .pf-shell')) global.MilePlatform.mount('apps');
      global.MilePlatform.openPreview(code);
    }
  }
  function openEditApp(code) {
    if (global.MilePlatform) {
      if (!$('#platformRoot .pf-shell')) { $('#appCenterRoot').style.display = 'none'; $('#platformRoot').style.display = ''; global.MilePlatform.mount('apps'); }
      global.MilePlatform.openEditModal(code);
    }
  }
  function openCreateApp() {
    if (!api.authUser()) { global.MileAppCenter.openLogin(true); openAppCenter('apps'); return; }
    if (!$('#platformRoot .pf-shell')) { $('#appCenterRoot').style.display = 'none'; $('#platformRoot').style.display = ''; global.MilePlatform.mount('apps'); }
    global.MilePlatform.openCreateModal();
  }
  function closePreview() {
    if (global.MilePlatform && $('#pfPreview') && $('#pfPreview').classList.contains('show')) {
      $('#pfPreviewMask').classList.remove('show');
      $('#pfPreview').classList.remove('show');
    }
  }

  function refreshAppsFromApi() {
    if (!api.authUser()) return;
    api.get('/api/apps').then(res => {
      if (res.ok) {
        state.apps = res.data.items;
        save();
        renderGrid($('#desktopSearch').value);
        if (global.MileWidgets) global.MileWidgets.refresh();
      }
    });
  }

  function init() {
    updateClock();
    setInterval(updateClock, 1000);
    renderTabs();
    applyWallpaper(state.wallpaper || 'lake', false);
    renderGrid('');
    if (global.MileWidgets) global.MileWidgets.init({ openTool, toast, saveWorkspace });

    $('#desktopSearch').addEventListener('input', e => renderGrid(e.target.value));
    $('#desktopSearch').addEventListener('keydown', e => {
      if (e.key === 'Enter' && selected) selected.click();
      if (e.key === 'Escape') { e.target.value = ''; e.target.blur(); renderGrid(''); selectIcon(null); }
    });

    $('#deskTabs').addEventListener('click', e => {
      const t = e.target.closest('[data-group]');
      if (!t) return;
      activeGroup = t.dataset.group;
      renderTabs(); renderGrid($('#desktopSearch').value);
    });

    $('#dockApps').onclick = () => openAppCenter('apps');
    $('#dockTools').onclick = () => { activeGroup = 'g-tool'; renderTabs(); renderGrid(''); };
    $('#dockPlugins').onclick = () => { if (global.MilePluginsAdmin) global.MilePluginsAdmin.mount('widgets'); };
    $('#dockAdmin').onclick = () => $('#settingsPanel').classList.toggle('show');
    $('#settingsPlugins').onclick = () => { $('#settingsPanel').classList.remove('show'); if (global.MilePluginsAdmin) global.MilePluginsAdmin.mount('widgets'); };
    $('#dockHelp').onclick = () => toast('单击打开应用 · 双击编辑应用 · 空白右击新增应用 · Ctrl K 搜索');
    $('#appCenterBack').onclick = closeAppCenter;

    $('#organizeBtn').onclick = () => {
      organizing = !organizing;
      $('#organizeBtn').textContent = organizing ? '完成整理' : '整理桌面';
      toast(organizing ? '可以拖动应用调整顺序' : '桌面布局已保存');
      if (!organizing && state.appOrder) saveWorkspace({ appOrder: state.appOrder });
    };

    $$('.wallpaper-choice').forEach(b => b.onclick = () => { applyWallpaper(b.dataset.wall, true); toast('壁纸已切换'); });

    $$('#contextMenu button').forEach(b => b.onclick = () => {
      const act = b.dataset.action;
      $('#contextMenu').classList.remove('show');
      if (act === 'newApp') openCreateApp();
      else if (act === 'upload') { openAppCenter('apps'); if (global.MilePlatform) setTimeout(() => global.MilePlatform.openUploadModal && global.MilePlatform.openUploadModal(), 250); }
      else if (act === 'open' && selected) selected.click();
      else if (act === 'organize') $('#organizeBtn').click();
    });

    $('#windowClose').onclick = closeWindow;
    $('#trafficLights').addEventListener('click', e => {
      const act = e.target.dataset && e.target.dataset.win;
      if (act === 'close') closeWindow();
      else if (act === 'min') $('#appWindow').classList.add('minimized');
      else if (act === 'max') $('#appWindow').classList.toggle('maximized');
    });
    $('#windowMask').addEventListener('click', e => { if (e.target === $('#windowMask')) closeWindow(); });

    document.addEventListener('click', e => {
      if (!e.target.closest('#contextMenu')) $('#contextMenu').classList.remove('show');
      if (!e.target.closest('#settingsPanel') && !e.target.closest('#dockAdmin')) $('#settingsPanel').classList.remove('show');
    });
    document.addEventListener('keydown', e => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        if ($('#appCenterPage').classList.contains('show')) closeAppCenter();
        $('#desktopSearch').focus();
      }
      if (e.key === 'Escape') {
        if ($('#pmModal') && $('#pmModal').classList.contains('show')) $('#pmModal').classList.remove('show');
        else if ($('#pfPreview') && $('#pfPreview').classList.contains('show')) closePreview();
        else if ($('#appCenterPage').classList.contains('show')) closeAppCenter();
        else closeWindow();
        $('#settingsPanel').classList.remove('show');
        $('#contextMenu').classList.remove('show');
      }
    });

    global.addEventListener('miledock:storage-ready', syncFromApi);
    refreshAppsFromApi();
  }

  global.MileDesktop = {
    init, toast, openTool, closeWindow, openAppCenter, closeAppCenter, syncFromApi, refreshAppsFromApi, openAppPreview, openEditApp,
    get selected() { return selected; }
  };
  init();
})(window);
