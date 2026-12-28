/* MileDock desktop tools — all run locally in browser */
(function (global) {
  const $ = (s, root) => (root || document).querySelector(s);
  const $$ = (s, root) => [...(root || document).querySelectorAll(s)];
  const state = global.MileStore.state;
  const save = global.MileStore.save;
  const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const toast = m => global.MileDesktop && global.MileDesktop.toast(m);
  let timer = null;
  let timerMode = 'focus';
  const DURATIONS = { focus: 25 * 60, short: 5 * 60, long: 15 * 60 };

  function setResult(el, msg, cls) {
    if (!el) return;
    el.textContent = msg;
    el.className = 'tool-result' + (cls ? ' ' + cls : '');
  }

  function copyText(text, label) {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(() => toast(label || '已复制到剪贴板')).catch(() => fallbackCopy(text));
    } else fallbackCopy(text);
  }
  function fallbackCopy(text) {
    const ta = document.createElement('textarea');
    ta.value = text;
    document.body.appendChild(ta);
    ta.select();
    try { document.execCommand('copy'); toast('已复制到剪贴板'); } catch (e) { toast('复制失败，请手动选择文本'); }
    ta.remove();
  }

  function formatJson(min) {
    const input = $('#jsonInput'), out = $('#jsonResult');
    const raw = input.value.trim();
    if (!raw) { setResult(out, '请先粘贴或输入 JSON 数据', 'error'); return; }
    try {
      const val = JSON.parse(raw);
      const res = JSON.stringify(val, null, min ? 0 : 2);
      setResult(out, res, 'success');
      input.value = res;
      const btn = $('#jsonCopy');
      if (btn) btn.disabled = false;
    } catch (e) {
      setResult(out, 'JSON 格式错误：' + e.message, 'error');
    }
  }
  function jsonSample() {
    $('#jsonInput').value = JSON.stringify({ name: 'MileDock', type: 'workspace', tools: ['JSON 格式化', '时间戳转换', '灵感便签'], createdAt: new Date().toISOString(), active: true }, null, 2);
    formatJson(false);
  }

  function previewBase64() {
    const inp = $('#baseInput'), out = $('#basePreview');
    let s = inp.value.trim();
    if (!s) { setResult(out, '请先粘贴 Base64 内容', 'error'); return; }
    s = s.replace(/\s+/g, '');
    let mime = 'image/png';
    const dataMatch = s.match(/^data:(image\/[\w.+-]+)(;charset=[\w-]+)?(;base64)?,/i);
    if (dataMatch) { mime = dataMatch[1]; if (!dataMatch[3]) { setResult(out, '请粘贴 base64 编码的图片数据（包含 data:image/...;base64,）', 'error'); return; } s = s.slice(s.indexOf(',') + 1); }
    const img = new Image();
    img.onload = () => {
      out.className = 'tool-result success';
      out.innerHTML = '';
      const meta = document.createElement('div');
      meta.style.cssText = 'font-size:11px;color:#2d805d;margin-bottom:6px';
      meta.textContent = `识别格式：${mime} · 尺寸：${img.naturalWidth} × ${img.naturalHeight}`;
      img.className = 'preview-img';
      const dl = document.createElement('button');
      dl.className = 'tool-btn secondary';
      dl.textContent = '下载图片';
      dl.onclick = () => {
        const a = document.createElement('a');
        a.href = `data:${mime};base64,${s}`;
        a.download = 'miledock-image-' + Date.now() + '.' + (mime.split('/')[1] || 'png');
        a.click();
      };
      out.append(meta, img, dl);
    };
    img.onerror = () => setResult(out, '无法识别图片数据，请检查 Base64 内容', 'error');
    img.src = `data:${mime};base64,${s}`;
  }
  function base64FromFile(e) {
    const f = e.target.files && e.target.files[0];
    if (!f) return;
    const reader = new FileReader();
    reader.onload = () => {
      $('#baseInput').value = reader.result;
      previewBase64();
      toast('已读取图片并生成 Base64');
    };
    reader.readAsDataURL(f);
  }

  function convertUnix() {
    const inp = $('#unixInput'), out = $('#unixResult');
    const raw = inp.value.trim();
    if (!raw) { setResult(out, '请输入秒级或毫秒级时间戳', 'error'); return; }
    let n = Number(raw);
    if (!Number.isFinite(n) && /^\d{4}[-/]\d{1,2}[-/]\d{1,2}/.test(raw)) {
      const d = new Date(raw.replace(/-/g, '/'));
      if (!isNaN(d)) { setResult(out, `秒级时间戳：${Math.floor(d.getTime() / 1000)}\n毫秒级时间戳：${d.getTime()}\nISO：${d.toISOString()}`, 'success'); return; }
    }
    if (!Number.isFinite(n)) { setResult(out, '请输入有效的时间戳或日期', 'error'); return; }
    const ms = Math.abs(n) < 1e12 ? n * 1000 : n;
    const d = new Date(ms);
    if (isNaN(d)) { setResult(out, '时间戳超出有效范围', 'error'); return; }
    setResult(out, `本地时间：${d.toLocaleString('zh-CN', { hour12: false })}\nISO 8601：${d.toISOString()}\n相对当前：${formatRelative(d.getTime())}`, 'success');
  }
  function formatRelative(ts) {
    const diff = ts - Date.now();
    const abs = Math.abs(diff), day = 86400000;
    const txt = abs > day ? Math.floor(abs / day) + ' 天' : abs > 3600000 ? Math.floor(abs / 3600000) + ' 小时' : abs > 60000 ? Math.floor(abs / 60000) + ' 分钟' : Math.floor(abs / 1000) + ' 秒';
    return diff >= 0 ? txt + ' 后' : txt + ' 前';
  }
  function fillNowUnix() {
    $('#unixInput').value = Math.floor(Date.now() / 1000);
    convertUnix();
  }
  function showNowUnix() {
    setResult($('#unixResult'), `当前时间戳（秒）：${Math.floor(Date.now() / 1000)}\n当前时间戳（毫秒）：${Date.now()}\n本地时间：${new Date().toLocaleString('zh-CN', { hour12: false })}`, 'success');
  }

  function paintTimer() {
    const el = $('#timerDisplay');
    if (!el) return;
    const m = String(Math.floor(state.timerLeft / 60)).padStart(2, '0');
    const s = String(state.timerLeft % 60).padStart(2, '0');
    el.textContent = m + ':' + s;
    const total = DURATIONS[timerMode];
    const ring = $('#timerRing');
    if (ring) ring.style.setProperty('--prog', ((total - state.timerLeft) / total * 100) + '%');
    document.title = timer && timerInt ? `${m}:${s} · 番茄专注钟` : 'MileDock · 我的空间';
  }
  let timerInt = null;
  function startTimer() {
    if (timerInt) {
      clearInterval(timerInt); timerInt = null;
      setResult($('#timerStatus'), '已暂停，随时可以继续。');
      $('#timerToggle').textContent = '继续专注';
      return;
    }
    setResult($('#timerStatus'), '专注进行中，保持节奏。', 'success');
    $('#timerToggle').textContent = '暂停';
    timerInt = setInterval(() => {
      state.timerLeft--;
      paintTimer();
      if (state.timerLeft <= 0) {
        clearInterval(timerInt); timerInt = null;
        state.timerLeft = DURATIONS[timerMode];
        paintTimer();
        $('#timerToggle').textContent = '开始专注';
        setResult($('#timerStatus'), '完成一轮专注，休息一下吧 ✦', 'success');
        toast('专注完成，起来活动一下吧');
      }
    }, 1000);
  }
  function resetTimer() {
    clearInterval(timerInt); timerInt = null;
    state.timerLeft = DURATIONS[timerMode];
    paintTimer();
    if ($('#timerToggle')) $('#timerToggle').textContent = '开始专注';
    setResult($('#timerStatus'), timerMode === 'focus' ? '准备好后，开始你的 25 分钟。' : '准备好后，开始短暂休息。');
  }
  function switchTimerMode(mode) {
    timerMode = mode;
    $$('.timer-mode').forEach(b => b.classList.toggle('active', b.dataset.mode === mode));
    resetTimer();
  }
  function cleanupTimer() {
    clearInterval(timerInt); timerInt = null;
    document.title = 'MileDock · 我的空间';
  }

  function apiCheck(res, out) {
    if (res.ok) return true;
    const msg = res.status === 401 ? '登录已过期，请重新登录个人空间' : (res.error || '请求失败');
    if (out) setResult(out, msg, 'error');
    else toast(msg);
    return false;
  }

  function addNote() {
    const ta = $('#noteText'), out = $('#noteResult');
    const val = ta.value.trim();
    if (!val) { setResult(out, '先写下一点灵感吧。', 'error'); return; }
    if (!global.MileApi || !global.MileApi.authUser()) { setResult(out, '请先登录个人空间后再保存便签。', 'error'); toast('请先登录以同步个人空间'); return; }
    setResult(out, '保存中…');
    global.MileApi.post('/api/workspace/notes', { text: val }).then(res => {
      if (!apiCheck(res, out)) return;
      state.notes.unshift(res.data.note);
      save();
      ta.value = '';
      renderNotes();
      setResult(out, '便签已同步到个人空间。', 'success');
    });
  }
  function delNote(id) {
    if (!global.MileApi || !global.MileApi.authUser()) { toast('请先登录'); return; }
    global.MileApi.del('/api/workspace/notes/' + encodeURIComponent(id)).then(res => {
      if (!apiCheck(res)) return;
      state.notes = state.notes.filter(n => n.id !== id);
      save();
      renderNotes();
    });
  }
  function renderNotes() {
    const list = $('#noteList');
    if (!list) return;
    if (!state.notes.length) { list.innerHTML = '<div class="note-empty">还没有便签，登录后写下第一个想法吧 ✎</div>'; return; }
    list.innerHTML = state.notes.map(n => `<div class="note-item"><span>${esc(n.text).replace(/\n/g, '<br>')}</span><span class="note-time">${esc(n.time || '')}</span><button title="删除" onclick="MileTools.delNote('${n.id}')">×</button></div>`).join('');
  }

  function compressPreview(e) {
    const f = e.target.files && e.target.files[0];
    if (!f) return;
    const u = URL.createObjectURL(f);
    const img = new Image();
    img.onload = () => {
      URL.revokeObjectURL(u);
      const maxW = 1600, quality = Math.min(0.92, Math.max(0.3, Number($('#compressQuality').value) / 100));
      let w = img.naturalWidth, h = img.naturalHeight;
      if (w > maxW) { h = Math.round(h * maxW / w); w = maxW; }
      const cv = document.createElement('canvas');
      cv.width = w; cv.height = h;
      const ctx = cv.getContext('2d');
      if (ctx) {
        ctx.drawImage(img, 0, 0, w, h);
        const mime = f.type === 'image/png' ? 'image/png' : 'image/jpeg';
        const outData = cv.toDataURL(mime, quality);
        const bytes = Math.round((outData.length - outData.indexOf(',') - 1) * 3 / 4);
        const ratio = ((1 - bytes / f.size) * 100).toFixed(1);
        const box = $('#compressOutput');
        if (box) {
          box.style.display = 'block';
          box.innerHTML = `<div class="img-compare"><div class="img-box"><b>原始图片</b><img src="${u === '' ? '' : originalUrl(f)}" alt="原图"><small>${(f.size / 1024).toFixed(1)} KB · ${img.naturalWidth} × ${img.naturalHeight}</small></div><div class="img-box"><b>压缩后（${quality * 100 | 0}% 质量）</b><img src="${outData}" alt="压缩后"><small>${(bytes / 1024).toFixed(1)} KB · ${w} × ${h} ${Number(ratio) > 0 ? '· 减少 ' + ratio + '%' : ''}</small></div></div>`;
          $('#compressDownload').style.display = 'inline-flex';
          $('#compressDownload').onclick = () => {
            const a = document.createElement('a');
            a.href = outData;
            a.download = 'compressed-' + f.name.replace(/\.[^.]+$/, '') + '.' + (mime === 'image/png' ? 'png' : 'jpg');
            a.click();
          };
        }
        setResult($('#compressResult'), `图片：${f.name}\n原始大小：${(f.size / 1024).toFixed(1)} KB\n压缩后：${(bytes / 1024).toFixed(1)} KB\n尺寸：${w} × ${h}\n处理完全在本地浏览器完成。`, 'success');
      }
    };
    img.onerror = () => { URL.revokeObjectURL(u); setResult($('#compressResult'), '无法读取该图片文件', 'error'); };
    img.src = u;
  }
  function originalUrl(f) { return URL.createObjectURL(f); }

  // Star roaming mini-game: click stars on a canvas to collect them
  let stars = [], starInt = null, collected = 0, starCtx = null;
  function initStar() {
    const cv = $('#starCanvas');
    if (!cv) return;
    const ratio = window.devicePixelRatio || 1;
    const w = cv.clientWidth, h = cv.clientHeight;
    cv.width = w * ratio; cv.height = h * ratio;
    starCtx = cv.getContext('2d');
    starCtx.scale(ratio, ratio);
    stars = Array.from({ length: 14 }, (_, i) => makeStar(w, h, i));
    collected = 0;
    updateStarHud();
    cv.onclick = e => {
      const r = cv.getBoundingClientRect(), x = e.clientX - r.left, y = e.clientY - r.top;
      for (let i = stars.length - 1; i >= 0; i--) {
        const s = stars[i];
        if (Math.hypot(x - s.x, y - s.y) < s.r + 12) {
          stars.splice(i, 1);
          collected++;
          state.stars = (state.stars || 0) + 1;
          save();
          if (global.MileApi && global.MileApi.authUser()) global.MileApi.post('/api/workspace/stars', {});
          setResult($('#starMsg'), `✦ 拾起了一颗小星星！本次已收集 ${collected} 颗`, 'success');
          updateStarHud();
          stars.push(makeStar(w, h));
          break;
        }
      }
    };
    if (starInt) cancelAnimationFrame(starInt);
    const tick = () => {
      if (!starCtx || !$('#starCanvas')) { cancelAnimationFrame(starInt); starInt = null; return; }
      starCtx.clearRect(0, 0, w, h);
      const grad = starCtx.createLinearGradient(0, 0, w, h);
      grad.addColorStop(0, '#17294f'); grad.addColorStop(.65, '#53628a'); grad.addColorStop(1, '#e5a78d');
      starCtx.fillStyle = grad; starCtx.fillRect(0, 0, w, h);
      // static dust
      starCtx.fillStyle = 'rgba(255,255,255,.35)';
      for (let i = 0; i < 55; i++) {
        const sx = (i * 137.5) % w, sy = (i * 73.1) % h;
        starCtx.fillRect(sx, sy, 1.2, 1.2);
      }
      stars.forEach((s, idx) => {
        s.phase += s.speed;
        const a = .55 + .45 * Math.sin(s.phase);
        starCtx.save();
        starCtx.translate(s.x, s.y + Math.sin(s.phase * .7) * 3);
        starCtx.globalAlpha = a;
        starCtx.fillStyle = '#fff4c6';
        starCtx.font = `${s.r * 2}px serif`;
        starCtx.textAlign = 'center'; starCtx.textBaseline = 'middle';
        starCtx.fillText(idx % 3 === 0 ? '☾' : '✦', 0, 0);
        starCtx.restore();
      });
      starInt = requestAnimationFrame(tick);
    };
    tick();
  }
  function makeStar(w, h) {
    return { x: 24 + Math.random() * Math.max(1, w - 48), y: 24 + Math.random() * Math.max(1, h - 48), r: 8 + Math.random() * 7, phase: Math.random() * 6, speed: .02 + Math.random() * .03 };
  }
  function updateStarHud() {
    const el = $('#starTotal');
    if (el) el.textContent = state.stars || 0;
    const c = $('#starCollected');
    if (c) c.textContent = collected;
  }

  // Family cash flow
  function cashSummary() {
    const income = state.cash.filter(x => x.type === 'in').reduce((a, b) => a + b.amount, 0);
    const expense = state.cash.filter(x => x.type === 'out').reduce((a, b) => a + Math.abs(b.amount), 0);
    return { income, expense, balance: income - expense };
  }
  function renderCash() {
    const s = cashSummary();
    const sum = $('#cashSummary');
    if (sum) sum.innerHTML = `<div class="cash-stat income"><span>本月收入</span><b>¥ ${s.income.toLocaleString('zh-CN')}</b></div><div class="cash-stat expense"><span>本月支出</span><b>¥ ${s.expense.toLocaleString('zh-CN')}</b></div><div class="cash-stat"><span>结余</span><b>¥ ${s.balance.toLocaleString('zh-CN')}</b></div>`;
    const list = $('#cashList');
    if (!list) return;
    list.innerHTML = state.cash.length ? state.cash.map(x => `<div class="cash-row"><div class="cash-cat">${esc(x.icon || '•')}</div><div class="cash-name"><b>${esc(x.title)}</b><div style="font-size:10px;color:#9aa4b3">${esc(x.category || '其他')}</div></div><span class="cash-date">${esc(x.date)}</span><span class="cash-amt ${x.type}">${x.type === 'in' ? '+' : '-'}¥ ${Math.abs(x.amount).toLocaleString('zh-CN')}</span><button title="删除" onclick="MileTools.delCash('${x.id}')">×</button></div>`).join('') : '<div class="note-empty">还没有收支记录，添加一笔吧。</div>';
  }
  function addCash() {
    const title = $('#cashTitle').value.trim();
    const amt = Number($('#cashAmount').value);
    const type = $('#cashType').value;
    const out = $('#cashResult');
    if (!title) { setResult(out, '请填写收支名称', 'error'); return; }
    if (!Number.isFinite(amt) || amt <= 0) { setResult(out, '请输入大于 0 的金额', 'error'); return; }
    if (!global.MileApi || !global.MileApi.authUser()) { setResult(out, '请先登录个人空间后再记账。', 'error'); toast('请先登录以同步个人空间'); return; }
    setResult(out, '保存中…');
    global.MileApi.post('/api/workspace/cash', { title, amount: amt, type, category: $('#cashCategory').value.trim(), date: $('#cashDate').value }).then(res => {
      if (!apiCheck(res, out)) return;
      state.cash.unshift(res.data.item);
      save();
      $('#cashTitle').value = ''; $('#cashAmount').value = '';
      renderCash();
      setResult(out, '已记录一笔收支并同步到个人空间。', 'success');
    });
  }
  function delCash(id) {
    if (!global.MileApi || !global.MileApi.authUser()) { toast('请先登录'); return; }
    global.MileApi.del('/api/workspace/cash/' + encodeURIComponent(id)).then(res => {
      if (!apiCheck(res)) return;
      state.cash = state.cash.filter(x => x.id !== id);
      save(); renderCash();
    });
  }

  const TOOLS = {
    json: {
      title: 'JSON 格式化',
      html: `<div class="tool-body"><div class="tool-card"><h2>JSON 格式化</h2><p>粘贴 JSON 数据，快速校验、格式化或压缩，并一键复制。</p><textarea id="jsonInput" placeholder='例如：{"name":"MileDock","type":"workspace"}' spellcheck="false"></textarea><div class="tool-actions"><button class="tool-btn" onclick="MileTools.formatJson(false)">格式化</button><button class="tool-btn secondary" onclick="MileTools.formatJson(true)">压缩</button><button class="tool-btn secondary" onclick="MileTools.jsonSample()">示例数据</button><button class="tool-btn secondary" onclick="document.getElementById('jsonInput').value='';document.getElementById('jsonResult').textContent='结果会显示在这里';document.getElementById('jsonResult').className='tool-result'">清空</button><button class="tool-btn secondary" id="jsonCopy" disabled onclick="MileTools.copyText(document.getElementById('jsonResult').textContent)">复制结果</button></div><div class="tool-result" id="jsonResult">结果会显示在这里</div></div></div>`,
      mount: () => {}
    },
    base64: {
      title: 'Base64 转图片',
      html: `<div class="tool-body"><div class="tool-card"><h2>Base64 转图片</h2><p>粘贴图片 Base64 编码或直接上传图片，识别格式、预览并下载。</p><textarea id="baseInput" placeholder="data:image/png;base64,..." spellcheck="false"></textarea><div class="tool-actions"><button class="tool-btn" onclick="MileTools.previewBase64()">解析图片</button><label class="tool-btn secondary" style="cursor:pointer">从本地选择<input type="file" accept="image/*" onchange="MileTools.base64FromFile(event)" hidden></label><button class="tool-btn secondary" onclick="document.getElementById('baseInput').value='';document.getElementById('basePreview').innerHTML='图片预览区域';document.getElementById('basePreview').className='tool-result'">清空</button></div><div id="basePreview" class="tool-result">图片预览区域</div></div></div>`,
      mount: () => {}
    },
    star: {
      title: '星夜漫游',
      html: `<div class="tool-body"><div class="tool-card" style="text-align:center"><h2>星夜漫游</h2><p>点击夜空里闪烁的星星，收集一点点灵感 ✦</p><canvas id="starCanvas" class="star-canvas" aria-label="星空画布"></canvas><div class="star-stats"><span>本次收集 <b id="starCollected">0</b> 颗</span><span>累计 <b id="starTotal">0</b> 颗</span></div><div class="tool-actions" style="justify-content:center"><button class="tool-btn" onclick="MileTools.collectStar()">拾起星星</button></div><div class="tool-result" id="starMsg">在星空里轻轻点一下，就能拾起一颗星星。</div></div></div>`,
      mount: initStar,
      cleanup: () => { if (starInt) { cancelAnimationFrame(starInt); starInt = null; } starCtx = null; }
    },
    cash: {
      title: '家庭现金流',
      html: `<div class="tool-body"><div class="tool-card"><h2>家庭现金流</h2><p>记录日常收入与支出，自动汇总本月结余（数据保存在本地浏览器）。</p><div class="cash-summary" id="cashSummary"></div><div class="tool-row"><input id="cashTitle" placeholder="收支名称，例如：超市采购"><input id="cashAmount" type="number" min="0" step="0.01" placeholder="金额"><select id="cashType" style="flex:0 0 120px"><option value="out">支出</option><option value="in">收入</option></select><input id="cashCategory" placeholder="分类（选填）" style="flex:0 0 120px"><input id="cashDate" type="date" value="${new Date().toISOString().slice(0, 10)}" style="flex:0 0 150px"><button class="tool-btn" onclick="MileTools.addCash()">记一笔</button></div><div class="tool-result" id="cashResult" style="display:none"></div><div class="cash-list" id="cashList"></div></div></div>`,
      mount: renderCash
    },
    timer: {
      title: '番茄专注钟',
      html: `<div class="tool-body"><div class="tool-card" style="text-align:center"><h2>番茄专注钟</h2><p>给自己一段不被打扰的专注时间。</p><div class="timer-modes"><button class="timer-mode active" data-mode="focus" onclick="MileTools.switchTimerMode('focus')">专注 25 分钟</button><button class="timer-mode" data-mode="short" onclick="MileTools.switchTimerMode('short')">短休息 5 分钟</button><button class="timer-mode" data-mode="long" onclick="MileTools.switchTimerMode('long')">长休息 15 分钟</button></div><div class="timer-ring" id="timerRing"><div class="timer-display" id="timerDisplay">25:00</div></div><div class="tool-actions" style="justify-content:center"><button class="tool-btn" id="timerToggle" onclick="MileTools.startTimer()">开始专注</button><button class="tool-btn secondary" onclick="MileTools.resetTimer()">重置</button></div><div class="tool-result" id="timerStatus">准备好后，开始你的 25 分钟。</div></div></div>`,
      mount: () => { state.timerLeft = DURATIONS[timerMode]; paintTimer(); },
      cleanup: cleanupTimer
    },
    unix: {
      title: '时间戳转换',
      html: `<div class="tool-body"><div class="tool-card"><h2>时间戳转换</h2><p>Unix 时间戳与本地日期时间互相转换，自动识别秒 / 毫秒。</p><input id="unixInput" placeholder="输入秒级或毫秒级时间戳，也可输入日期（如 2026-12-28 09:00:00）"><div class="tool-actions"><button class="tool-btn" onclick="MileTools.convertUnix()">转换</button><button class="tool-btn secondary" onclick="MileTools.fillNowUnix()">填入当前时间</button><button class="tool-btn secondary" onclick="MileTools.showNowUnix()">获取当前时间戳</button></div><div class="tool-result" id="unixResult">结果会显示在这里</div><div class="tool-hint">秒级时间戳为 10 位数字，毫秒级为 13 位数字。</div></div></div>`,
      mount: () => {}
    },
    compress: {
      title: '图片压缩',
      html: `<div class="tool-body"><div class="tool-card"><h2>图片压缩</h2><p>选择一张图片，在浏览器本地按质量压缩并预览对比效果，可下载压缩结果。</p><label class="dropzone" id="compressDrop"><strong>点击选择图片，或拖拽到此处</strong><span>支持 PNG / JPG / WebP 等常见图片格式</span><input type="file" id="imageFile" accept="image/*" onchange="MileTools.compressPreview(event)" hidden></label><div class="tool-row" style="margin-top:14px"><label style="flex:0 0 auto;font-size:12px;color:#6b778c">压缩质量：<b id="qualityVal">75</b>%</label><input type="range" id="compressQuality" min="20" max="95" value="75" style="flex:1;padding:0"><button class="tool-btn secondary" id="compressDownload" style="display:none" onclick="">下载压缩图</button></div><div id="compressOutput" style="display:none"></div><div class="tool-result" id="compressResult">选择图片后显示尺寸与压缩信息。</div></div></div>`,
      mount: () => {
        const dz = $('#compressDrop');
        if (!dz) return;
        dz.addEventListener('dragover', e => { e.preventDefault(); dz.classList.add('dragover'); });
        dz.addEventListener('dragleave', () => dz.classList.remove('dragover'));
        dz.addEventListener('drop', e => {
          e.preventDefault(); dz.classList.remove('dragover');
          const f = e.dataTransfer.files && e.dataTransfer.files[0];
          if (f) { const dt = new DataTransfer(); dt.items.add(f); $('#imageFile').files = dt.files; compressPreview({ target: { files: dt.files } }); }
        });
        $('#compressQuality').addEventListener('input', e => { $('#qualityVal').textContent = e.target.value; if ($('#imageFile').files.length) compressPreview({ target: $('#imageFile') }); });
      }
    },
    notes: {
      title: '灵感便签',
      html: `<div class="tool-body"><div class="tool-card"><h2>灵感便签</h2><p>随手记下一个想法，别让灵感溜走。便签同步在你的个人空间中。</p><textarea id="noteText" placeholder="今天有什么新想法？" style="font-family:inherit;min-height:100px"></textarea><div class="tool-actions"><button class="tool-btn" onclick="MileTools.addNote()">保存便签</button><button class="tool-btn secondary" onclick="document.getElementById('noteText').value=''">清空输入</button></div><div class="tool-result" id="noteResult">便签保存在个人空间，登录后自动同步。</div><h3 style="font-size:13px;margin:20px 0 0;color:#4a5568">我的便签</h3><div class="note-list" id="noteList"></div></div></div>`,
      mount: renderNotes
    }
  };

  global.MileTools = {
    TOOLS, open(id) { return TOOLS[id] || null; },
    formatJson, jsonSample, copyText, previewBase64, base64FromFile,
    convertUnix, fillNowUnix, showNowUnix,
    startTimer, resetTimer, switchTimerMode, cleanupTimer,
    addNote, delNote, renderNotes,
    compressPreview,
    collectStar() { setResult($('#starMsg'), `✦ 你拾到了一颗小星星！本次已收集 ${++collected} 颗`, 'success'); state.stars = (state.stars || 0) + 1; save(); if (global.MileApi && global.MileApi.authUser()) global.MileApi.post('/api/workspace/stars', {}); updateStarHud(); },
    addCash, delCash, renderCash
  };
})(window);
