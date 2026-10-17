import type { ReactNode } from 'react';
import { StyleSheet, Text, View } from 'react-native';

import { colors, spacing } from '../theme/colors';

interface SettingSliderProps {
  label: string;
  value: number;
  minLabel: string;
  maxLabel: string;
  onDecrease: () => void;
  onIncrease: () => void;
  formatValue?: (value: number) => string;
}

export function SettingSlider({
  label,
  value,
  minLabel,
  maxLabel,
  onDecrease,
  onIncrease,
  formatValue = (v) => `${Math.round(v * 100)}%`,
}: SettingSliderProps) {
  const clamped = Math.max(0, Math.min(1, value));
  const fillWidth = `${clamped * 100}%` as `${number}%`;
  const thumbLeft = `${clamped * 100}%` as `${number}%`;

  return (
    <View style={styles.container}>
      <View style={styles.header}>
        <Text style={styles.label}>{label}</Text>
        <Text style={styles.value}>{formatValue(clamped)}</Text>
      </View>
      <View style={styles.track}>
        <View style={[styles.fill, { width: fillWidth }]} />
        <View style={[styles.thumb, { left: thumbLeft }]} />
      </View>
      <View style={styles.footer}>
        <Text style={styles.footerLabel} onPress={onDecrease}>
          {minLabel}
        </Text>
        <Text style={styles.footerLabel} onPress={onIncrease}>
          {maxLabel}
        </Text>
      </View>
    </View>
  );
}

interface SettingToggleProps {
  label: string;
  description?: string;
  value: boolean;
  onToggle: () => void;
}

export function SettingToggle({
  label,
  description,
  value,
  onToggle,
}: SettingToggleProps) {
  return (
    <View style={styles.toggleRow}>
      <View style={styles.toggleText}>
        <Text style={styles.label}>{label}</Text>
        {description ? <Text style={styles.description}>{description}</Text> : null}
      </View>
      <Text style={styles.toggleControl} onPress={onToggle}>
        {value ? 'ON' : 'OFF'}
      </Text>
    </View>
  );
}

interface SettingSectionProps {
  title: string;
  children: ReactNode;
}

export function SettingSection({ title, children }: SettingSectionProps) {
  return (
    <View style={styles.section}>
      <Text style={styles.sectionTitle}>{title}</Text>
      <View style={styles.sectionBody}>{children}</View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    marginBottom: spacing.lg,
  },
  header: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    marginBottom: spacing.sm,
  },
  label: {
    color: colors.textPrimary,
    fontSize: 15,
    fontWeight: '600',
  },
  value: {
    color: colors.textMuted,
    fontSize: 13,
  },
  track: {
    height: 6,
    borderRadius: 3,
    backgroundColor: colors.surfaceElevated,
    overflow: 'visible',
    position: 'relative',
  },
  fill: {
    position: 'absolute',
    left: 0,
    top: 0,
    bottom: 0,
    backgroundColor: colors.accent,
    borderRadius: 3,
  },
  thumb: {
    position: 'absolute',
    top: -5,
    width: 16,
    height: 16,
    marginLeft: -8,
    borderRadius: 8,
    backgroundColor: colors.textPrimary,
    borderWidth: 2,
    borderColor: colors.accent,
  },
  footer: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    marginTop: spacing.sm,
  },
  footerLabel: {
    color: colors.textMuted,
    fontSize: 12,
  },
  toggleRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingVertical: spacing.md,
    borderBottomWidth: StyleSheet.hairlineWidth,
    borderBottomColor: colors.borderSubtle,
  },
  toggleText: {
    flex: 1,
    paddingRight: spacing.lg,
  },
  description: {
    color: colors.textMuted,
    fontSize: 12,
    marginTop: 2,
  },
  toggleControl: {
    color: colors.accent,
    fontSize: 14,
    fontWeight: '700',
    minWidth: 36,
    textAlign: 'right',
  },
  section: {
    marginBottom: spacing.xxl,
  },
  sectionTitle: {
    color: colors.textSecondary,
    fontSize: 12,
    fontWeight: '700',
    letterSpacing: 1,
    textTransform: 'uppercase',
    marginBottom: spacing.md,
  },
  sectionBody: {
    backgroundColor: colors.surface,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: colors.border,
    paddingHorizontal: spacing.lg,
  },
});
