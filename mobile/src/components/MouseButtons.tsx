import { Pressable, StyleSheet, Text, View } from 'react-native';

import { mouseEventEngine } from '../engine/MouseEventEngine';
import { useHaptics } from '../hooks/useHaptics';
import { colors, radii, spacing } from '../theme/colors';

interface MouseButtonsProps {
  disabled?: boolean;
}

export function MouseButtons({ disabled = false }: MouseButtonsProps) {
  const { clickFeedback } = useHaptics();

  const handleLeftPressIn = () => {
    if (disabled) {
      return;
    }
    clickFeedback();
    mouseEventEngine.dispatch({ type: 'buttonDown', button: 'left' });
  };

  const handleLeftPressOut = () => {
    if (disabled) {
      return;
    }
    mouseEventEngine.dispatch({ type: 'buttonUp', button: 'left' });
  };

  const handleRightPress = () => {
    if (disabled) {
      return;
    }
    clickFeedback();
    mouseEventEngine.dispatch({ type: 'click', button: 'right' });
  };

  return (
    <View style={styles.container}>
      <Pressable
        disabled={disabled}
        onPressIn={handleLeftPressIn}
        onPressOut={handleLeftPressOut}
        style={({ pressed }) => [
          styles.button,
          styles.leftButton,
          pressed && styles.buttonPressed,
        ]}
        accessibilityRole="button"
        accessibilityLabel="Left click"
      >
        <Text style={styles.buttonLabel}>LEFT CLICK</Text>
      </Pressable>

      <View style={styles.divider} />

      <Pressable
        disabled={disabled}
        onPress={handleRightPress}
        style={({ pressed }) => [
          styles.button,
          styles.rightButton,
          pressed && styles.buttonPressed,
        ]}
        accessibilityRole="button"
        accessibilityLabel="Right click"
      >
        <Text style={styles.buttonLabel}>RIGHT CLICK</Text>
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flexDirection: 'row',
    height: 88,
    borderTopWidth: 1,
    borderTopColor: colors.border,
    backgroundColor: colors.surface,
  },
  button: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: colors.button,
  },
  leftButton: {
    borderBottomLeftRadius: radii.lg,
  },
  rightButton: {
    borderBottomRightRadius: radii.lg,
  },
  buttonPressed: {
    backgroundColor: colors.buttonPressed,
  },
  buttonLabel: {
    color: colors.textSecondary,
    fontSize: 13,
    fontWeight: '700',
    letterSpacing: 1.2,
  },
  divider: {
    width: 1,
    backgroundColor: colors.border,
  },
});
