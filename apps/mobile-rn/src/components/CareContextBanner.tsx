import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export function CareContextBanner({
  colors,
  profileName,
  familyName,
  canEdit = true,
}: {
  colors: MediCareColors;
  profileName?: string;
  familyName?: string;
  canEdit?: boolean;
}) {
  if (!profileName) return null;
  return (
    <View
      accessible
      accessibilityLabel={`Đang chăm sóc ${profileName}${
        familyName ? `, trong gia đình ${familyName}` : ''
      }${canEdit ? '' : ', chỉ xem'}`}
      style={[styles.banner, { backgroundColor: colors.primarySoft }]}
    >
      <Text style={[styles.label, { color: colors.primaryStrong }]}>
        {familyName ? `Gia đình · ${familyName}` : 'Đang chăm sóc'}
      </Text>
      <Text style={[styles.name, { color: colors.text }]} numberOfLines={2}>
        {profileName}
      </Text>
      {!canEdit ? (
        <Text style={[styles.readOnly, { color: colors.textSecondary }]}>
          Chỉ xem
        </Text>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  banner: {
    borderRadius: radius.sm,
    marginBottom: spacing.md,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
  },
  label: { ...typography.label, marginBottom: spacing.xxs },
  name: { ...typography.title },
  readOnly: { ...typography.label, marginTop: spacing.xxs },
});
