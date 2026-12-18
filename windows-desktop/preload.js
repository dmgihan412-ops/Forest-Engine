const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('stcWindowsBridge', {
  isDesktopApp: true,
  readWorkspaceSync: () => ipcRenderer.sendSync('stc-read-workspace-sync'),
  writeWorkspace: (jsonText) => ipcRenderer.invoke('stc-write-workspace', jsonText),
  onMenuCommand: (handler) => {
    if (typeof handler !== 'function') return;
    ipcRenderer.on('stc-menu-command', (_event, cmd) => handler(cmd));
  }
});
