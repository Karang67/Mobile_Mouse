import { useCallback } from 'react';
import { StyleSheet, View } from 'react-native';
import { Gesture, GestureDetector } from 'react-native-gesture-handler';
import Animated, {
  runOnJS,
  useAnimatedStyle,
  useSharedValue,
  withTiming,
} from 'react-native-reanimated';

import { useTouchpadGestures } from '../hooks/useTouchpadGestures';
import { colors, radii, spacing } from '../theme/colors';

export function TouchpadArea() {
  const { onTouchBegin, onTouchMove, onTouchEnd } = useTouchpadGestures();
  const active = useSharedValue(0);
  const lastTranslationX = useSharedValue(0);
  const lastTranslationY = useSharedValue(0);

  const handleBegin = useCallback(
    (x: number, y: number, pointers: number) => {
      onTouchBegin(x, y, pointers);
    },
    [onTouchBegin],
  );

  const handleMove = useCallback(
    (dx: number, dy: number, pointers: number) => {
      onTouchMove(dx, dy, pointers);
    },
    [onTouchMove],
  );

  const handleEnd = useCallback(
    (dx: number, dy: number, pointers: number) => {
      onTouchEnd(dx, dy, pointers);
    },
    [onTouchEnd],
  );

  const panGesture = Gesture.Pan()
    .minDistance(0)
    .onBegin((event) => {
      active.value = withTiming(1, { duration: 80 });
      lastTranslationX.value = 0;
      lastTranslationY.value = 0;
      runOnJS(handleBegin)(event.x, event.y, event.numberOfPointers);
    })
    .onUpdate((event) => {
      const dx = event.translationX - lastTranslationX.value;
      const dy = event.translationY - lastTranslationY.value;
      lastTranslationX.value = event.translationX;
      lastTranslationY.value = event.translationY;
      runOnJS(handleMove)(dx, dy, event.numberOfPointers);
    })
    .onEnd((event) => {
      active.value = withTiming(0, { duration: 120 });
      lastTranslationX.value = 0;
      lastTranslationY.value = 0;
      runOnJS(handleEnd)(
        event.translationX,
        event.translationY,
        event.numberOfPointers,
      );
    })
    .onFinalize((event) => {
      active.value = withTiming(0, { duration: 120 });
      lastTranslationX.value = 0;
      lastTranslationY.value = 0;
      runOnJS(handleEnd)(
        event.translationX,
        event.translationY,
        event.numberOfPointers,
      );
    });

  const animatedStyle = useAnimatedStyle(() => ({
    backgroundColor: active.value > 0 ? colors.touchpadActive : colors.touchpad,
    borderColor: active.value > 0 ? colors.border : colors.borderSubtle,
  }));

  return (
    <View style={styles.wrapper}>
      <GestureDetector gesture={panGesture}>
        <Animated.View style={[styles.touchpad, animatedStyle]}>
          <View style={styles.gridLineHorizontal} />
          <View style={styles.gridLineVertical} />
        </Animated.View>
      </GestureDetector>
    </View>
  );
}

const styles = StyleSheet.create({
  wrapper: {
    flex: 1,
    padding: spacing.md,
  },
  touchpad: {
    flex: 1,
    borderRadius: radii.lg,
    borderWidth: 1,
    overflow: 'hidden',
    justifyContent: 'center',
    alignItems: 'center',
  },
  gridLineHorizontal: {
    position: 'absolute',
    width: '60%',
    height: StyleSheet.hairlineWidth,
    backgroundColor: colors.borderSubtle,
    opacity: 0.35,
  },
  gridLineVertical: {
    position: 'absolute',
    height: '60%',
    width: StyleSheet.hairlineWidth,
    backgroundColor: colors.borderSubtle,
    opacity: 0.35,
  },
});
