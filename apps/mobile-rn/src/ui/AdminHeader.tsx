import React from 'react';
import {
  ActivityIndicator,
  Image,
  Pressable,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import { spacing, typography, type MediCareColors } from '../theme/tokens';
import { Glyph } from './Glyph';

export function AdminHeader({
  colors,
  onOpenGroups,
  onLogout,
  isLoggingOut = false,
}: {
  colors: MediCareColors;
  onOpenGroups: () => void;
  onLogout: () => void;
  isLoggingOut?: boolean;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compact = width < 350 || fontScale >= 1.3;
  return (
    <View style={[styles.bar, { backgroundColor: colors.primaryStrong }]}>
      <Image
        source={require('../assets/medicare_logo_house.png')}
        style={styles.logo}
      />
      <View style={styles.copy}>
        <Text
          style={[
            styles.title,
            { color: colors.onPrimary, lineHeight: 23 * fontScale },
          ]}
        >
          MediCare
        </Text>
        <Text
          numberOfLines={1}
          style={[styles.subtitle, { lineHeight: 14 * fontScale }]}
        >
          {compact ? 'QUẢN TRỊ' : 'QUẢN TRỊ HỆ THỐNG'}
        </Text>
      </View>
      <Pressable
        accessibilityLabel="Quản lý hội nhóm"
        accessibilityRole="button"
        onPress={onOpenGroups}
        style={styles.action}
      >
        <Glyph name="community" color={colors.onPrimary} size={22} />
      </Pressable>
      <Pressable
        accessibilityLabel="Đăng xuất quản trị"
        accessibilityRole="button"
        accessibilityState={{ disabled: isLoggingOut }}
        disabled={isLoggingOut}
        onPress={onLogout}
        style={styles.action}
      >
        {isLoggingOut ? (
          <ActivityIndicator color={colors.onPrimary} size="small" />
        ) : (
          <Glyph name="logout" color={colors.onPrimary} size={22} />
        )}
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  bar: {
    minHeight: 68,
    paddingHorizontal: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
  },
  logo: { width: 30, height: 30 },
  copy: { flex: 1, minWidth: 0 },
  title: {
    ...typography.title,
    fontSize: 19,
    lineHeight: 23,
    flexShrink: 1,
  },
  subtitle: {
    ...typography.overline,
    color: '#C7E3F7',
    fontSize: 10,
    lineHeight: 14,
  },
  action: {
    width: 48,
    height: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
