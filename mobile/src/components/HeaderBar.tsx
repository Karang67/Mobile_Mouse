import { Image, Pressable, StyleSheet, Text, View } from 'react-native';

import { colors, radii, spacing } from '../theme/colors';
import type { ConnectionStatus } from '../types/mouse';

interface ConnectionStatusBadgeProps {
  status: ConnectionStatus;
  latencyMs?: number | null;
}

const STATUS_CONFIG: Record<
  ConnectionStatus,
  { label: string; color: string; dot: string }
> = {
  connected: {
    label: 'Connected',
    color: colors.success,
    dot: '🟢',
  },
  disconnected: {
    label: 'Disconnected',
    color: colors.danger,
    dot: '🔴',
  },
  connecting: {
    label: 'Connecting',
    color: colors.warning,
    dot: '🟡',
  },
  reconnecting: {
    label: 'Reconnecting',
    color: colors.warning,
    dot: '🟡',
  },
};

export function ConnectionStatusBadge({
  status,
  latencyMs,
}: ConnectionStatusBadgeProps) {
  const config = STATUS_CONFIG[status];

  return (
    <View style={styles.container}>
      <Text style={styles.dot}>{config.dot}</Text>
      <Text style={[styles.label, { color: config.color }]}>{config.label}</Text>
      {status === 'connected' && latencyMs != null && (
        <Text style={styles.latency}>{latencyMs} ms</Text>
      )}
    </View>
  );
}

interface HeaderBarProps {
  status: ConnectionStatus;
  latencyMs?: number | null;
  onSettingsPress: () => void;
}

export function HeaderBar({
  status,
  latencyMs,
  onSettingsPress,
}: HeaderBarProps) {
  return (
    <View style={styles.header}>
      <View style={styles.leftGroup}>
        <View style={styles.logoBadge}>
          <Image
            source={require('../../assets/logo.png')}
            style={styles.logoImage}
            resizeMode="cover"
          />
        </View>
        <Text style={styles.brandTitle}>Touchpad</Text>
      </View>

      <View style={styles.rightGroup}>
        <ConnectionStatusBadge status={status} latencyMs={latencyMs} />
        <Pressable
          onPress={onSettingsPress}
          style={({ pressed }) => [styles.settingsButton, pressed && styles.pressed]}
          hitSlop={12}
          accessibilityRole="button"
          accessibilityLabel="Open settings"
        >
          <Text style={styles.settingsIcon}>⚙</Text>
        </Pressable>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: spacing.lg,
    paddingVertical: spacing.md,
    borderBottomWidth: StyleSheet.hairlineWidth,
    borderBottomColor: colors.borderSubtle,
  },
  leftGroup: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  logoBadge: {
    width: 28,
    height: 28,
    borderRadius: 7,
    overflow: 'hidden',
    borderWidth: 1,
    borderColor: 'rgba(56, 189, 248, 0.4)',
    backgroundColor: '#0A0A0B',
  },
  logoImage: {
    width: '100%',
    height: '100%',
  },
  brandTitle: {
    fontSize: 16,
    fontWeight: '700',
    color: colors.textPrimary,
    letterSpacing: -0.2,
  },
  rightGroup: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  container: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  dot: {
    fontSize: 10,
  },
  label: {
    fontSize: 14,
    fontWeight: '600',
  },
  latency: {
    fontSize: 12,
    color: colors.textMuted,
    marginLeft: spacing.xs,
  },
  settingsButton: {
    width: 36,
    height: 36,
    borderRadius: radii.sm,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: colors.surfaceElevated,
    borderWidth: 1,
    borderColor: colors.border,
  },
  settingsIcon: {
    fontSize: 18,
    color: colors.textSecondary,
  },
  pressed: {
    opacity: 0.7,
  },
});
