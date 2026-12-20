const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('api', {
  getState: () => ipcRenderer.invoke('get-state'),
  toggle: () => ipcRenderer.invoke('toggle'),
  onState: (callback) => ipcRenderer.on('state', (_event, value) => callback(value)),
});
