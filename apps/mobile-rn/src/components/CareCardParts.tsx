import React from 'react';
import {
  ActivityIndicator,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import {
  iconSize,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';

/** A coloured line that always says its meaning in words. */
export function CareNotice({
  colors,
  tone,
  children,
}: {
  colors: MediCareColors;
  /** `neutral` marks something unknown; `plain` only tells. */
  tone: 'error' | 'warning' | 'success' | 'neutral' | 'plain';
  children: string;
}) {
  const [color, backgroundColor] = {
    error: [colors.error, colors.errorSoft],
    warning: [colors.warning, colors.warningSoft],
    success: [colors.success, colors.successSoft],
    neutral: [colors.textSecondary, colors.surfaceLow],
    plain: [colors.textSecondary, colors.surfaceLow],
  }[tone];
  return (
    <View style={[styles.notice, { backgroundColor }]}>
      {tone === 'plain' ? null : tone === 'neutral' ? (
        <Text
          accessible={false}
          importantForAccessibility="no"
          style={[styles.question, { color }]}
        >
          ?
        </Text>
      ) : (
        <Glyph
          name={tone === 'success' ? 'check' : 'warning'}
          color={color}
          size={iconSize.sm}
        />
      )}
      <Text style={[styles.noticeText, { color }]}>{children}</Text>
    </View>
  );
}

export function CheckRow({
  colors,
  label,
  accessibilityLabel = label,
  checked,
  disabled = false,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  accessibilityLabel?: string;
  checked: boolean;
  disabled?: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityLabel={accessibilityLabel}
      accessibilityRole="checkbox"
      accessibilityState={{ checked, disabled }}
      disabled={disabled}
      onPress={onPress}
      style={styles.checkRow}
    >
      <View
        style={[
          styles.checkbox,
          {
            backgroundColor: checked ? colors.primary : colors.surface,
            borderColor: checked ? colors.primary : colors.textMuted,
          },
        ]}
      >
        {checked ? (
          <Glyph name="check" color={colors.onPrimary} size={iconSize.sm} />
        ) : null}
      </View>
      <Text style={[styles.checkText, { color: colors.text }]}>{label}</Text>
    </Pressable>
  );
}

export function CareButton({
  colors,
  label,
  accessibilityLabel = label,
  variant = 'solid',
  disabled = false,
  busy = false,
  fillsRow = false,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  accessibilityLabel?: string;
  variant?: 'solid' | 'outline' | 'link';
  disabled?: boolean;
  busy?: boolean;
  /** For a link alone on its line; Android may clip a label that sizes itself. */
  fillsRow?: boolean;
  onPress: () => void;
}) {
  const isSolid = variant === 'solid';
  const isOff = disabled || busy;
  const color = isOff
    ? colors.textSecondary
    : isSolid
    ? colors.onPrimary
    : colors.primary;
  return (
    <Pressable
      accessibilityLabel={accessibilityLabel}
      accessibilityRole="button"
      accessibilityState={{ disabled: isOff, busy }}
      disabled={isOff}
      onPress={onPress}
      style={({ pressed }) => [
        styles.button,
        isSolid && {
          backgroundColor: isOff ? colors.surfaceMuted : colors.primary,
        },
        variant === 'outline' && {
          backgroundColor: colors.surface,
          borderColor: colors.outline,
          borderWidth: 1,
        },
        variant === 'link' && styles.link,
        pressed && styles.pressed,
      ]}
    >
      {busy ? <ActivityIndicator color={color} /> : null}
      <Text style={[styles.buttonText, fillsRow && styles.filled, { color }]}>
        {label}
      </Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  notice: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: spacing.xs,
    borderRadius: radius.sm,
    padding: spacing.sm,
  },
  noticeText: { ...typography.bodySmall, flex: 1 },
  question: { ...typography.label, width: iconSize.sm, textAlign: 'center' },
  checkRow: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  checkbox: {
    width: 24,
    height: 24,
    borderRadius: 6,
    borderWidth: 2,
    alignItems: 'center',
    justifyContent: 'center',
  },
  checkText: { ...typography.bodySmall, flex: 1 },
  button: {
    minHeight: 52,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
  },
  // Full width: Android clips a centred label that sizes its own button.
  link: { minHeight: 48, justifyContent: 'flex-start', paddingHorizontal: 0 },
  buttonText: { ...typography.label, flexShrink: 1, textAlign: 'center' },
  filled: { flexGrow: 1, textAlign: 'left' },
  pressed: { opacity: 0.78 },
});
