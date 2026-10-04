import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { Glyph } from '../ui/Glyph';
import { MediCareColors, radius } from '../theme/tokens';

export type MainTab = 'home' | 'family' | 'community' | 'messages' | 'profile';

const tabs: Array<{
  key: MainTab;
  label: string;
  glyph: Parameters<typeof Glyph>[0]['name'];
}> = [
  { key: 'home', label: 'Trang chủ', glyph: 'home' },
  { key: 'family', label: 'Gia đình', glyph: 'family' },
  { key: 'community', label: 'Cộng đồng', glyph: 'community' },
  { key: 'messages', label: 'Tin nhắn', glyph: 'messages' },
  { key: 'profile', label: 'Tôi', glyph: 'profile' },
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
              numberOfLines={2}
              style={[
                styles.label,
                { color: selected ? colors.primary : colors.textMuted },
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
    minHeight: 48,
    textAlign: 'center',
    textAlignVertical: 'top',
    width: '100%',
  },
  pressed: {
    opacity: 0.78,
  },
});
