/* Shared client-side state/cache for MileDock (synced with mock backend via MileApi) */
(function (global) {
  const KEY = 'miledock.cache.v2';
  const defaults = {
    iconOrder: ['json', 'base64', 'star', 'cash', 'timer', 'unix', 'compress', 'notes'],
    wallpaper: 'lake',
    babyBirthday: '2021-10-09',
    notes: [],
    cash: [],
    stars: 12,
    apps: [],
    stats: { apps: 6, active: 5, creations: 12, aiCallsMonth: 8642 },
    user: null,
    prefs: { welcome: true, confirm: true, autosave: true, defaultView: 'card', language: 'zh-CN' }
  };

  function load() {
    try {
      const raw = localStorage.getItem(KEY);
      if (!raw) return { ...defaults, prefs: { ...defaults.prefs } };
      const parsed = JSON.parse(raw);
      return { ...defaults, ...parsed, prefs: { ...defaults.prefs, ...(parsed.prefs || {}) } };
    } catch (e) { return { ...defaults, prefs: { ...defaults.prefs } }; }
  }

  const state = load();
  function save() {
    try { localStorage.setItem(KEY, JSON.stringify(state)); } catch (e) {}
  }
  function reset() {
    localStorage.removeItem(KEY);
    Object.assign(state, { ...defaults, prefs: { ...defaults.prefs } });
  }

  global.MileStore = { state, save, reset, defaults };
})(window);
