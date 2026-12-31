import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  confirmActionDraft,
  createActionDraft,
  getActionDraft,
  type ConfirmActionDraftRequest,
} from '../api/actionDrafts';
import {
  getBookingCapacity,
  getDoctors,
  getPatientBookings,
  type BookingCapacity,
  type BookingRequestType,
  type DoctorSummary,
} from '../api/booking';
import { ApiError } from '../api/http';
import {
  preferredAtFromDayAndTime,
  preferredTimeNote,
  preferredTimes,
  requestTypeText,
  upcomingDays,
  vietnamDateQuery,
} from '../screens/bookingTime';
import type { FollowUp } from '../screens/followUpParse';
import { displayIsoDate } from '../screens/localCalendarDate';
import { weekdays } from '../screens/ocrParse';
import {
  cardSurface,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { CareButton, CareNotice, CheckRow } from './CareCardParts';
import { PickerShortcut } from './PickerShortcut';

const TYPES: BookingRequestType[] = ['OFFLINE_CLINIC', 'ONLINE_CHAT'];
const NO_ANSWER =
  'Chưa nhận được trả lời từ máy chủ. Bấm gửi lại để kiểm tra, app sẽ không gửi trùng.';

type Booking = NonNullable<ConfirmActionDraftRequest['booking']>;

/** Asks a doctor for the follow-up written on a prescription. */
export function FollowUpCard({
  colors,
  accessToken,
  profileId,
  familyId,
  profileName,
  followUp,
  prescriptionDate,
  onDone,
  onSkip,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId: number;
  familyId?: number | null;
  profileName: string;
  followUp: FollowUp;
  prescriptionDate?: string;
  /** Opens the medication schedule after the request was sent. */
  onDone: () => void;
  onSkip: () => void;
}) {
  const [doctors, setDoctors] = useState<DoctorSummary[]>([]);
  const [doctorsPage, setDoctorsPage] = useState(0);
  const [hasMoreDoctors, setHasMoreDoctors] = useState(false);
  const [doctorsState, setDoctorsState] = useState<
    'loading' | 'ready' | 'failed'
  >('loading');
  const [doctorId, setDoctorId] = useState<number>();
  const [isChoosingDoctor, setChoosingDoctor] = useState(true);
  /** Opens every choice; otherwise only what is still missing is asked. */
  const [isChanging, setChanging] = useState(false);
  const [requestType, setRequestType] =
    useState<BookingRequestType>('OFFLINE_CLINIC');
  const [date, setDate] = useState(
    followUp.date ? displayIsoDate(followUp.date) : '',
  );
  const [time, setTime] = useState<string>();
  const [capacity, setCapacity] = useState<BookingCapacity | 'failed'>();
  const [capacityTry, setCapacityTry] = useState(0);
  const [wish, setWish] = useState('');
  const [message, setMessage] = useState('');
  const [shareMedicines, setShareMedicines] = useState(false);
  const [isSending, setSending] = useState(false);
  const [isUnanswered, setUnanswered] = useState(false);
  const [isSent, setSent] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const sending = useRef(false);
  const draftId = useRef<number | undefined>(undefined);
  /** The request whose answer was lost; a resend must repeat it exactly. */
  const unanswered = useRef<Booking | undefined>(undefined);
  const hasLoadedDoctors = useRef(false);

  const loadDoctors = useCallback(async () => {
    setDoctorsState('loading');
    try {
      const [page, bookings] = await Promise.all([
        getDoctors(accessToken),
        // Only used for a suggestion, so the card works without it.
        getPatientBookings(accessToken).catch(() => null),
      ]);
      const last = (bookings?.content ?? [])
        .filter(booking => booking.healthProfileId === profileId)
        .sort((a, b) =>
          (b.createdAt ?? '').localeCompare(a.createdAt ?? ''),
        )[0];
      setDoctors(page.content);
      setDoctorsPage(0);
      setHasMoreDoctors(page.last === false);
      if (page.content.some(doctor => doctor.id === last?.doctorId)) {
        setDoctorId(last?.doctorId);
        setChoosingDoctor(false);
      }
      setDoctorsState('ready');
    } catch {
      setDoctorsState('failed');
    }
  }, [accessToken, profileId]);
  useEffect(() => {
    // A renewed access token must not reset the doctor the user chose.
    if (hasLoadedDoctors.current) return;
    hasLoadedDoctors.current = true;
    loadDoctors();
  }, [loadDoctors]);

  async function loadMoreDoctors() {
    try {
      const page = await getDoctors(accessToken, doctorsPage + 1);
      setDoctors(current => [...current, ...page.content]);
      setDoctorsPage(current => current + 1);
      setHasMoreDoctors(page.last === false);
    } catch {
      setError('Chưa tải thêm được bác sĩ. Vui lòng thử lại.');
    }
  }

  const isClinic = requestType === 'OFFLINE_CLINIC';
  const isoDate = vietnamDateQuery(date);
  useEffect(() => {
    setCapacity(undefined);
    if (!isClinic || !doctorId || !isoDate) return;
    let active = true;
    getBookingCapacity(accessToken, doctorId, isoDate)
      .then(value => active && setCapacity(value))
      .catch(() => active && setCapacity('failed'));
    return () => {
      active = false;
    };
  }, [accessToken, doctorId, isClinic, isoDate, capacityTry]);

  const doctor = doctors.find(item => item.id === doctorId);
  const day = isoDate ? dayOption(isoDate) : undefined;
  const seats = capacity && capacity !== 'failed' ? capacity : null;
  const isFull = (slot: string) =>
    seats
      ? (slot < '12:00' ? seats.morningRemaining : seats.afternoonRemaining) <=
        0
      : false;
  const preferredAt = preferredAtFromDayAndTime(day, time);
  const isLocked = isSending || isUnanswered;
  // After a lost answer the server decides, not the seats left by then.
  const canSend =
    !isSending &&
    (isUnanswered ||
      (doctor !== undefined &&
        (!isClinic ||
          (preferredAt !== undefined &&
            seats !== null &&
            !isFull(time ?? '')))));

  async function send() {
    if (sending.current || !doctorId) return;
    sending.current = true;
    setSending(true);
    setError(null);
    const booking: Booking = unanswered.current ?? {
      doctorId,
      requestType,
      preferredAt: isClinic ? preferredAt : undefined,
      preferredTimeNote: isClinic
        ? preferredTimeNote(day, time)
        : wish.trim() || undefined,
      message: message.trim() || undefined,
      shareMedicines,
    };
    try {
      if (draftId.current === undefined) {
        const created = await createActionDraft(
          accessToken,
          profileId,
          {
            type: 'FOLLOW_UP_BOOKING',
            followUp: { prescriptionDate, suggestedDate: followUp.date },
          },
          familyId,
        );
        draftId.current = created.id;
      }
    } catch (cause) {
      setError(
        cause instanceof ApiError
          ? cause.message
          : 'Chưa gửi được yêu cầu. Kiểm tra kết nối rồi thử lại.',
      );
      finish();
      return;
    }
    try {
      await confirmActionDraft(
        accessToken,
        draftId.current,
        { booking },
        familyId,
      );
      setUnanswered(false);
      setSent(true);
    } catch (cause) {
      await explain(cause, draftId.current, booking);
    }
    finish();
  }

  function finish() {
    sending.current = false;
    setSending(false);
  }

  async function explain(cause: unknown, id: number, booking: Booking) {
    if (
      !(cause instanceof ApiError) ||
      cause.status < 400 ||
      cause.status >= 500
    ) {
      unanswered.current = booking;
      setUnanswered(true);
      setError(NO_ANSWER);
      return;
    }
    if (cause.status === 409) {
      const current = await getActionDraft(accessToken, id, familyId).catch(
        () => null,
      );
      if (current?.status === 'CONFIRMED') {
        setUnanswered(false);
        setSent(true);
        return;
      }
      if (current && current.status !== 'PENDING') {
        draftId.current = undefined;
      }
    }
    unanswered.current = undefined;
    setUnanswered(false);
    setError(cause.message);
    setTime(undefined);
    setCapacityTry(count => count + 1);
  }

  const text = { color: colors.text };
  const secondary = { color: colors.textSecondary };
  if (isSent && doctor) {
    const when = isClinic
      ? `${time}, ${date}`
      : wish.trim() || 'chưa ghi thời gian';
    return (
      <View style={styles.root}>
        <View style={[styles.card, cardSurface(colors)]}>
          <CareNotice colors={colors} tone="success">
            Đã gửi yêu cầu, chờ bác sĩ xác nhận.
          </CareNotice>
          <Text style={[styles.heading, text]}>{doctorLabel(doctor)}</Text>
          <Text style={[styles.small, secondary]}>
            {`Khám cho ${profileName} · ${when} · ${requestTypeText(
              requestType,
            )}`}
          </Text>
        </View>
        <CareButton colors={colors} label="Xem lịch thuốc" onPress={onDone} />
      </View>
    );
  }

  return (
    <View style={styles.root}>
      <View style={[styles.card, cardSurface(colors)]}>
        <Text style={[styles.small, secondary]}>
          {`Tái khám cho ${profileName}, trên đơn ghi`}
        </Text>
        <Text style={[styles.heading, text]}>{`“${followUp.source}”`}</Text>
        {!followUp.date ? (
          <Text style={[styles.small, secondary]}>
            Đơn không ghi rõ ngày. Bạn chọn ngày nếu muốn hẹn khám.
          </Text>
        ) : followUp.basis === 'today' ? (
          <Text style={[styles.small, secondary]}>
            Tính từ hôm nay vì chưa đọc được ngày trên đơn.
          </Text>
        ) : null}
        {followUp.date ? (
          <Text style={[styles.small, secondary]}>
            Bạn có muốn gửi yêu cầu khám luôn không?
          </Text>
        ) : null}
      </View>

      <View style={[styles.card, cardSurface(colors)]}>
        <View style={styles.summary}>
          <View style={styles.summaryText}>
            <Text style={[styles.heading, text]}>
              {doctor ? doctorLabel(doctor) : 'Chưa chọn bác sĩ'}
            </Text>
            <Text style={[styles.small, secondary]}>
              {[
                requestTypeText(requestType),
                isClinic
                  ? isoDate
                    ? dayText(isoDate)
                    : 'chưa chọn ngày'
                  : null,
              ]
                .filter(Boolean)
                .join(' · ')}
            </Text>
            {message.trim() && !isChanging ? (
              <Text style={[styles.small, secondary]}>
                {`Lời nhắn: “${message.trim()}”`}
              </Text>
            ) : null}
          </View>
          <CareButton
            colors={colors}
            label={isChanging ? 'Thu gọn' : 'Thay đổi'}
            accessibilityLabel={
              isChanging
                ? 'Thu gọn các lựa chọn tái khám'
                : 'Thay đổi bác sĩ, hình thức, ngày hoặc lời nhắn'
            }
            variant="link"
            disabled={isLocked}
            onPress={() => setChanging(current => !current)}
          />
        </View>

        {isChanging ? (
          <>
            <Text style={[styles.heading, text]}>Hình thức</Text>
            <View style={styles.chips}>
              {TYPES.map(type => (
                <Chip
                  key={type}
                  colors={colors}
                  label={requestTypeText(type)}
                  selected={type === requestType}
                  disabled={isLocked}
                  onPress={() => setRequestType(type)}
                />
              ))}
            </View>
          </>
        ) : null}
        {isClinic && (isChanging || !followUp.date) ? (
          <PickerShortcut
            colors={colors}
            mode="date"
            format="display-date"
            label="Ngày khám"
            value={date}
            minimumDate={new Date()}
            disabled={isLocked}
            onChange={value => {
              setDate(value);
              setTime(undefined);
            }}
          />
        ) : null}
        {isChanging ? (
          <Field
            colors={colors}
            label="Lời nhắn cho bác sĩ"
            placeholder="Không bắt buộc"
            maxLength={500}
            value={message}
            disabled={isLocked}
            onChangeText={setMessage}
          />
        ) : null}
        {doctorsState === 'loading' ? (
          <ActivityIndicator color={colors.primary} />
        ) : doctorsState === 'failed' ? (
          <>
            <Text style={[styles.small, { color: colors.error }]}>
              Chưa tải được danh sách bác sĩ.
            </Text>
            <CareButton
              colors={colors}
              label="Tải lại danh sách bác sĩ"
              variant="link"
              onPress={loadDoctors}
            />
          </>
        ) : isChanging || isChoosingDoctor ? (
          <>
            <Text style={[styles.heading, text]}>Bác sĩ</Text>
            {doctors.length === 0 ? (
              <Text style={[styles.small, secondary]}>
                Chưa có bác sĩ nhận lịch.
              </Text>
            ) : null}
            <View style={styles.chips}>
              {doctors.map(item => (
                <Chip
                  key={item.id}
                  colors={colors}
                  label={doctorLabel(item)}
                  selected={item.id === doctorId}
                  disabled={isLocked}
                  onPress={() => {
                    setDoctorId(item.id);
                    setChoosingDoctor(false);
                  }}
                />
              ))}
            </View>
            {hasMoreDoctors ? (
              <CareButton
                colors={colors}
                label="Xem thêm bác sĩ"
                variant="link"
                disabled={isLocked}
                onPress={loadMoreDoctors}
              />
            ) : null}
          </>
        ) : null}

        {!isClinic ? (
          <Field
            colors={colors}
            label="Thời gian mong muốn"
            placeholder="Ví dụ: buổi tối sau 19 giờ"
            maxLength={300}
            value={wish}
            disabled={isLocked}
            onChangeText={setWish}
          />
        ) : !isoDate || !doctorId ? null : capacity === 'failed' ? (
          <CareButton
            colors={colors}
            label="Chưa xem được chỗ trống. Thử lại"
            variant="link"
            onPress={() => setCapacityTry(count => count + 1)}
          />
        ) : seats ? (
          <>
            <Text style={[styles.small, secondary]}>
              {`Chọn giờ khám. Sáng ${seatsText(
                seats.morningRemaining,
              )} · Chiều ${seatsText(seats.afternoonRemaining)}`}
            </Text>
            <View style={styles.chips}>
              {preferredTimes.map(slot => {
                const isPast = !preferredAtFromDayAndTime(day, slot);
                const note = isFull(slot)
                  ? 'hết chỗ'
                  : isPast
                  ? 'đã qua'
                  : null;
                return (
                  <Chip
                    key={slot}
                    colors={colors}
                    label={note ? `${slot}, ${note}` : slot}
                    selected={slot === time}
                    disabled={isLocked || note !== null}
                    onPress={() => setTime(slot)}
                  />
                );
              })}
            </View>
          </>
        ) : (
          <ActivityIndicator color={colors.primary} />
        )}
        <CheckRow
          colors={colors}
          label="Gửi kèm danh sách thuốc cho bác sĩ"
          checked={shareMedicines}
          disabled={isLocked}
          onPress={() => setShareMedicines(current => !current)}
        />
      </View>

      {error ? (
        <Text
          accessibilityRole="alert"
          style={[styles.small, { color: colors.error }]}
        >
          {error}
        </Text>
      ) : null}
      <CareButton
        colors={colors}
        label="Gửi yêu cầu tái khám"
        disabled={!canSend}
        busy={isSending}
        onPress={send}
      />
      <CareButton
        colors={colors}
        label="Để sau"
        variant="outline"
        disabled={isSending}
        onPress={onSkip}
      />
    </View>
  );
}

function Chip({
  colors,
  label,
  selected,
  disabled,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  selected: boolean;
  disabled: boolean;
  onPress: () => void;
}) {
  const color = selected
    ? colors.primary
    : disabled
    ? colors.textMuted
    : colors.text;
  return (
    <Pressable
      accessibilityLabel={label}
      accessibilityRole="button"
      accessibilityState={{ selected, disabled }}
      disabled={disabled}
      onPress={onPress}
      style={[
        styles.chip,
        {
          backgroundColor: selected
            ? colors.primarySoft
            : disabled
            ? colors.surfaceLow
            : colors.surface,
          borderColor: selected ? colors.primary : colors.outline,
        },
      ]}
    >
      <Text style={[styles.chipText, { color }]}>{label}</Text>
    </Pressable>
  );
}

function Field({
  colors,
  label,
  placeholder,
  maxLength,
  value,
  disabled,
  onChangeText,
}: {
  colors: MediCareColors;
  label: string;
  placeholder: string;
  maxLength: number;
  value: string;
  disabled: boolean;
  onChangeText: (value: string) => void;
}) {
  return (
    <View style={styles.field}>
      <Text style={[styles.chipText, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
        accessibilityLabel={label}
        editable={!disabled}
        maxLength={maxLength}
        multiline
        onChangeText={onChangeText}
        placeholder={placeholder}
        placeholderTextColor={colors.textMuted}
        style={[
          styles.input,
          {
            backgroundColor: colors.background,
            borderColor: colors.outline,
            color: colors.text,
          },
        ]}
        value={value}
      />
    </View>
  );
}

function dayText(isoDate: string) {
  return `${weekdays[new Date(isoDate).getUTCDay()]} ${displayIsoDate(
    isoDate,
  )}`;
}

function seatsText(remaining: number) {
  return remaining > 0 ? `còn ${remaining} chỗ` : 'đã hết chỗ';
}

function doctorLabel(doctor: DoctorSummary) {
  const name = /^bs\b/i.test(doctor.fullName)
    ? doctor.fullName
    : `BS. ${doctor.fullName}`;
  return [name, doctor.specialty].filter(Boolean).join(' · ');
}

/** The booking screen's day label, for a day further away than its list. */
function dayOption(isoDate: string) {
  const [year, month, day] = isoDate.split('-').map(Number);
  const noonTheDayBefore = new Date(Date.UTC(year, month - 1, day - 1, 5));
  return upcomingDays(noonTheDayBefore, 1)[0];
}

const styles = StyleSheet.create({
  root: { gap: spacing.sm },
  card: { padding: spacing.md, gap: spacing.xs },
  heading: typography.section,
  summary: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  summaryText: { flex: 1 },
  small: typography.bodySmall,
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  chip: {
    minHeight: 48,
    maxWidth: '100%',
    justifyContent: 'center',
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  chipText: typography.label,
  field: { gap: spacing.xxs },
  input: {
    ...typography.body,
    minHeight: 48,
    borderRadius: radius.sm,
    borderWidth: 1,
    paddingHorizontal: spacing.md,
  },
});
