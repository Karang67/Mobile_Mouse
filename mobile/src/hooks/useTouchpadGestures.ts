import { useCallback, useEffect, useRef } from 'react';

import {
  applyCursorMotion,
  applyScrollMotion,
  TAP_MAX_DURATION_MS,
  TAP_MOVE_THRESHOLD,
} from '../engine/motion';
import { mouseEventEngine } from '../engine/MouseEventEngine';
import { useConnectionStore } from '../store/connectionStore';
import { useSettingsStore } from '../store/settingsStore';
import { useHaptics } from './useHaptics';

interface TouchpadGestureState {
  touchStartTime: number;
  lastTapTime: number;
  pendingSingleTapTimer: ReturnType<typeof setTimeout> | null;
  awaitingDoubleTapDrag: boolean;
  isDragging: boolean;
  twoFingerActive: boolean;
  startX: number;
  startY: number;
}

const initialState = (): TouchpadGestureState => ({
  touchStartTime: 0,
  lastTapTime: 0,
  pendingSingleTapTimer: null,
  awaitingDoubleTapDrag: false,
  isDragging: false,
  twoFingerActive: false,
  startX: 0,
  startY: 0,
});

export function useTouchpadGestures() {
  const settings = useSettingsStore();
  const clickLockActive = useConnectionStore((s) => s.clickLockActive);
  const { clickFeedback } = useHaptics();
  const stateRef = useRef<TouchpadGestureState>(initialState());

  useEffect(() => {
    return () => {
      const timer = stateRef.current.pendingSingleTapTimer;
      if (timer) {
        clearTimeout(timer);
      }
    };
  }, []);

  const clearPendingSingleTap = useCallback(() => {
    const timer = stateRef.current.pendingSingleTapTimer;
    if (timer) {
      clearTimeout(timer);
      stateRef.current.pendingSingleTapTimer = null;
    }
  }, []);

  const fireSingleTap = useCallback(() => {
    clickFeedback();
    mouseEventEngine.dispatch({ type: 'click', button: 'left' });
  }, [clickFeedback]);

  const fireDoubleClick = useCallback(() => {
    clickFeedback();
    mouseEventEngine.dispatch({ type: 'doubleClick' });
  }, [clickFeedback]);

  const onTouchBegin = useCallback(
    (x: number, y: number, pointerCount: number) => {
      const state = stateRef.current;
      state.touchStartTime = Date.now();
      state.startX = x;
      state.startY = y;

      if (pointerCount >= 2) {
        state.twoFingerActive = settings.twoFingerScrollEnabled;
        state.awaitingDoubleTapDrag = false;
        clearPendingSingleTap();
        return;
      }

      const sinceLastTap = Date.now() - state.lastTapTime;
      if (
        settings.doubleTapDragEnabled &&
        sinceLastTap <= settings.doubleTapTimeoutMs
      ) {
        state.awaitingDoubleTapDrag = true;
        clearPendingSingleTap();
      } else {
        state.awaitingDoubleTapDrag = false;
      }
    },
    [
      clearPendingSingleTap,
      settings.doubleTapDragEnabled,
      settings.doubleTapTimeoutMs,
      settings.twoFingerScrollEnabled,
    ],
  );

  const onTouchMove = useCallback(
    (dx: number, dy: number, pointerCount: number) => {
      const state = stateRef.current;

      if (pointerCount >= 2 && settings.twoFingerScrollEnabled) {
        if (!state.twoFingerActive) {
          state.twoFingerActive = true;
          state.awaitingDoubleTapDrag = false;
          if (state.isDragging && !clickLockActive) {
            mouseEventEngine.dispatch({ type: 'buttonUp', button: 'left' });
            state.isDragging = false;
          }
        }
        const scroll = applyScrollMotion({ dx, dy }, settings);
        if (scroll.dx !== 0 || scroll.dy !== 0) {
          mouseEventEngine.dispatch({ type: 'scroll', ...scroll });
        }
        return;
      }

      if (state.twoFingerActive) {
        return;
      }

      const distance = Math.hypot(dx, dy);

      if (
        settings.doubleTapDragEnabled &&
        state.awaitingDoubleTapDrag &&
        distance > TAP_MOVE_THRESHOLD &&
        !state.isDragging
      ) {
        state.isDragging = true;
        clickFeedback();
        mouseEventEngine.dispatch({ type: 'buttonDown', button: 'left' });
      }

      const shouldMove =
        state.isDragging ||
        clickLockActive ||
        distance > TAP_MOVE_THRESHOLD;

      if (!shouldMove) {
        return;
      }

      const motion = applyCursorMotion({ dx, dy }, settings);
      if (motion.dx !== 0 || motion.dy !== 0) {
        mouseEventEngine.dispatch({ type: 'move', ...motion });
      }
    },
    [clickFeedback, clickLockActive, settings],
  );

  const onTouchEnd = useCallback(
    (totalDx: number, totalDy: number, pointerCount: number) => {
      const state = stateRef.current;
      const duration = Date.now() - state.touchStartTime;
      const distance = Math.hypot(totalDx, totalDy);

      if (pointerCount >= 2 || state.twoFingerActive) {
        state.twoFingerActive = false;
        state.awaitingDoubleTapDrag = false;
        return;
      }

      if (state.isDragging) {
        if (!clickLockActive) {
          mouseEventEngine.dispatch({ type: 'buttonUp', button: 'left' });
        }
        state.isDragging = false;
        state.awaitingDoubleTapDrag = false;
        state.lastTapTime = Date.now();
        return;
      }

      const isTap =
        distance <= TAP_MOVE_THRESHOLD && duration <= TAP_MAX_DURATION_MS;

      if (!isTap) {
        state.awaitingDoubleTapDrag = false;
        return;
      }

      const now = Date.now();
      const sinceLastTap = now - state.lastTapTime;

      if (state.awaitingDoubleTapDrag) {
        fireDoubleClick();
        state.awaitingDoubleTapDrag = false;
        state.lastTapTime = now;
        clearPendingSingleTap();
        return;
      }

      if (sinceLastTap <= settings.doubleTapTimeoutMs) {
        fireDoubleClick();
        state.lastTapTime = 0;
        clearPendingSingleTap();
        return;
      }

      state.lastTapTime = now;
      clearPendingSingleTap();
      state.pendingSingleTapTimer = setTimeout(() => {
        fireSingleTap();
        state.pendingSingleTapTimer = null;
      }, settings.doubleTapTimeoutMs);
    },
    [
      clearPendingSingleTap,
      clickLockActive,
      fireDoubleClick,
      fireSingleTap,
      settings.doubleTapTimeoutMs,
    ],
  );

  return {
    onTouchBegin,
    onTouchMove,
    onTouchEnd,
  };
}
