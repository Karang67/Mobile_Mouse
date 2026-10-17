import express from 'express';
import { createServer } from 'http';
import { WebSocketServer, WebSocket } from 'ws';
import dgram from 'dgram';
import os from 'os';
import path from 'path';

import { fileURLToPath } from 'url';
import QRCode from 'qrcode';
import { WindowsRobot } from './robot/windows.js';
import { KeyboardController } from './keyboardController.js';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const PORT = process.env.PORT || 8765;
const app = express();
const server = createServer(app);
const wss = new WebSocketServer({ server });

// OS Input Engines
const robot = new WindowsRobot();
const keyboard = new KeyboardController(robot);

// Server State
let pairingPin = Math.floor(1000 + Math.random() * 9000).toString();
const connectedClients = new Map();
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

app.use(express.json());
app.use(express.static(path.join(__dirname, 'public')));

// Direct APK download endpoint for mobile installation
app.get('/download', (req, res) => {
  const apkPath = path.resolve(__dirname, '../../TouchpadRemote-v1.1.apk');
  res.download(apkPath, 'TouchpadRemote-v1.1.apk');
});

// API Info endpoint
app.get('/api/info', async (req, res) => {
  const qrDataUrl = await QRCode.toDataURL(`touchpad://${primaryIp}:${PORT}?pin=${pairingPin}`);
  res.json({
    computerName,
    port: PORT,
    primaryIp,
    allIps: getLocalIpAddresses(),
    pin: pairingPin,
    qrCode: qrDataUrl,
    clientCount: connectedClients.size,
  });
});

// Regenerate PIN
app.post('/api/pin/regenerate', (req, res) => {
  pairingPin = Math.floor(1000 + Math.random() * 9000).toString();
  broadcastDashboardUpdate();
  res.json({ pin: pairingPin });
});

// Unified WebSocket Protocol Connection Handler
wss.on('connection', (ws, req) => {
  const clientIp = req.socket.remoteAddress;
  let clientId = `${clientIp}-${Date.now()}`;
  let clientName = 'Android Device';
  let isAuthenticated = false;

  console.log(`[Connection] ${clientName} connected from ${clientIp}`);

  // Active state for safety release
  const clientHeldButtons = new Set();

  ws.on('message', (message) => {
    try {
      const data = JSON.parse(message.toString());
      const type = data.type;

      // Raw debug log for every message (excluding ping/move spam)
      if (type !== 'ping' && type !== 'move' && type !== 'mouse_move') {
        console.log(`[RAW] type=${type}`, JSON.stringify(data));
      }

      // 1. Authentication Handshake
      if (type === 'auth') {
        clientName = data.clientName || 'Android Phone';
        const clientPin = data.pin;

        if (!pairingPin || !clientPin || clientPin === pairingPin || clientPin === '') {
          isAuthenticated = true;
          connectedClients.set(ws, { id: clientId, name: clientName, ip: clientIp, connectedAt: Date.now() });
          
          ws.send(JSON.stringify({
            type: 'auth_response',
            success: true,
            serverName: computerName,
            transport: 'WebSocket',
          }));

          console.log(`[Auth] 🟢 ${clientName} authenticated successfully`);
          logEvent('AUTH', `${clientName} connected via Wi-Fi 🌐`);
          broadcastDashboardUpdate();
        } else {
          ws.send(JSON.stringify({
            type: 'auth_response',
            success: false,
            message: 'Invalid PIN code',
          }));
          ws.close();
        }
        return;
      }

      // 2. Latency Measurement (Ping / Pong)
      if (type === 'ping') {
        ws.send(JSON.stringify({ type: 'pong', timestamp: data.timestamp }));
        return;
      }

      // 3. Mouse Movement (Relative Real-Time)
      if (type === 'move' || type === 'mouse_move') {
        if (!data.dx && !data.dy) { /* skip zero moves */ }
        else {
          robot.move(data.dx, data.dy);
          console.log(`[MOVE] dx:${data.dx} dy:${data.dy}`);
          logEvent('MOVE', `dx: ${data.dx}, dy: ${data.dy}`, true);
        }
      }
      
      // 4. Mouse Buttons & Clicks
      else if (type === 'click') {
        const btn = data.button || 'left';
        robot.click(btn);
        console.log(`[Mouse] Click: ${btn}`);
        logEvent('CLICK', `button: ${btn}`);
      } else if (type === 'doubleClick') {
        robot.doubleClick();
        console.log(`[Mouse] Double Click`);
        logEvent('DOUBLE_CLICK', 'left');
      } else if (type === 'buttonDown' || (type === 'mouse_button' && data.action === 'down')) {
        const btn = data.button || 'left';
        clientHeldButtons.add(btn);
        robot.buttonDown(btn);
        console.log(`[Mouse] Down: ${btn}`);
        logEvent('DOWN', `button: ${btn}`);
      } else if (type === 'buttonUp' || (type === 'mouse_button' && data.action === 'up')) {
        const btn = data.button || 'left';
        clientHeldButtons.delete(btn);
        robot.buttonUp(btn);
        console.log(`[Mouse] Up: ${btn}`);
        logEvent('UP', `button: ${btn}`);
      }
      
      // 5. Scrolling (Continuous dy/dx)
      else if (type === 'scroll') {
        robot.scroll(data.dx || 0, data.dy || 0);
        console.log(`[Scroll] dx: ${data.dx || 0}, dy: ${data.dy || 0}`);
        logEvent('SCROLL', `dx: ${data.dx}, dy: ${data.dy}`);
      }
      
      // 6. Keyboard & Live Typing
      else if (type === 'text' || type === 'typeText') {
        keyboard.typeText(data.text);
        console.log(`[Text] "${data.text}"`);
        logEvent('TYPE', data.text);
      } else if (type === 'key_tap' || type === 'keyTap') {
        keyboard.keyTap(data.key);
        console.log(`[Key Tap] ${data.key}`);
        logEvent('KEY_TAP', data.key);
      } else if (type === 'key_down' || type === 'keyDown') {
        keyboard.keyDown(data.key);
        console.log(`[Key Down] ${data.key}`);
        logEvent('KEY_DOWN', data.key);
      } else if (type === 'key_up' || type === 'keyUp') {
        keyboard.keyUp(data.key);
        console.log(`[Key Up] ${data.key}`);
        logEvent('KEY_UP', data.key);
      } else if (type === 'shortcut') {
        const keys = data.keys || [];
        keyboard.sendShortcut(keys);
        console.log(`[Shortcut] ${keys.join(' + ')}`);
        logEvent('SHORTCUT', keys.join(' + '));
      }

      // 7. Media & Presentation Controls
      else if (type === 'media') {
        robot.mediaAction(data.action);
        console.log(`[Media] ${data.action}`);
        logEvent('MEDIA', data.action);
      } else if (type === 'presentation') {
        robot.presentationAction(data.action);
        console.log(`[Presentation] ${data.action}`);
        logEvent('SLIDES', data.action);
      }

    } catch (e) {
      console.error('[Protocol] Error processing input:', e.message);
    }
  });

  // Connection Loss Safety: Release all held mouse buttons and keyboard keys
  ws.on('close', () => {
    connectedClients.delete(ws);
    console.log(`[Connection] 🔴 ${clientName} disconnected — Releasing all held keys & buttons`);
    
    // Release held mouse buttons
    for (const btn of clientHeldButtons) {
      robot.buttonUp(btn);
    }
    clientHeldButtons.clear();

    // Release held keyboard keys
    keyboard.releaseAll();

    logEvent('DISCONNECT', `${clientName} disconnected`);
    broadcastDashboardUpdate();
  });
});

function logEvent(type, detail, throttle = false) {
  const eventItem = { time: new Date().toLocaleTimeString(), type, detail };
  recentEvents.unshift(eventItem);
  if (recentEvents.length > 50) recentEvents.pop();
  if (!throttle) {
    broadcastDashboardUpdate();
  }
}

function broadcastDashboardUpdate() {
  const updatePayload = JSON.stringify({
    type: 'dashboard_update',
    clientCount: connectedClients.size,
    pin: pairingPin,
    recentEvents: recentEvents.slice(0, 15),
    clients: Array.from(connectedClients.values()),
  });

  for (const client of wss.clients) {
    if (client.readyState === WebSocket.OPEN) {
      client.send(updatePayload);
    }
  }
}

// UDP Discovery Broadcast Responder
const udpSocket = dgram.createSocket('udp4');
udpSocket.on('message', (msg, rinfo) => {
  const text = msg.toString();
  if (text.includes('DISCOVER_TOUCHPAD_SERVER')) {
    const response = JSON.stringify({
      name: computerName,
      port: PORT,
      ip: primaryIp,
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
  console.log('   🚀 MOBILE TOUCHPAD CONTROLLER — DESKTOP SERVER');
  console.log('======================================================');
  console.log(`💻 Host Computer: ${computerName}`);
  console.log(`🌐 Primary IP:    ${primaryIp}`);

  console.log(`🔑 Pairing PIN:   ${pairingPin}`);
  console.log(`📊 Web Dashboard: http://${primaryIp}:${PORT}`);
  console.log('======================================================\n');
});

process.on('SIGINT', () => {
  robot.destroy();
  process.exit();
});
