import { WindowsRobot } from './windows.js';
import { MacRobot } from './mac.js';
import { LinuxRobot } from './linux.js';

export function createRobot() {
  switch (process.platform) {
    case 'win32':
      return { robot: new WindowsRobot(), platformName: 'Windows' };
    case 'darwin':
      return { robot: new MacRobot(), platformName: 'macOS' };
    case 'linux':
      return { robot: new LinuxRobot(), platformName: 'Linux' };
    default:
      throw new Error(`Unsupported desktop platform: ${process.platform}`);
  }
}
