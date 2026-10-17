import { useRouter } from 'expo-router';
import { useEffect } from 'react';
import { StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { ClickLockButton } from '../src/components/ClickLockButton';
import { HeaderBar } from '../src/components/HeaderBar';
import { MouseButtons } from '../src/components/MouseButtons';
import { ScrollWheel } from '../src/components/ScrollWheel';
import { TouchpadArea } from '../src/components/TouchpadArea';
import { useConnectionStore } from '../src/store/connectionStore';
import { colors } from '../src/theme/colors';

export default function TouchpadScreen() {
  const router = useRouter();
  const status = useConnectionStore((s) => s.status);
  const latencyMs = useConnectionStore((s) => s.latencyMs);
  const setStatus = useConnectionStore((s) => s.setStatus);
  const setConnectionInfo = useConnectionStore((s) => s.setConnectionInfo);

  // Simulated connection for UI development — replaced in Phase 5–6.
  useEffect(() => {
    setStatus('connected');
    setConnectionInfo({
      connectionType: 'wifi',
      latencyMs: 12,
      computerName: 'Demo-PC',
    });
  }, [setConnectionInfo, setStatus]);

  return (
    <SafeAreaView style={styles.safeArea} edges={['top', 'left', 'right']}>
      <View style={styles.container}>
        <HeaderBar
          status={status}
          latencyMs={latencyMs}
          onSettingsPress={() => router.push('/settings')}
        />

        <View style={styles.touchpadSection}>
          <TouchpadArea />
          <ScrollWheel />
        </View>

        <ClickLockButton />
        <MouseButtons disabled={status === 'disconnected'} />
      </View>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
    backgroundColor: colors.background,
  },
  container: {
    flex: 1,
    backgroundColor: colors.background,
  },
  touchpadSection: {
    flex: 1,
    position: 'relative',
  },
});
