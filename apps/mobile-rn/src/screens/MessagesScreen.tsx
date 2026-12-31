import { getConsultationContactName } from './consultationContact';
import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import {
  getDoctorBookings,
  getConsultationInbox,
  getPatientBookings,
  type Booking,
  type ConsultationInboxItem,
} from '../api/booking';
import { ApiError } from '../api/http';
import type { AuthSession } from '../api/auth';
import { Glyph } from '../ui/Glyph';
import {
  cardSurface,
  domainColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { AVATAR_TEXT_MAX_SCALE } from '../ui/a11y';
import { CollapsedBookingRow } from '../components/CollapsedBookingRow';
import { shortVietnamDate } from './bookingTime';
import { formatDisplayDate } from './localCalendarDate';

export function MessagesScreen({
  accessToken,
  colors,
  role,
  onOpenBooking,
  onOpenConsultation,
}: {
  accessToken: string;
  colors: MediCareColors;
  role: AuthSession['user']['role'];
  onOpenBooking?: () => void;
  onOpenConsultation: (booking: Booking | { id: number }) => void;
}) {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [inbox, setInbox] = useState<ConsultationInboxItem[]>([]);
  const [bookingPage, setBookingPage] = useState(0);
  const [inboxPage, setInboxPage] = useState(0);
  const [moreBookings, setMoreBookings] = useState(false);
  const [moreInbox, setMoreInbox] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [isLoading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [page, threads] = await Promise.all([
        role === 'DOCTOR'
          ? getDoctorBookings(accessToken)
          : getPatientBookings(accessToken),
        getConsultationInbox(accessToken),
      ]);
      setBookings(page.content);
      setBookingPage(0);
      setMoreBookings(page.last === false);
      setInbox(threads.content);
      setInboxPage(0);
      setMoreInbox(threads.last === false);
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

  async function loadMore(kind: 'booking' | 'inbox') {
    if (loadingMore) return;
    setLoadingMore(true);
    try {
      if (kind === 'booking') {
        const next = bookingPage + 1;
        const result =
          role === 'DOCTOR'
            ? await getDoctorBookings(accessToken, next)
            : await getPatientBookings(accessToken, next);
        setBookings(current => [...current, ...result.content]);
        setBookingPage(next);
        setMoreBookings(result.last === false);
      } else {
        const next = inboxPage + 1;
        const result = await getConsultationInbox(accessToken, next);
        setInbox(current => [...current, ...result.content]);
        setInboxPage(next);
        setMoreInbox(result.last === false);
      }
    } catch (cause) {
      setError(
        cause instanceof ApiError
          ? cause.message
          : 'Không thể tải thêm cuộc tư vấn.',
      );
    } finally {
      setLoadingMore(false);
    }
  }

  useEffect(() => {
    load();
  }, [load]);

  const consultations = bookings.filter(
    item => item.requestType === 'ONLINE_CHAT',
  );
  const pending = consultations.filter(
    item => item.status.toUpperCase() === 'PENDING',
  );
  const active = consultations.filter(item =>
    ['ACTIVE', 'APPROVED'].includes(item.status.toUpperCase()),
  );
  const restricted = consultations.filter(
    item => item.status.toUpperCase() === 'RESTRICTED',
  );
  const ended = consultations.filter(item =>
    ['COMPLETED', 'CANCELLED', 'REJECTED'].includes(item.status.toUpperCase()),
  );
  const bookingIds = new Set(consultations.map(item => item.id));
  const inboxOnly = inbox.filter(item => !bookingIds.has(item.latestBookingId));

  return (
    <View style={[styles.screen, { backgroundColor: colors.background }]}>
      <View style={styles.heading}>
        <Text
          accessibilityRole="header"
          style={[styles.headingText, { color: colors.text }]}
        >
          Tin nhắn tư vấn
        </Text>
        {role === 'USER' && onOpenBooking ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Đặt lịch với bác sĩ"
            onPress={onOpenBooking}
            style={({ pressed }) => [
              styles.requestButton,
              { backgroundColor: colors.primarySoft },
              pressed && { opacity: 0.75 },
            ]}
          >
            <Glyph name="calendar" size={20} color={colors.primary} />
            <Text
              textBreakStrategy="simple"
              style={[styles.requestLabel, { color: colors.primaryStrong }]}
            >
              Đặt lịch với bác sĩ
            </Text>
          </Pressable>
        ) : null}
      </View>
      <ScrollView
        contentContainerStyle={styles.content}
        refreshControl={
          <RefreshControl
            refreshing={isLoading}
            onRefresh={load}
            colors={[colors.primary]}
          />
        }
      >
        {error ? (
          <Pressable
            accessibilityLabel="Thử tải lại danh sách tư vấn"
            accessibilityRole="button"
            onPress={load}
            style={[styles.emptyCard, cardSurface(colors)]}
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
            {inboxOnly.length || moreInbox ? (
              <View style={styles.section}>
                <View style={styles.sectionHeading}>
                  <View
                    style={[
                      styles.sectionMarker,
                      { backgroundColor: domainColors.communication.primary },
                    ]}
                  />
                  <Text
                    accessibilityRole="header"
                    style={[styles.sectionTitle, { color: colors.text }]}
                  >
                    Tin nhắn gần đây
                  </Text>
                  <Text
                    style={[styles.sectionCount, { color: colors.textMuted }]}
                  >
                    {inboxOnly.length}
                    {moreInbox ? '+' : ''}
                  </Text>
                </View>
                {inboxOnly.map(item => (
                  <Pressable
                    key={item.id}
                    accessibilityRole="button"
                    accessibilityLabel={`Mở hội thoại ${
                      role === 'DOCTOR'
                        ? item.patientFullName
                        : item.doctorFullName
                    }`}
                    accessibilityHint={`${statusLabel(
                      item.status,
                    )}. Mở phòng tư vấn`}
                    onPress={() =>
                      onOpenConsultation({ id: item.latestBookingId })
                    }
                    style={({ pressed }) => [
                      styles.threadRow,
                      { backgroundColor: colors.surface },
                      pressed && styles.pressed,
                    ]}
                  >
                    <View
                      style={[
                        styles.threadAvatar,
                        { backgroundColor: domainColors.communication.surface },
                      ]}
                    >
                      <Glyph
                        name="messages"
                        color={domainColors.communication.primary}
                        size={20}
                      />
                    </View>
                    <View style={styles.bookingBody}>
                      <Text
                        style={[styles.bookingName, { color: colors.text }]}
                      >
                        {role === 'DOCTOR'
                          ? item.patientFullName
                          : item.doctorFullName}
                      </Text>
                      <Text
                        style={[
                          styles.bookingDetail,
                          { color: colors.textSecondary },
                        ]}
                      >
                        {statusLabel(item.status)}
                      </Text>
                    </View>
                    <Glyph name="arrowRight" color={colors.primary} size={20} />
                  </Pressable>
                ))}
                {moreInbox ? (
                  <Pressable
                    accessibilityRole="button"
                    accessibilityLabel="Tải thêm hội thoại"
                    disabled={loadingMore}
                    onPress={() => loadMore('inbox')}
                    style={({ pressed }) => [
                      styles.loadMoreButton,
                      pressed && styles.pressed,
                      loadingMore && styles.disabled,
                    ]}
                  >
                    <Text style={[styles.retry, { color: colors.primary }]}>
                      {loadingMore ? 'Đang tải…' : 'Tải thêm hội thoại'}
                    </Text>
                  </Pressable>
                ) : null}
              </View>
            ) : null}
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
              bookings={restricted}
              colors={colors}
              heading="Đã hạn chế"
              role={role}
              onOpen={onOpenConsultation}
            />
            <BookingSection
              bookings={ended}
              colors={colors}
              folded={role === 'USER'}
              heading="Đã kết thúc"
              role={role}
              onOpen={onOpenConsultation}
            />
            {moreBookings ? (
              <Pressable
                accessibilityRole="button"
                accessibilityLabel="Tải thêm lịch sử tư vấn"
                disabled={loadingMore}
                onPress={() => loadMore('booking')}
                style={({ pressed }) => [
                  styles.loadMoreButton,
                  pressed && styles.pressed,
                  loadingMore && styles.disabled,
                ]}
              >
                <Text style={[styles.retry, { color: colors.primary }]}>
                  {loadingMore ? 'Đang tải…' : 'Tải thêm lịch sử'}
                </Text>
              </Pressable>
            ) : null}
            {consultations.length === 0 && inbox.length === 0 ? (
              <View style={[styles.emptyCard, cardSurface(colors)]}>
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
  folded = false,
  heading,
  role,
  onOpen,
}: {
  bookings: Booking[];
  colors: MediCareColors;
  /** One row per request; tapping opens its history or its details. */
  folded?: boolean;
  heading: string;
  role: AuthSession['user']['role'];
  onOpen: (booking: Booking) => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compactBookingCard = width <= 380 || (fontScale >= 1.3 && width <= 480);
  const [openId, setOpenId] = useState<number | null>(null);
  if (!bookings.length) return null;
  return (
    <View style={styles.section}>
      <View style={styles.sectionHeading}>
        <View
          style={[
            styles.sectionMarker,
            { backgroundColor: sectionColor(heading, colors) },
          ]}
        />
        <Text
          accessibilityRole="header"
          style={[styles.sectionTitle, { color: colors.text }]}
        >
          {heading}
        </Text>
        <Text style={[styles.sectionCount, { color: colors.textMuted }]}>
          {bookings.length}
        </Text>
      </View>
      {bookings.map(booking => {
        const name =
          role === 'DOCTOR'
            ? booking.healthProfileName?.trim() || booking.patientFullName
            : booking.doctorFullName || 'Bác sĩ MediCare';
        const status = statusLabel(booking.status);
        const canOpen = canOpenConsultation(booking);
        const contact =
          role === 'DOCTOR' ? getConsultationContactName(booking) : null;
        const context = [
          contact && contact !== name ? `Người liên hệ · ${contact}` : null,
          role !== 'DOCTOR' && booking.healthProfileName
            ? `Hồ sơ · ${booking.healthProfileName}`
            : null,
          booking.familyName ? `Gia đình · ${booking.familyName}` : null,
        ]
          .filter(Boolean)
          .join(' · ');
        const time = bookingTimeLabel(booking, compactBookingCard);
        const topic = booking.note?.trim();
        const spokenDetails = [
          context,
          time,
          topic ? `Chủ đề · ${topic}` : null,
          status,
        ]
          .filter(Boolean)
          .join('. ');
        const isOpen = openId === booking.id;
        const row = folded ? (
          <View style={[styles.foldedRow, cardSurface(colors)]}>
            <CollapsedBookingRow
              colors={colors}
              title={`BS. ${name}`}
              meta={[
                booking.healthProfileName,
                shortVietnamDate(booking.scheduledAt || booking.createdAt),
                topic,
              ]
                .filter(Boolean)
                .join(' · ')}
              status={status}
              statusColor={bookingStatusColor(booking, colors)}
              isOpen={canOpen ? undefined : isOpen}
              hint={
                canOpen
                  ? 'Mở lịch sử tư vấn'
                  : isOpen
                  ? 'Thu gọn chi tiết'
                  : 'Xem chi tiết'
              }
              onPress={() =>
                canOpen
                  ? onOpen(booking)
                  : setOpenId(isOpen ? null : booking.id)
              }
            />
            {isOpen && !canOpen ? (
              <View style={styles.foldedDetails}>
                {[context, time, topic ? `Chủ đề · ${topic}` : null]
                  .filter(Boolean)
                  .map(line => (
                    <Text
                      key={line}
                      style={[
                        styles.bookingDetail,
                        { color: colors.textSecondary },
                      ]}
                    >
                      {line}
                    </Text>
                  ))}
              </View>
            ) : null}
          </View>
        ) : null;
        if (row) return <React.Fragment key={booking.id}>{row}</React.Fragment>;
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
              {
                backgroundColor: colors.surface,
                borderColor: colors.border,
                borderLeftColor: sectionColor(heading, colors),
              },
              pressed && styles.pressed,
            ]}
          >
            {!compactBookingCard ? (
              <View
                style={[
                  styles.avatar,
                  { backgroundColor: domainColors.communication.surface },
                ]}
              >
                <Text
                  maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
                  style={[
                    styles.avatarText,
                    { color: domainColors.communication.primary },
                  ]}
                >
                  B
                </Text>
              </View>
            ) : null}
            <View style={styles.bookingBody}>
              <Text
                numberOfLines={compactBookingCard ? undefined : 1}
                style={[styles.bookingName, { color: colors.text }]}
              >
                {role === 'DOCTOR' ? name : `BS. ${name}`}
              </Text>
              {heading === 'Đã kết thúc' ? (
                <Text
                  style={[
                    styles.bookingStatus,
                    { color: bookingStatusColor(booking, colors) },
                  ]}
                >
                  {status}
                </Text>
              ) : null}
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
                  numberOfLines={compactBookingCard ? undefined : 2}
                  style={[
                    styles.bookingDetail,
                    { color: colors.textSecondary },
                  ]}
                >
                  Chủ đề · {topic}
                </Text>
              ) : null}
            </View>
          </Pressable>
        );
      })}
    </View>
  );
}

function bookingTimeLabel(booking: Booking, compact: boolean) {
  if (booking.scheduledAt) {
    return `${compact ? 'Hẹn' : 'Lịch hẹn'} · ${formatBookingDate(
      booking.scheduledAt,
    )}`;
  }
  if (booking.preferredTimeNote?.trim()) {
    return `${
      compact ? 'Giờ' : 'Giờ mong muốn'
    } · ${booking.preferredTimeNote.trim()}`;
  }
  if (booking.createdAt) {
    return `${compact ? 'Gửi' : 'Gửi lúc'} · ${formatBookingDate(
      booking.createdAt,
    )}`;
  }
  return 'Chưa có thời gian';
}

function formatBookingDate(value: string) {
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? value
    : `${formatDisplayDate(date)} · ${date.toLocaleTimeString('vi-VN', {
        hour: '2-digit',
        minute: '2-digit',
      })}`;
}

function sectionColor(heading: string, colors: MediCareColors) {
  if (heading === 'Đang tư vấn') return colors.success;
  if (heading === 'Chờ xác nhận' || heading === 'Đã hạn chế') {
    return domainColors.appointment.primary;
  }
  return colors.textMuted;
}

function bookingStatusColor(booking: Booking, colors: MediCareColors) {
  const status = booking.status.toUpperCase();
  if (status === 'PENDING' || status === 'RESTRICTED') {
    return domainColors.appointment.primary;
  }
  if (status === 'COMPLETED') return colors.success;
  if (status === 'CANCELLED' || status === 'REJECTED') return colors.error;
  if (canOpenConsultation(booking)) {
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
    case 'RESTRICTED':
      return 'Đã hạn chế';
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
  heading: {
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
    gap: spacing.xs,
  },
  headingText: { ...typography.section },
  requestButton: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    borderRadius: radius.sm,
  },
  // Fills the button: a label sized to its own text can lose its last word on Android.
  requestLabel: { ...typography.label, flex: 1, marginLeft: spacing.xs },
  content: { padding: spacing.md, paddingBottom: spacing.xxl, gap: spacing.lg },
  section: { gap: spacing.xs },
  sectionHeading: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
    minHeight: 36,
  },
  sectionMarker: { width: 4, height: 20, borderRadius: radius.pill },
  sectionCount: { ...typography.bodySmall, marginLeft: 'auto' },
  sectionTitle: { ...typography.title, fontSize: 17, lineHeight: 22 },
  bookingCard: {
    minHeight: 76,
    borderRadius: radius.sm,
    borderWidth: StyleSheet.hairlineWidth,
    borderLeftWidth: 3,
    padding: spacing.sm,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  foldedRow: { paddingHorizontal: spacing.md },
  foldedDetails: { gap: spacing.xxs, paddingBottom: spacing.sm },
  threadRow: {
    minHeight: 64,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  threadAvatar: {
    width: 40,
    height: 40,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  avatar: {
    width: 42,
    height: 42,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  avatarText: { ...typography.label, fontSize: 18, lineHeight: 24 },
  bookingBody: { flex: 1, minWidth: 0, gap: spacing.xxs },
  bookingName: { ...typography.section, fontSize: 16, lineHeight: 22 },
  bookingDetail: typography.bodySmall,
  bookingStatus: typography.label,
  emptyCard: {
    borderRadius: radius.md,
    padding: spacing.md,
    alignItems: 'center',
    gap: 8,
  },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, textAlign: 'center' },
  retry: typography.label,
  loadMoreButton: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
  },
  disabled: { opacity: 0.5 },
  pressed: { opacity: 0.78 },
  loader: { marginTop: 48 },
});
