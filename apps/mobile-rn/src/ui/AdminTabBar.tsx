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
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export type AdminTab = 'dashboard' | 'users' | 'ekyc' | 'moderation' | 'groups';

const tabs = [
  { id: 'dashboard', label: 'Tổng quan', shortLabel: 'Tổng', icon: 'chart' },
  { id: 'users', label: 'Người dùng', shortLabel: 'Người', icon: 'family' },
  { id: 'ekyc', label: 'Bác sĩ', shortLabel: 'Bác sĩ', icon: 'shield' },
  { id: 'moderation', label: 'Báo cáo', shortLabel: 'Báo cáo', icon: 'flag' },
  { id: 'groups', label: 'Hội nhóm', shortLabel: 'Nhóm', icon: 'community' },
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
        { backgroundColor: colors.primaryStrong },
      ]}
    >
      {tabs.map(tab => {
        const active = selected === tab.id;
        const foreground = active ? colors.onPrimary : '#C7E3F7';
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
                active && styles.activeIconWell,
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
    width: 48,
    height: 30,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  largeTextIconWell: { width: 24, height: 24 },
  activeIconWell: { backgroundColor: 'rgba(255,255,255,0.18)' },
  label: {
    ...typography.overline,
    fontSize: 11,
    lineHeight: 16,
    maxWidth: '100%',
    flexShrink: 1,
    textAlign: 'center',
  },
  pressed: { opacity: 0.75 },
});
