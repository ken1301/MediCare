import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import type { DoseNotice } from '../screens/useDoseCheckIn';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';

export type DoseState = 'pending' | 'late' | 'taken' | 'skipped';

const stateLabels = {
  pending: undefined,
  late: 'Trễ giờ',
  taken: 'Đã uống',
  skipped: 'Đã bỏ qua',
} as const;

/** One dose on one line: a box to tick, the medicine, when and how much. */
export function DoseRow({
  colors,
  name,
  details,
  state,
  showDivider = false,
  highlighted = false,
  onToggle,
  onOpen,
}: {
  colors: MediCareColors;
  name: string;
  /** Time and amount; the state is added in words after them. */
  details: (string | undefined)[];
  state: DoseState;
  showDivider?: boolean;
  /** The dose a notification points at. */
  highlighted?: boolean;
  /** Left out when this person may not record doses. */
  onToggle?: () => void;
  onOpen?: () => void;
}) {
  const taken = state === 'taken';
  const facts = details.filter(Boolean).join(' · ');
  const spoken = [facts, stateLabels[state]].filter(Boolean).join(' · ');
  const stateColor = taken
    ? colors.success
    : state === 'late'
    ? colors.warning
    : colors.textSecondary;
  const text = (
    <>
      {highlighted ? (
        <Text style={[styles.badge, { color: colors.primary }]}>
          Từ thông báo
        </Text>
      ) : null}
      <Text style={[styles.name, { color: colors.text }]}>{name}</Text>
      <Text style={[styles.details, { color: colors.textSecondary }]}>
        {facts}
        {stateLabels[state] ? (
          <Text style={[styles.state, { color: stateColor }]}>
            {facts ? ' · ' : ''}
            {stateLabels[state]}
          </Text>
        ) : null}
      </Text>
    </>
  );
  return (
    <View
      style={[
        styles.row,
        showDivider && [styles.divider, { borderBottomColor: colors.divider }],
        highlighted && { backgroundColor: colors.primarySoft },
      ]}
    >
      {onToggle ? (
        <Pressable
          accessibilityLabel={`Đánh dấu đã uống ${name}, ${spoken}`}
          accessibilityRole="checkbox"
          accessibilityState={{ checked: taken }}
          onPress={onToggle}
          style={({ pressed }) => [styles.target, pressed && styles.pressed]}
        >
          <View
            style={[
              styles.box,
              {
                backgroundColor: taken ? colors.success : colors.surface,
                borderColor: taken ? colors.success : colors.textMuted,
              },
            ]}
          >
            {taken ? (
              <Glyph name="check" color={colors.onPrimary} size={18} />
            ) : null}
          </View>
        </Pressable>
      ) : null}
      {onOpen ? (
        <Pressable
          accessibilityHint="Mở lịch thuốc"
          accessibilityLabel={`${name}. ${spoken}`}
          accessibilityRole="button"
          onPress={onOpen}
          style={({ pressed }) => [styles.text, pressed && styles.pressed]}
        >
          {text}
        </Pressable>
      ) : (
        <View style={styles.text}>{text}</View>
      )}
    </View>
  );
}

/** Sits under the scrolling list, so it is seen wherever the tap was. */
export function DoseNoticeBar({
  colors,
  notice,
  onUndo,
  onClose,
}: {
  colors: MediCareColors;
  notice: DoseNotice | null;
  onUndo: () => void;
  onClose: () => void;
}) {
  if (!notice) return null;
  const failed = notice.kind === 'error';
  const message = failed
    ? notice.message
    : notice.doses.length === 1
    ? `Đã ghi: uống ${notice.doses[0].name}`
    : `Đã ghi ${notice.doses.length} liều đã uống`;
  const action = failed ? 'Đóng' : 'Hoàn tác';
  return (
    <View
      accessibilityLiveRegion="polite"
      accessibilityRole={failed ? 'alert' : undefined}
      style={[styles.bar, { backgroundColor: colors.text }]}
    >
      <Text style={[styles.barText, { color: colors.surface }]}>{message}</Text>
      <Pressable
        accessibilityLabel={action}
        accessibilityRole="button"
        onPress={failed ? onClose : onUndo}
        style={({ pressed }) => [styles.barAction, pressed && styles.pressed]}
      >
        <Text style={[styles.barActionText, { color: colors.primarySoft }]}>
          {action}
        </Text>
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  row: {
    minHeight: 56,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingVertical: spacing.xxs,
  },
  divider: { borderBottomWidth: 1 },
  // Pulled in so the box lines up with the 36dp icons of other rows.
  target: {
    marginHorizontal: -6,
    width: 48,
    height: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  box: {
    width: 28,
    height: 28,
    borderRadius: radius.sm,
    borderWidth: 2,
    alignItems: 'center',
    justifyContent: 'center',
  },
  text: {
    flex: 1,
    minWidth: 0,
    minHeight: 48,
    justifyContent: 'center',
    paddingVertical: spacing.xxs,
  },
  badge: typography.overline,
  name: { ...typography.label, fontSize: 16, lineHeight: 23 },
  details: { ...typography.bodySmall, fontVariant: ['tabular-nums'] },
  state: typography.label,
  bar: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    borderRadius: radius.md,
    marginHorizontal: spacing.md,
    marginVertical: spacing.xs,
    paddingHorizontal: spacing.md,
  },
  barText: { ...typography.bodySmall, flex: 1, paddingVertical: spacing.xs },
  barAction: { minHeight: 48, minWidth: 48, justifyContent: 'center' },
  barActionText: typography.label,
  pressed: { opacity: 0.78 },
});
