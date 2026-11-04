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
              backgroundColor: colors.primarySoft,
              borderColor: colors.surface,
            },
          ]}
        >
          <Glyph name="profile" color={colors.primary} size={44} />
        </View>
        <View style={styles.identityText}>
          <Text style={[styles.name, { color: colors.text }]}>{fullName}</Text>
          <Text style={[styles.roleSubtitle, { color: colors.textSecondary }]}>
            {roleLabel(session.user.role)}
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
        <Glyph name="arrowRight" color={colors.outline} size={20} />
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

      <Text style={[styles.sectionLabel, { color: colors.text }]}>Dịch vụ</Text>
      <View style={[styles.actionGroup, { backgroundColor: colors.surface }]}>
        <ActionRow
          accessibilityLabel="Mở tư vấn bác sĩ"
          colors={colors}
          icon="calendar"
          label="Tư vấn bác sĩ"
          onPress={onOpenBooking}
          last={session.user.role !== 'USER'}
        />
        {session.user.role === 'USER' ? (
          <ActionRow
            accessibilityLabel="Mở xác thực bác sĩ"
            colors={colors}
            icon="profile"
            label="Xác thực bác sĩ"
            onPress={onOpenDoctorVerification}
            last
          />
        ) : null}
      </View>
      <Pressable
        accessibilityLabel="Đăng xuất"
        accessibilityRole="button"
        disabled={isLoggingOut}
        onPress={handleLogout}
        style={[styles.logoutButton, { backgroundColor: colors.surface }]}
      >
        {isLoggingOut ? (
          <ActivityIndicator color={colors.error} />
        ) : (
          <Glyph name="logout" color={colors.error} size={22} />
        )}
        <Text
          numberOfLines={1}
          style={[styles.logoutText, { color: colors.error }]}
        >
          {isLoggingOut ? 'Đang đăng xuất...' : 'Đăng xuất'}
        </Text>
      </Pressable>
    </ScrollView>
  );
}

function ActionRow({
  accessibilityLabel,
  colors,
  icon,
  label,
  onPress,
  last,
}: {
  accessibilityLabel: string;
  colors: MediCareColors;
  icon: Parameters<typeof Glyph>[0]['name'];
  label: string;
  onPress: () => void;
  last?: boolean;
}) {
  return (
    <Pressable
      accessibilityLabel={accessibilityLabel}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [
        styles.actionRow,
        !last && {
          borderBottomColor: colors.surfaceMuted,
          borderBottomWidth: StyleSheet.hairlineWidth,
        },
        pressed && styles.pressed,
      ]}
    >
      <Glyph name={icon} color={colors.primary} size={21} />
      <Text style={[styles.actionLabel, { color: colors.text }]}>{label}</Text>
      <Glyph name="arrowRight" color={colors.outline} size={18} />
    </Pressable>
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
      <Glyph name={icon} color={colors.primary} size={20} />
      <View style={styles.flex}>
        <Text style={[styles.infoLabel, { color: colors.textMuted }]}>
          {label}
        </Text>
        <Text style={[styles.infoValue, { color: colors.text }]}>{value}</Text>
      </View>
    </View>
  );
}

function roleLabel(role: string) {
  switch (role) {
    case 'DOCTOR':
      return 'Bác sĩ';
    case 'ADMIN':
      return 'Quản trị viên';
    case 'USER':
      return 'Người dùng MediCare';
    default:
      return 'Tài khoản MediCare';
  }
}

const styles = StyleSheet.create({
  content: {
    paddingHorizontal: 18,
    paddingTop: 12,
    paddingBottom: 34,
    gap: spacing.sm,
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
    minHeight: 160,
    flexDirection: 'column',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.sm,
    paddingVertical: spacing.md,
  },
  identityText: { alignItems: 'center', flexShrink: 1 },
  avatar: {
    width: 96,
    height: 96,
    borderRadius: radius.pill,
    borderWidth: 2,
    alignItems: 'center',
    justifyContent: 'center',
  },
  name: {
    ...typography.title,
    fontSize: 23,
    lineHeight: 31,
    textAlign: 'center',
  },
  roleSubtitle: { ...typography.bodySmall, marginTop: spacing.xxs },
  medicalCard: {
    minHeight: 76,
    borderRadius: radius.md,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  medicalTitle: typography.title,
  medicalSubtitle: { ...typography.bodySmall, marginTop: 2 },
  flex: { flex: 1 },
  sectionLabel: {
    ...typography.section,
    fontSize: 17,
    lineHeight: 24,
    marginTop: spacing.xs,
  },
  infoCard: {
    borderRadius: radius.md,
    overflow: 'hidden',
  },
  infoRow: {
    minHeight: 68,
    paddingHorizontal: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  infoLabel: { ...typography.bodySmall, fontSize: 13, lineHeight: 19 },
  infoValue: {
    ...typography.label,
    fontSize: 15,
    lineHeight: 22,
    marginTop: 2,
  },
  actionGroup: { borderRadius: radius.md, overflow: 'hidden' },
  actionRow: {
    minHeight: 56,
    paddingHorizontal: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  actionLabel: { ...typography.label, flex: 1 },
  logoutButton: {
    minHeight: 52,
    borderRadius: radius.md,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.sm,
  },
  logoutText: { ...typography.label, fontSize: 16, lineHeight: 24 },
  pressed: { opacity: 0.78 },
});
