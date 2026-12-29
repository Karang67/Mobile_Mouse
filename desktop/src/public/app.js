async function initDashboard() {
  const hostnameEl = document.getElementById('hostname');
  const serverIpEl = document.getElementById('server-ip');
  const serverPortEl = document.getElementById('server-port');
  const pinCodeEl = document.getElementById('pin-code');
  const qrImageEl = document.getElementById('qr-image');
  const clientCountEl = document.getElementById('client-count-badge');
  const clientsListEl = document.getElementById('clients-list');
  const eventLogsEl = document.getElementById('event-logs');
  const regenPinBtn = document.getElementById('btn-regen-pin');

  // Fetch initial info
  try {
    const res = await fetch('/api/info');
    const data = await res.json();

    hostnameEl.textContent = data.computerName;
    serverIpEl.textContent = data.primaryIp;
    serverPortEl.textContent = data.port;
    pinCodeEl.textContent = data.pin || 'HOST ONLY';
    if (data.qrCode) {
      qrImageEl.src = data.qrCode;
    }
    clientCountEl.textContent = `${data.clientCount} Active`;
  } catch (err) {
    console.error('Failed to load server info:', err);
  }

  // Regenerate PIN
  regenPinBtn.addEventListener('click', async () => {
    try {
      const res = await fetch('/api/pin/regenerate', { method: 'POST' });
      const data = await res.json();
      pinCodeEl.textContent = data.pin;
      // Refresh QR code
      const infoRes = await fetch('/api/info');
      const info = await infoRes.json();
      qrImageEl.src = info.qrCode;
    } catch (err) {
      console.error('Failed to regenerate PIN:', err);
    }
  });

  // Open WebSocket connection for live dashboard telemetry (host PC only)
  const wsProtocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
  const ws = new WebSocket(`${wsProtocol}//${window.location.host}/?role=dashboard`);

  ws.onmessage = (event) => {
    try {
      const msg = JSON.parse(event.data);
      if (msg.type === 'dashboard_update') {
        clientCountEl.textContent = `${msg.clientCount} Active`;
        if (msg.pin) pinCodeEl.textContent = msg.pin;

        // Render clients list
        if (msg.clients && msg.clients.length > 0) {
          clientsListEl.innerHTML = msg.clients
            .map(
              (c) => `
              <div class="client-item">
                <div>
                  <div class="client-name">📱 ${escapeHtml(c.name)}</div>
                  <div class="client-ip">${escapeHtml(c.ip)}</div>
                </div>
                <span class="status-indicator active"></span>
              </div>
            `,
            )
            .join('');
        } else {
          clientsListEl.innerHTML = '<p class="empty-state">No mobile devices connected yet.</p>';
        }

        // Render live event logs
        if (msg.recentEvents && msg.recentEvents.length > 0) {
          eventLogsEl.innerHTML = msg.recentEvents
            .map((e) => {
              const typeClass = getTypeClass(e.type);
              return `
                <div class="log-item">
                  <span class="log-time">${escapeHtml(e.time)}</span>
                  <span class="log-type ${typeClass}">${escapeHtml(e.type)}</span>
                  <span class="log-detail">${escapeHtml(e.detail)}</span>
                </div>
              `;
            })
            .join('');
        }
      }
    } catch (e) {
      console.error('Error handling WebSocket message:', e);
    }
  };
}

function getTypeClass(type) {
  if (type === 'AUTH') return 'type-auth';
  if (type === 'MOVE') return 'type-move';
  if (type.includes('CLICK') || type.includes('DOWN') || type.includes('UP')) return 'type-click';
  if (type.includes('KEY') || type === 'TYPE') return 'type-key';
  return 'type-system';
}

function escapeHtml(str) {
  if (!str) return '';
  return String(str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#039;');
}

document.addEventListener('DOMContentLoaded', initDashboard);
