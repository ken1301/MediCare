import React, { useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Modal,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { getAuthorCard, type AuthorCard } from '../../api/articles';
import { ApiError } from '../../api/http';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../../theme/tokens';
import { AVATAR_TEXT_MAX_SCALE } from '../../ui/a11y';
import { Glyph } from '../../ui/Glyph';

export type BookingContext = {
  /** Name of the person the booking would be for (the active care profile). */
  profileName?: string;
  /** False for "Chỉ xem" profiles: the viewer may read but not book for them. */
  canEdit: boolean;
};

/**
 * Quick author card opened from an avatar or name. Doctors show their
 * specialty, hospital and article count with shortcuts to book, open the full
 * profile or join their group. Patient authors show the name only.
 */
export function AuthorCardSheet({
  accessToken,
  colors,
  userId,
  fallbackName,
  booking,
  onClose,
  onBook,
  onOpenProfile,
  onOpenGroup,
}: {
  accessToken: string;
  colors: MediCareColors;
  userId: number;
  fallbackName?: string;
  booking?: BookingContext;
  onClose: () => void;
  onBook?: (card: AuthorCard) => void;
  onOpenProfile?: (card: AuthorCard) => void;
  onOpenGroup?: (groupId: number) => void;
}) {
  const [card, setCard] = useState<AuthorCard | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    setCard(null);
    setError(null);
    getAuthorCard(accessToken, userId)
      .then(result => {
        if (active) setCard(result);
      })
      .catch(cause => {
        if (active) {
          setError(
            cause instanceof ApiError
              ? cause.message
              : 'Không thể tải thông tin người đăng.',
          );
        }
      });
    return () => {
      active = false;
    };
  }, [accessToken, userId]);

  const name = card?.fullName?.trim() || fallbackName?.trim() || 'Thành viên';
  const isDoctor = card?.role === 'DOCTOR';
  const isAdmin = card?.role === 'ADMIN';
  const groupId = card?.privateGroupId ?? card?.specialtyGroupId;
  const bookingBlockedByProfile = Boolean(
    card?.canBook && booking && !booking.canEdit,
  );
  const showBook = Boolean(card?.canBook && onBook && !bookingBlockedByProfile);

  return (
    <Modal visible transparent animationType="slide" onRequestClose={onClose}>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Đóng thông tin người đăng"
        onPress={onClose}
        style={[styles.backdrop, { backgroundColor: colors.scrim }]}
      />
      <SafeAreaView
        edges={['bottom']}
        style={[styles.sheet, { backgroundColor: colors.surface }]}
      >
        <View
          accessibilityViewIsModal
          style={styles.body}
        >
          <View style={[styles.handle, { backgroundColor: colors.outline }]} />
          <View style={styles.header}>
            <View
              style={[styles.avatar, { backgroundColor: colors.primarySoft }]}
            >
              <Text
                maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
                style={[styles.avatarText, { color: colors.primary }]}
              >
                {name.charAt(0).toLocaleUpperCase('vi-VN')}
              </Text>
            </View>
            <View style={styles.flex}>
              <View style={styles.nameRow}>
                <Text
                  accessibilityRole="header"
                  numberOfLines={2}
                  style={[styles.name, { color: colors.text }]}
                >
                  {name}
                </Text>
                {card?.verifiedDoctor ? (
                  <Glyph name="shield" color={colors.primary} size={18} />
                ) : null}
              </View>
              <Text style={[styles.meta, { color: colors.textSecondary }]}>
                {isDoctor
                  ? [card?.specialty || 'Bác sĩ', card?.hospitalName]
                      .filter(Boolean)
                      .join(' · ')
                  : isAdmin
                  ? 'Quản trị viên MediCare'
                  : card
                  ? 'Thành viên MediCare'
                  : ''}
              </Text>
            </View>
          </View>

          {!card && !error ? <ActivityIndicator color={colors.primary} /> : null}
          {error ? (
            <Text
              accessibilityRole="alert"
              style={[styles.meta, { color: colors.error }]}
            >
              {error}
            </Text>
          ) : null}

          {card && (isDoctor || isAdmin) ? (
            <Text style={[styles.meta, { color: colors.textSecondary }]}>
              {card.articleCount
                ? `${card.articleCount} bài cẩm nang đã đăng`
                : 'Chưa có bài cẩm nang'}
            </Text>
          ) : null}
          {card && isDoctor && !card.acceptingBookings ? (
            <Text style={[styles.notice, { color: colors.warning }]}>
              Bác sĩ hiện không nhận tư vấn.
            </Text>
          ) : null}
          {bookingBlockedByProfile ? (
            <Text style={[styles.notice, { color: colors.textSecondary }]}>
              Hồ sơ {booking?.profileName ?? 'đang chọn'} chỉ được xem nên
              không thể đặt khám. Hãy chọn hồ sơ khác ở màn Đặt khám.
            </Text>
          ) : null}

          {showBook && card ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={`Đặt khám với ${name}`}
              onPress={() => onBook?.(card)}
              style={[styles.primary, { backgroundColor: colors.primary }]}
            >
              <Text style={[styles.primaryText, { color: colors.onPrimary }]}>
                Đặt khám
              </Text>
              {booking?.profileName ? (
                <Text
                  numberOfLines={1}
                  style={[styles.primaryHint, { color: colors.onPrimary }]}
                >
                  cho {booking.profileName}
                </Text>
              ) : null}
            </Pressable>
          ) : null}
          {card && isDoctor && onOpenProfile ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={`Xem hồ sơ đầy đủ của ${name}`}
              onPress={() => onOpenProfile(card)}
              style={[styles.secondary, { borderColor: colors.primary }]}
            >
              <Text style={[styles.secondaryText, { color: colors.primary }]}>
                Xem hồ sơ đầy đủ
              </Text>
            </Pressable>
          ) : null}
          {card && isDoctor && groupId && onOpenGroup ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={`Mở nhóm của ${name}`}
              onPress={() => onOpenGroup(groupId)}
              style={[styles.secondary, { borderColor: colors.primary }]}
            >
              <Text style={[styles.secondaryText, { color: colors.primary }]}>
                Tham gia nhóm của bác sĩ
              </Text>
            </Pressable>
          ) : null}
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Đóng"
            onPress={onClose}
            style={styles.closeButton}
          >
            <Text style={[styles.secondaryText, { color: colors.textSecondary }]}>
              Đóng
            </Text>
          </Pressable>
        </View>
      </SafeAreaView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  backdrop: { flex: 1 },
  sheet: {
    borderTopLeftRadius: radius.sheet,
    borderTopRightRadius: radius.sheet,
  },
  body: { padding: spacing.lg, paddingTop: spacing.sm, gap: spacing.sm },
  handle: {
    alignSelf: 'center',
    width: 40,
    height: 4,
    borderRadius: radius.pill,
    marginBottom: spacing.xs,
  },
  header: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  avatar: {
    width: 56,
    height: 56,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  avatarText: typography.title,
  flex: { flex: 1, minWidth: 0 },
  nameRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.xxs },
  name: { ...typography.title, flexShrink: 1 },
  meta: typography.bodySmall,
  notice: typography.label,
  primary: {
    minHeight: 52,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
    paddingVertical: spacing.xs,
    marginTop: spacing.xs,
  },
  primaryText: typography.label,
  primaryHint: { ...typography.bodySmall, fontSize: 12, lineHeight: 16 },
  secondary: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  secondaryText: typography.label,
  closeButton: { minHeight: 48, alignItems: 'center', justifyContent: 'center' },
});
