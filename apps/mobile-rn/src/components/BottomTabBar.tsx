import React from 'react';
import {
  Pressable,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import { Glyph } from '../ui/Glyph';
import { MediCareColors, radius } from '../theme/tokens';

export type MainTab = 'home' | 'family' | 'community' | 'messages' | 'profile';

const tabs: Array<{
  key: MainTab;
  label: string;
  shortLabel: string;
  smallestLabel: string;
  glyph: Parameters<typeof Glyph>[0]['name'];
}> = [
  {
    key: 'home',
    label: 'Trang chủ',
    shortLabel: 'Nhà',
    smallestLabel: 'Nhà',
    glyph: 'home',
  },
  {
    key: 'family',
    label: 'Gia đình',
    shortLabel: 'Gia',
    smallestLabel: 'Gia',
    glyph: 'family',
  },
  {
    key: 'community',
    label: 'Cộng đồng',
    shortLabel: 'Nhóm',
    smallestLabel: 'Hội',
    glyph: 'community',
  },
  {
    key: 'messages',
    label: 'Tin nhắn',
    shortLabel: 'Tin',
    smallestLabel: 'Tin',
    glyph: 'messages',
  },
  {
    key: 'profile',
    label: 'Tôi',
    shortLabel: 'Tôi',
    smallestLabel: 'Tôi',
    glyph: 'profile',
  },
];

export function BottomTabBar({
  activeTab,
  colors,
  onSelect,
}: {
  activeTab: MainTab;
  colors: MediCareColors;
  onSelect: (tab: MainTab) => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compactLabels = width < 390 || fontScale >= 1.3;
  return (
    <View
      style={[
        styles.bar,
        { backgroundColor: colors.surface, borderTopColor: colors.outline },
      ]}
    >
      {tabs.map(tab => {
        const selected = tab.key === activeTab;
        return (
          <Pressable
            key={tab.key}
            accessibilityRole="tab"
            accessibilityState={{ selected }}
            accessibilityLabel={tab.label}
            onPress={() => onSelect(tab.key)}
            style={({ pressed }) => [styles.item, pressed && styles.pressed]}
          >
            <View
              style={[
                styles.iconIndicator,
                selected && { backgroundColor: colors.primarySoft },
              ]}
            >
              <Glyph
                name={tab.glyph}
                color={selected ? colors.primary : colors.textMuted}
                size={24}
              />
            </View>
            <Text
              numberOfLines={1}
              style={[
                styles.label,
                { color: selected ? colors.primary : colors.textMuted },
              ]}
            >
              {fontScale >= 1.8
                ? tab.smallestLabel
                : compactLabels
                ? tab.shortLabel
                : tab.label}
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
    borderTopWidth: StyleSheet.hairlineWidth,
    borderTopLeftRadius: radius.lg,
    borderTopRightRadius: radius.lg,
  },
  item: {
    flex: 1,
    minHeight: 62,
    alignItems: 'center',
    justifyContent: 'center',
  },
  iconIndicator: {
    width: 58,
    height: 34,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  label: {
    fontSize: 12,
    lineHeight: 16,
    fontWeight: '600',
    marginTop: 4,
    textAlign: 'center',
    width: '100%',
  },
  pressed: {
    opacity: 0.78,
  },
});
