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
  const [tab, setTab] = useState<'ai' | 'doctor'>('doctor');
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
      <View style={[styles.tabs, { backgroundColor: colors.surface }]}>
        {(
          [
            ['ai', 'AI Care'],
            ['doctor', 'Bác sĩ'],
          ] as const
        ).map(([key, label]) => (
          <Pressable
            key={key}
            accessibilityLabel={label}
            accessibilityRole="tab"
            accessibilityState={{ selected: tab === key }}
            onPress={() => setTab(key)}
            style={styles.tab}
          >
            <Text
              style={[
                styles.tabText,
                { color: tab === key ? colors.primary : colors.textMuted },
              ]}
            >
              {label}
            </Text>
            <View
              style={[
                styles.indicator,
                { backgroundColor: colors.primary },
                tab !== key && styles.transparentIndicator,
              ]}
            />
          </Pressable>
        ))}
      </View>

      {tab === 'ai' ? (
        <View style={styles.aiBody}>
          <View style={[styles.emptyCard, { backgroundColor: colors.surface }]}>
            <Text style={[styles.emptyTitle, { color: colors.text }]}>
              AI Care đang tạm tắt
            </Text>
            <Text style={[styles.emptyText, { color: colors.textMuted }]}>
              Tính năng sẽ được mở lại khi hoàn tất kiểm thử an toàn.
            </Text>
          </View>
        </View>
      ) : (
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
                  style={[
                    styles.emptyCard,
                    { backgroundColor: colors.surface },
                  ]}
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
      )}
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
        const isPending = booking.status.toUpperCase() === 'PENDING';
        return (
          <Pressable
            key={booking.id}
            accessibilityLabel={
              canOpen ? `Mở tư vấn với ${name}` : `${name}, ${status}`
            }
            accessibilityRole={canOpen ? 'button' : undefined}
            accessibilityState={{ disabled: !canOpen }}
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
              <Text style={[styles.bookingHint, { color: colors.textMuted }]}>
                {isPending
                  ? role === 'DOCTOR'
                    ? 'Đang chờ bạn xác nhận yêu cầu'
                    : 'Đang chờ bác sĩ xác nhận yêu cầu'
                  : heading === 'Đang tư vấn'
                  ? 'Chạm để tiếp tục cuộc tư vấn'
                  : 'Phiên tư vấn đã lưu trữ'}
              </Text>
              {booking.healthProfileName ? (
                <Text
                  style={[styles.bookingHint, { color: colors.textSecondary }]}
                >
                  Hồ sơ · {booking.healthProfileName}
                </Text>
              ) : null}
              {booking.familyName ? (
                <Text
                  style={[styles.bookingHint, { color: colors.textSecondary }]}
                >
                  Gia đình · {booking.familyName}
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
  tabs: { minHeight: 50, flexDirection: 'row' },
  tab: { flex: 1, alignItems: 'center', justifyContent: 'flex-end' },
  tabText: { ...typography.label, paddingBottom: 10 },
  indicator: { height: 3, alignSelf: 'stretch' },
  transparentIndicator: { backgroundColor: 'transparent' },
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
  bookingHint: typography.bodySmall,
  bookingStatus: { ...typography.label, maxWidth: 92, textAlign: 'right' },
  bookingStatusCompact: { maxWidth: '100%', textAlign: 'left' },
  aiBody: { flex: 1, justifyContent: 'center', padding: 20 },
  emptyCard: {
    borderRadius: radius.md,
    padding: 26,
    alignItems: 'center',
    gap: 8,
  },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, textAlign: 'center' },
  retry: typography.label,
  loader: { marginTop: 48 },
  pressed: { opacity: 0.78 },
});
