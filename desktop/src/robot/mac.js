import { execFile } from 'child_process';

/**
 * macOS input controller using cliclick (if installed) and AppleScript (osascript).
 * Note: Requires Accessibility permissions for Terminal / Node in System Settings.
 */
class MacRobot {
  constructor() {
    this.hasCliclick = false;
    this.mouseX = 0;
    this.mouseY = 0;
    this.detectTools();
  }

  detectTools() {
    execFile('which', ['cliclick'], (err, stdout) => {
      if (!err && stdout.trim()) {
        this.hasCliclick = true;
        console.log('[Robot:macOS] Using cliclick for low-latency mouse control');
      } else {
        console.log('[Robot:macOS] Using osascript (install cliclick via `brew install cliclick` for smoother cursor movement)');
      }
    });
  }

  runOsa(script) {
    execFile('osascript', ['-e', script], (err) => {
      if (err) {
        console.error('[Robot:macOS] osascript error:', err.message);
      }
    });
  }

  runCliclick(args) {
    execFile('cliclick', args, (err) => {
      if (err) {
        console.error('[Robot:macOS] cliclick error:', err.message);
      }
    });
  }

  move(dx, dy) {
    const safeDx = Math.round(Number(dx) || 0);
    const safeDy = Math.round(Number(dy) || 0);
    if (safeDx === 0 && safeDy === 0) return;

    if (this.hasCliclick) {
      const signX = safeDx >= 0 ? `+${safeDx}` : `${safeDx}`;
      const signY = safeDy >= 0 ? `+${safeDy}` : `${safeDy}`;
      this.runCliclick([`m:${signX},${signY}`]);
    } else {
      const script = `
        tell application "System Events"
          set currentPos to do shell script "python3 -c 'import Quartz; p=Quartz.CGEventGetLocation(Quartz.CGEventCreate(None)); print(int(p.x), int(p.y))'"
          set parts to words of currentPos
          set nx to (item 1 of parts as integer) + (${safeDx})
          set ny to (item 2 of parts as integer) + (${safeDy})
        end tell
        do shell script "python3 -c 'import Quartz; e=Quartz.CGEventCreateMouseEvent(None, Quartz.kCGEventMouseMoved, (" & nx & "," & ny & "), 0); Quartz.CGEventPost(Quartz.kCGHIDEventTap, e)'"
      `;
      this.runOsa(script);
    }
  }

  click(button = 'left') {
    if (this.hasCliclick) {
      this.runCliclick([button === 'right' ? 'rc:.' : 'c:.']);
    } else {
      const evType = button === 'right' ? 'kCGEventRightMouseDown/Up' : 'kCGEventLeftMouseDown/Up';
      this.runOsa(`do shell script "python3 -c 'import Quartz; p=Quartz.CGEventGetLocation(Quartz.CGEventCreate(None)); ${
        button === 'right'
          ? 'd=Quartz.CGEventCreateMouseEvent(None,Quartz.kCGEventRightMouseDown,p,1);u=Quartz.CGEventCreateMouseEvent(None,Quartz.kCGEventRightMouseUp,p,1)'
          : 'd=Quartz.CGEventCreateMouseEvent(None,Quartz.kCGEventLeftMouseDown,p,0);u=Quartz.CGEventCreateMouseEvent(None,Quartz.kCGEventLeftMouseUp,p,0)'
      }; Quartz.CGEventPost(Quartz.kCGHIDEventTap,d); Quartz.CGEventPost(Quartz.kCGHIDEventTap,u)'"`);
    }
  }

  doubleClick() {
    if (this.hasCliclick) {
      this.runCliclick(['dc:.']);
    } else {
      this.click('left');
      setTimeout(() => this.click('left'), 60);
    }
  }

  buttonDown(button = 'left') {
    if (this.hasCliclick) {
      this.runCliclick([button === 'right' ? 'rd:.' : 'dd:.']);
    }
  }

  buttonUp(button = 'left') {
    if (this.hasCliclick) {
      this.runCliclick([button === 'right' ? 'ru:.' : 'du:.']);
    }
  }

  scroll(dx, dy) {
    const safeDy = Math.round(Number(dy) || 0);
    const safeDx = Math.round(Number(dx) || 0);
    if (safeDx === 0 && safeDy === 0) return;
    this.runOsa(`do shell script "python3 -c 'import Quartz; e=Quartz.CGEventCreateScrollWheelEvent(None, Quartz.kCGScrollEventUnitPixel, 2, ${safeDy}, ${safeDx}); Quartz.CGEventPost(Quartz.kCGHIDEventTap, e)'"`);
  }

  typeText(text) {
    if (!text) return;
    const escaped = String(text).replace(/\\/g, '\\\\').replace(/"/g, '\\"');
    this.runOsa(`tell application "System Events" to keystroke "${escaped}"`);
  }

  keyTap(key) {
    const code = MAC_KEY_CODES[String(key || '').toLowerCase()];
    if (code !== undefined) {
      this.runOsa(`tell application "System Events" to key code ${code}`);
    } else if (key && String(key).length === 1) {
      this.typeText(key);
    }
  }

  keyDown(key) {
    const code = MAC_KEY_CODES[String(key || '').toLowerCase()];
    if (code !== undefined) {
      this.runOsa(`tell application "System Events" to key down ${code}`);
    }
  }

  keyUp(key) {
    const code = MAC_KEY_CODES[String(key || '').toLowerCase()];
    if (code !== undefined) {
      this.runOsa(`tell application "System Events" to key up ${code}`);
    }
  }

  lock() {
    this.runOsa('tell application "System Events" to keystroke "q" using {control down, command down}');
  }

  mediaAction(action) {
    switch (action) {
      case 'volume_up':
        this.runOsa('set volume output volume ((output volume of (get volume settings)) + 6)');
        break;
      case 'volume_down':
        this.runOsa('set volume output volume ((output volume of (get volume settings)) - 6)');
        break;
      case 'mute':
        this.runOsa('set volume output muted not (output muted of (get volume settings))');
        break;
      case 'play_pause':
        this.keyTap('space');
        break;
      case 'next':
        this.runOsa('tell application "System Events" to keystroke "n" using shift down');
        break;
      case 'prev':
        this.runOsa('tell application "System Events" to keystroke "p" using shift down');
        break;
      case 'stop':
        this.keyTap('k');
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
        this.runOsa('tell application "System Events" to keystroke "p" using {option down, command down}');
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

const MAC_KEY_CODES = {
  enter: 36,
  return: 36,
  tab: 48,
  space: 49,
  backspace: 51,
  delete: 117,
  del: 117,
  escape: 53,
  esc: 53,
  left: 123,
  right: 124,
  down: 125,
  up: 126,
  home: 115,
  end: 119,
  page_up: 116,
  page_down: 121,
  f5: 96,
  shift: 56,
  ctrl: 59,
  control: 59,
  alt: 58,
  cmd: 55,
  win: 55,
  meta: 55,
};

export { MacRobot };
