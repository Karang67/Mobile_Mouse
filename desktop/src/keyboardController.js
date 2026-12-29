class KeyboardController {
  constructor(robot) {
    if (!robot) {
      throw new Error('KeyboardController requires a platform robot instance');
    }
    this.robot = robot;
    this.pressedKeys = new Set();
  }

  keyDown(key) {
    if (!key) return;
    this.pressedKeys.add(key.toLowerCase());
    this.robot.keyDown(key);
  }

  keyUp(key) {
    if (!key) return;
    this.pressedKeys.delete(key.toLowerCase());
    this.robot.keyUp(key);
  }

  keyTap(key) {
    if (!key) return;
    this.robot.keyTap(key);
  }

  typeText(text) {
    if (!text) return;
    this.robot.typeText(text);
  }

  sendShortcut(keys) {
    if (!Array.isArray(keys) || keys.length === 0) return;

    const lowerKeys = keys.map(k => String(k).toLowerCase().trim());
    if ((lowerKeys.includes('win') || lowerKeys.includes('meta') || lowerKeys.includes('cmd')) && lowerKeys.includes('l')) {
      if (this.robot && typeof this.robot.lock === 'function') {
        this.robot.lock();
        return;
      }
    }

    // 1. Press all modifiers/keys in forward order
    for (const k of keys) {
      this.keyDown(k);
    }

    // 2. 50ms hold delay so OS & target apps process modifier combination
    setTimeout(() => {
      // 3. Release all keys in reverse order
      for (let i = keys.length - 1; i >= 0; i--) {
        this.keyUp(keys[i]);
      }
    }, 50);
  }

  releaseAll() {
    for (const key of this.pressedKeys) {
      this.robot.keyUp(key);
    }
    this.pressedKeys.clear();
  }
}

export { KeyboardController };
