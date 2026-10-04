import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export function RetryBanner({
  colors,
  message,
  onRetry,
}: {
  colors: MediCareColors;
  message: string;
  onRetry: () => void;
}) {
  return (
    <View
      accessibilityRole="alert"
      style={[
        styles.banner,
        { backgroundColor: colors.surface, borderColor: colors.error },
      ]}
    >
      <Text style={[styles.message, { color: colors.error }]}>{message}</Text>
      <Pressable
        accessibilityLabel="Thử tải lại"
        accessibilityRole="button"
        onPress={onRetry}
        style={[styles.button, { borderColor: colors.error }]}
      >
        <Text style={[styles.buttonText, { color: colors.error }]}>
          Thử lại
        </Text>
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  banner: {
    minHeight: 56,
    borderRadius: radius.sm,
    borderWidth: 1,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  message: { ...typography.bodySmall, flex: 1 },
  button: {
    minHeight: 40,
    borderRadius: radius.pill,
    borderWidth: 1,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  buttonText: typography.label,
});
