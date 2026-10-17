import type { MouseEvent } from '../types/mouse';

export type MouseEventListener = (event: MouseEvent) => void;
export type MouseEventSink = (event: MouseEvent) => void;

/**
 * Central dispatch point for all mouse events.
 * UI and gesture layers emit here; transport layers subscribe later.
 */
export class MouseEventEngine {
  private listeners = new Set<MouseEventListener>();
  private sink: MouseEventSink | null = null;
  private leftButtonHeld = false;
  private rightButtonHeld = false;

  setSink(sink: MouseEventSink | null): void {
    this.sink = sink;
  }

  dispatch(event: MouseEvent): void {
    this.trackButtonState(event);

    if (__DEV__) {
      console.log('[MouseEvent]', JSON.stringify(event));
    }

    this.sink?.(event);
    this.listeners.forEach((listener) => listener(event));
  }

  subscribe(listener: MouseEventListener): () => void {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  }

  isLeftButtonHeld(): boolean {
    return this.leftButtonHeld;
  }

  isRightButtonHeld(): boolean {
    return this.rightButtonHeld;
  }

  releaseAllButtons(): void {
    if (this.leftButtonHeld) {
      this.dispatch({ type: 'buttonUp', button: 'left' });
    }
    if (this.rightButtonHeld) {
      this.dispatch({ type: 'buttonUp', button: 'right' });
    }
  }

  private trackButtonState(event: MouseEvent): void {
    switch (event.type) {
      case 'buttonDown':
        if (event.button === 'left') {
          this.leftButtonHeld = true;
        } else {
          this.rightButtonHeld = true;
        }
        break;
      case 'buttonUp':
        if (event.button === 'left') {
          this.leftButtonHeld = false;
        } else {
          this.rightButtonHeld = false;
        }
        break;
      case 'click':
        break;
      default:
        break;
    }
  }
}

export const mouseEventEngine = new MouseEventEngine();
