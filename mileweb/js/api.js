/* MileDock API 适配层
 * 默认使用真实后端（Sa-Token：请求头 miledock-token）；accessMode === 'mock' 时
 * 退回浏览器本地 Mock（数据存于 localStorage `miledock.db.v1`、站点文件存于
 * IndexedDB `miledock.sites.v1`）。登录态保存在 `miledock.token.v1`，
 * 刷新令牌保存在 `miledock.refreshToken.v1`。
 *
 * 真实后端接口：
 *   Auth:      POST /client-api/auth/login|loginChallenge|refresh|logout,
 *              GET  /client-api/auth/getUserInfo,
 *              POST /admin-api/auth/app/page|get|create|update|updateStatus|loginPolicies|loginPolicy
 * Mock 接口：
 *   Auth:      POST /api/auth/register|login|logout, GET /api/auth/me, PATCH /api/users/me
 *   Workspace: GET/PATCH /api/workspace, POST/DELETE /api/workspace/notes|cash, POST /api/workspace/stars
 *   Groups:    GET/POST /api/groups, PATCH/DELETE /api/groups/:id   (iTab-style 标签分组)
 *   Apps:      GET/POST /api/apps, GET/PATCH/DELETE /api/apps/:code
 *              GET/POST /api/apps/:code/resources, GET /api/apps/:code/activities
 *              POST /api/apps/upload  (手动文件夹上传)
 *   Plugins:   GET/POST /api/plugins, PATCH/DELETE /api/plugins/:id, POST /api/plugins/:id/toggle
 *   Community: GET /api/community/apps, POST /api/community/apps/:code/install
 *   MCP:       GET /api/mcp/info, GET/POST /api/mcp/tokens, DELETE /api/mcp/tokens/:id
 *              POST /api/mcp/publish (AI Agent 通过 MCP 发布网页产品到「我的应用」)
 *              GET /api/mcp/calls
 */
(function (global) {
  const DB_KEY = 'miledock.db.v1';
  const TOKEN_KEY = 'miledock.token.v1';
  const REFRESH_KEY = 'miledock.refreshToken.v1';
  const MODE_KEY = 'miledock.accessMode.v1';
  const SITE_DB = 'miledock.sites.v1';
  const TOKEN_TTL = 7 * 24 * 3600 * 1000;
  const LATENCY = 120;

  function uid(prefix) {
    return prefix + '_' + Date.now().toString(36) + Math.random().toString(36).slice(2, 7);
  }
  function now() { return new Date().toISOString(); }
  function clone(o) { return JSON.parse(JSON.stringify(o)); }
  function sleep(ms) { return new Promise(r => setTimeout(r, ms)); }
  function fail(status, message) { const e = new Error(message); e.status = status; throw e; }

  // ---- IndexedDB: uploaded static site files ----
  function openSiteDb() {
    return new Promise((resolve, reject) => {
      if (!global.indexedDB) return reject(new Error('IndexedDB unavailable'));
      const req = indexedDB.open(SITE_DB, 1);
      req.onupgradeneeded = () => { if (!req.result.objectStoreNames.contains('sites')) req.result.createObjectStore('sites'); };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => reject(req.error);
    });
  }
  async function saveSite(code, site) {
    try { const d = await openSiteDb(); await new Promise((res, rej) => { const tx = d.transaction('sites', 'readwrite'); tx.objectStore('sites').put(site, code); tx.oncomplete = res; tx.onerror = rej; }); d.close(); } catch (e) {}
  }
  async function getSite(code) {
    try {
      const d = await openSiteDb();
      const val = await new Promise((res, rej) => { const req = d.transaction('sites', 'readonly').objectStore('sites').get(code); req.onsuccess = () => res(req.result); req.onerror = rej; });
      d.close();
      return val || null;
    } catch (e) { return null; }
  }

  const initialGroups = () => ([
    { id: 'g-all', name: '全部应用', icon: '▦', builtin: true, color: '#6f9b7e' },
    { id: 'g-mine', name: '我的创作', icon: '✦', builtin: true, color: '#8a7cd8' },
    { id: 'g-code', name: '编程开发', icon: '⌘', color: '#4b8bd4' },
    { id: 'g-design', name: '设计创意', icon: '◈', color: '#d9779b' },
    { id: 'g-product', name: '效率工具', icon: '▣', color: '#e19b5b' },
    { id: 'g-study', name: '学习成长', icon: '✎', color: '#58a89a' }
  ]);

  const initialApps = () => ([
    { id: uid('app'), name: '知识库助手', code: 'knowledge-hub', status: 'ENABLED', logo: 'logo-purple', icon: '✧', desc: '把课堂笔记和资料变成随时能问的 AI 知识伙伴。', time: '2 小时前', created: '2026-12-20 14:32:18', updatedAt: '2026-12-28 09:00:00', aiCalls: 1286, files: 28, storageMB: 180, source: 'ai_mcp', visibility: 'private', tags: ['学习', 'AI'], groupId: 'g-study', ai: { agent: 'Cursor', model: 'Claude', prompt: '做一个能提问课堂笔记的知识库页面' }, entry: 'index.html' },
    { id: uid('app'), name: '拾星星球', code: 'star-planet', status: 'ENABLED', logo: 'logo-blue', icon: '✦', desc: '记录每天的小发现，也能和 AI 一起整理灵感。', time: '昨天', created: '2026-12-18 09:12:40', updatedAt: '2026-12-27 18:20:00', aiCalls: 640, files: 12, storageMB: 64, source: 'ai_mcp', visibility: 'public', tags: ['灵感', '互动'], groupId: 'g-design', ai: { agent: 'Grok Build', model: 'Claude', prompt: '做一个星空粒子收集小游戏' }, entry: 'index.html' },
    { id: uid('app'), name: '个人工具箱', code: 'my-toolbox', status: 'ENABLED', logo: 'logo-green', icon: '▣', desc: '把常用的小工具收纳在一起，打造自己的效率空间。', time: '2 天前', created: '2026-12-15 20:08:11', updatedAt: '2026-12-26 11:05:00', aiCalls: 312, files: 8, storageMB: 32, source: 'manual_upload', visibility: 'private', tags: ['工具', '效率'], groupId: 'g-product', entry: 'index.html' },
    { id: uid('app'), name: '接口调试平台', code: 'api-playground', status: 'ENABLED', logo: 'logo-orange', icon: '⌘', desc: '练习调用 API，看看不同 AI 服务如何工作。', time: '3 天前', created: '2026-12-11 16:45:02', updatedAt: '2026-12-25 16:40:00', aiCalls: 918, files: 19, storageMB: 96, source: 'ai_mcp', visibility: 'public', tags: ['API', '编程'], groupId: 'g-code', ai: { agent: 'Cursor', model: 'GPT', prompt: '做一个可视化 API 调试面板' }, entry: 'index.html' },
    { id: uid('app'), name: '自动化实验室', code: 'automation-lab', status: 'ENABLED', logo: 'logo-pink', icon: '⌁', desc: '尝试自动化点子，把重复的小事交给 AI。', time: '5 天前', created: '2026-12-09 11:20:55', updatedAt: '2026-12-23 14:12:00', aiCalls: 205, files: 5, storageMB: 18, source: 'ai_mcp', visibility: 'private', tags: ['AI', '自动化'], groupId: 'g-product', ai: { agent: 'Grok Build', model: 'Claude', prompt: '做一个自动化流程演示工具' }, entry: 'index.html' },
    { id: uid('app'), name: '旧版测试项目', code: 'legacy-demo', status: 'DISABLED', logo: 'logo-cyan', icon: '◇', desc: '存放还在试验中的想法，随时可以重新开始。', time: '12 天前', created: '2026-11-28 18:03:27', updatedAt: '2026-12-16 10:00:00', aiCalls: 47, files: 2, storageMB: 8, source: 'manual_upload', visibility: 'private', tags: ['试验'], groupId: 'g-code', entry: 'index.html' }
  ]);

  const initialCommunity = () => ([
    { code: 'community-pomo', name: '森林番茄钟', desc: 'AI 生成的高颜值专注计时器，完成一轮就种下一棵树。', author: '林小满', logo: 'logo-green', icon: '◴', tags: ['效率', '计时'], groupId: 'g-product', ai: { agent: 'Cursor', model: 'Claude' }, likes: 324, installs: 1280, created: '2026-12-22', entry: 'index.html', demoHtml: '<div style="font-family:system-ui;padding:36px;text-align:center"><h1>🌲 森林番茄钟</h1><p>专注 25 分钟，种下一棵树。</p><div style="font-size:56px;font-weight:700;color:#6f9b7e;margin:20px">25:00</div><button style="padding:10px 24px;border-radius:10px;border:0;background:#6f9b7e;color:#fff;font-size:15px">开始专注</button></div>' },
    { code: 'community-palette', name: '配色灵感机', desc: '一句话生成整套配色方案，支持一键复制 CSS 变量。', author: '阿蓝', logo: 'logo-blue', icon: '◈', tags: ['设计', '配色'], groupId: 'g-design', ai: { agent: 'Grok Build', model: 'Claude' }, likes: 218, installs: 940, created: '2026-12-19', entry: 'index.html', demoHtml: '<div style="font-family:system-ui;padding:32px"><h1>◈ 配色灵感机</h1><div style="display:flex;gap:8px;height:180px;border-radius:14px;overflow:hidden"><div style="flex:1;background:#2d4059"></div><div style="flex:1;background:#ea5455"></div><div style="flex:1;background:#f07b3f"></div><div style="flex:1;background:#ffd460"></div></div><p style="color:#889">由 AI 生成的演示页面 · 安装后可看到完整静态站点</p></div>' },
    { code: 'community-md', name: 'Markdown 手账', desc: '本地优先的轻量写作页，实时预览与标签归档。', author: 'Kiki', logo: 'logo-purple', icon: '✎', tags: ['写作', '学习'], groupId: 'g-study', ai: { agent: 'Cursor', model: 'GPT' }, likes: 176, installs: 712, created: '2026-12-15', entry: 'index.html', demoHtml: '<div style="font-family:system-ui;padding:32px"><h1>✎ Markdown 手账</h1><p>左侧写作，右侧实时预览，支持标签归档。</p><div style="display:grid;grid-template-columns:1fr 1fr;gap:16px"><textarea style="padding:12px;border:1px solid #ddd;border-radius:10px;min-height:140px"># 今日灵感\n\n- AI 生成网页\n- 发布到 MileDock</textarea><div style="padding:12px;border:1px solid #eee;border-radius:10px"><h2>今日灵感</h2><ul><li>AI 生成网页</li><li>发布到 MileDock</li></ul></div></div></div>' },
    { code: 'community-api', name: 'MCP 调试台', desc: '可视化查看 MCP 工具清单与调用记录，适合调试自己的 AI 应用。', author: '老周', logo: 'logo-orange', icon: '⌘', tags: ['MCP', '编程'], groupId: 'g-code', ai: { agent: 'Claude Code', model: 'Claude' }, likes: 402, installs: 1560, created: '2026-12-24', entry: 'index.html', demoHtml: '<div style="font-family:system-ui;padding:32px"><h1>⌘ MCP 调试台</h1><p>Tools: publish_app · list_groups · update_app</p><pre style="background:#1e2430;color:#a8e6cf;padding:16px;border-radius:10px">{ "tool": "publish_app", "status": "ok" }</pre></div>' }
  ]);

  function defaultDb() {
    return {
      users: [], credentials: [], sessions: [],
      workspaces: {}, apps: {}, resources: {}, activities: {},
      groups: {}, mcpTokens: {}, mcpCalls: {}, plugins: {}, community: initialCommunity()
    };
  }
  function loadDb() {
    try { const raw = localStorage.getItem(DB_KEY); if (!raw) return defaultDb(); return { ...defaultDb(), ...JSON.parse(raw) }; }
    catch (e) { return defaultDb(); }
  }
  const db = loadDb();
  function saveDb() { try { localStorage.setItem(DB_KEY, JSON.stringify(db)); } catch (e) {} }

  function makeToken(userId) {
    const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' })).replace(/=/g, '');
    const payload = btoa(unescape(encodeURIComponent(JSON.stringify({ sub: userId, iat: Date.now(), exp: Date.now() + TOKEN_TTL })))).replace(/=/g, '');
    const sig = btoa(uid('sig') + '.' + Date.now()).replace(/=/g, '').slice(0, 32);
    return `${header}.${payload}.${sig}`;
  }
  function getToken() { return localStorage.getItem(TOKEN_KEY); }
  function setToken(t) { t ? localStorage.setItem(TOKEN_KEY, t) : localStorage.removeItem(TOKEN_KEY); }
  function getRefreshToken() { return localStorage.getItem(REFRESH_KEY); }
  function setRefreshToken(t) { t ? localStorage.setItem(REFRESH_KEY, t) : localStorage.removeItem(REFRESH_KEY); }
  function getAccessMode() { return localStorage.getItem(MODE_KEY) === 'mock' ? 'mock' : 'server'; }
  function setAccessMode(mode) {
    if (mode === 'mock') localStorage.setItem(MODE_KEY, 'mock');
    else localStorage.removeItem(MODE_KEY);
  }
  function authUser() {
    const token = getToken(); if (!token) return null;
    const session = db.sessions.find(s => s.token === token);
    if (!session || session.expiresAt < Date.now()) { setToken(null); return null; }
    return db.users.find(u => u.id === session.userId) || null;
  }
  function requireUser() {
    const u = authUser(); if (!u) fail(401, '登录已过期，请重新登录'); return u;
  }
  function groupsFor(userId) {
    if (!db.groups[userId]) { db.groups[userId] = initialGroups(); saveDb(); }
    return db.groups[userId];
  }
  function workspaceFor(userId) {
    if (!db.workspaces[userId]) {
      db.workspaces[userId] = {
        iconOrder: ['json', 'base64', 'star', 'cash', 'timer', 'unix', 'compress', 'notes'],
        wallpaper: 'lake', babyBirthday: '2021-10-09', notes: [],
        cash: [
          { id: 'c1', title: '工资收入', category: '收入', amount: 18500, date: '2026-12-05', type: 'in', icon: '✦' },
          { id: 'c2', title: '房租', category: '居住', amount: -4800, date: '2026-12-06', type: 'out', icon: '⌂' },
          { id: 'c3', title: '日常餐饮', category: '饮食', amount: -1260, date: '2026-12-12', type: 'out', icon: '◔' },
          { id: 'c4', title: '交通出行', category: '出行', amount: -380, date: '2026-12-18', type: 'out', icon: '✈' }
        ],
        stars: 12,
        prefs: { welcome: true, confirm: true, autosave: true, defaultView: 'card', language: 'zh-CN' }
      };
      saveDb();
    }
    return db.workspaces[userId];
  }
  function appsFor(userId) {
    if (!db.apps[userId]) { db.apps[userId] = initialApps(); saveDb(); }
    db.apps[userId].forEach(a => {
      if (!a.tags) a.tags = [];
      if (!a.source) a.source = 'manual_upload';
      if (!a.visibility) a.visibility = 'private';
      if (!a.groupId) a.groupId = 'g-mine';
      if (!a.entry) a.entry = 'index.html';
    });
    return db.apps[userId];
  }
  function tokensFor(userId) {
    if (!db.mcpTokens[userId]) {
      db.mcpTokens[userId] = [{ id: uid('tok'), name: 'Cursor 默认凭证', token: 'mdk_live_' + Math.random().toString(36).slice(2, 10) + Math.random().toString(36).slice(2, 10), createdAt: '2026-12-26 10:00:00', lastUsed: '2026-12-28 09:42:00', active: true }];
      saveDb();
    }
    return db.mcpTokens[userId];
  }
  function callsFor(userId) { if (!db.mcpCalls[userId]) db.mcpCalls[userId] = []; return db.mcpCalls[userId]; }
  function publicUser(u) { return { id: u.id, name: u.name, account: u.account, bio: u.bio || '', avatar: u.name.slice(0, 1).toUpperCase(), role: 'creator', createdAt: u.createdAt }; }
  function logActivity(code, action, detail) {
    if (!db.activities[code]) db.activities[code] = [];
    db.activities[code].unshift({ id: uid('act'), action, detail, at: now() });
    db.activities[code] = db.activities[code].slice(0, 50);
  }
  function normalizeTags(tags) {
    if (Array.isArray(tags)) return tags.map(t => String(t).trim()).filter(Boolean).slice(0, 8);
    if (typeof tags === 'string') return tags.split(/[,，\s]+/).map(t => t.trim()).filter(Boolean).slice(0, 8);
    return [];
  }
  function parseTagsQuery(q) { return q && q.tags ? String(q.tags).split(',').filter(Boolean) : []; }

  async function handle(method, path, body, query) {
    const parts = path.replace(/^\/api\/?/, '').split('/').filter(Boolean);

    // ---- Auth ----
    if (method === 'POST' && path === '/api/auth/register') {
      const account = String(body.account || '').trim();
      const password = String(body.password || '');
      if (!account) fail(400, '请填写邮箱或手机号');
      if (password.length < 6) fail(400, '密码至少需要 6 位');
      if (db.users.some(u => u.account.toLowerCase() === account.toLowerCase())) fail(409, '该账号已注册');
      const nick = String(body.nickname || '').trim() || (account.includes('@') ? account.split('@')[0] : account.slice(-4));
      const user = { id: uid('usr'), name: nick, account, bio: '', createdAt: now() };
      db.users.push(user);
      db.credentials.push({ userId: user.id, account: account.toLowerCase(), password });
      workspaceFor(user.id); appsFor(user.id); groupsFor(user.id); tokensFor(user.id);
      const token = makeToken(user.id);
      db.sessions.push({ token, userId: user.id, createdAt: now(), expiresAt: Date.now() + TOKEN_TTL });
      saveDb(); setToken(token);
      return { token, user: publicUser(user) };
    }
    if (method === 'POST' && path === '/api/auth/login') {
      const account = String(body.account || '').trim().toLowerCase();
      const password = String(body.password || '');
      if (!account || !password) fail(400, '请填写账号和密码');
      const cred = db.credentials.find(c => c.account === account && c.password === password);
      if (!cred) fail(401, '账号或密码错误');
      const user = db.users.find(u => u.id === cred.userId);
      if (!user) fail(401, '账号不存在');
      const token = makeToken(user.id);
      db.sessions = db.sessions.filter(s => s.userId !== user.id);
      db.sessions.push({ token, userId: user.id, createdAt: now(), expiresAt: Date.now() + TOKEN_TTL });
      saveDb(); setToken(token);
      return { token, user: publicUser(user) };
    }
    if (method === 'POST' && path === '/api/auth/logout') {
      const token = getToken();
      db.sessions = db.sessions.filter(s => s.token !== token);
      saveDb(); setToken(null);
      return { ok: true };
    }
    if (method === 'GET' && path === '/api/auth/me') {
      const user = requireUser();
      return { user: publicUser(user), sessions: db.sessions.filter(s => s.userId === user.id).map(s => ({ token: s.token.slice(0, 16) + '…', createdAt: s.createdAt, current: s.token === getToken() })) };
    }
    if (method === 'PATCH' && path === '/api/users/me') {
      const user = requireUser();
      if (body.nickname !== undefined) { const n = String(body.nickname).trim(); if (!n) fail(400, '昵称不能为空'); user.name = n; }
      if (body.bio !== undefined) user.bio = String(body.bio).trim();
      saveDb();
      return { user: publicUser(user) };
    }

    // ---- Workspace ----
    if (path === '/api/workspace') {
      const user = requireUser(), ws = workspaceFor(user.id);
      if (method === 'GET') {
        const apps = appsFor(user.id);
        return { workspace: clone(ws), groups: clone(groupsFor(user.id)), stats: { apps: apps.length, active: apps.filter(a => a.status === 'ENABLED').length, creations: 10 + apps.length, aiCallsMonth: 8642 } };
      }
      if (method === 'PATCH') {
        if (Array.isArray(body.iconOrder)) ws.iconOrder = body.iconOrder;
        if (Array.isArray(body.appOrder)) ws.appOrder = body.appOrder;
        if (body.babyBirthday) ws.babyBirthday = body.babyBirthday;
        if (body.wallpaper) ws.wallpaper = body.wallpaper;
        if (body.prefs) ws.prefs = { ...ws.prefs, ...body.prefs };
        saveDb();
        return { workspace: clone(ws) };
      }
    }
    if (method === 'POST' && path === '/api/workspace/notes') {
      const ws = workspaceFor(requireUser().id);
      const text = String(body.text || '').trim();
      if (!text) fail(400, '便签内容不能为空');
      const note = { id: uid('note'), text, createdAt: now(), time: new Date().toLocaleString('zh-CN', { hour12: false, month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' }) };
      ws.notes.unshift(note); saveDb(); return { note };
    }
    if (method === 'DELETE' && parts[1] === 'notes' && parts[2]) {
      const ws = workspaceFor(requireUser().id);
      ws.notes = ws.notes.filter(n => n.id !== parts[2]); saveDb(); return { ok: true };
    }
    if (method === 'POST' && path === '/api/workspace/cash') {
      const ws = workspaceFor(requireUser().id);
      const title = String(body.title || '').trim(), amount = Number(body.amount);
      if (!title) fail(400, '请填写收支名称');
      if (!Number.isFinite(amount) || amount <= 0) fail(400, '请输入大于 0 的金额');
      const type = body.type === 'in' ? 'in' : 'out';
      const item = { id: uid('cash'), title, category: String(body.category || '').trim() || (type === 'in' ? '收入' : '其他'), amount: type === 'in' ? amount : -amount, date: body.date || new Date().toISOString().slice(0, 10), type, icon: type === 'in' ? '✦' : '◔' };
      ws.cash.unshift(item); saveDb(); return { item };
    }
    if (method === 'DELETE' && parts[1] === 'cash' && parts[2]) {
      const ws = workspaceFor(requireUser().id);
      ws.cash = ws.cash.filter(c => c.id !== parts[2]); saveDb(); return { ok: true };
    }
    if (method === 'POST' && path === '/api/workspace/stars') {
      const ws = workspaceFor(requireUser().id);
      ws.stars = (ws.stars || 0) + 1; saveDb(); return { stars: ws.stars };
    }

    // ---- Groups (iTab-style tag pages) ----
    if (path === '/api/groups') {
      const groups = groupsFor(requireUser().id);
      if (method === 'GET') return { items: clone(groups) };
      if (method === 'POST') {
        const name = String(body.name || '').trim();
        if (!name) fail(400, '请填写分组名称');
        if (groups.some(g => g.name === name)) fail(409, '分组已存在');
        const group = { id: uid('g'), name, icon: body.icon || '◈', color: body.color || '#6f9b7e' };
        groups.push(group); saveDb(); return { group: clone(group) };
      }
    }
    if (parts[0] === 'groups' && parts[1]) {
      const groups = groupsFor(requireUser().id);
      const idx = groups.findIndex(g => g.id === parts[1]);
      if (idx < 0) fail(404, '分组不存在');
      if (method === 'PATCH' && parts.length === 2) {
        const g = groups[idx];
        if (g.builtin && body.name) fail(400, '内置分组不可重命名');
        if (body.name !== undefined) { const n = String(body.name).trim(); if (!n) fail(400, '名称不能为空'); g.name = n; }
        if (body.icon !== undefined) g.icon = body.icon;
        if (body.color !== undefined) g.color = body.color;
        saveDb(); return { group: clone(g) };
      }
      if (method === 'DELETE' && parts.length === 2) {
        if (groups[idx].builtin) fail(400, '内置分组不可删除');
        groups.splice(idx, 1);
        appsFor(requireUser().id).forEach(a => { if (a.groupId === parts[1]) a.groupId = 'g-mine'; });
        saveDb(); return { ok: true };
      }
    }

    // ---- Apps (workbench / 我的应用) ----
    if (path === '/api/apps/upload' && method === 'POST') {
      const user = requireUser();
      const list = appsFor(user.id);
      const name = String(body.name || '').trim() || '手动上传应用';
      const files = body.files || {};
      const fileNames = Object.keys(files);
      if (!fileNames.length) fail(400, '文件夹为空，未检测到可上传的文件');
      const entry = String(body.entry || '').trim() || (fileNames.includes('index.html') ? 'index.html' : fileNames.find(f => /\.html?$/i.test(f)) || fileNames[0]);
      let code;
      do { code = 'up-' + Math.random().toString(36).slice(2, 8) + '-' + Date.now().toString(36).slice(-4); } while (list.some(a => a.code === code));
      const bytes = Object.values(files).reduce((s, v) => s + String(v).length, 0);
      const sizeKB = Math.max(1, Math.round(bytes * 0.75 / 1024));
      const app = { id: uid('app'), name, code, status: 'ENABLED', logo: 'logo-green', icon: '▤', desc: String(body.desc || '').trim() || `手动上传的静态网页产品 · ${fileNames.length} 个文件`, time: '刚刚', created: now().replace('T', ' ').slice(0, 19), updatedAt: now(), aiCalls: 0, files: fileNames.length, storageMB: +(sizeKB / 1024).toFixed(2), source: 'manual_upload', visibility: body.visibility === 'public' ? 'public' : 'private', tags: normalizeTags(body.tags), groupId: body.groupId || 'g-mine', entry, hasSite: true };
      list.unshift(app);
      await saveSite(code, { files, entry, name, uploadedAt: now(), origin: 'manual_upload' });
      logActivity(code, 'upload', `上传文件夹（${fileNames.length} 个文件，入口 ${entry}）`);
      saveDb();
      return { app: clone(app) };
    }
    if (path === '/api/apps') {
      const list = appsFor(requireUser().id);
      if (method === 'GET') {
        let out = clone(list);
        const tagList = parseTagsQuery(query);
        if (query.q) { const q = query.q.toLowerCase(); out = out.filter(a => (a.name + a.code + (a.desc || '') + (a.tags || []).join(' ')).toLowerCase().includes(q)); }
        if (query.status && query.status !== 'ALL') out = out.filter(a => a.status === query.status);
        if (query.groupId && query.groupId !== 'g-all') {
          if (query.groupId === 'g-mine') out = out.filter(a => a.source !== 'community');
          else out = out.filter(a => a.groupId === query.groupId);
        }
        if (tagList.length) out = out.filter(a => tagList.every(t => (a.tags || []).includes(t)));
        if (query.source && query.source !== 'ALL') out = out.filter(a => a.source === query.source);
        if (query.sort === 'name') out.sort((a, b) => a.name.localeCompare(b.name, 'zh-CN'));
        if (query.sort === 'status') out.sort((a, b) => (a.status === 'ENABLED' ? 0 : 1) - (b.status === 'ENABLED' ? 0 : 1));
        return { items: out, total: list.length, active: list.filter(a => a.status === 'ENABLED').length, tags: [...new Set(list.flatMap(a => a.tags || []))] };
      }
      if (method === 'POST') {
        const name = String(body.name || '').trim();
        if (!name) fail(400, '请填写应用名称');
        let code;
        do { code = 'app-' + Math.random().toString(36).slice(2, 8) + '-' + Date.now().toString(36).slice(-4); }
        while (list.some(a => a.code === code));
        const logo = ['logo-purple', 'logo-blue', 'logo-green', 'logo-orange', 'logo-pink', 'logo-cyan'][Math.floor(Math.random() * 6)];
        const app = { id: uid('app'), name, code, status: 'ENABLED', logo, icon: '✧', desc: String(body.desc || '').trim() || '暂无应用描述', time: '刚刚', created: now().replace('T', ' ').slice(0, 19), updatedAt: now(), aiCalls: 0, files: 0, storageMB: 0, source: 'ai_mcp', visibility: 'private', tags: normalizeTags(body.tags), groupId: body.groupId || 'g-mine', entry: 'index.html', ai: { agent: '工作台手动创建', model: '—' } };
        list.unshift(app);
        logActivity(code, 'create', '创建应用');
        saveDb();
        return { app: clone(app) };
      }
    }
    if (parts[0] === 'apps' && parts[1]) {
      const code = parts[1], list = appsFor(requireUser().id);
      const idx = list.findIndex(a => a.code === code);
      if (idx < 0) fail(404, '应用不存在或无权访问');
      const app = list[idx];
      if (method === 'GET' && parts.length === 2) return { app: clone(app), activities: clone(db.activities[code] || []), site: await getSite(code) };
      if (method === 'PATCH' && parts.length === 2) {
        if (body.name !== undefined) { const n = String(body.name).trim(); if (!n) fail(400, '应用名称不能为空'); app.name = n; }
        if (body.desc !== undefined) app.desc = String(body.desc).trim();
        if (body.status !== undefined) { if (!['ENABLED', 'DISABLED'].includes(body.status)) fail(400, '无效的应用状态'); app.status = body.status; }
        if (body.logo !== undefined) app.logo = body.logo;
        if (body.icon !== undefined) app.icon = body.icon;
        if (body.tags !== undefined) app.tags = normalizeTags(body.tags);
        if (body.groupId !== undefined) app.groupId = body.groupId;
        if (body.visibility !== undefined) app.visibility = body.visibility === 'public' ? 'public' : 'private';
        app.time = '刚刚'; app.updatedAt = now();
        logActivity(code, body.status ? 'status' : 'update', body.status ? `状态变更为 ${body.status}` : '更新应用信息');
        saveDb(); return { app: clone(app) };
      }
      if (method === 'DELETE' && parts.length === 2) {
        list.splice(idx, 1); delete db.resources[code]; saveDb(); return { ok: true };
      }
      if (method === 'GET' && parts[2] === 'resources') {
        if (!db.resources[code]) db.resources[code] = [
          { id: uid('res'), name: '学习资料', type: 'folder', size: null, date: '2026-12-25', status: '文件夹' },
          { id: uid('res'), name: '物理课堂笔记.pdf', type: 'pdf', size: '2.4 MB', date: '2026-12-24', status: 'AI 已读懂' },
          { id: uid('res'), name: '英语单词清单.docx', type: 'doc', size: '860 KB', date: '2026-12-22', status: '等待整理' }
        ];
        saveDb(); return { items: clone(db.resources[code]) };
      }
      if (method === 'POST' && parts[2] === 'resources') {
        if (!db.resources[code]) db.resources[code] = [];
        const item = { id: uid('res'), name: String(body.name || '未命名文件'), type: body.type || 'file', size: body.size || '—', date: new Date().toISOString().slice(0, 10), status: '等待解析' };
        db.resources[code].unshift(item); app.files = (app.files || 0) + 1;
        logActivity(code, 'resource', `添加资料 ${item.name}`);
        saveDb(); return { item: clone(item) };
      }
      if (method === 'GET' && parts[2] === 'activities') return { items: clone(db.activities[code] || []) };
    }

    // ---- Community (别人制作的应用) ----
    if (method === 'GET' && path === '/api/community/apps') {
      let out = clone(db.community);
      if (query.q) { const q = query.q.toLowerCase(); out = out.filter(a => (a.name + a.desc + (a.tags || []).join(' ')).toLowerCase().includes(q)); }
      if (query.tag) out = out.filter(a => (a.tags || []).includes(query.tag));
      return { items: out };
    }
    if (method === 'POST' && parts[0] === 'community' && parts[1] === 'apps' && parts[3] === 'install') {
      const user = requireUser(), list = appsFor(user.id);
      const src = db.community.find(c => c.code === parts[2]);
      if (!src) fail(404, '社区应用不存在');
      if (list.some(a => a.originCode === src.code)) fail(409, '该应用已在「我的应用」中');
      let code;
      do { code = src.code + '-' + Math.random().toString(36).slice(2, 6); } while (list.some(a => a.code === code));
      const app = { id: uid('app'), name: src.name, code, originCode: src.code, status: 'ENABLED', logo: src.logo, icon: src.icon, desc: src.desc, time: '刚刚', created: now().replace('T', ' ').slice(0, 19), updatedAt: now(), aiCalls: 0, files: 1, storageMB: 0.04, source: 'community', visibility: 'private', tags: [...(src.tags || [])], groupId: src.groupId || 'g-mine', entry: 'index.html', author: src.author, hasSite: true };
      list.unshift(app);
      await saveSite(code, { files: { 'index.html': '<!doctype html><html lang="zh-CN"><meta charset="utf-8"><title>' + src.name + '</title><body style="margin:0;background:#fafbfc">' + src.demoHtml + '</body></html>' }, entry: 'index.html', name: src.name, origin: 'community_install' });
      src.installs++;
      logActivity(code, 'install', `从社区安装「${src.name}」`);
      saveDb(); return { app: clone(app) };
    }

    // ---- MCP Server (工作台) ----
    if (method === 'GET' && path === '/api/mcp/info') {
      const user = requireUser();
      return {
        server: { name: 'miledock-workbench', version: '1.0.0', transport: 'streamable-http', endpoint: 'http://127.0.0.1:4173/mcp', docs: '通过 MCP 将 AI Agent 生成的网页产品直接发布到个人空间' },
        tools: [
          { name: 'list_groups', description: '列出个人空间中的标签分组', inputSchema: { type: 'object', properties: {} } },
          { name: 'publish_app', description: 'AI Agent 创建完网页产品后，直接发布到「我的应用」并托管静态文件', inputSchema: { type: 'object', required: ['name', 'files'], properties: { name: { type: 'string' }, desc: { type: 'string' }, tags: { type: 'array', items: { type: 'string' } }, groupId: { type: 'string' }, entry: { type: 'string', default: 'index.html' }, files: { type: 'object', additionalProperties: { type: 'string' }, description: '相对路径 -> HTML/CSS/JS 内容' } } } },
          { name: 'update_app', description: '更新已发布应用的信息、标签或分组', inputSchema: { type: 'object', required: ['code'], properties: { code: { type: 'string' }, name: { type: 'string' }, desc: { type: 'string' }, tags: { type: 'array', items: { type: 'string' } } } } }
        ],
        tokens: clone(tokensFor(user.id)),
        calls: clone(callsFor(user.id)).slice(0, 20),
        config: { mcpServers: { miledock: { url: 'http://127.0.0.1:4173/mcp', headers: { Authorization: 'Bearer ' + tokensFor(user.id).find(t => t.active).token } } } }
      };
    }
    if (path === '/api/mcp/tokens') {
      const user = requireUser(), tokens = tokensFor(user.id);
      if (method === 'GET') return { items: clone(tokens) };
      if (method === 'POST') {
        const name = String(body.name || '').trim() || '新 MCP 凭证';
        const tok = { id: uid('tok'), name, token: 'mdk_live_' + Math.random().toString(36).slice(2, 10) + Math.random().toString(36).slice(2, 10), createdAt: now().replace('T', ' ').slice(0, 19), lastUsed: '尚未使用', active: true };
        tokens.unshift(tok); saveDb(); return { token: clone(tok) };
      }
    }
    if (method === 'DELETE' && parts[0] === 'mcp' && parts[1] === 'tokens' && parts[2]) {
      const tokens = tokensFor(requireUser().id);
      const idx = tokens.findIndex(t => t.id === parts[2]);
      if (idx < 0) fail(404, '凭证不存在');
      tokens.splice(idx, 1); saveDb(); return { ok: true };
    }
    if (method === 'POST' && path === '/api/mcp/publish') {
      const user = requireUser(), list = appsFor(user.id), tokens = tokensFor(user.id);
      const token = tokens.find(t => t.active);
      if (!token) fail(403, '没有可用的 MCP 访问凭证，请先在工作台创建');
      const name = String(body.name || '').trim();
      if (!name) fail(400, 'publish_app 缺少必填参数 name');
      const files = body.files && typeof body.files === 'object' ? body.files : null;
      if (!files || !Object.keys(files).length) fail(400, 'publish_app 缺少必填参数 files');
      const fileNames = Object.keys(files);
      const entry = String(body.entry || '').trim() || (fileNames.includes('index.html') ? 'index.html' : fileNames[0]);
      let code;
      do { code = 'mcp-' + Math.random().toString(36).slice(2, 8) + '-' + Date.now().toString(36).slice(-4); } while (list.some(a => a.code === code));
      const bytes = Object.values(files).reduce((s, v) => s + String(v).length, 0);
      const sizeKB = Math.max(1, Math.round(bytes * 0.75 / 1024));
      const app = { id: uid('app'), name, code, status: 'ENABLED', logo: ['logo-purple', 'logo-blue', 'logo-green', 'logo-orange', 'logo-pink'][Math.floor(Math.random() * 5)], icon: '✦', desc: String(body.desc || '').trim() || '由 AI Agent 通过 MCP 发布的网页产品', time: '刚刚', created: now().replace('T', ' ').slice(0, 19), updatedAt: now(), aiCalls: 1, files: fileNames.length, storageMB: +(sizeKB / 1024).toFixed(2), source: 'ai_mcp', visibility: body.visibility === 'public' ? 'public' : 'private', tags: normalizeTags(body.tags), groupId: body.groupId || 'g-mine', entry, hasSite: true, ai: { agent: body.agent || 'AI Agent', model: body.model || 'Claude', prompt: String(body.prompt || '').slice(0, 200) } };
      list.unshift(app);
      await saveSite(code, { files, entry, name, uploadedAt: now(), origin: 'mcp_publish' });
      token.lastUsed = now().replace('T', ' ').slice(0, 19);
      callsFor(user.id).unshift({ id: uid('call'), tool: 'publish_app', app: name, code, agent: app.ai.agent, at: token.lastUsed, status: 'ok' });
      callsFor(user.id).splice(20);
      logActivity(code, 'mcp_publish', `AI Agent（${app.ai.agent}）通过 MCP 发布应用`);
      saveDb(); return { app: clone(app), previewUrl: '/preview/' + code };
    }
    if (method === 'GET' && path === '/api/mcp/calls') return { items: clone(callsFor(requireUser().id)) };

    // ---- Desktop widget plugins ----
    if (path === '/api/plugins') {
      const user = requireUser();
      if (!db.plugins[user.id]) db.plugins[user.id] = [];
      const list = db.plugins[user.id];
      if (method === 'GET') return { items: clone(list) };
      if (method === 'POST') {
        const name = String(body.name || '').trim();
        if (!name) fail(400, '组件名称不能为空');
        const code = String(body.code || '').trim();
        if (!code) fail(400, '组件代码不能为空');
        const plugin = {
          id: uid('plug'), name, desc: String(body.desc || '').trim() || '自定义桌面插件',
          icon: String(body.icon || '◈').slice(0, 4), span: body.span === 2 ? 2 : 1,
          slug: 'custom-' + uid('w'),
          code, enabled: true, builtin: false, custom: true,
          createdAt: now().replace('T', ' ').slice(0, 19), updatedAt: now()
        };
        list.push(plugin); saveDb(); return { plugin: clone(plugin) };
      }
    }
    if (parts[0] === 'plugins' && parts[1]) {
      const user = requireUser();
      if (!db.plugins[user.id]) db.plugins[user.id] = [];
      const list = db.plugins[user.id];
      const idx = list.findIndex(p => p.id === parts[1] || p.code === parts[1]);
      if (idx < 0) fail(404, '插件不存在');
      if (method === 'PATCH') {
        const p = list[idx];
        if (body.name !== undefined) p.name = String(body.name).trim() || p.name;
        if (body.desc !== undefined) p.desc = String(body.desc).trim();
        if (body.icon !== undefined) p.icon = String(body.icon).slice(0, 4) || p.icon;
        if (body.code !== undefined) p.code = String(body.code);
        if (body.span !== undefined) p.span = body.span === 2 ? 2 : 1;
        if (body.order !== undefined) {
          const [moved] = list.splice(idx, 1);
          list.splice(Math.max(0, Math.min(list.length, body.order)), 0, moved);
        }
        p.updatedAt = now(); saveDb(); return { plugin: clone(list.find(x => x.id === p.id)) };
      }
      if (method === 'DELETE') {
        if (list[idx].builtin) fail(400, '内置组件不可删除，可将其禁用');
        list.splice(idx, 1); saveDb(); return { ok: true };
      }
      if (method === 'POST' && parts[2] === 'toggle') {
        list[idx].enabled = Boolean(body.enabled);
        list[idx].updatedAt = now(); saveDb(); return { plugin: clone(list[idx]) };
      }
    }

    fail(404, '接口不存在：' + method + ' ' + path);
  }

  function queryString(query) {
    const params = new URLSearchParams();
    Object.entries(query || {}).forEach(([k, v]) => {
      if (v !== undefined && v !== null && v !== '') params.set(k, String(v));
    });
    const s = params.toString();
    return s ? '?' + s : '';
  }

  // ---- Real backend (Sa-Token + CommonResult) ----
  function backendError(data, status) {
    const e = new Error((data && (data.msg || data.message)) || ('请求失败（HTTP ' + status + '）'));
    e.status = status === 401 ? 401 : (status || 500);
    return e;
  }
  async function backendFetch(method, path, body, query) {
    const headers = { Accept: 'application/json' };
    const token = getToken();
    if (token) headers['miledock-token'] = token;
    if (body !== undefined && body !== null) headers['Content-Type'] = 'application/json';
    const url = path + queryString(query);
    const res = await fetch(url, { method, headers, body: body === undefined || body === null ? undefined : JSON.stringify(body) });
    let data = null;
    try { data = await res.json(); } catch (e) {}
    if (!res.ok || (data && data.code !== undefined && data.code !== 0)) throw backendError(data, res.status);
    return data ? (data.data !== undefined ? data.data : data) : null;
  }

  function request(method, path, body, query) {
    const serverPath = (getAccessMode() === 'server' && (path.startsWith('/client-api/') || path.startsWith('/admin-api/')));
    if (serverPath) {
      return backendFetch(method, path, body, query)
        .then(data => ({ ok: true, status: 200, data, token: getToken() }))
        .catch(e => ({ ok: false, status: e.status || 500, error: e.message, token: getToken() }));
    }
    return sleep(LATENCY).then(() => {
      try { return { ok: true, status: 200, data: handle(method, path, body || {}, query || {}), token: getToken() }; }
      catch (e) { return { ok: false, status: e.status || 500, error: e.message, token: getToken() }; }
    });
  }

  // 真实后端登录：POST /client-api/auth/login，成功返回 token + refreshToken
  async function backendLogin(payload) {
    setAccessMode('server');
    const data = await backendFetch('POST', '/client-api/auth/login', payload);
    if (!data || !data.token) throw new Error('登录响应缺少令牌');
    setToken(data.token);
    setRefreshToken(data.refreshToken || null);
    return { token: data.token, expiresIn: data.expiresIn, refreshExpiresIn: data.refreshExpiresIn };
  }
  async function backendLogout() {
    try {
      if (getToken()) await backendFetch('POST', '/client-api/auth/logout', {});
    } catch (e) {}
    setToken(null);
    setRefreshToken(null);
    return { ok: true };
  }
  async function backendUserInfo() {
    const info = await backendFetch('GET', '/client-api/auth/getUserInfo');
    return {
      id: info && info.accountId,
      name: info && info.subjectId ? String(info.subjectId) : 'MileDock 用户',
      account: info && info.subjectId ? String(info.subjectId) : '',
      subjectSource: info && info.subjectSource,
      subjectScope: info && info.subjectScope,
      subjectType: info && info.subjectType,
      accountSubjectId: info && info.accountSubjectId,
      role: 'creator'
    };
  }

  // Build an iframe srcdoc from uploaded site files (inline CSS/JS/images as data URIs)
  function buildPreviewSrcDoc(site) {
    if (!site || !site.files) return null;
    const files = site.files;
    const entry = site.entry && files[site.entry] ? site.entry : Object.keys(files).find(f => /\.html?$/i.test(f));
    if (!entry) return null;
    let html = String(files[entry]);
    const ext = p => (p.split('?')[0].split('/').pop().split('.').pop() || '').toLowerCase();
    const mime = { html: 'text/html', css: 'text/css', js: 'application/javascript', png: 'image/png', jpg: 'image/jpeg', jpeg: 'image/jpeg', gif: 'image/gif', svg: 'image/svg+xml', webp: 'image/webp', json: 'application/json' };
    const resolve = ref => {
      if (!ref || /^(https?:|data:|blob:|\/\/|#)/i.test(ref)) return null;
      const clean = decodeURIComponent(ref.split('?')[0]).replace(/^\.\//, '').replace(/^\/+/, '');
      return files[clean] !== undefined ? { path: clean, content: files[clean] } : null;
    };
    html = html.replace(/<link\b([^>]*?)href=["']([^"']+)["']([^>]*)>/gi, (m, a, href, b) => {
      const f = resolve(href);
      if (f && ext(f.path) === 'css') return `<style data-src="${f.path}">\n${f.content}\n</style>`;
      return m;
    });
    html = html.replace(/<script\b([^>]*?)src=["']([^"']+)["']([^>]*)>/gi, (m, a, src, b) => {
      const f = resolve(src);
      if (f && ext(f.path) === 'js') return `<script data-src="${f.path}">\n${f.content}\n</script>`;
      return m;
    });
    html = html.replace(/(src|href)=["']([^"']+)["']/gi, (m, attr, ref) => {
      const f = resolve(ref);
      if (f && !['css', 'js', 'html'].includes(ext(f.path))) {
        const mt = mime[ext(f.path)] || 'application/octet-stream';
        return `${attr}="data:${mt};base64,${btoa(unescape(encodeURIComponent(f.content)))}"`;
      }
      return m;
    });
    return html;
  }

  global.MileApi = {
    request,
    get: (p, q) => request('GET', p, null, q),
    post: (p, b) => request('POST', p, b),
    patch: (p, b) => request('PATCH', p, b),
    del: (p) => request('DELETE', p),
    getToken, setToken, getRefreshToken, setRefreshToken,
    getAccessMode, setAccessMode,
    backendLogin, backendLogout, backendUserInfo,
    authUser: () => authUser() ? publicUser(authUser()) : null,
    getSite, buildPreviewSrcDoc,
    clearDb: () => { localStorage.removeItem(DB_KEY); localStorage.removeItem(MODE_KEY); setToken(null); setRefreshToken(null); location.reload(); }
  };
})(window);
