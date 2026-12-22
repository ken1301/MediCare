import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import type { ScanQuality } from '../screens/ocrQuality';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';

const REASONS: Record<Exclude<ScanQuality, 'ok'>, string> = {
  blurry: 'Ảnh có vẻ bị mờ.',
  too_little_text: 'Đọc được quá ít chữ.',
  low_confidence: 'Chữ trên ảnh khó đọc.',
};

/**
 * Shown before the medicine cards when a photo looks too poor to trust.
 * The user may still continue: the warning advises, it never blocks.
 */
export function OcrQualityWarning({
  colors,
  quality,
  onRetake,
  onContinue,
}: {
  colors: MediCareColors;
  quality: Exclude<ScanQuality, 'ok'>;
  onRetake: () => void;
  onContinue: () => void;
}) {
  return (
    <View
      accessibilityRole="alert"
      style={[styles.box, { backgroundColor: colors.warningSoft }]}
    >
      <View style={styles.row}>
        <Glyph name="warning" color={colors.warning} size={18} />
        <View style={styles.texts}>
          <Text style={[styles.reason, { color: colors.warning }]}>
            {REASONS[quality]}
          </Text>
          <Text style={[styles.tip, { color: colors.warning }]}>
            Đặt toa trên mặt phẳng, đủ sáng, chụp thẳng.
          </Text>
        </View>
      </View>
      <View style={styles.actions}>
        <Pressable
          accessibilityLabel="Chụp lại ảnh toa thuốc"
          accessibilityRole="button"
          onPress={onRetake}
          style={({ pressed }) => [
            styles.button,
            { backgroundColor: colors.primary, borderColor: colors.primary },
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.buttonText, { color: colors.onPrimary }]}>
            Chụp lại
          </Text>
        </Pressable>
        <Pressable
          accessibilityLabel="Vẫn tiếp tục với ảnh này"
          accessibilityRole="button"
          onPress={onContinue}
          style={({ pressed }) => [
            styles.button,
            { borderColor: colors.primary, backgroundColor: colors.surface },
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.buttonText, { color: colors.primary }]}>
            Vẫn tiếp tục
          </Text>
        </Pressable>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  box: { borderRadius: radius.md, padding: spacing.sm, gap: spacing.sm },
  row: { flexDirection: 'row', alignItems: 'flex-start', gap: spacing.sm },
  texts: { flex: 1, gap: spacing.xs },
  reason: typography.label,
  tip: typography.bodySmall,
  actions: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  button: {
    minHeight: 48,
    flexGrow: 1,
    borderWidth: 1,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  buttonText: typography.label,
  pressed: { opacity: 0.78 },
});
