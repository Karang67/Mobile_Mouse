import AsyncStorage from '@react-native-async-storage/async-storage';
import { create } from 'zustand';
import { createJSONStorage, persist } from 'zustand/middleware';

import { DEFAULT_SETTINGS, type AppSettings } from '../types/settings';

interface SettingsState extends AppSettings {
  hydrated: boolean;
  updateSettings: (partial: Partial<AppSettings>) => void;
  resetSettings: () => void;
}

export const useSettingsStore = create<SettingsState>()(
  persist(
    (set) => ({
      ...DEFAULT_SETTINGS,
      hydrated: false,
      updateSettings: (partial) => set((state) => ({ ...state, ...partial })),
      resetSettings: () => set({ ...DEFAULT_SETTINGS }),
    }),
    {
      name: 'touchpad-settings',
      storage: createJSONStorage(() => AsyncStorage),
      onRehydrateStorage: () => (state) => {
        if (state) {
          state.hydrated = true;
        }
      },
      partialize: (state) => {
        const { hydrated: _hydrated, updateSettings: _u, resetSettings: _r, ...rest } =
          state;
        return rest;
      },
    },
  ),
);
