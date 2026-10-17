import { create } from 'zustand';

import type { ConnectionStatus, ConnectionType } from '../types/mouse';
import { mouseEventEngine } from '../engine/MouseEventEngine';

interface ConnectionState {
  status: ConnectionStatus;
  connectionType: ConnectionType;
  latencyMs: number | null;
  computerName: string | null;
  clickLockActive: boolean;
  setStatus: (status: ConnectionStatus) => void;
  setConnectionInfo: (info: {
    connectionType?: ConnectionType;
    latencyMs?: number | null;
    computerName?: string | null;
  }) => void;
  setClickLockActive: (active: boolean) => void;
  toggleClickLock: () => void;
  handleConnectionLost: () => void;
}

export const useConnectionStore = create<ConnectionState>((set, get) => ({
  status: 'disconnected',
  connectionType: null,
  latencyMs: null,
  computerName: null,
  clickLockActive: false,

  setStatus: (status) => set({ status }),

  setConnectionInfo: (info) =>
    set((state) => ({
      connectionType: info.connectionType ?? state.connectionType,
      latencyMs: info.latencyMs ?? state.latencyMs,
      computerName: info.computerName ?? state.computerName,
    })),

  setClickLockActive: (active) => set({ clickLockActive: active }),

  toggleClickLock: () => {
    const { clickLockActive } = get();
    const next = !clickLockActive;

    if (next) {
      mouseEventEngine.dispatch({ type: 'buttonDown', button: 'left' });
    } else {
      mouseEventEngine.dispatch({ type: 'buttonUp', button: 'left' });
    }

    set({ clickLockActive: next });
  },

  handleConnectionLost: () => {
    const { clickLockActive } = get();

    if (clickLockActive || mouseEventEngine.isLeftButtonHeld()) {
      mouseEventEngine.releaseAllButtons();
    }

    set({
      status: 'disconnected',
      clickLockActive: false,
      latencyMs: null,
    });
  },
}));
