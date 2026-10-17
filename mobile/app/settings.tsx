import { useRouter } from 'expo-router';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import {
  SettingSection,
  SettingSlider,
  SettingToggle,
} from '../src/components/SettingControls';
import { useConnectionStore } from '../src/store/connectionStore';
import { useSettingsStore } from '../src/store/settingsStore';
import { colors, spacing } from '../src/theme/colors';

export default function SettingsScreen() {
  const router = useRouter();
  const settings = useSettingsStore();
  const updateSettings = useSettingsStore((s) => s.updateSettings);
  const resetSettings = useSettingsStore((s) => s.resetSettings);

  const status = useConnectionStore((s) => s.status);
  const connectionType = useConnectionStore((s) => s.connectionType);
  const latencyMs = useConnectionStore((s) => s.latencyMs);
  const computerName = useConnectionStore((s) => s.computerName);

  const bump = (key: keyof typeof settings, delta: number, min = 0, max = 1) => {
    const current = settings[key];
    if (typeof current !== 'number') {
      return;
    }
    updateSettings({ [key]: Math.max(min, Math.min(max, current + delta)) });
  };

  return (
    <SafeAreaView style={styles.safeArea} edges={['top', 'left', 'right', 'bottom']}>
      <View style={styles.header}>
        <Pressable onPress={() => router.back()} hitSlop={12}>
          <Text style={styles.back}>← Back</Text>
        </Pressable>
        <Text style={styles.title}>Settings</Text>
        <View style={styles.headerSpacer} />
      </View>

      <ScrollView
        style={styles.scroll}
        contentContainerStyle={styles.scrollContent}
        showsVerticalScrollIndicator={false}
      >
        <SettingSection title="Connection">
          <View style={styles.connectionCard}>
            <Text style={styles.connectionStatus}>
              {status === 'connected' ? '🟢 Connected' : '🔴 Disconnected'}
            </Text>
            {computerName ? (
              <Text style={styles.connectionDetail}>Computer: {computerName}</Text>
            ) : null}
            <Text style={styles.connectionDetail}>
              Connection Type: {connectionType?.toUpperCase() ?? '—'}
            </Text>
            {latencyMs != null ? (
              <Text style={styles.connectionDetail}>Latency: {latencyMs} ms</Text>
            ) : null}
          </View>
        </SettingSection>

        <SettingSection title="Cursor">
          <SettingSlider
            label="Cursor Sensitivity"
            value={settings.cursorSensitivity}
            minLabel="Low"
            maxLabel="High"
            onDecrease={() => bump('cursorSensitivity', -0.05)}
            onIncrease={() => bump('cursorSensitivity', 0.05)}
          />
          <SettingSlider
            label="Pointer Acceleration"
            value={settings.pointerAcceleration}
            minLabel="Off"
            maxLabel="High"
            onDecrease={() => bump('pointerAcceleration', -0.05)}
            onIncrease={() => bump('pointerAcceleration', 0.05)}
          />
          <SettingSlider
            label="Maximum Cursor Speed"
            value={settings.maxCursorSpeed / 80}
            minLabel="Slow"
            maxLabel="Fast"
            formatValue={(v) => `${Math.round(v * 80)} px`}
            onDecrease={() =>
              updateSettings({
                maxCursorSpeed: Math.max(10, settings.maxCursorSpeed - 5),
              })
            }
            onIncrease={() =>
              updateSettings({
                maxCursorSpeed: Math.min(80, settings.maxCursorSpeed + 5),
              })
            }
          />
        </SettingSection>

        <SettingSection title="Scroll">
          <SettingSlider
            label="Scroll Speed"
            value={settings.scrollSpeed}
            minLabel="Slow"
            maxLabel="Fast"
            onDecrease={() => bump('scrollSpeed', -0.05)}
            onIncrease={() => bump('scrollSpeed', 0.05)}
          />
          <SettingToggle
            label="Natural Scrolling"
            value={settings.naturalScrolling}
            onToggle={() =>
              updateSettings({ naturalScrolling: !settings.naturalScrolling })
            }
          />
          <SettingToggle
            label="Horizontal Scrolling"
            value={settings.horizontalScrolling}
            onToggle={() =>
              updateSettings({ horizontalScrolling: !settings.horizontalScrolling })
            }
          />
          <SettingToggle
            label="Virtual Scroll Wheel"
            value={settings.scrollWheelEnabled}
            onToggle={() =>
              updateSettings({ scrollWheelEnabled: !settings.scrollWheelEnabled })
            }
          />
        </SettingSection>

        <SettingSection title="Haptics">
          <SettingToggle
            label="Enable Vibration"
            value={settings.hapticsEnabled}
            onToggle={() =>
              updateSettings({ hapticsEnabled: !settings.hapticsEnabled })
            }
          />
          <SettingToggle
            label="Click Intensity: Light"
            value={settings.clickVibrationIntensity === 'light'}
            onToggle={() => updateSettings({ clickVibrationIntensity: 'light' })}
          />
          <SettingToggle
            label="Click Intensity: Medium"
            value={settings.clickVibrationIntensity === 'medium'}
            onToggle={() => updateSettings({ clickVibrationIntensity: 'medium' })}
          />
          <SettingToggle
            label="Click Intensity: Heavy"
            value={settings.clickVibrationIntensity === 'heavy'}
            onToggle={() => updateSettings({ clickVibrationIntensity: 'heavy' })}
          />
        </SettingSection>

        <SettingSection title="Gestures">
          <SettingToggle
            label="Two-Finger Scrolling"
            value={settings.twoFingerScrollEnabled}
            onToggle={() =>
              updateSettings({
                twoFingerScrollEnabled: !settings.twoFingerScrollEnabled,
              })
            }
          />
          <SettingToggle
            label="Double-Tap Drag"
            value={settings.doubleTapDragEnabled}
            onToggle={() =>
              updateSettings({
                doubleTapDragEnabled: !settings.doubleTapDragEnabled,
              })
            }
          />
          <SettingToggle
            label="Click & Lock"
            value={settings.clickLockFeatureEnabled}
            onToggle={() =>
              updateSettings({
                clickLockFeatureEnabled: !settings.clickLockFeatureEnabled,
              })
            }
          />
          <SettingSlider
            label="Double-Tap Timeout"
            value={settings.doubleTapTimeoutMs / 500}
            minLabel="Fast"
            maxLabel="Slow"
            formatValue={(v) => `${Math.round(v * 500)} ms`}
            onDecrease={() =>
              updateSettings({
                doubleTapTimeoutMs: Math.max(150, settings.doubleTapTimeoutMs - 25),
              })
            }
            onIncrease={() =>
              updateSettings({
                doubleTapTimeoutMs: Math.min(500, settings.doubleTapTimeoutMs + 25),
              })
            }
          />
        </SettingSection>

        <Pressable style={styles.resetButton} onPress={resetSettings}>
          <Text style={styles.resetText}>Reset to Defaults</Text>
        </Pressable>
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
    backgroundColor: colors.background,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: spacing.lg,
    paddingVertical: spacing.md,
    borderBottomWidth: StyleSheet.hairlineWidth,
    borderBottomColor: colors.borderSubtle,
  },
  back: {
    color: colors.accent,
    fontSize: 16,
    fontWeight: '600',
  },
  title: {
    color: colors.textPrimary,
    fontSize: 18,
    fontWeight: '700',
  },
  headerSpacer: {
    width: 48,
  },
  scroll: {
    flex: 1,
  },
  scrollContent: {
    padding: spacing.lg,
    paddingBottom: spacing.xxl * 2,
  },
  connectionCard: {
    paddingVertical: spacing.lg,
    gap: spacing.sm,
  },
  connectionStatus: {
    color: colors.textPrimary,
    fontSize: 16,
    fontWeight: '600',
  },
  connectionDetail: {
    color: colors.textSecondary,
    fontSize: 14,
  },
  resetButton: {
    alignItems: 'center',
    paddingVertical: spacing.lg,
    marginTop: spacing.md,
  },
  resetText: {
    color: colors.danger,
    fontSize: 15,
    fontWeight: '600',
  },
});
