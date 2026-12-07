import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import {
  fonts,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { initialsOf } from './CareSwitcherSheet';
import { AVATAR_TEXT_MAX_SCALE } from '../ui/a11y';

/** The one place a person sees and changes whose health data is on screen. */
export function CareSwitcherButton({
  colors,
  profileName,
  familyName,
  canEdit = true,
  onPress,
}: {
  colors: MediCareColors;
  profileName: string;
  familyName?: string;
  canEdit?: boolean;
  onPress: () => void;
}) {
  const context = familyName ? familyName : 'Hồ sơ cá nhân';
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`Đang chăm sóc ${profileName}, ${context}${
        canEdit ? '' : ', chỉ xem'
      }. Đổi người`}
      onPress={onPress}
      style={({ pressed }) => [
        styles.root,
        { backgroundColor: colors.surface, borderColor: colors.border },
        pressed && styles.pressed,
      ]}
    >
      <View style={[styles.avatar, { backgroundColor: colors.primarySoft }]}>
        <Text
          maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
          style={[styles.initials, { color: colors.primary }]}
        >
          {initialsOf(profileName)}
        </Text>
      </View>
      <View style={styles.copy}>
        <Text numberOfLines={2} style={[styles.name, { color: colors.text }]}>
          {profileName}
        </Text>
        <Text style={[styles.meta, { color: colors.textSecondary }]}>
          {canEdit ? context : `${context} · Chỉ xem`}
        </Text>
      </View>
      <Glyph name="chevronDown" color={colors.primary} size={20} />
    </Pressable>
  );
}

const styles = StyleSheet.create({
  root: {
    minHeight: 64,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    borderRadius: radius.card,
    borderWidth: 1,
  },
  avatar: {
    width: 44,
    height: 44,
    borderRadius: 22,
    alignItems: 'center',
    justifyContent: 'center',
  },
  initials: { fontFamily: fonts.bold, fontWeight: '700', fontSize: 15 },
  copy: { flex: 1, gap: 2 },
  name: { ...typography.section },
  meta: { ...typography.bodySmall, fontSize: 13, lineHeight: 18 },
  pressed: { opacity: 0.8 },
});
