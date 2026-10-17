import { Pressable, StyleSheet, Text } from 'react-native';

import { useConnectionStore } from '../store/connectionStore';
import { useSettingsStore } from '../store/settingsStore';
import { useHaptics } from '../hooks/useHaptics';
import { colors, radii, spacing } from '../theme/colors';

export function ClickLockButton() {
  const clickLockFeatureEnabled = useSettingsStore((s) => s.clickLockFeatureEnabled);
  const clickLockActive = useConnectionStore((s) => s.clickLockActive);
  const toggleClickLock = useConnectionStore((s) => s.toggleClickLock);
  const { selectionFeedback } = useHaptics();

  if (!clickLockFeatureEnabled) {
    return null;
  }

  const handlePress = () => {
    selectionFeedback();
    toggleClickLock();
  };

  return (
    <Pressable
      onPress={handlePress}
      style={({ pressed }) => [
        styles.button,
        clickLockActive && styles.buttonActive,
        pressed && styles.buttonPressed,
      ]}
      accessibilityRole="button"
      accessibilityState={{ selected: clickLockActive }}
      accessibilityLabel={clickLockActive ? 'Click and lock on' : 'Click and lock off'}
    >
      <Text style={[styles.icon, clickLockActive && styles.iconActive]}>🔒</Text>
      <Text style={[styles.label, clickLockActive && styles.labelActive]}>
        {clickLockActive ? 'Click & Lock ON' : 'Click & Lock'}
      </Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  button: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.sm,
    marginHorizontal: spacing.md,
    marginBottom: spacing.sm,
    paddingVertical: spacing.sm,
    paddingHorizontal: spacing.lg,
    borderRadius: radii.md,
    borderWidth: 1,
    borderColor: colors.border,
    backgroundColor: colors.surfaceElevated,
  },
  buttonActive: {
    backgroundColor: colors.clickLockActive,
    borderColor: colors.clickLockBorder,
  },
  buttonPressed: {
    opacity: 0.85,
  },
  icon: {
    fontSize: 14,
  },
  iconActive: {
    fontSize: 15,
  },
  label: {
    color: colors.textSecondary,
    fontSize: 13,
    fontWeight: '600',
  },
  labelActive: {
    color: colors.textPrimary,
  },
});
