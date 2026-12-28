/* Chrome Extension storage adapter + identity sync placeholder
 * Loaded before api.js so localStorage is transparently backed by chrome.storage.local,
 * and MileApi can use chrome.storage.sync for settings & chrome.identity for OAuth cloud sync.
 */
(function (global) {
  if (!global.chrome || !global.chrome.storage) return;
  const storage = global.chrome.storage;
  const keys = ['miledock.db.v1', 'miledock.token.v1', 'miledock.cache.v2', 'miledock.state.v1'];
  const mem = {};

  function loadAll() {
    return new Promise(resolve => {
      storage.local.get(keys, data => {
        Object.assign(mem, data);
        Object.keys(mem).forEach(k => {
          try { localStorage.setItem(k, mem[k]); } catch (e) {}
        });
        resolve();
      });
    });
  }
  function write(key, val) {
    mem[key] = val;
    if (val === null || val === undefined) storage.local.remove(key);
    else storage.local.set({ [key]: val });
  }

  // Preload before app scripts execute (chrome.storage.local.get is async, so
  // we mirror values into localStorage once they arrive and re-render desktop).
  const ready = loadAll().then(() => {
    global.dispatchEvent(new Event('miledock:storage-ready'));
    return true;
  });

  // Intercept localStorage writes made by api.js / store.js and mirror them.
  const rawSet = Storage.prototype.setItem;
  const rawRemove = Storage.prototype.removeItem;
  Storage.prototype.setItem = function (k, v) {
    rawSet.call(this, k, v);
    if (keys.includes(k)) write(k, String(v));
  };
  Storage.prototype.removeItem = function (k) {
    rawRemove.call(this, k);
    if (keys.includes(k)) write(k, null);
  };

  global.MileExtension = {
    ready,
    isExtension: true,
    async syncSettings() {
      const d = await storage.local.get('miledock.cache.v2');
      if (d['miledock.cache.v2']) await storage.sync.set({ workspace: d['miledock.cache.v2'] });
    },
    async restoreSettings() {
      const s = await storage.sync.get('workspace');
      if (s.workspace) await storage.local.set({ 'miledock.cache.v2': s.workspace });
    },
    async signInWithGoogle() {
      if (!global.chrome.identity) throw new Error('当前环境不支持 chrome.identity');
      return new Promise((resolve, reject) => {
        global.chrome.identity.getAuthToken({ interactive: true }, (token) => {
          if (global.chrome.runtime.lastError) return reject(new Error(global.chrome.runtime.lastError.message));
          resolve(token);
        });
      });
    },
    async signOutGoogle() {
      if (!global.chrome.identity || !global.MileApi || !global.MileApi.getToken()) return;
      const token = global.MileApi.getToken();
      return new Promise(resolve => global.chrome.identity.removeCachedAuthToken({ token }, resolve));
    }
  };
})(window);
