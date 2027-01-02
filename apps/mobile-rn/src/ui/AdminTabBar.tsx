import React from 'react';
import {
  Pressable,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import { Glyph } from './Glyph';
import {
  fonts,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export type AdminTab = 'dashboard' | 'users' | 'ekyc' | 'community';

const tabs = [
  { id: 'dashboard', label: 'Tổng quan', icon: 'chart' },
  { id: 'users', label: 'Người dùng', icon: 'family' },
  { id: 'ekyc', label: 'Bác sĩ', icon: 'shield' },
  { id: 'community', label: 'Cộng đồng', icon: 'community' },
] as const;

export function AdminTabBar({
  colors,
  selected,
  onSelect,
}: {
  colors: MediCareColors;
  selected: AdminTab;
  onSelect: (tab: AdminTab) => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  // Four tabs stay on one row even at 200% text; large text only shrinks the
  // icon so the bar does not eat the screen.
  const largeText = fontScale >= 1.8 || width < 320;
  return (
    <View
      style={[
        styles.bar,
        largeText && styles.largeTextBar,
        { backgroundColor: colors.surface, borderTopColor: colors.border },
      ]}
    >
      {tabs.map(tab => {
        const active = selected === tab.id;
        const foreground = active ? colors.primary : colors.textMuted;
        return (
          <Pressable
            key={tab.id}
            accessibilityLabel={`Quản trị: ${tab.label}`}
            accessibilityRole="tab"
            accessibilityState={{ selected: active }}
            onPress={() => onSelect(tab.id)}
            style={({ pressed }) => [
              styles.tab,
              largeText && styles.largeTextTab,
              pressed && styles.pressed,
            ]}
          >
            {/* Android drops a view with no background and loses its rounded corners
                when the background comes back; keep the view. */}
            <View
              collapsable={false}
              style={[
                styles.iconWell,
                largeText && styles.largeTextIconWell,
                active && { backgroundColor: colors.primarySoft },
              ]}
            >
              <Glyph
                name={tab.icon}
                color={foreground}
                size={largeText ? 18 : 22}
              />
            </View>
            <Text
              numberOfLines={2}
              style={[
                styles.label,
                active && styles.labelActive,
                largeText && styles.largeTextLabel,
                {
                  color: foreground,
                  lineHeight: (largeText ? 14 : 16) * fontScale,
                },
              ]}
            >
              {tab.label}
            </Text>
          </Pressable>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  bar: {
    flexDirection: 'row',
    paddingHorizontal: spacing.xs,
    paddingTop: spacing.xs,
    paddingBottom: spacing.xs,
    borderTopWidth: 1,
  },
  largeTextBar: {
    paddingTop: spacing.xxs,
    paddingBottom: spacing.xxs,
  },
  tab: {
    minHeight: 64,
    flex: 1,
    minWidth: 0,
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xxs,
  },
  largeTextTab: {
    minHeight: 56,
    gap: 0,
    paddingHorizontal: spacing.xxs,
  },
  largeTextLabel: { fontSize: 11 },
  iconWell: {
    width: 52,
    height: 28,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  largeTextIconWell: { width: 24, height: 24 },
  label: {
    ...typography.overline,
    fontSize: 12,
    lineHeight: 16,
    maxWidth: '100%',
    flexShrink: 1,
    textAlign: 'center',
  },
  labelActive: { fontFamily: fonts.semibold, fontWeight: '600' },
  pressed: { opacity: 0.75 },
});
