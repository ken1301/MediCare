import React from 'react';
import {
  ActivityIndicator,
  Image,
  StyleSheet,
  Text,
  View,
  useWindowDimensions,
} from 'react-native';
import type { MediCareColors } from '../theme/tokens';
import { spacing, typography } from '../theme/tokens';

const houseLogo = require('../assets/medicare_logo_house.png');

export function SplashScreen({ colors }: { colors: MediCareColors }) {
  const { height, fontScale } = useWindowDimensions();
  const isCompact = height < 560 || fontScale >= 1.3;

  return (
    <View
      style={[
        styles.root,
        isCompact && styles.compactRoot,
        { backgroundColor: colors.surface },
      ]}
    >
      <View accessible accessibilityLabel="MediCare" style={styles.brand}>
        <Image
          accessible={false}
          source={houseLogo}
          resizeMode="contain"
          style={[styles.logo, isCompact && styles.compactLogo]}
        />
        <Text style={[styles.wordmark, { color: colors.primary }]}>
          MediCare
        </Text>
      </View>
      <ActivityIndicator
        accessibilityLabel="Đang tải MediCare"
        color={colors.primary}
        size="small"
        style={[styles.loader, isCompact && styles.compactLoader]}
      />
      <Text style={[styles.status, { color: colors.textSecondary }]}>
        Đang chuẩn bị MediCare…
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  root: {
    alignItems: 'center',
    flex: 1,
    justifyContent: 'center',
    padding: spacing.xl,
  },
  compactRoot: { paddingHorizontal: spacing.md, paddingVertical: spacing.xs },
  brand: { alignItems: 'center' },
  logo: { height: 104, width: 104 },
  compactLogo: { height: 80, width: 80 },
  wordmark: {
    ...typography.title,
    fontSize: 26,
    lineHeight: 34,
    marginTop: spacing.xs,
  },
  loader: { marginTop: spacing.xxl },
  compactLoader: { marginTop: spacing.lg },
  status: { ...typography.body, marginTop: spacing.sm, textAlign: 'center' },
});
