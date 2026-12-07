import React from 'react';
import {
  ActivityIndicator,
  Pressable,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import {
  fonts,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from './Glyph';

/**
 * Brand bar on every admin screen: "MediCare · Quản trị" above the page title,
 * logout on the right. Groups live in the tab bar, so no duplicate shortcut here.
 */
export function AdminHeader({
  colors,
  title = 'Tổng quan',
  onLogout,
  isLoggingOut = false,
}: {
  colors: MediCareColors;
  title?: string;
  /** Kept for callers that still pass it; groups are reached from the tab bar. */
  onOpenGroups?: () => void;
  onLogout: () => void;
  isLoggingOut?: boolean;
}) {
  const { fontScale } = useWindowDimensions();
  return (
    <View style={[styles.bar, { backgroundColor: colors.primary }]}>
      <View style={styles.mark}>
        <Glyph name="shield" color={colors.onPrimary} size={20} />
      </View>
      <View style={styles.copy}>
        <Text
          numberOfLines={1}
          style={[styles.eyebrow, { lineHeight: 16 * fontScale }]}
        >
          MediCare · Quản trị
        </Text>
        <Text
          accessibilityRole="header"
          numberOfLines={2}
          style={[
            styles.title,
            { color: colors.onPrimary, lineHeight: 24 * fontScale },
          ]}
        >
          {title}
        </Text>
      </View>
      <Pressable
        accessibilityLabel="Đăng xuất quản trị"
        accessibilityRole="button"
        accessibilityState={{ disabled: isLoggingOut }}
        disabled={isLoggingOut}
        onPress={onLogout}
        style={({ pressed }) => [styles.action, pressed && styles.pressed]}
      >
        {isLoggingOut ? (
          <ActivityIndicator color={colors.onPrimary} size="small" />
        ) : (
          <Glyph name="logout" color={colors.onPrimary} size={20} />
        )}
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  bar: {
    minHeight: 72,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  mark: {
    width: 40,
    height: 40,
    borderRadius: radius.sm,
    backgroundColor: 'rgba(255,255,255,0.16)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  copy: { flex: 1, minWidth: 0 },
  eyebrow: {
    fontFamily: fonts.medium,
    fontWeight: '500',
    fontSize: 12,
    lineHeight: 16,
    color: '#D7EAFF',
  },
  title: {
    ...typography.title,
    fontSize: 19,
    lineHeight: 24,
    flexShrink: 1,
  },
  action: {
    width: 44,
    height: 44,
    borderRadius: radius.sm,
    backgroundColor: 'rgba(255,255,255,0.16)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  pressed: { opacity: 0.75 },
});
