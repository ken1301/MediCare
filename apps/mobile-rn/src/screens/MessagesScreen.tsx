import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import {
  getDoctorBookings,
  getPatientBookings,
  type Booking,
} from '../api/booking';
import { ApiError } from '../api/http';
import type { AuthSession } from '../api/auth';
import {
  domainColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export function MessagesScreen({
  accessToken,
  colors,
  role,
  onOpenConsultation,
}: {
  accessToken: string;
  colors: MediCareColors;
  role: AuthSession['user']['role'];
  onOpenConsultation: (booking: Booking) => void;
}) {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const page =
        role === 'DOCTOR'
          ? await getDoctorBookings(accessToken)
          : await getPatientBookings(accessToken);
      setBookings(page.content);
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải danh sách tư vấn.',
      );
    } finally {
      setLoading(false);
    }
  }, [accessToken, role]);

  useEffect(() => {
    load();
  }, [load]);

  const pending = bookings.filter(
    item => item.status.toUpperCase() === 'PENDING',
  );
  const active = bookings.filter(item =>
    ['ACTIVE', 'APPROVED'].includes(item.status.toUpperCase()),
  );
  const ended = bookings.filter(item =>
    ['COMPLETED', 'CANCELLED', 'REJECTED', 'RESTRICTED'].includes(
      item.status.toUpperCase(),
    ),
  );

  return (
    <View style={[styles.screen, { backgroundColor: colors.background }]}>
      <View style={styles.heading}>
        <Text style={[styles.headingText, { color: colors.text }]}>
          Tư vấn bác sĩ
        </Text>
      </View>
      <ScrollView contentContainerStyle={styles.content}>
        {error ? (
          <Pressable
            accessibilityLabel="Thử tải lại danh sách tư vấn"
            accessibilityRole="button"
            onPress={load}
            style={[styles.emptyCard, { backgroundColor: colors.surface }]}
          >
            <Text style={[styles.emptyTitle, { color: colors.error }]}>
              {error}
            </Text>
            <Text style={[styles.retry, { color: colors.primary }]}>
              Thử lại
            </Text>
          </Pressable>
        ) : isLoading ? (
          <ActivityIndicator color={colors.primary} style={styles.loader} />
        ) : (
          <>
            <BookingSection
              bookings={pending}
              colors={colors}
              heading="Chờ xác nhận"
              role={role}
              onOpen={onOpenConsultation}
            />
            <BookingSection
              bookings={active}
              colors={colors}
              heading="Đang tư vấn"
              role={role}
              onOpen={onOpenConsultation}
            />
            <BookingSection
              bookings={ended}
              colors={colors}
              heading="Đã kết thúc"
              role={role}
              onOpen={onOpenConsultation}
            />
            {bookings.length === 0 ? (
              <View
                style={[styles.emptyCard, { backgroundColor: colors.surface }]}
              >
                <Text style={[styles.emptyTitle, { color: colors.text }]}>
                  Chưa có cuộc tư vấn
                </Text>
                <Text style={[styles.emptyText, { color: colors.textMuted }]}>
                  Các cuộc tư vấn với bác sĩ sẽ hiển thị tại đây.
                </Text>
              </View>
            ) : null}
          </>
        )}
      </ScrollView>
    </View>
  );
}

function BookingSection({
  bookings,
  colors,
  heading,
  role,
  onOpen,
}: {
  bookings: Booking[];
  colors: MediCareColors;
  heading: string;
  role: AuthSession['user']['role'];
  onOpen: (booking: Booking) => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compactBookingCard = width <= 380 || (fontScale >= 1.3 && width <= 480);
  if (!bookings.length) return null;
  return (
    <View style={styles.section}>
      <Text
        style={[
          styles.sectionTitle,
          {
            color: sectionColor(heading, colors),
          },
        ]}
      >
        {heading}
      </Text>
      {bookings.map(booking => {
        const name =
          role === 'DOCTOR'
            ? booking.patientFullName
            : booking.doctorFullName || 'Bác sĩ MediCare';
        const status = statusLabel(booking.status);
        const canOpen = canOpenConsultation(booking);
        const context = [
          booking.healthProfileName
            ? `Hồ sơ · ${booking.healthProfileName}`
            : null,
          booking.familyName ? `Gia đình · ${booking.familyName}` : null,
        ]
          .filter(Boolean)
          .join(' · ');
        const time = bookingTimeLabel(booking);
        const topic = booking.note?.trim();
        const spokenDetails = [
          context,
          time,
          topic ? `Chủ đề · ${topic}` : null,
          status,
        ]
          .filter(Boolean)
          .join('. ');
        return (
          <Pressable
            key={booking.id}
            accessibilityLabel={
              canOpen
                ? `Mở tư vấn với ${name}. ${spokenDetails}`
                : `${name}. ${spokenDetails}`
            }
            accessibilityRole={canOpen ? 'button' : undefined}
            accessibilityState={{ disabled: !canOpen }}
            accessibilityHint={canOpen ? 'Mở chi tiết cuộc tư vấn' : undefined}
            disabled={!canOpen}
            onPress={canOpen ? () => onOpen(booking) : undefined}
            style={({ pressed }) => [
              styles.bookingCard,
              { backgroundColor: colors.surface },
              pressed && styles.pressed,
            ]}
          >
            <View
              style={[styles.avatar, { backgroundColor: colors.surfaceMuted }]}
            >
              <Text style={[styles.avatarText, { color: colors.primary }]}>
                B
              </Text>
            </View>
            <View style={styles.bookingBody}>
              <Text
                numberOfLines={compactBookingCard ? undefined : 1}
                style={[styles.bookingName, { color: colors.text }]}
              >
                {role === 'DOCTOR' ? name : `BS. ${name}`}
              </Text>
              {context ? (
                <Text
                  style={[
                    styles.bookingDetail,
                    { color: colors.textSecondary },
                  ]}
                >
                  {context}
                </Text>
              ) : null}
              <Text
                style={[styles.bookingDetail, { color: colors.textSecondary }]}
              >
                {time}
              </Text>
              {topic ? (
                <Text
                  numberOfLines={2}
                  style={[
                    styles.bookingDetail,
                    { color: colors.textSecondary },
                  ]}
                >
                  Chủ đề · {topic}
                </Text>
              ) : null}
              {compactBookingCard ? (
                <Text
                  style={[
                    styles.bookingStatus,
                    styles.bookingStatusCompact,
                    {
                      color: bookingStatusColor(booking, colors),
                    },
                  ]}
                >
                  {status}
                </Text>
              ) : null}
            </View>
            {!compactBookingCard ? (
              <Text
                style={[
                  styles.bookingStatus,
                  {
                    color: bookingStatusColor(booking, colors),
                  },
                ]}
              >
                {status}
              </Text>
            ) : null}
          </Pressable>
        );
      })}
    </View>
  );
}

function bookingTimeLabel(booking: Booking) {
  if (booking.scheduledAt) {
    return `Lịch hẹn · ${formatBookingDate(booking.scheduledAt)}`;
  }
  if (booking.preferredTimeNote?.trim()) {
    return `Giờ mong muốn · ${booking.preferredTimeNote.trim()}`;
  }
  if (booking.createdAt) {
    return `Gửi lúc · ${formatBookingDate(booking.createdAt)}`;
  }
  return 'Chưa có thời gian';
}

function formatBookingDate(value: string) {
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? value
    : date.toLocaleString('vi-VN', {
        day: '2-digit',
        month: 'short',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      });
}

function sectionColor(heading: string, colors: MediCareColors) {
  if (heading === 'Đang tư vấn') return colors.success;
  if (heading === 'Chờ xác nhận') return domainColors.appointment.primary;
  return colors.textMuted;
}

function bookingStatusColor(booking: Booking, colors: MediCareColors) {
  if (booking.status.toUpperCase() === 'PENDING') {
    return domainColors.appointment.primary;
  }
  if (
    canOpenConsultation(booking) &&
    booking.status.toUpperCase() !== 'COMPLETED'
  ) {
    return colors.primary;
  }
  return colors.textMuted;
}

function canOpenConsultation(booking: Booking) {
  return (
    booking.requestType === 'ONLINE_CHAT' &&
    ['APPROVED', 'ACTIVE', 'RESTRICTED', 'COMPLETED'].includes(
      booking.status.toUpperCase(),
    )
  );
}

function statusLabel(status: string) {
  switch (status.toUpperCase()) {
    case 'ACTIVE':
    case 'APPROVED':
      return 'Đang tư vấn';
    case 'PENDING':
      return 'Chờ xác nhận';
    case 'COMPLETED':
      return 'Đã kết thúc';
    case 'CANCELLED':
      return 'Đã hủy';
    case 'REJECTED':
      return 'Đã từ chối';
    default:
      return 'Đã kết thúc';
  }
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  heading: { paddingHorizontal: 16, paddingVertical: spacing.sm },
  headingText: { ...typography.section },
  content: { padding: 16, paddingBottom: spacing.xxl, gap: 24 },
  section: { gap: 12 },
  sectionTitle: { ...typography.title, fontSize: 17, lineHeight: 22 },
  bookingCard: {
    minHeight: 94,
    borderRadius: 20,
    padding: 16,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 14,
    elevation: 1,
  },
  avatar: {
    width: 54,
    height: 54,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  avatarText: { fontSize: 22, lineHeight: 26, fontWeight: '800' },
  bookingBody: { flex: 1, gap: 4 },
  bookingName: { ...typography.title, fontSize: 17, lineHeight: 22 },
  bookingDetail: typography.bodySmall,
  bookingStatus: { ...typography.label, maxWidth: 92, textAlign: 'right' },
  bookingStatusCompact: { maxWidth: '100%', textAlign: 'left' },
  emptyCard: {
    borderRadius: radius.md,
    padding: spacing.md,
    alignItems: 'center',
    gap: 8,
  },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, textAlign: 'center' },
  retry: typography.label,
  loader: { marginTop: 48 },
  pressed: { opacity: 0.78 },
});
