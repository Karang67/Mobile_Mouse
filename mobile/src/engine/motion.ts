import type { AppSettings } from '../types/settings';

export interface MotionInput {
  dx: number;
  dy: number;
}

export function applyCursorMotion(
  { dx, dy }: MotionInput,
  settings: Pick<
    AppSettings,
    'cursorSensitivity' | 'pointerAcceleration' | 'maxCursorSpeed'
  >,
): MotionInput {
  const sensitivity = 0.4 + settings.cursorSensitivity * 1.8;
  let outDx = dx * sensitivity;
  let outDy = dy * sensitivity;

  const speed = Math.hypot(dx, dy);
  const acceleration = 1 + settings.pointerAcceleration * Math.min(speed / 40, 2);
  outDx *= acceleration;
  outDy *= acceleration;

  const outSpeed = Math.hypot(outDx, outDy);
  if (outSpeed > settings.maxCursorSpeed) {
    const scale = settings.maxCursorSpeed / outSpeed;
    outDx *= scale;
    outDy *= scale;
  }

  return {
    dx: Math.round(outDx),
    dy: Math.round(outDy),
  };
}

export function applyScrollMotion(
  { dx, dy }: MotionInput,
  settings: Pick<
    AppSettings,
    'scrollSpeed' | 'naturalScrolling' | 'horizontalScrolling'
  >,
): MotionInput {
  const speed = 0.25 + settings.scrollSpeed * 1.5;
  let outDx = settings.horizontalScrolling ? dx * speed : 0;
  let outDy = dy * speed;

  if (settings.naturalScrolling) {
    outDy *= -1;
  }

  return {
    dx: Math.round(outDx),
    dy: Math.round(outDy),
  };
}

export const TAP_MOVE_THRESHOLD = 8;
export const TAP_MAX_DURATION_MS = 220;
