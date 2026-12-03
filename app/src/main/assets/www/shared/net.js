// Connexion WebSocket avec reconnexion automatique
window.Net = function (onMsg, onOpen) {
  let ws, timer, closedByUs = false;
  const api = {
    send(o) { if (ws && ws.readyState === 1) ws.send(JSON.stringify(o)); },
    get ok() { return ws && ws.readyState === 1; },
  };
  function connect() {
    ws = new WebSocket((location.protocol === 'https:' ? 'wss://' : 'ws://') + location.host);
    ws.onopen = () => { document.documentElement.classList.remove('offline'); onOpen && onOpen(api); };
    ws.onmessage = e => { try { onMsg(JSON.parse(e.data), api); } catch (err) { console.error(err); } };
    ws.onclose = () => { document.documentElement.classList.add('offline'); if (!closedByUs) { clearTimeout(timer); timer = setTimeout(connect, 1200); } };
  }
  connect();
  return api;
};
window.esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
