import * as Haptics from 'expo-haptics';
import { useCallback } from 'react';

import { useSettingsStore } from '../store/settingsStore';

function intensityToStyle(intensity: 'light' | 'medium' | 'heavy') {
  switch (intensity) {
    case 'light':
      return Haptics.ImpactFeedbackStyle.Light;
    case 'heavy':
      return Haptics.ImpactFeedbackStyle.Heavy;
    default:
      return Haptics.ImpactFeedbackStyle.Medium;
  }
}

export function useHaptics() {
  const hapticsEnabled = useSettingsStore((s) => s.hapticsEnabled);
  const clickVibrationIntensity = useSettingsStore((s) => s.clickVibrationIntensity);

  const clickFeedback = useCallback(() => {
    if (!hapticsEnabled) {
      return;
    }
    void Haptics.impactAsync(intensityToStyle(clickVibrationIntensity));
  }, [clickVibrationIntensity, hapticsEnabled]);

  const selectionFeedback = useCallback(() => {
    if (!hapticsEnabled) {
      return;
    }
    void Haptics.selectionAsync();
  }, [hapticsEnabled]);

  return { clickFeedback, selectionFeedback };
}
