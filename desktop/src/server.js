import express from 'express';
import { createServer as createHttpServer } from 'http';
import { createServer as createHttpsServer } from 'https';
import { WebSocketServer, WebSocket } from 'ws';
import crypto from 'crypto';
import dgram from 'dgram';
import fs from 'fs';
import os from 'os';
import path from 'path';
import { fileURLToPath } from 'url';
import QRCode from 'qrcode';
import { createRobot } from './robot/index.js';
import { KeyboardController } from './keyboardController.js';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const PORT = Number(process.env.PORT) || 8765;
const APP_VERSION = '1.2.0';
const MAX_AUTH_ATTEMPTS = 3;
const MAX_TEXT_LENGTH = 2000;
const MAX_DELTA = 1000;

const app = express();

// Optional TLS (HTTPS / WSS) when SSL_CERT and SSL_KEY paths are provided
const sslCertPath = process.env.SSL_CERT;
const sslKeyPath = process.env.SSL_KEY;
const useHttps = Boolean(sslCertPath && sslKeyPath && fs.existsSync(sslCertPath) && fs.existsSync(sslKeyPath));
const protocol = useHttps ? 'https' : 'http';

const server = useHttps
  ? createHttpsServer(
      {
        cert: fs.readFileSync(sslCertPath),
        key: fs.readFileSync(sslKeyPath),
      },
      app,
    )
  : createHttpServer(app);

const wss = new WebSocketServer({
  server,
  maxPayload: 64 * 1024, // 64 KB limit per message
});

// Cross-platform OS Input Engine
const { robot, platformName } = createRobot();
const keyboard = new KeyboardController(robot);

// Server State
function generatePin() {
  return crypto.randomInt(100000, 1000000).toString();
}

function verifyPin(inputPin) {
  if (typeof inputPin !== 'string') return false;
  const candidate = Buffer.from(inputPin.trim(), 'utf8');
  const expected = Buffer.from(pairingPin, 'utf8');
  if (candidate.length !== expected.length) return false;
  return crypto.timingSafeEqual(candidate, expected);
}

function isLoopbackAddress(address) {
  if (!address) return false;
  return address === '127.0.0.1' || address === '::1' || address === '::ffff:127.0.0.1';
}

function clampDelta(value) {
  const num = Number(value);
  if (!Number.isFinite(num)) return 0;
  return Math.max(-MAX_DELTA, Math.min(MAX_DELTA, Math.round(num)));
}

let pairingPin = generatePin();
const connectedClients = new Map();
const dashboardSockets = new Set();
const recentEvents = [];

function getLocalIpAddresses() {
  const interfaces = os.networkInterfaces();
  const addresses = [];
  for (const name of Object.keys(interfaces)) {
    for (const iface of interfaces[name]) {
      if (iface.family === 'IPv4' && !iface.internal) {
        addresses.push({ interface: name, ip: iface.address });
      }
    }
  }
  return addresses;
}

const primaryIp = getLocalIpAddresses()[0]?.ip || '127.0.0.1';
const computerName = os.hostname();

// Basic security headers for all HTTP responses
app.disable('x-powered-by');
app.use((req, res, next) => {
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Referrer-Policy', 'no-referrer');
  res.setHeader(
    'Content-Security-Policy',
    "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; font-src 'self' https://fonts.gstatic.com; connect-src 'self' ws: wss:; script-src 'self';",
  );
  next();
});

app.use(express.json({ limit: '16kb' }));
app.use(express.static(path.join(__dirname, 'public')));

// Direct APK download endpoint (serves latest available APK safely)
function resolveLatestApk() {
  const candidates = [
    path.resolve(__dirname, '../../TouchpadRemote.apk'),
    path.resolve(__dirname, '../../TouchpadRemote-v1.2.apk'),
    path.resolve(__dirname, '../../TouchpadRemote-v1.1.apk'),
  ];
  return candidates.find((p) => fs.existsSync(p)) || null;
}

app.get('/download', (req, res) => {
  const apkPath = resolveLatestApk();
  if (!apkPath) {
    return res.status(404).json({ error: 'APK file not found on server' });
  }
  const fileName = path.basename(apkPath);
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.download(apkPath, fileName);
});

// Public / Dashboard API Info endpoint
// Only loopback requests (the host PC itself) receive the pairing PIN and QR code.
app.get('/api/info', async (req, res) => {
  const isLocal = isLoopbackAddress(req.socket.remoteAddress);
  const remoteUrl = `${protocol}://${primaryIp}:${PORT}/remote.html`;

  const baseInfo = {
    computerName,
    platform: platformName,
    version: APP_VERSION,
    port: PORT,
    protocol,
    primaryIp,
    remoteUrl,
    apkAvailable: Boolean(resolveLatestApk()),
    clientCount: connectedClients.size,
  };

  if (!isLocal) {
    return res.json(baseInfo);
  }

  try {
    const qrDataUrl = await QRCode.toDataURL(remoteUrl);
    const pairingUri = `touchpad://${primaryIp}:${PORT}?pin=${pairingPin}`;
    return res.json({
      ...baseInfo,
      allIps: getLocalIpAddresses(),
      pin: pairingPin,
      pairingUri,
      qrCode: qrDataUrl,
    });
  } catch (err) {
    console.error('[API] Failed to generate QR code:', err.message);
    return res.status(500).json({ error: 'Failed to generate pairing QR code' });
  }
});

// Regenerate PIN (host PC only)
app.post('/api/pin/regenerate', (req, res) => {
  if (!isLoopbackAddress(req.socket.remoteAddress)) {
    return res.status(403).json({ error: 'Only the host computer can regenerate the pairing PIN' });
  }
  pairingPin = generatePin();
  broadcastDashboardUpdate();
  return res.json({ pin: pairingPin });
});

// Unified WebSocket Protocol Connection Handler
wss.on('connection', (ws, req) => {
  const clientIp = req.socket.remoteAddress || 'unknown';
  const reqUrl = new URL(req.url || '/', `${protocol}://${req.headers.host || 'localhost'}`);
  const wantsDashboard = reqUrl.searchParams.get('role') === 'dashboard';

  // Local host dashboard socket (read-only telemetry, receives PIN updates)
  if (wantsDashboard && isLoopbackAddress(clientIp)) {
    dashboardSockets.add(ws);
    sendDashboardSnapshot(ws);
    ws.on('close', () => {
      dashboardSockets.delete(ws);
    });
    return;
  }

  const clientId = `${clientIp}-${Date.now()}-${crypto.randomBytes(4).toString('hex')}`;
  let clientName = 'Remote Device';
  let isAuthenticated = false;
  let failedAuthAttempts = 0;

  // Active state for safety release on disconnect
  const clientHeldButtons = new Set();

  // Require auth within 30 seconds or close idle unauthenticated connections
  const authTimeout = setTimeout(() => {
    if (!isAuthenticated) {
      ws.close(4001, 'Authentication timeout');
    }
  }, 30000);

  ws.on('message', (message) => {
    let data;
    try {
      data = JSON.parse(message.toString());
    } catch {
      ws.send(JSON.stringify({ type: 'error', message: 'Invalid JSON payload' }));
      return;
    }

    if (!data || typeof data !== 'object' || typeof data.type !== 'string') {
      return;
    }

    const type = data.type;

    try {
      // 1. Authentication Handshake (required before any control command)
      if (type === 'auth') {
        if (isAuthenticated) {
          ws.send(JSON.stringify({ type: 'auth_response', success: true, serverName: computerName }));
          return;
        }

        const rawName = typeof data.clientName === 'string' ? data.clientName.trim() : '';
        clientName = rawName.slice(0, 64) || 'Remote Device';

        if (verifyPin(data.pin)) {
          isAuthenticated = true;
          clearTimeout(authTimeout);
          connectedClients.set(ws, {
            id: clientId,
            name: clientName,
            ip: clientIp,
            connectedAt: Date.now(),
          });

          ws.send(
            JSON.stringify({
              type: 'auth_response',
              success: true,
              serverName: computerName,
              platform: platformName,
              transport: useHttps ? 'WSS' : 'WS',
            }),
          );

          console.log(`[Auth] ${clientName} (${clientIp}) authenticated`);
          logEvent('AUTH', `${clientName} connected`);
          broadcastDashboardUpdate();
        } else {
          failedAuthAttempts += 1;
          ws.send(
            JSON.stringify({
              type: 'auth_response',
              success: false,
              message: 'Invalid pairing PIN',
              attemptsLeft: Math.max(0, MAX_AUTH_ATTEMPTS - failedAuthAttempts),
            }),
          );

          if (failedAuthAttempts >= MAX_AUTH_ATTEMPTS) {
            console.warn(`[Auth] Blocked ${clientIp} after ${MAX_AUTH_ATTEMPTS} invalid PIN attempts`);
            ws.close(4003, 'Too many invalid PIN attempts');
          }
        }
        return;
      }

      // 2. Latency Measurement (Ping / Pong)
      if (type === 'ping') {
        ws.send(JSON.stringify({ type: 'pong', timestamp: data.timestamp }));
        return;
      }

      // 3. Enforce authentication for ALL input/control commands
      if (!isAuthenticated) {
        ws.send(JSON.stringify({ type: 'error', message: 'Authentication required' }));
        return;
      }

      // 4. Mouse Movement (Relative Real-Time)
      if (type === 'move' || type === 'mouse_move') {
        const dx = clampDelta(data.dx);
        const dy = clampDelta(data.dy);
        if (dx !== 0 || dy !== 0) {
          robot.move(dx, dy);
          logEvent('MOVE', `dx: ${dx}, dy: ${dy}`, true);
        }
      }

      // 5. Mouse Buttons & Clicks
      else if (type === 'click') {
        const btn = normalizeButton(data.button);
        robot.click(btn);
        logEvent('CLICK', `button: ${btn}`);
      } else if (type === 'doubleClick') {
        robot.doubleClick();
        logEvent('DOUBLE_CLICK', 'left');
      } else if (type === 'buttonDown' || (type === 'mouse_button' && data.action === 'down')) {
        const btn = normalizeButton(data.button);
        clientHeldButtons.add(btn);
        robot.buttonDown(btn);
        logEvent('DOWN', `button: ${btn}`);
      } else if (type === 'buttonUp' || (type === 'mouse_button' && data.action === 'up')) {
        const btn = normalizeButton(data.button);
        clientHeldButtons.delete(btn);
        robot.buttonUp(btn);
        logEvent('UP', `button: ${btn}`);
      }

      // 6. Scrolling (Continuous dy/dx)
      else if (type === 'scroll') {
        const dx = clampDelta(data.dx);
        const dy = clampDelta(data.dy);
        robot.scroll(dx, dy);
        logEvent('SCROLL', `dx: ${dx}, dy: ${dy}`, true);
      }

      // 7. Keyboard & Live Typing
      else if (type === 'text' || type === 'typeText') {
        if (typeof data.text === 'string' && data.text.length > 0 && data.text.length <= MAX_TEXT_LENGTH) {
          keyboard.typeText(data.text);
          logEvent('TYPE', `${data.text.length} char(s)`);
        }
      } else if (type === 'key_tap' || type === 'keyTap') {
        if (typeof data.key === 'string' && data.key.length <= 32) {
          keyboard.keyTap(data.key);
          logEvent('KEY_TAP', data.key);
        }
      } else if (type === 'key_down' || type === 'keyDown') {
        if (typeof data.key === 'string' && data.key.length <= 32) {
          keyboard.keyDown(data.key);
          logEvent('KEY_DOWN', data.key);
        }
      } else if (type === 'key_up' || type === 'keyUp') {
        if (typeof data.key === 'string' && data.key.length <= 32) {
          keyboard.keyUp(data.key);
          logEvent('KEY_UP', data.key);
        }
      } else if (type === 'shortcut') {
        if (Array.isArray(data.keys) && data.keys.length > 0 && data.keys.length <= 6) {
          const keys = data.keys.map((k) => String(k).slice(0, 24));
          keyboard.sendShortcut(keys);
          logEvent('SHORTCUT', keys.join(' + '));
        }
      }

      // 8. Media & Presentation Controls
      else if (type === 'media') {
        if (typeof data.action === 'string') {
          robot.mediaAction(data.action);
          logEvent('MEDIA', data.action);
        }
      } else if (type === 'presentation') {
        if (typeof data.action === 'string') {
          robot.presentationAction(data.action);
          logEvent('SLIDES', data.action);
        }
      }
    } catch (e) {
      console.error('[Protocol] Error processing input:', e.message);
    }
  });

  // Connection Loss Safety: Release all held mouse buttons and keyboard keys
  ws.on('close', () => {
    clearTimeout(authTimeout);
    const wasConnected = connectedClients.delete(ws);

    for (const btn of clientHeldButtons) {
      robot.buttonUp(btn);
    }
    clientHeldButtons.clear();
    keyboard.releaseAll();

    if (wasConnected) {
      console.log(`[Connection] ${clientName} disconnected — released all held inputs`);
      logEvent('DISCONNECT', `${clientName} disconnected`);
      broadcastDashboardUpdate();
    }
  });
});

function normalizeButton(btn) {
  if (btn === 'right' || btn === 'middle') return btn;
  return 'left';
}

function logEvent(type, detail, throttle = false) {
  const eventItem = { time: new Date().toLocaleTimeString(), type, detail };
  recentEvents.unshift(eventItem);
  if (recentEvents.length > 50) recentEvents.pop();
  if (!throttle) {
    broadcastDashboardUpdate();
  }
}

function buildDashboardPayload() {
  return JSON.stringify({
    type: 'dashboard_update',
    clientCount: connectedClients.size,
    pin: pairingPin,
    recentEvents: recentEvents.slice(0, 15),
    clients: Array.from(connectedClients.values()),
  });
}

function sendDashboardSnapshot(ws) {
  if (ws.readyState === WebSocket.OPEN) {
    ws.send(buildDashboardPayload());
  }
}

function broadcastDashboardUpdate() {
  const payload = buildDashboardPayload();
  for (const client of dashboardSockets) {
    if (client.readyState === WebSocket.OPEN) {
      client.send(payload);
    }
  }
}

// UDP Discovery Broadcast Responder (never exposes PIN)
const udpSocket = dgram.createSocket('udp4');
udpSocket.on('message', (msg, rinfo) => {
  const text = msg.toString();
  if (text.includes('DISCOVER_TOUCHPAD_SERVER')) {
    const response = JSON.stringify({
      name: computerName,
      platform: platformName,
      port: PORT,
      ip: primaryIp,
      protocol,
    });
    udpSocket.send(response, rinfo.port, rinfo.address);
  }
});

udpSocket.bind(PORT, () => {
  udpSocket.setBroadcast(true);
  console.log(`[UDP] Discovery service active on UDP port ${PORT}`);
});

server.listen(PORT, () => {
  console.log('\n======================================================');
  console.log('   MOBILE TOUCHPAD CONTROLLER — DESKTOP SERVER');
  console.log('======================================================');
  console.log(`Platform:       ${platformName}`);
  console.log(`Host Computer:  ${computerName}`);
  console.log(`Primary IP:     ${primaryIp}`);
  console.log(`Pairing PIN:    ${pairingPin}`);
  console.log(`Dashboard:      ${protocol}://localhost:${PORT}`);
  console.log(`Web Remote PWA: ${protocol}://${primaryIp}:${PORT}/remote.html`);
  console.log(`TLS Enabled:    ${useHttps ? 'YES (HTTPS/WSS)' : 'NO (local HTTP/WS)'}`);
  console.log('======================================================\n');
});

process.on('SIGINT', () => {
  robot.destroy();
  process.exit(0);
});
