export type VibrationIntensity = 'light' | 'medium' | 'heavy';

export interface AppSettings {
  cursorSensitivity: number;
  pointerAcceleration: number;
  maxCursorSpeed: number;
  scrollSpeed: number;
  naturalScrolling: boolean;
  horizontalScrolling: boolean;
  hapticsEnabled: boolean;
  clickVibrationIntensity: VibrationIntensity;
  twoFingerScrollEnabled: boolean;
  doubleTapDragEnabled: boolean;
  clickLockFeatureEnabled: boolean;
  doubleTapTimeoutMs: number;
  scrollWheelEnabled: boolean;
}

export const DEFAULT_SETTINGS: AppSettings = {
  cursorSensitivity: 0.55,
  pointerAcceleration: 0.35,
  maxCursorSpeed: 45,
  scrollSpeed: 0.65,
  naturalScrolling: false,
  horizontalScrolling: true,
  hapticsEnabled: true,
  clickVibrationIntensity: 'medium',
  twoFingerScrollEnabled: true,
  doubleTapDragEnabled: true,
  clickLockFeatureEnabled: true,
  doubleTapTimeoutMs: 300,
  scrollWheelEnabled: true,
};
