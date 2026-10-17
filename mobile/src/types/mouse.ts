export type MouseButton = 'left' | 'right' | 'middle';

export type MouseEvent =
  | {
      type: 'move';
      dx: number;
      dy: number;
    }
  | {
      type: 'click';
      button: MouseButton;
    }
  | {
      type: 'doubleClick';
    }
  | {
      type: 'buttonDown';
      button: 'left' | 'right';
    }
  | {
      type: 'buttonUp';
      button: 'left' | 'right';
    }
  | {
      type: 'scroll';
      dx: number;
      dy: number;
    };

export type ConnectionStatus =
  | 'connected'
  | 'disconnected'
  | 'connecting'
  | 'reconnecting';

export type ConnectionType = 'wifi' | 'bluetooth' | 'usb' | null;
