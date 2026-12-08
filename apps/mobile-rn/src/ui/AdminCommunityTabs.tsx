import React from 'react';
import {
  Pressable,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import {
  fonts,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export type AdminCommunitySection = 'moderation' | 'groups' | 'articles';

export const adminCommunitySections: readonly {
  id: AdminCommunitySection;
  label: string;
}[] = [
  { id: 'moderation', label: 'Báo cáo' },
  { id: 'groups', label: 'Hội nhóm' },
  { id: 'articles', label: 'Cẩm nang' },
];

export function isAdminCommunitySection(
  value: string | null,
): value is AdminCommunitySection {
  return adminCommunitySections.some(section => section.id === value);
}

/**
 * Switches between the three content tools that share the admin "Cộng đồng" tab:
 * reported posts, group requests and health articles.
 */
export function AdminCommunityTabs({
  colors,
  selected,
  onSelect,
}: {
  colors: MediCareColors;
  selected: AdminCommunitySection;
  onSelect: (section: AdminCommunitySection) => void;
}) {
  const { fontScale } = useWindowDimensions();
  return (
    <View
      accessibilityRole="tablist"
      style={[
        styles.bar,
        { backgroundColor: colors.surface, borderBottomColor: colors.border },
      ]}
    >
      {adminCommunitySections.map(section => {
        const active = selected === section.id;
        return (
          <Pressable
            key={section.id}
            accessibilityLabel={`Cộng đồng: ${section.label}`}
            accessibilityRole="tab"
            accessibilityState={{ selected: active }}
            onPress={() => onSelect(section.id)}
            style={({ pressed }) => [styles.tab, pressed && styles.pressed]}
          >
            <View style={styles.labelArea}>
              <Text
                numberOfLines={2}
                style={[
                  styles.label,
                  active && styles.labelActive,
                  {
                    color: active ? colors.primary : colors.textSecondary,
                    lineHeight: 20 * fontScale,
                  },
                ]}
              >
                {section.label}
              </Text>
            </View>
            <View
              style={[
                styles.indicator,
                { backgroundColor: colors.primary },
                !active && styles.hiddenIndicator,
              ]}
            />
          </Pressable>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  bar: {
    flexDirection: 'row',
    borderBottomWidth: 1,
  },
  tab: {
    flex: 1,
    minWidth: 0,
    minHeight: 48,
    alignItems: 'stretch',
    paddingHorizontal: spacing.xxs,
  },
  labelArea: { flexGrow: 1, alignItems: 'center', justifyContent: 'center' },
  label: {
    ...typography.label,
    textAlign: 'center',
    paddingTop: spacing.sm,
    paddingBottom: spacing.xs,
  },
  labelActive: { fontFamily: fonts.semibold, fontWeight: '600' },
  indicator: { height: 3, alignSelf: 'stretch' },
  hiddenIndicator: { backgroundColor: 'transparent' },
  pressed: { opacity: 0.75 },
});
