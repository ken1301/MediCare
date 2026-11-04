import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';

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
      style={[
        styles.banner,
        {
          backgroundColor: colors.primarySoft,
          borderColor: colors.surfaceMuted,
        },
      ]}
    >
      <View style={[styles.mark, { backgroundColor: colors.surface }]}>
        <Glyph name="family" color={colors.primary} size={22} />
      </View>
      <View style={styles.content}>
        <Text style={[styles.label, { color: colors.primaryStrong }]}>
          {familyName ? `GIA ĐÌNH · ${familyName}` : 'ĐANG CHĂM SÓC'}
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
    </View>
  );
}

const styles = StyleSheet.create({
  banner: {
    borderRadius: radius.md,
    borderWidth: StyleSheet.hairlineWidth,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    marginBottom: spacing.md,
    padding: spacing.sm,
  },
  mark: {
    width: 40,
    height: 40,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  content: { flex: 1 },
  label: {
    ...typography.overline,
    letterSpacing: 0.2,
    marginBottom: spacing.xxs,
  },
  name: { ...typography.title, fontSize: 18, lineHeight: 25 },
  readOnly: { ...typography.bodySmall, marginTop: spacing.xxs },
});
