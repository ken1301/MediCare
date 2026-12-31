import React from 'react';
import {
  Pressable,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import { Glyph } from '../ui/Glyph';
import { spacing, typography, type MediCareColors } from '../theme/tokens';

/** One request folded to a single row: who, when and why, and its status. */
export function CollapsedBookingRow({
  colors,
  title,
  meta,
  status,
  statusColor,
  isOpen,
  hint,
  showDivider = false,
  onPress,
}: {
  colors: MediCareColors;
  title: string;
  meta: string;
  status: string;
  statusColor: string;
  /** Leave out when the row opens another screen instead of unfolding. */
  isOpen?: boolean;
  hint: string;
  showDivider?: boolean;
  onPress: () => void;
}) {
  const { fontScale } = useWindowDimensions();
  // Beside the name, a large status leaves only one word per line.
  const stacked = fontScale >= 1.3;
  const unfolds = isOpen !== undefined;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={[title, meta, status].filter(Boolean).join('. ')}
      accessibilityHint={hint}
      accessibilityState={unfolds ? { expanded: isOpen } : undefined}
      onPress={onPress}
      style={({ pressed }) => [
        styles.row,
        showDivider && {
          borderBottomColor: colors.divider,
          borderBottomWidth: StyleSheet.hairlineWidth,
        },
        pressed && styles.pressed,
      ]}
    >
      <View style={[styles.content, stacked && styles.stacked]}>
        <View style={stacked ? undefined : styles.copy}>
          <Text style={[styles.title, { color: colors.text }]}>{title}</Text>
          {meta ? (
            <Text
              numberOfLines={stacked ? 2 : 1}
              style={[styles.meta, { color: colors.textSecondary }]}
            >
              {meta}
            </Text>
          ) : null}
        </View>
        <Text style={[styles.status, { color: statusColor }]}>{status}</Text>
      </View>
      <View style={isOpen ? styles.flipped : undefined}>
        <Glyph
          name={unfolds ? 'chevronDown' : 'arrowRight'}
          color={colors.textSecondary}
          size={18}
        />
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: {
    minHeight: 56,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
    paddingVertical: spacing.xs,
  },
  content: {
    flex: 1,
    minWidth: 0,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  stacked: { flexDirection: 'column', alignItems: 'stretch', gap: 2 },
  copy: { flex: 1, minWidth: 0 },
  title: typography.label,
  meta: typography.bodySmall,
  status: typography.label,
  flipped: { transform: [{ rotate: '180deg' }] },
  pressed: { opacity: 0.78 },
});
