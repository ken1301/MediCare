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

export type AdminTab =
  | 'dashboard'
  | 'users'
  | 'ekyc'
  | 'moderation'
  | 'groups'
  | 'articles';

const tabs = [
  { id: 'dashboard', label: 'Tổng quan', shortLabel: 'Tổng', icon: 'chart' },
  { id: 'users', label: 'Người dùng', shortLabel: 'Người', icon: 'family' },
  { id: 'ekyc', label: 'Bác sĩ', shortLabel: 'Bác sĩ', icon: 'shield' },
  { id: 'moderation', label: 'Kiểm duyệt', shortLabel: 'Duyệt', icon: 'flag' },
  { id: 'groups', label: 'Hội nhóm', shortLabel: 'Nhóm', icon: 'community' },
  { id: 'articles', label: 'Cẩm nang', shortLabel: 'Cẩm nang', icon: 'book' },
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
  const compact = width < 350 || fontScale >= 1.3;
  const largeText = fontScale >= 1.8;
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
            <View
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
              {compact ? tab.shortLabel : tab.label}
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
    flexWrap: 'wrap',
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
    flexBasis: '30%',
    minHeight: 48,
    flexDirection: 'row',
    gap: spacing.xxs,
    paddingHorizontal: spacing.xxs,
  },
  largeTextLabel: { flex: 1, minWidth: 0, maxWidth: '100%' },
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
    fontSize: 11,
    lineHeight: 16,
    maxWidth: '100%',
    flexShrink: 1,
    textAlign: 'center',
  },
  labelActive: { fontFamily: fonts.semibold, fontWeight: '600' },
  pressed: { opacity: 0.75 },
});
