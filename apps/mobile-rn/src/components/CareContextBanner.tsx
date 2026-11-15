import React from 'react';
import { StyleSheet, Text, useWindowDimensions, View } from 'react-native';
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
  const { width, fontScale } = useWindowDimensions();
  const compact = width < 350 || fontScale >= 1.8;
  if (!profileName && !familyName) return null;
  const careLabel = profileName || 'Chưa chọn hồ sơ chăm sóc';
  return (
    <View
      accessible
      accessibilityLabel={`${profileName ? 'Đang chăm sóc' : 'Chưa chọn'} ${
        profileName || 'hồ sơ chăm sóc'
      }${
        familyName ? `, trong gia đình ${familyName}` : ', trong hồ sơ cá nhân'
      }${canEdit ? '' : ', chỉ xem'}`}
      style={[
        styles.banner,
        {
          backgroundColor: colors.surface,
          borderColor: colors.surfaceMuted,
          borderLeftColor: colors.primary,
        },
      ]}
    >
      {!compact ? (
        <View style={[styles.mark, { backgroundColor: colors.primarySoft }]}>
          <Glyph name="family" color={colors.primary} size={22} />
        </View>
      ) : null}
      <View style={styles.content}>
        <Text style={[styles.label, { color: colors.primaryStrong }]}>
          {familyName ? `GIA ĐÌNH · ${familyName}` : 'HỒ SƠ CÁ NHÂN'}
        </Text>
        <Text style={[styles.name, { color: colors.text }]}>{careLabel}</Text>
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
    borderRadius: radius.sm,
    borderWidth: StyleSheet.hairlineWidth,
    borderLeftWidth: 4,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    marginBottom: spacing.sm,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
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
