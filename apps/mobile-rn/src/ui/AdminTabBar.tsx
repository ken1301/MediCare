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

export type AdminTab = 'dashboard' | 'users' | 'ekyc' | 'moderation';

const tabs = [
  { id: 'dashboard', label: 'Tổng quan', shortLabel: 'Tổng', icon: 'chart' },
  { id: 'users', label: 'Người dùng', shortLabel: 'Người', icon: 'family' },
  { id: 'ekyc', label: 'Bác sĩ', shortLabel: 'Bác sĩ', icon: 'shield' },
  { id: 'moderation', label: 'Báo cáo', shortLabel: 'Báo cáo', icon: 'flag' },
] as const;

export function AdminTabBar({
  colors,
  selected,
  onSelect,
}: {
  colors: MediCareColors;
  selected: AdminTab | null;
  onSelect: (tab: AdminTab) => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compact = width < 350 || fontScale >= 1.3;
  return (
    <View style={[styles.bar, { backgroundColor: colors.primaryStrong }]}>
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
            style={({ pressed }) => [styles.tab, pressed && styles.pressed]}
          >
            <View style={[styles.iconWell, active && styles.activeIconWell]}>
              <Glyph name={tab.icon} color={foreground} size={22} />
            </View>
            <Text
              numberOfLines={2}
              style={[
                styles.label,
                { color: foreground, lineHeight: 16 * fontScale },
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
  tab: {
    minHeight: 64,
    flex: 1,
    minWidth: 0,
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xxs,
  },
  iconWell: {
    width: 48,
    height: 30,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  activeIconWell: { backgroundColor: 'rgba(255,255,255,0.18)' },
  label: {
    ...typography.overline,
    fontSize: 11,
    lineHeight: 16,
    width: '100%',
    flexShrink: 1,
    textAlign: 'center',
  },
  pressed: { opacity: 0.75 },
});
