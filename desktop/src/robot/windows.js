import { spawn, exec } from 'child_process';
import path from 'path';
import { fileURLToPath } from 'url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

/**
 * High-performance Windows native input simulator using compiled native robot.exe.
 * Provides microsecond (<0.1ms) execution latency via Win32 SendInput and mouse_event.
 */
class WindowsRobot {
  constructor() {
    this.process = null;
    this.isReady = false;
    this.queue = [];
    this.init();
  }

  init() {
    const exePath = path.join(__dirname, 'robot.exe');

    try {
      this.process = spawn(exePath, [], {
        stdio: ['pipe', 'pipe', 'inherit'],
      });

      this.process.on('error', (err) => {
        console.error('[Robot] Error in robot.exe process:', err.message);
        this.isReady = false;
        setTimeout(() => this.init(), 1000);
      });

      this.process.stdout.on('data', (data) => {
        const msg = data.toString().trim();
        if (msg.includes('READY')) {
          this.isReady = true;
          while (this.queue.length > 0) {
            const cmd = this.queue.shift();
            this.sendCommand(cmd);
          }
        }
      });

      this.process.on('close', (code) => {
        this.isReady = false;
        this.process = null;
      });
    } catch (e) {
      console.error('[Robot] Failed to launch robot.exe:', e.message);
    }
  }

  sendCommand(cmd) {
    if (!this.process || !this.process.stdin || !this.process.stdin.writable) {
      if (!this.process) this.init();
      this.queue.push(cmd);
      if (this.queue.length > 200) this.queue.shift();
      return;
    }
    if (!this.isReady) {
      this.queue.push(cmd);
      if (this.queue.length > 200) this.queue.shift();
      return;
    }
    try {
      this.process.stdin.write(cmd + '\n');
    } catch (e) {
      console.error('[Robot] Error writing command to robot.exe:', e.message);
    }
  }

  move(dx, dy) {
    const safeDx = Math.round(Number(dx) || 0);
    const safeDy = Math.round(Number(dy) || 0);
    this.sendCommand(`MOVE ${safeDx} ${safeDy}`);
  }

  click(button = 'left') {
    this.sendCommand(`CLICK ${button}`);
  }

  doubleClick() {
    this.sendCommand('DBLCLICK');
  }

  buttonDown(button = 'left') {
    this.sendCommand(`DOWN ${button}`);
  }

  buttonUp(button = 'left') {
    this.sendCommand(`UP ${button}`);
  }

  scroll(dx, dy) {
    this.sendCommand(`SCROLL ${Math.round(dx)} ${Math.round(dy)}`);
  }

  typeText(text) {
    if (!text) return;
    const b64 = Buffer.from(text, 'utf-8').toString('base64');
    this.sendCommand(`TYPE ${b64}`);
  }

  resolveVk(key) {
    if (!key) return undefined;
    const k = key.toLowerCase();
    if (VK_MAP[k] !== undefined) return VK_MAP[k];
    if (k.length === 1) {
      if (k >= 'a' && k <= 'z') return k.toUpperCase().charCodeAt(0);
      if (k >= '0' && k <= '9') return k.charCodeAt(0);
    }
    return undefined;
  }

  keyTap(key) {
    const vk = this.resolveVk(key);
    if (vk !== undefined) {
      this.sendCommand(`KEYTAP ${vk}`);
    } else if (key.length >= 1) {
      this.typeText(key);
    }
  }

  keyDown(key) {
    const vk = this.resolveVk(key);
    if (vk !== undefined) {
      this.sendCommand(`KEYDOWN ${vk}`);
    }
  }

  keyUp(key) {
    const vk = this.resolveVk(key);
    if (vk !== undefined) {
      this.sendCommand(`KEYUP ${vk}`);
    }
  }

  lock() {
    try {
      exec('rundll32.exe user32.dll,LockWorkStation');
      console.log('[Robot] Windows workstation locked');
    } catch (e) {
      console.error('[Robot] Lock error:', e.message);
    }
  }

  mediaAction(action) {
    switch (action) {
      case 'volume_up':
        this.sendCommand(`KEYTAP ${VK_MAP.volume_up}`);
        this.sendCommand(`KEYTAP ${VK_MAP.up}`);
        break;
      case 'volume_down':
        this.sendCommand(`KEYTAP ${VK_MAP.volume_down}`);
        this.sendCommand(`KEYTAP ${VK_MAP.down}`);
        break;
      case 'mute':
        this.sendCommand(`KEYTAP ${VK_MAP.volume_mute}`);
        this.sendCommand(`KEYTAP 0x4d`); // 'm' for YouTube/VLC mute
        break;
      case 'play_pause':
        this.sendCommand(`KEYTAP ${VK_MAP.media_play_pause}`);
        this.sendCommand(`KEYTAP ${VK_MAP.space}`); // Space for YouTube/video play-pause
        break;
      case 'next':
        this.sendCommand(`KEYTAP ${VK_MAP.media_next_track}`);
        this.sendCommand(`KEYDOWN ${VK_MAP.shift}`);
        this.sendCommand(`KEYTAP 0x4e`); // 'n' for YouTube next video
        this.sendCommand(`KEYUP ${VK_MAP.shift}`);
        break;
      case 'prev':
        this.sendCommand(`KEYTAP ${VK_MAP.media_prev_track}`);
        this.sendCommand(`KEYDOWN ${VK_MAP.shift}`);
        this.sendCommand(`KEYTAP 0x50`); // 'p' for YouTube prev video
        this.sendCommand(`KEYUP ${VK_MAP.shift}`);
        break;
      case 'stop':
        this.sendCommand(`KEYTAP ${VK_MAP.media_stop}`);
        this.sendCommand(`KEYTAP 0x4b`); // 'k' for YouTube pause
        break;
    }
  }

  presentationAction(action) {
    switch (action) {
      case 'next':
        this.sendCommand(`KEYTAP ${VK_MAP.right}`);
        break;
      case 'prev':
        this.sendCommand(`KEYTAP ${VK_MAP.left}`);
        break;
      case 'fullscreen':
        this.sendCommand(`KEYTAP ${VK_MAP.f5}`);
        break;
      case 'exit':
        this.sendCommand(`KEYTAP ${VK_MAP.escape}`);
        break;
      case 'blank':
        this.typeText('b');
        break;
      case 'white':
        this.typeText('w');
        break;
    }
  }

  destroy() {
    if (this.process) {
      try {
        this.process.kill();
      } catch (e) {}
      this.process = null;
    }
  }
}

// Windows Virtual Key Codes (VK)
const VK_MAP = {
  backspace: 0x08,
  tab: 0x09,
  clear: 0x0c,
  enter: 0x0d,
  return: 0x0d,
  shift: 0x10,
  ctrl: 0x11,
  control: 0x11,
  alt: 0x12,
  pause: 0x13,
  caps_lock: 0x14,
  escape: 0x1b,
  esc: 0x1b,
  space: 0x20,
  page_up: 0x21,
  page_down: 0x22,
  end: 0x23,
  home: 0x24,
  left: 0x25,
  up: 0x26,
  right: 0x27,
  down: 0x28,
  insert: 0x2d,
  delete: 0x2e,
  del: 0x2e,
  win: 0x5b,
  cmd: 0x5b,
  meta: 0x5b,
  f1: 0x70,
  f2: 0x71,
  f3: 0x72,
  f4: 0x73,
  f5: 0x74,
  f6: 0x75,
  f7: 0x76,
  f8: 0x77,
  f9: 0x78,
  f10: 0x79,
  f11: 0x7a,
  f12: 0x7b,
  volume_mute: 0xad,
  volume_down: 0xae,
  volume_up: 0xaf,
  media_next_track: 0xb0,
  media_prev_track: 0xb1,
  media_stop: 0xb2,
  media_play_pause: 0xb3,
};

export { WindowsRobot };
