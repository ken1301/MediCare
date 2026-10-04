import React from 'react';
import { ActivityIndicator, Image, StyleSheet, Text, View } from 'react-native';
import type { MediCareColors } from '../theme/tokens';
import { spacing, typography } from '../theme/tokens';

const houseLogo = require('../assets/medicare_logo_house.png');

export function SplashScreen({ colors }: { colors: MediCareColors }) {
  return (
    <View style={[styles.root, { backgroundColor: colors.surface }]}>
      <View accessible accessibilityLabel="MediCare" style={styles.brand}>
        <Image
          accessible={false}
          source={houseLogo}
          resizeMode="contain"
          style={styles.logo}
        />
        <Text style={[styles.wordmark, { color: colors.primary }]}>
          MediCare
        </Text>
      </View>
      <ActivityIndicator
        accessibilityLabel="Đang tải MediCare"
        color={colors.primary}
        size="small"
        style={styles.loader}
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
  brand: { alignItems: 'center' },
  logo: { height: 104, width: 104 },
  wordmark: {
    ...typography.title,
    fontSize: 26,
    lineHeight: 34,
    marginTop: spacing.xs,
  },
  loader: { marginTop: spacing.xxl },
  status: { ...typography.body, marginTop: spacing.sm, textAlign: 'center' },
});
