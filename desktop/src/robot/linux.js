import { execFile } from 'child_process';

/**
 * Linux input controller using xdotool (X11).
 * Install with: sudo apt install xdotool
 */
class LinuxRobot {
  constructor() {
    this.available = false;
    execFile('which', ['xdotool'], (err, stdout) => {
      if (!err && stdout.trim()) {
        this.available = true;
        console.log('[Robot:Linux] Using xdotool');
      } else {
        console.warn('[Robot:Linux] xdotool not found. Install it with: sudo apt install xdotool');
      }
    });
  }

  run(args) {
    if (!this.available) return;
    execFile('xdotool', args, (err) => {
      if (err) {
        console.error('[Robot:Linux] xdotool error:', err.message);
      }
    });
  }

  mapButton(button = 'left') {
    if (button === 'right') return '3';
    if (button === 'middle') return '2';
    return '1';
  }

  move(dx, dy) {
    const safeDx = Math.round(Number(dx) || 0);
    const safeDy = Math.round(Number(dy) || 0);
    if (safeDx === 0 && safeDy === 0) return;
    this.run(['mousemove_relative', '--', String(safeDx), String(safeDy)]);
  }

  click(button = 'left') {
    this.run(['click', this.mapButton(button)]);
  }

  doubleClick() {
    this.run(['click', '--repeat', '2', '1']);
  }

  buttonDown(button = 'left') {
    this.run(['mousedown', this.mapButton(button)]);
  }

  buttonUp(button = 'left') {
    this.run(['mouseup', this.mapButton(button)]);
  }

  scroll(dx, dy) {
    const safeDy = Math.round(Number(dy) || 0);
    const safeDx = Math.round(Number(dx) || 0);
    if (safeDy > 0) this.run(['click', '--repeat', String(Math.min(10, Math.abs(safeDy))), '4']);
    else if (safeDy < 0) this.run(['click', '--repeat', String(Math.min(10, Math.abs(safeDy))), '5']);
    if (safeDx > 0) this.run(['click', '--repeat', String(Math.min(10, Math.abs(safeDx))), '6']);
    else if (safeDx < 0) this.run(['click', '--repeat', String(Math.min(10, Math.abs(safeDx))), '7']);
  }

  typeText(text) {
    if (!text) return;
    this.run(['type', '--delay', '0', '--', String(text)]);
  }

  mapKey(key) {
    const k = String(key || '').toLowerCase();
    return LINUX_KEY_MAP[k] || String(key);
  }

  keyTap(key) {
    if (!key) return;
    this.run(['key', this.mapKey(key)]);
  }

  keyDown(key) {
    if (!key) return;
    this.run(['keydown', this.mapKey(key)]);
  }

  keyUp(key) {
    if (!key) return;
    this.run(['keyup', this.mapKey(key)]);
  }

  lock() {
    execFile('loginctl', ['lock-session'], () => {});
  }

  mediaAction(action) {
    switch (action) {
      case 'volume_up':
        this.keyTap('XF86AudioRaiseVolume');
        break;
      case 'volume_down':
        this.keyTap('XF86AudioLowerVolume');
        break;
      case 'mute':
        this.keyTap('XF86AudioMute');
        break;
      case 'play_pause':
        this.keyTap('XF86AudioPlay');
        break;
      case 'next':
        this.keyTap('XF86AudioNext');
        break;
      case 'prev':
        this.keyTap('XF86AudioPrev');
        break;
      case 'stop':
        this.keyTap('XF86AudioStop');
        break;
    }
  }

  presentationAction(action) {
    switch (action) {
      case 'next':
        this.keyTap('right');
        break;
      case 'prev':
        this.keyTap('left');
        break;
      case 'fullscreen':
        this.keyTap('f5');
        break;
      case 'exit':
        this.keyTap('escape');
        break;
      case 'blank':
        this.typeText('b');
        break;
      case 'white':
        this.typeText('w');
        break;
    }
  }

  destroy() {}
}

const LINUX_KEY_MAP = {
  backspace: 'BackSpace',
  tab: 'Tab',
  enter: 'Return',
  return: 'Return',
  shift: 'Shift_L',
  ctrl: 'Control_L',
  control: 'Control_L',
  alt: 'Alt_L',
  escape: 'Escape',
  esc: 'Escape',
  space: 'space',
  page_up: 'Prior',
  page_down: 'Next',
  end: 'End',
  home: 'Home',
  left: 'Left',
  up: 'Up',
  right: 'Right',
  down: 'Down',
  insert: 'Insert',
  delete: 'Delete',
  del: 'Delete',
  win: 'Super_L',
  cmd: 'Super_L',
  meta: 'Super_L',
  f1: 'F1',
  f2: 'F2',
  f3: 'F3',
  f4: 'F4',
  f5: 'F5',
  f6: 'F6',
  f7: 'F7',
  f8: 'F8',
  f9: 'F9',
  f10: 'F10',
  f11: 'F11',
  f12: 'F12',
};

export { LinuxRobot };
