(() => {
  const pairScreen = document.getElementById('pair-screen');
  const remoteScreen = document.getElementById('remote-screen');
  const serverSubtitle = document.getElementById('server-subtitle');
  const pairForm = document.getElementById('pair-form');
  const pinInput = document.getElementById('pin-input');
  const deviceNameInput = document.getElementById('device-name-input');
  const pairError = document.getElementById('pair-error');
  const connectedHost = document.getElementById('connected-host');
  const latencyBadge = document.getElementById('latency-badge');
  const btnDisconnect = document.getElementById('btn-disconnect');
  const btnInstallPwa = document.getElementById('btn-install-pwa');
  const btnApkDownload = document.getElementById('btn-apk-download');

  let ws = null;
  let pingTimer = null;
  let lastPingAt = 0;
  let dragLocked = false;
  let deferredInstallPrompt = null;

  // Register PWA Service Worker
  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('/sw.js').catch(() => {});
  }

  window.addEventListener('beforeinstallprompt', (event) => {
    event.preventDefault();
    deferredInstallPrompt = event;
    btnInstallPwa.hidden = false;
  });

  btnInstallPwa.addEventListener('click', async () => {
    if (!deferredInstallPrompt) return;
    deferredInstallPrompt.prompt();
    await deferredInstallPrompt.userChoice;
    deferredInstallPrompt = null;
    btnInstallPwa.hidden = true;
  });

  // Load non-sensitive server info
  async function loadServerInfo() {
    try {
      const res = await fetch('/api/info');
      const info = await res.json();
      serverSubtitle.textContent = `${info.computerName} (${info.platform}) · v${info.version}`;
      if (!info.apkAvailable) {
        btnApkDownload.hidden = true;
      }
    } catch {
      serverSubtitle.textContent = 'Enter the 6-digit PIN from your desktop dashboard';
    }
  }
  loadServerInfo();

  function showError(msg) {
    pairError.textContent = msg;
    pairError.hidden = false;
  }

  function clearError() {
    pairError.hidden = true;
    pairError.textContent = '';
  }

  function sendPacket(payload) {
    if (ws && ws.readyState === WebSocket.OPEN) {
      ws.send(JSON.stringify(payload));
    }
  }

  function disconnect() {
    if (pingTimer) {
      clearInterval(pingTimer);
      pingTimer = null;
    }
    if (ws) {
      ws.close();
      ws = null;
    }
    dragLocked = false;
    document.getElementById('btn-lock').classList.remove('active');
    remoteScreen.hidden = true;
    pairScreen.hidden = false;
  }

  pairForm.addEventListener('submit', (event) => {
    event.preventDefault();
    clearError();

    const pin = pinInput.value.trim();
    if (!/^\d{6}$/.test(pin)) {
      showError('Please enter the 6-digit pairing PIN.');
      return;
    }

    const clientName = deviceNameInput.value.trim() || navigator.platform || 'Web Browser';
    const wsProtocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    ws = new WebSocket(`${wsProtocol}//${window.location.host}`);

    ws.onopen = () => {
      sendPacket({ type: 'auth', pin, clientName });
    };

    ws.onmessage = (msgEvent) => {
      let data;
      try {
        data = JSON.parse(msgEvent.data);
      } catch {
        return;
      }

      if (data.type === 'auth_response') {
        if (data.success) {
          connectedHost.textContent = `${data.serverName} (${data.platform || 'Desktop'})`;
          pairScreen.hidden = true;
          remoteScreen.hidden = false;
          pingTimer = setInterval(() => {
            lastPingAt = Date.now();
            sendPacket({ type: 'ping', timestamp: lastPingAt });
          }, 3000);
        } else {
          showError(data.message || 'Invalid PIN');
        }
      } else if (data.type === 'pong') {
        const ms = Math.max(1, Date.now() - lastPingAt);
        latencyBadge.textContent = `${ms} ms`;
      } else if (data.type === 'error') {
        showError(data.message || 'Connection error');
      }
    };

    ws.onclose = () => {
      if (!remoteScreen.hidden) {
        disconnect();
        showError('Disconnected from desktop.');
      }
    };

    ws.onerror = () => {
      showError('Unable to reach desktop server.');
    };
  });

  btnDisconnect.addEventListener('click', disconnect);

  // Tabs
  document.querySelectorAll('.tab').forEach((tab) => {
    tab.addEventListener('click', () => {
      document.querySelectorAll('.tab').forEach((t) => t.classList.remove('active'));
      document.querySelectorAll('.tab-panel').forEach((p) => p.classList.remove('active'));
      tab.classList.add('active');
      document.getElementById(`tab-${tab.dataset.tab}`).classList.add('active');
    });
  });

  // Touchpad gestures (1 finger move/tap, 2 fingers scroll)
  const pad = document.getElementById('touchpad-surface');
  let lastX = 0;
  let lastY = 0;
  let touchStartAt = 0;
  let moved = false;
  let lastScrollY = 0;

  pad.addEventListener(
    'touchstart',
    (e) => {
      e.preventDefault();
      if (e.touches.length === 1) {
        lastX = e.touches[0].clientX;
        lastY = e.touches[0].clientY;
        touchStartAt = Date.now();
        moved = false;
      } else if (e.touches.length === 2) {
        lastScrollY = (e.touches[0].clientY + e.touches[1].clientY) / 2;
      }
    },
    { passive: false },
  );

  pad.addEventListener(
    'touchmove',
    (e) => {
      e.preventDefault();
      if (e.touches.length === 1) {
        const dx = Math.round((e.touches[0].clientX - lastX) * 1.6);
        const dy = Math.round((e.touches[0].clientY - lastY) * 1.6);
        lastX = e.touches[0].clientX;
        lastY = e.touches[0].clientY;
        if (Math.abs(dx) > 0 || Math.abs(dy) > 0) {
          moved = true;
          sendPacket({ type: 'move', dx, dy });
        }
      } else if (e.touches.length === 2) {
        const midY = (e.touches[0].clientY + e.touches[1].clientY) / 2;
        const delta = Math.round((midY - lastScrollY) * 0.4);
        lastScrollY = midY;
        if (delta !== 0) {
          moved = true;
          sendPacket({ type: 'scroll', dx: 0, dy: delta });
        }
      }
    },
    { passive: false },
  );

  pad.addEventListener(
    'touchend',
    (e) => {
      if (!moved && Date.now() - touchStartAt < 250 && e.touches.length === 0) {
        sendPacket({ type: 'click', button: 'left' });
      }
    },
    { passive: true },
  );

  // Side scroll strip
  const scrollStrip = document.getElementById('scroll-strip');
  let stripLastY = 0;
  scrollStrip.addEventListener(
    'touchstart',
    (e) => {
      e.preventDefault();
      stripLastY = e.touches[0].clientY;
    },
    { passive: false },
  );
  scrollStrip.addEventListener(
    'touchmove',
    (e) => {
      e.preventDefault();
      const dy = Math.round((stripLastY - e.touches[0].clientY) * 0.35);
      if (dy !== 0) {
        stripLastY = e.touches[0].clientY;
        sendPacket({ type: 'scroll', dx: 0, dy });
      }
    },
    { passive: false },
  );

  // Mouse buttons
  document.getElementById('btn-left').addEventListener('click', () => sendPacket({ type: 'click', button: 'left' }));
  document.getElementById('btn-right').addEventListener('click', () => sendPacket({ type: 'click', button: 'right' }));
  const lockBtn = document.getElementById('btn-lock');
  lockBtn.addEventListener('click', () => {
    dragLocked = !dragLocked;
    lockBtn.classList.toggle('active', dragLocked);
    sendPacket({ type: dragLocked ? 'buttonDown' : 'buttonUp', button: 'left' });
  });

  // Keyboard
  const textInput = document.getElementById('text-input');
  document.getElementById('btn-send-text').addEventListener('click', () => {
    if (textInput.value) {
      sendPacket({ type: 'text', text: textInput.value });
      textInput.value = '';
    }
  });
  textInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && textInput.value) {
      e.preventDefault();
      sendPacket({ type: 'text', text: textInput.value });
      textInput.value = '';
    }
  });

  document.querySelectorAll('[data-key]').forEach((btn) => {
    btn.addEventListener('click', () => sendPacket({ type: 'key_tap', key: btn.dataset.key }));
  });
  document.querySelectorAll('[data-shortcut]').forEach((btn) => {
    btn.addEventListener('click', () =>
      sendPacket({ type: 'shortcut', keys: btn.dataset.shortcut.split(',') }),
    );
  });
  document.querySelectorAll('[data-media]').forEach((btn) => {
    btn.addEventListener('click', () => sendPacket({ type: 'media', action: btn.dataset.media }));
  });
  document.querySelectorAll('[data-slide]').forEach((btn) => {
    btn.addEventListener('click', () => sendPacket({ type: 'presentation', action: btn.dataset.slide }));
  });
})();
