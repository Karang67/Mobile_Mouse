import { useCallback } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { Gesture, GestureDetector } from 'react-native-gesture-handler';
import { runOnJS, useSharedValue } from 'react-native-reanimated';

import { applyScrollMotion } from '../engine/motion';
import { mouseEventEngine } from '../engine/MouseEventEngine';
import { useSettingsStore } from '../store/settingsStore';
import { colors, radii, spacing } from '../theme/colors';

export function ScrollWheel() {
  const scrollWheelEnabled = useSettingsStore((s) => s.scrollWheelEnabled);
  const settings = useSettingsStore();
  const lastTranslationX = useSharedValue(0);
  const lastTranslationY = useSharedValue(0);

  const handleScroll = useCallback(
    (dx: number, dy: number) => {
      const scroll = applyScrollMotion({ dx, dy }, settings);
      if (scroll.dx !== 0 || scroll.dy !== 0) {
        mouseEventEngine.dispatch({ type: 'scroll', ...scroll });
      }
    },
    [settings],
  );

  const panGesture = Gesture.Pan()
    .onBegin(() => {
      lastTranslationX.value = 0;
      lastTranslationY.value = 0;
    })
    .onUpdate((event) => {
      const dx = event.translationX - lastTranslationX.value;
      const dy = event.translationY - lastTranslationY.value;
      lastTranslationX.value = event.translationX;
      lastTranslationY.value = event.translationY;
      runOnJS(handleScroll)(dx, dy);
    })
    .onFinalize(() => {
      lastTranslationX.value = 0;
      lastTranslationY.value = 0;
    });

  if (!scrollWheelEnabled) {
    return null;
  }

  return (
    <View style={styles.container}>
      <GestureDetector gesture={panGesture}>
        <View style={styles.wheel}>
          <Text style={styles.arrow}>▲</Text>
          <View style={styles.track}>
            <View style={styles.trackLine} />
          </View>
          <Text style={styles.arrow}>▼</Text>
        </View>
      </GestureDetector>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    position: 'absolute',
    right: spacing.lg,
    top: '35%',
    bottom: '35%',
    width: 44,
    zIndex: 10,
  },
  wheel: {
    flex: 1,
    borderRadius: radii.md,
    borderWidth: 1,
    borderColor: colors.border,
    backgroundColor: colors.surfaceElevated,
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingVertical: spacing.sm,
  },
  arrow: {
    color: colors.textMuted,
    fontSize: 10,
  },
  track: {
    flex: 1,
    justifyContent: 'center',
    alignItems: 'center',
    width: '100%',
  },
  trackLine: {
    width: 2,
    height: '70%',
    borderRadius: 1,
    backgroundColor: colors.border,
  },
});
