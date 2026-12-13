import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { spacing, typography, type MediCareColors } from '../theme/tokens';
import { Glyph } from '../ui/Glyph';

/** Shared white header for pushed screens: back, one title, optional subtitle. */
export function ScreenHeader({
  colors,
  title,
  subtitle,
  subtitleLines,
  onBack,
  right,
}: {
  colors: MediCareColors;
  title: string;
  subtitle?: string;
  subtitleLines?: number;
  onBack?: () => void;
  right?: React.ReactNode;
}) {
  return (
    <View
      style={[
        styles.root,
        { backgroundColor: colors.surface, borderBottomColor: colors.border },
      ]}
    >
      {onBack ? (
        <Pressable
          accessibilityLabel="Quay lại"
          accessibilityRole="button"
          onPress={onBack}
          style={styles.back}
        >
          <Glyph name="arrowLeft" color={colors.text} size={22} />
        </Pressable>
      ) : null}
      <View style={styles.copy}>
        <Text
          accessibilityRole="header"
          numberOfLines={2}
          style={[styles.title, { color: colors.text }]}
        >
          {title}
        </Text>
        {subtitle ? (
          <Text
            numberOfLines={subtitleLines}
            style={[styles.subtitle, { color: colors.textSecondary }]}
          >
            {subtitle}
          </Text>
        ) : null}
      </View>
      {right}
    </View>
  );
}

const styles = StyleSheet.create({
  root: {
    minHeight: 64,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    borderBottomWidth: 1,
  },
  back: {
    width: 48,
    height: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  copy: { flex: 1, paddingHorizontal: spacing.xxs },
  title: { ...typography.title },
  subtitle: { ...typography.bodySmall, fontSize: 13, lineHeight: 18 },
});
