import React, { useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import type { AuthSession } from '../api/auth';
import { logoutStoredSession } from '../auth/sessionManager';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { IconTile } from '../ui/IconTile';

export function ProfileScreen({
  colors,
  session,
  onLoggedOut,
  onOpenMedicalProfile,
  onOpenBooking,
  onOpenDoctorVerification,
}: {
  colors: MediCareColors;
  session: AuthSession;
  onLoggedOut: () => void;
  onOpenMedicalProfile: () => void;
  onOpenBooking: () => void;
  onOpenDoctorVerification: () => void;
}) {
  const [isLoggingOut, setLoggingOut] = useState(false);
  const fullName = session.user.fullName?.trim() || 'Người dùng MediCare';

  async function handleLogout() {
    setLoggingOut(true);
    try {
      await logoutStoredSession();
    } catch {
      // Local credentials are cleared by logoutStoredSession's finally block.
    } finally {
      setLoggingOut(false);
      onLoggedOut();
    }
  }

  return (
    <ScrollView
      contentContainerStyle={styles.content}
      showsVerticalScrollIndicator={false}
      style={{ backgroundColor: colors.background }}
    >
      <View style={styles.header}>
        <Text style={[styles.headerTitle, { color: colors.primaryStrong }]}>
          Thông tin tài khoản
        </Text>
      </View>

      <View style={styles.identity}>
        <View
          style={[
            styles.avatar,
            {
              backgroundColor: colors.surfaceMuted,
              borderColor: colors.surface,
            },
          ]}
        >
          <Glyph name="profile" color={colors.primary} size={36} />
        </View>
        <View style={styles.identityText}>
          <Text style={[styles.name, { color: colors.text }]}>{fullName}</Text>
          <Text style={[styles.membership, { color: colors.textMuted }]}>
            Thành viên MediCare
          </Text>
        </View>
      </View>

      <Pressable
        accessibilityLabel="Mở hồ sơ y tế"
        accessibilityRole="button"
        onPress={onOpenMedicalProfile}
        style={({ pressed }) => [
          styles.medicalCard,
          {
            backgroundColor: colors.surface,
            borderColor: colors.surfaceMuted,
          },
          pressed && styles.pressed,
        ]}
      >
        <IconTile domain="brand" icon="heartOutline" />
        <View style={styles.flex}>
          <Text style={[styles.medicalTitle, { color: colors.text }]}>
            Hồ sơ y tế
          </Text>
          <Text style={[styles.medicalSubtitle, { color: colors.textMuted }]}>
            Xem tiền sử, dị ứng và nhóm máu
          </Text>
        </View>
        <Text style={[styles.chevron, { color: colors.outline }]}>›</Text>
      </Pressable>

      <Text style={[styles.sectionLabel, { color: colors.text }]}>
        Thông tin cá nhân
      </Text>
      <View
        style={[
          styles.infoCard,
          {
            backgroundColor: colors.surface,
            borderColor: colors.surfaceMuted,
          },
        ]}
      >
        <InfoRow
          colors={colors}
          icon="profile"
          label="Họ và tên"
          value={fullName}
        />
        <InfoRow
          colors={colors}
          icon="mail"
          label="Email"
          value={session.user.email}
        />
        <InfoRow
          colors={colors}
          icon="messages"
          label="Số điện thoại"
          value={session.user.phone || 'Chưa cập nhật'}
        />
        <InfoRow
          colors={colors}
          icon="calendar"
          label="Ngày sinh"
          value={session.user.dateOfBirth || 'Chưa cập nhật'}
          last
        />
      </View>

      <Pressable
        accessibilityLabel="Mở tư vấn bác sĩ"
        accessibilityRole="button"
        onPress={onOpenBooking}
        style={[styles.outlineButton, { borderColor: colors.primary }]}
      >
        <Text style={[styles.outlineText, { color: colors.primary }]}>
          Tư vấn bác sĩ
        </Text>
        <Text style={[styles.chevron, { color: colors.primary }]}>›</Text>
      </Pressable>
      {session.user.role === 'USER' ? (
        <Pressable
          accessibilityLabel="Mở xác thực bác sĩ"
          accessibilityRole="button"
          onPress={onOpenDoctorVerification}
          style={[styles.outlineButton, { borderColor: colors.primary }]}
        >
          <Text style={[styles.outlineText, { color: colors.primary }]}>
            Xác thực Bác sĩ
          </Text>
          <Text style={[styles.chevron, { color: colors.primary }]}>›</Text>
        </Pressable>
      ) : null}
      <Pressable
        accessibilityLabel="Đăng xuất"
        accessibilityRole="button"
        disabled={isLoggingOut}
        onPress={handleLogout}
        style={[styles.logoutButton, { borderColor: colors.error }]}
      >
        {isLoggingOut ? (
          <ActivityIndicator color={colors.error} />
        ) : (
          <Glyph name="logout" color={colors.error} size={22} />
        )}
        <Text style={[styles.logoutText, { color: colors.error }]}>
          {isLoggingOut ? 'Đang đăng xuất...' : 'Đăng xuất'}
        </Text>
      </Pressable>
    </ScrollView>
  );
}

function InfoRow({
  colors,
  icon,
  label,
  value,
  last,
}: {
  colors: MediCareColors;
  icon: Parameters<typeof Glyph>[0]['name'];
  label: string;
  value: string;
  last?: boolean;
}) {
  return (
    <View
      style={[
        styles.infoRow,
        !last && {
          borderBottomColor: colors.surfaceMuted,
          borderBottomWidth: StyleSheet.hairlineWidth,
        },
      ]}
    >
      <View style={[styles.infoIcon, { backgroundColor: colors.primarySoft }]}>
        <Glyph name={icon} color={colors.primary} size={22} />
      </View>
      <View style={styles.flex}>
        <Text style={[styles.infoLabel, { color: colors.textMuted }]}>
          {label}
        </Text>
        <Text style={[styles.infoValue, { color: colors.text }]}>{value}</Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  content: {
    paddingHorizontal: 18,
    paddingTop: 18,
    paddingBottom: 34,
    gap: 16,
  },
  header: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
  },
  headerTitle: {
    ...typography.title,
  },
  identity: {
    minHeight: 88,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
  },
  identityText: { flex: 1 },
  avatar: {
    width: 72,
    height: 72,
    borderRadius: radius.pill,
    borderWidth: 2,
    alignItems: 'center',
    justifyContent: 'center',
  },
  name: { ...typography.title, fontSize: 22, lineHeight: 29 },
  membership: { ...typography.bodySmall, marginTop: spacing.xxs },
  medicalCard: {
    minHeight: 88,
    borderRadius: radius.md,
    borderWidth: 1,
    padding: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  medicalTitle: typography.title,
  medicalSubtitle: { ...typography.bodySmall, marginTop: 2 },
  flex: { flex: 1 },
  chevron: { fontSize: 30, lineHeight: 32 },
  sectionLabel: {
    ...typography.section,
    marginTop: spacing.xs,
  },
  infoCard: {
    borderRadius: radius.md,
    borderWidth: 1,
    overflow: 'hidden',
  },
  infoRow: {
    minHeight: 76,
    paddingHorizontal: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  infoIcon: {
    width: 44,
    height: 44,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
  },
  infoLabel: typography.bodySmall,
  infoValue: {
    ...typography.label,
    fontSize: 16,
    lineHeight: 22,
    marginTop: 2,
  },
  outlineButton: {
    minHeight: 52,
    borderRadius: radius.pill,
    borderWidth: 1,
    paddingHorizontal: 18,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  outlineText: typography.label,
  logoutButton: {
    minHeight: 52,
    borderRadius: radius.pill,
    borderWidth: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.sm,
  },
  logoutText: typography.label,
  pressed: { opacity: 0.78 },
});
