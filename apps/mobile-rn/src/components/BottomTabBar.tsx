import React from 'react';
import {
  Pressable,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import { Glyph } from '../ui/Glyph';
import { fonts, MediCareColors, radius } from '../theme/tokens';

export type MainTab =
  | 'home'
  | 'family'
  | 'community'
  | 'messages'
  | 'schedule'
  | 'profile';

type TabSpec = {
  key: MainTab;
  label: string;
  compactLabel: string;
  glyph: Parameters<typeof Glyph>[0]['name'];
};

const patientTabs: TabSpec[] = [
  {
    key: 'home',
    label: 'Trang chủ',
    compactLabel: 'Trang\nchủ',
    glyph: 'home',
  },
  {
    key: 'family',
    label: 'Sức khỏe',
    compactLabel: 'Sức\nkhỏe',
    glyph: 'heartOutline',
  },
  {
    key: 'messages',
    label: 'Tư vấn',
    compactLabel: 'Tư\nvấn',
    glyph: 'calendar',
  },
  {
    key: 'community',
    label: 'Cộng đồng',
    compactLabel: 'Cộng\nđồng',
    glyph: 'community',
  },
  {
    key: 'profile',
    label: 'Tài khoản',
    compactLabel: 'Tài\nkhoản',
    glyph: 'profile',
  },
];

/**
 * Doctors work from their queue. They have no family health tab, but keep
 * the community tab to write articles and propose groups.
 */
const doctorTabs: TabSpec[] = [
  { key: 'home', label: 'Hàng đợi', compactLabel: 'Hàng\nđợi', glyph: 'list' },
  {
    key: 'schedule',
    label: 'Lịch làm việc',
    compactLabel: 'Lịch\nlàm việc',
    glyph: 'calendar',
  },
  {
    key: 'messages',
    label: 'Tư vấn',
    compactLabel: 'Tư\nvấn',
    glyph: 'messages',
  },
  {
    key: 'community',
    label: 'Cộng đồng',
    compactLabel: 'Cộng\nđồng',
    glyph: 'community',
  },
  {
    key: 'profile',
    label: 'Tài khoản',
    compactLabel: 'Tài\nkhoản',
    glyph: 'profile',
  },
];

export function tabsForRole(role?: string): MainTab[] {
  return (role === 'DOCTOR' ? doctorTabs : patientTabs).map(tab => tab.key);
}

export function BottomTabBar({
  activeTab,
  brandBackground = false,
  colors,
  role,
  onSelect,
}: {
  activeTab: MainTab;
  brandBackground?: boolean;
  colors: MediCareColors;
  role?: string;
  onSelect: (tab: MainTab) => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compactLabels = width < 390 || fontScale >= 1.3;
  const background = brandBackground ? colors.primaryStrong : colors.surface;
  const selectedColor = brandBackground ? colors.onPrimary : colors.primary;
  const inactiveColor = brandBackground ? '#C7E3F7' : colors.textMuted;
  const indicatorColor = brandBackground
    ? 'rgba(255,255,255,0.18)'
    : colors.primarySoft;

  return (
    <View
      style={[
        styles.bar,
        {
          backgroundColor: background,
          borderTopColor: brandBackground ? background : colors.border,
        },
      ]}
    >
      {(role === 'DOCTOR' ? doctorTabs : patientTabs).map(tab => {
        const selected = tab.key === activeTab;
        const foreground = selected ? selectedColor : inactiveColor;
        return (
          <Pressable
            key={tab.key}
            accessibilityRole="tab"
            accessibilityState={{ selected }}
            accessibilityLabel={tab.label}
            onPress={() => onSelect(tab.key)}
            style={({ pressed }) => [
              styles.item,
              compactLabels && styles.compactItem,
              pressed && styles.pressed,
            ]}
          >
            {/* Android drops a view with no background and loses its rounded corners
                when the background comes back; keep the view. */}
            <View
              collapsable={false}
              style={[
                styles.iconIndicator,
                selected && { backgroundColor: indicatorColor },
              ]}
            >
              <Glyph name={tab.glyph} color={foreground} size={24} />
            </View>
            <Text
              style={[
                styles.label,
                selected && styles.labelSelected,
                { color: foreground },
              ]}
            >
              {compactLabels ? tab.compactLabel : tab.label}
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
    minHeight: 72,
    paddingHorizontal: 4,
    paddingTop: 5,
    paddingBottom: 4,
    borderTopWidth: 1,
  },
  item: {
    flex: 1,
    minHeight: 62,
    alignItems: 'center',
    justifyContent: 'center',
  },
  compactItem: { justifyContent: 'flex-start', paddingTop: 4 },
  iconIndicator: {
    width: 56,
    height: 32,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  label: {
    fontFamily: fonts.medium,
    fontSize: 12,
    lineHeight: 16,
    fontWeight: '500',
    marginTop: 4,
    textAlign: 'center',
    width: '100%',
  },
  labelSelected: { fontFamily: fonts.semibold, fontWeight: '600' },
  pressed: {
    opacity: 0.78,
  },
});
