const { app, BrowserWindow, Menu, ipcMain, shell } = require('electron');
const path = require('path');
const fs = require('fs');

const WORKSPACE_FILE = path.join(app.getPath('userData'), 'stc_workspace.json');

function resolveAppHtmlPath() {
  const packagedPath = path.join(process.resourcesPath || '', 'stc_forestry_app.html');
  if (fs.existsSync(packagedPath)) return packagedPath;
  const localCopy = path.join(__dirname, 'stc_forestry_app.html');
  if (fs.existsSync(localCopy)) return localCopy;
  return path.resolve(__dirname, '..', 'public', 'stc_forestry_app.html');
}

function readWorkspaceSafe() {
  try {
    if (fs.existsSync(WORKSPACE_FILE)) {
      return fs.readFileSync(WORKSPACE_FILE, 'utf8');
    }
  } catch (e) {}
  return '';
}

function writeWorkspaceSafe(jsonText) {
  try {
    if (typeof jsonText !== 'string' || !jsonText.trim()) return false;
    fs.mkdirSync(path.dirname(WORKSPACE_FILE), { recursive: true });
    const tmpFile = WORKSPACE_FILE + '.tmp';
    fs.writeFileSync(tmpFile, jsonText, 'utf8');
    fs.renameSync(tmpFile, WORKSPACE_FILE);
    return true;
  } catch (e) {
    return false;
  }
}

ipcMain.on('stc-read-workspace-sync', (event) => {
  event.returnValue = readWorkspaceSafe();
});

ipcMain.handle('stc-write-workspace', async (_event, jsonText) => {
  return writeWorkspaceSafe(jsonText);
});

function createMainWindow() {
  const win = new BrowserWindow({
    width: 1366,
    height: 860,
    minWidth: 900,
    minHeight: 620,
    title: 'State Timber Corporation - STC Forestry',
    backgroundColor: '#0E1420',
    autoHideMenuBar: false,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: false
    }
  });

  const sendMenuCmd = (cmd) => {
    if (!win.isDestroyed()) win.webContents.send('stc-menu-command', cmd);
  };

  const menuTemplate = [
    {
      label: 'File',
      submenu: [
        { label: 'Import Backup / Survey (.json)...', accelerator: 'CmdOrCtrl+O', click: () => sendMenuCmd('open-file') },
        { label: 'Export Full PC Backup (.json)...', accelerator: 'CmdOrCtrl+Shift+S', click: () => sendMenuCmd('export-backup') },
        { label: 'Export Current Survey (.json)...', click: () => sendMenuCmd('save-survey') },
        { type: 'separator' },
        { label: 'Download A4 PDF Package...', click: () => sendMenuCmd('export-pdf') },
        { label: 'Print...', accelerator: 'CmdOrCtrl+P', click: () => win.webContents.print({ printBackground: true }) },
        { type: 'separator' },
        { label: 'Open Data Storage Folder', click: () => shell.openPath(path.dirname(WORKSPACE_FILE)) },
        { type: 'separator' },
        { role: 'quit' }
      ]
    },
    {
      label: 'Edit',
      submenu: [
        { role: 'undo' },
        { role: 'redo' },
        { type: 'separator' },
        { role: 'cut' },
        { role: 'copy' },
        { role: 'paste' },
        { role: 'selectAll' }
      ]
    },
    {
      label: 'View',
      submenu: [
        { label: 'Toggle Map Fullscreen', accelerator: 'F11', click: () => sendMenuCmd('toggle-map-fullscreen') },
        { role: 'togglefullscreen', label: 'Toggle Window Fullscreen' },
        { type: 'separator' },
        { role: 'zoomIn' },
        { role: 'zoomOut' },
        { role: 'resetZoom' },
        { type: 'separator' },
        { role: 'reload' }
      ]
    }
  ];

  Menu.setApplicationMenu(Menu.buildFromTemplate(menuTemplate));
  win.maximize();
  win.loadFile(resolveAppHtmlPath());

  win.webContents.setWindowOpenHandler(({ url }) => {
    if (url.startsWith('https://') || url.startsWith('http://')) {
      shell.openExternal(url);
      return { action: 'deny' };
    }
    return { action: 'allow' };
  });
}

app.whenReady().then(() => {
  createMainWindow();
  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createMainWindow();
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
