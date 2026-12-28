/* Chrome extension integration: toolbar icon click + storage hydration + OAuth hook */
(function (global) {
  if (!global.chrome || !global.chrome.runtime || !global.chrome.runtime.id) return;

  const openNewTab = () => global.chrome.tabs.create({ url: global.chrome.runtime.getURL('index.html') });
  if (global.chrome.action) global.chrome.action.onClicked.addListener(openNewTab);

  // When chrome.storage finishes loading, sync state from Mock API into all views.
  global.MileExtension.ready.then(() => {
    if (global.MileStore) {
      global.MileStore.state = global.MileStore.state; // state object already hydrated from localStorage
    }
    if (global.MileApi && global.MileApi.authUser() && global.MileAppCenter) {
      global.MileAppCenter.refreshWorkspace && global.MileAppCenter.refreshWorkspace();
      global.MileAppCenter.refreshApps && global.MileAppCenter.refreshApps();
      global.MilePlatform && global.MilePlatform.renderAppsData && global.MilePlatform.renderAppsData();
    }
  });
})(window);
