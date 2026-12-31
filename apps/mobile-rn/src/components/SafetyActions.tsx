import React from 'react';
import { Linking, Pressable, StyleSheet, Text, View } from 'react-native';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export const emergencySigns = [
  'Khó thở, tím môi, thở rít',
  'Đau hoặc tức ngực',
  'Co giật, lơ mơ, bất tỉnh',
  'Méo miệng, yếu hoặc liệt nửa người',
  'Chảy máu nhiều không cầm',
  'Sưng môi, lưỡi sau khi dùng thuốc hoặc ăn',
  'Trẻ dưới 3 tháng bị sốt, hoặc sốt từ 40°C',
  'Có ý định tự làm hại bản thân',
];

export function callEmergency() {
  Linking.openURL('tel:115').catch(() => {});
}

export function SafetyActions({
  actions,
  colors,
  onOpenBooking,
}: {
  actions: string[];
  colors: MediCareColors;
  onOpenBooking?: () => void;
}) {
  const showEmergency = actions.includes('go_emergency');
  const showBooking = actions.includes('book_doctor') && !!onOpenBooking;
  if (!showEmergency && !showBooking) {
    return null;
  }
  return (
    <View style={styles.safetyActions}>
      {showEmergency ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Gọi cấp cứu 115"
          onPress={callEmergency}
          style={({ pressed }) => [
            styles.actionButton,
            { backgroundColor: colors.error },
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.actionText, { color: colors.onPrimary }]}>
            Gọi 115
          </Text>
        </Pressable>
      ) : null}
      {showBooking ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Đặt lịch khám với bác sĩ"
          onPress={onOpenBooking}
          style={({ pressed }) => [
            styles.actionButton,
            { borderColor: colors.primary, borderWidth: 1 },
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.actionText, { color: colors.primary }]}>
            Đặt khám
          </Text>
        </Pressable>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  safetyActions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.xs,
    marginTop: spacing.xs,
  },
  actionButton: {
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
  },
  actionText: { ...typography.label },
  pressed: { opacity: 0.76 },
});
