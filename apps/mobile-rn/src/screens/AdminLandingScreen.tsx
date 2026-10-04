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
import { Glyph } from '../ui/Glyph';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export function AdminLandingScreen({
  colors,
  session,
  onLoggedOut,
  onOpenModeration,
  onOpenEkyc,
}: {
  colors: MediCareColors;
  session: AuthSession;
  onLoggedOut: () => void;
  onOpenModeration: () => void;
  onOpenEkyc: () => void;
}) {
  const [isLoggingOut, setLoggingOut] = useState(false);

  async function handleLogout() {
    setLoggingOut(true);
    try {
      await logoutStoredSession();
    } catch {
      // logoutStoredSession always clears local credentials in its finally block.
    } finally {
      setLoggingOut(false);
      onLoggedOut();
    }
  }

  return (
    <ScrollView
      contentContainerStyle={styles.container}
      style={{ backgroundColor: colors.background }}
    >
      <View style={styles.content}>
        <View style={[styles.icon, { backgroundColor: colors.primarySoft }]}>
          <Glyph name="profile" color={colors.primary} size={28} />
        </View>
        <Text style={[styles.title, { color: colors.text }]}>
          Khu vực quản trị
        </Text>
        <Text style={[styles.description, { color: colors.textSecondary }]}>
          Xin chào {session.user.fullName || session.user.email}.
        </Text>

        <Text style={[styles.sectionTitle, { color: colors.text }]}>
          Chọn một mục để tiếp tục
        </Text>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Mở xác thực bác sĩ"
          onPress={onOpenEkyc}
          style={({ pressed }) => [
            styles.actionButton,
            {
              backgroundColor: colors.surface,
              borderColor: colors.surfaceMuted,
            },
            pressed && styles.pressed,
          ]}
        >
          <Glyph name="profile" color={colors.primary} size={24} />
          <Text style={[styles.actionText, { color: colors.text }]}>
            Xác thực bác sĩ
          </Text>
          <Glyph name="arrowRight" color={colors.primary} size={20} />
        </Pressable>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Mở kiểm duyệt báo cáo"
          onPress={onOpenModeration}
          style={({ pressed }) => [
            styles.actionButton,
            {
              backgroundColor: colors.surface,
              borderColor: colors.surfaceMuted,
            },
            pressed && styles.pressed,
          ]}
        >
          <Glyph name="community" color={colors.primary} size={24} />
          <Text style={[styles.actionText, { color: colors.text }]}>
            Kiểm duyệt báo cáo
          </Text>
          <Glyph name="arrowRight" color={colors.primary} size={20} />
        </Pressable>

        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Đăng xuất"
          disabled={isLoggingOut}
          onPress={handleLogout}
          style={({ pressed }) => [
            styles.logoutButton,
            { borderColor: colors.error },
            pressed && styles.pressed,
            isLoggingOut && styles.disabled,
          ]}
        >
          {isLoggingOut ? (
            <ActivityIndicator color={colors.error} />
          ) : (
            <Glyph name="logout" color={colors.error} size={22} />
          )}
          <Text style={[styles.logoutText, { color: colors.error }]}>
            {isLoggingOut ? 'Đang đăng xuất…' : 'Đăng xuất'}
          </Text>
        </Pressable>
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: {
    flexGrow: 1,
    alignItems: 'center',
    justifyContent: 'center',
    padding: spacing.xl,
  },
  content: { maxWidth: 480, width: '100%' },
  icon: {
    width: 56,
    height: 56,
    borderRadius: radius.md,
    alignItems: 'center',
    justifyContent: 'center',
  },
  title: {
    ...typography.title,
    fontSize: 22,
    lineHeight: 30,
    marginTop: spacing.md,
  },
  description: {
    ...typography.body,
    marginTop: spacing.xs,
  },
  sectionTitle: {
    ...typography.section,
    marginTop: spacing.xxl,
    marginBottom: spacing.sm,
  },
  actionButton: {
    minHeight: 64,
    borderRadius: radius.md,
    borderWidth: 1,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
    marginBottom: spacing.sm,
  },
  actionText: { ...typography.body, flex: 1 },
  logoutButton: {
    minHeight: 52,
    borderRadius: radius.pill,
    borderWidth: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.sm,
    marginTop: spacing.xxl,
    paddingHorizontal: spacing.xl,
    paddingVertical: spacing.xs,
  },
  logoutText: { ...typography.label, fontSize: 16, lineHeight: 23 },
  pressed: { opacity: 0.78 },
  disabled: { opacity: 0.6 },
});
