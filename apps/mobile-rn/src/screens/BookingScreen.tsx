import React, {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import {
  ActivityIndicator,
  Alert,
  Keyboard,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  useWindowDimensions,
  View,
} from 'react-native';
import {
  approveBooking,
  cancelBooking,
  completeBooking,
  confirmBookingSchedule,
  createBooking,
  declineBookingReschedule,
  getBookingCapacity,
  getDoctorBookings,
  getDoctors,
  getPatientBookings,
  requestBookingReschedule,
  rejectBooking,
  restrictBooking,
  unrestrictBooking,
  type Booking,
  type BookingCapacity,
  type CreateBookingRequest,
  type DoctorSummary,
} from '../api/booking';
import type { AuthSession } from '../api/auth';
import { ApiError } from '../api/http';
import { RetryBanner } from '../components/RetryBanner';
import { PickerShortcut } from '../components/PickerShortcut';
import { CollapsedBookingRow } from '../components/CollapsedBookingRow';
import {
  maskAppointmentTime,
  type AppointmentDateTimeInput,
} from './appointmentDateTime';
import { maskDisplayDate } from './localCalendarDate';
import { DoctorProfileScreen } from './DoctorProfileScreen';
import { bookingReasons, hasReason, toggleReason } from './bookingReasons';
import { lastDoctorId } from './lastDoctor';
import {
  defaultVietnamAppointmentDateTime,
  parseVietnamAppointmentDateTime,
  preferredAtFromDayAndTime,
  preferredTimeNote,
  preferredTimes,
  requestTypeText,
  shortVietnamDate,
  upcomingDays,
  BOOKABLE_DAY_COUNT,
  QUICK_DAY_COUNT,
  vietnamDateQuery,
  vietnamDateQueryFromInstant,
  vietnamDateTimeInput,
  vietnamDateTimeInputFromNote,
  vietnamShiftForInstant,
  type DayOption,
} from './bookingTime';
import {
  cardSurface,
  domainColors,
  getColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { formatRelativeTime } from '../ui/relativeTime';
import { AVATAR_TEXT_MAX_SCALE } from '../ui/a11y';

// Static button fill for StyleSheet; the app ships one tested light palette.
const lightColors = getColors('light');

type BookingAction =
  | 'approve'
  | 'reject'
  | 'cancel'
  | 'confirm'
  | 'complete'
  | 'restrict'
  | 'unrestrict'
  | 'reschedule'
  | 'acceptReschedule'
  | 'declineReschedule';
type BookingActionDraft = {
  bookingId: number;
  type: 'reject' | 'cancel' | 'confirm' | 'reschedule' | 'declineReschedule';
  reason: string;
  dateTime: AppointmentDateTimeInput;
  location: string;
  note: string;
};

export function BookingScreen({
  colors,
  accessToken,
  profileId,
  profileName,
  familyName,
  familyId,
  canEdit,
  role,
  startWithRequest = false,
  doctorView,
  doctorName,
  contactName,
  onBack,
  onChangePerson,
  onOpenConsultation,
  onOpenNotifications,
  initialDoctorId,
  focusBookingId,
  initialNote,
  initialDoctorProfileId,
  onOpenArticle,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId?: number | null;
  profileName?: string;
  familyName?: string;
  familyId?: number | null;
  canEdit: boolean;
  role: AuthSession['user']['role'];
  startWithRequest?: boolean;
  /** Doctor tabs: the queue (needs a reply, today) or the working schedule. */
  doctorView?: 'queue' | 'schedule';
  doctorName?: string;
  /** The signed-in account, shown as the contact on a new request. */
  contactName?: string;
  onBack?: () => void;
  /** Opens the person switcher from the booking form. */
  onChangePerson?: () => void;
  onOpenConsultation: (booking: Booking) => void;
  onOpenNotifications?: () => void;
  /** Prefills the request form, e.g. "Đặt khám" from an article's author card. */
  initialDoctorId?: number;
  focusBookingId?: number;
  initialNote?: string;
  /** Opens straight on this doctor's profile; Back then leaves the screen. */
  initialDoctorProfileId?: number;
  /** Opens one of the doctor's articles from the profile. */
  onOpenArticle?: (articleId: number) => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compact = width < 390 || fontScale >= 1.3;
  const isDoctor = role === 'DOCTOR';
  const canCreatePatientBooking =
    !isDoctor && canEdit && typeof profileId === 'number' && profileId > 0;
  const [doctors, setDoctors] = useState<DoctorSummary[]>([]);
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [bookingsPage, setBookingsPage] = useState(0);
  const [moreBookings, setMoreBookings] = useState(false);
  const [doctorsPage, setDoctorsPage] = useState(0);
  const [moreDoctors, setMoreDoctors] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [isLoading, setLoading] = useState(true);
  const [isSaving, setSaving] = useState(false);
  const [isFormOpen, setFormOpen] = useState(
    startWithRequest && canCreatePatientBooking,
  );
  const [selectedDoctorProfileId, setSelectedDoctorProfileId] = useState<
    number | null
  >(initialDoctorProfileId ?? null);
  // The profile was the entry point, so Back goes to where the user came from.
  const profileIsEntry = useRef(Boolean(initialDoctorProfileId));
  const [actionId, setActionId] = useState<number | null>(null);
  const [actionDraft, setActionDraft] = useState<BookingActionDraft | null>(
    null,
  );
  const [error, setError] = useState<string | null>(null);
  const bookingLoadGeneration = useRef(0);
  const [refreshing, setRefreshing] = useState(false);
  const detailTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const clearDetailTimer = useCallback(() => {
    if (detailTimer.current !== null) clearTimeout(detailTimer.current);
    detailTimer.current = null;
  }, []);
  // Problems with the form stay beside the send button, where the user is.
  const sendingRequest = useRef(false);
  const pendingSubmission = useRef<{ payload: string; key: string } | null>(
    null,
  );
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [created, setCreated] = useState(false);
  const scroll = useRef<React.ElementRef<typeof ScrollView>>(null);
  const viewport = useRef<React.ElementRef<typeof View>>(null);
  const actionForm = useRef<React.ElementRef<typeof View>>(null);
  const [keyboardTop, setKeyboardTop] = useState<number>();
  const [keyboardInset, setKeyboardInset] = useState(0);
  const scrollOffset = useRef(0);
  useEffect(() => {
    const show = Keyboard.addListener(
      'keyboardDidShow',
      ({ endCoordinates }) => {
        setKeyboardTop(endCoordinates.screenY);
        setKeyboardInset(endCoordinates.height);
      },
    );
    const hide = Keyboard.addListener('keyboardDidHide', () => {
      setKeyboardTop(undefined);
      setKeyboardInset(0);
    });
    return () => {
      show.remove();
      hide.remove();
    };
  }, []);
  useEffect(() => {
    if (!actionDraft?.bookingId || !actionForm.current) return;
    const frame = requestAnimationFrame(() => {
      viewport.current?.measureInWindow((_left, top, _width, visibleHeight) => {
        actionForm.current?.measureInWindow((_x, y, _w, height) => {
          const bottom = Math.min(top + visibleHeight, keyboardTop ?? Infinity);
          const overlap = y + height + spacing.md - bottom;
          // If the entire form cannot fit, reveal its first field on opening.
          const delta = keyboardTop
            ? overlap
            : Math.min(overlap, y - top - spacing.md);
          if (delta > 0) {
            scroll.current?.scrollTo({
              y: scrollOffset.current + delta,
              animated: true,
            });
          }
        });
      });
    });
    return () => cancelAnimationFrame(frame);
  }, [keyboardTop, actionDraft?.bookingId, actionDraft?.type]);

  const [draft, setDraft] = useState<CreateBookingRequest>(() =>
    emptyDraft(profileId, initialDoctorId, initialNote),
  );
  // On the schedule tab, the one request shown with all its details.
  const [openBookingId, setOpenBookingId] = useState<number | null>(null);
  const suggestedDoctorId = useMemo(() => {
    const id = lastDoctorId(bookings, profileId);
    return doctors.some(doctor => doctor.id === id) ? id : undefined;
  }, [bookings, doctors, profileId]);
  useEffect(() => {
    if (!suggestedDoctorId) return;
    // Only fills an empty choice, and only for the person it belongs to.
    setDraft(current =>
      current.doctorId || current.healthProfileId !== profileId
        ? current
        : { ...current, doctorId: suggestedDoctorId },
    );
  }, [suggestedDoctorId, profileId, draft.doctorId, draft.healthProfileId]);
  const firstReset = useRef(true);

  useEffect(() => {
    // The first run would only undo the initial state above.
    if (firstReset.current) {
      firstReset.current = false;
      return;
    }
    profileIsEntry.current = false;
    setFormOpen(startWithRequest && canCreatePatientBooking);
    setSelectedDoctorProfileId(null);
    setDraft(emptyDraft(profileId, initialDoctorId, initialNote));
    setError(null);
    setCreated(false);
  }, [
    canCreatePatientBooking,
    initialDoctorId,
    initialNote,
    profileId,
    startWithRequest,
  ]);

  const load = useCallback(async () => {
    const generation = ++bookingLoadGeneration.current;
    clearDetailTimer();
    // Bound the entire notification lookup, including pagination and reading
    // the response body, even if the native network promise never settles.
    if (focusBookingId) {
      detailTimer.current = setTimeout(() => {
        if (bookingLoadGeneration.current !== generation) return;
        bookingLoadGeneration.current += 1;
        detailTimer.current = null;
        setBookings([]);
        setMoreBookings(false);
        setActionDraft(null);
        setError('Tải lịch hẹn quá lâu. Kiểm tra kết nối rồi thử lại.');
        setLoading(false);
        setRefreshing(false);
      }, 15000);
    }
    const isCurrentRequest = () => bookingLoadGeneration.current === generation;
    setLoading(true);
    setError(null);
    try {
      if (focusBookingId) {
        // Only search the caller's authorized pages. Bound automatic work on slow links.
        const fetchPage = isDoctor ? getDoctorBookings : getPatientBookings;
        let page = 0;
        let result = await fetchPage(accessToken, page);
        while (
          result.last === false &&
          page < 4 &&
          !result.content.some(item => item.id === focusBookingId)
        ) {
          if (!isCurrentRequest()) return;
          result = await fetchPage(accessToken, ++page);
        }
        if (!isCurrentRequest()) return;
        setBookings(result.content.filter(item => item.id === focusBookingId));
        setBookingsPage(page);
        setMoreBookings(result.last === false);
      } else if (isDoctor) {
        const result = await getDoctorBookings(accessToken);
        if (!isCurrentRequest()) return;
        setBookings(result.content);
        setBookingsPage(0);
        setMoreBookings(result.last === false);
      } else {
        const [doctorPage, bookingPage] = await Promise.all([
          getDoctors(accessToken),
          getPatientBookings(accessToken),
        ]);
        if (!isCurrentRequest()) return;
        setDoctors(doctorPage.content);
        setDoctorsPage(0);
        setMoreDoctors(doctorPage.last === false);
        setBookings(bookingPage.content);
        setBookingsPage(0);
        setMoreBookings(bookingPage.last === false);
      }
    } catch (requestError) {
      if (!isCurrentRequest()) return;
      if (focusBookingId) {
        setBookings([]);
        setMoreBookings(false);
        setActionDraft(null);
      }
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : focusBookingId
          ? 'Không tải được lịch hẹn. Kiểm tra kết nối rồi thử lại.'
          : 'Không thể tải dữ liệu tư vấn.',
      );
    } finally {
      if (isCurrentRequest()) {
        clearDetailTimer();
        setLoading(false);
        setRefreshing(false);
      }
    }
  }, [accessToken, isDoctor, focusBookingId, clearDetailTimer]);

  async function loadMoreBookings() {
    if (!moreBookings || loadingMore) return;
    setLoadingMore(true);
    try {
      const next = bookingsPage + 1;
      const result = isDoctor
        ? await getDoctorBookings(accessToken, next)
        : await getPatientBookings(accessToken, next);
      setBookings(current => [...current, ...result.content]);
      setBookingsPage(next);
      setMoreBookings(result.last === false);
    } catch (cause) {
      setError(
        cause instanceof ApiError
          ? cause.message
          : 'Không thể tải thêm yêu cầu tư vấn.',
      );
    } finally {
      setLoadingMore(false);
    }
  }

  async function loadMoreDoctors() {
    if (!moreDoctors || loadingMore) return;
    setLoadingMore(true);
    try {
      const next = doctorsPage + 1;
      const result = await getDoctors(accessToken, next);
      setDoctors(current => [...current, ...result.content]);
      setDoctorsPage(next);
      setMoreDoctors(result.last === false);
    } catch (cause) {
      setError(
        cause instanceof ApiError
          ? cause.message
          : 'Không thể tải thêm bác sĩ.',
      );
    } finally {
      setLoadingMore(false);
    }
  }

  useEffect(() => {
    load();
    return () => {
      // A notification target or session changed, or this screen was closed.
      // Ignore any response still in flight for the previous request.
      bookingLoadGeneration.current += 1;
      clearDetailTimer();
    };
  }, [load, clearDetailTimer]);

  useEffect(() => {
    setSubmitError(null);
  }, [draft.doctorId, draft.note, draft.preferredAt, isFormOpen]);

  async function save() {
    if (sendingRequest.current) return;
    if (
      !canCreatePatientBooking ||
      !profileId ||
      draft.healthProfileId !== profileId
    ) {
      setFormOpen(false);
      setDraft(emptyDraft(profileId));
      setError('Hồ sơ này không có quyền gửi yêu cầu tư vấn.');
      return;
    }
    if (!draft.doctorId) {
      setSubmitError('Chọn một bác sĩ trước khi gửi yêu cầu.');
      return;
    }
    if (!draft.note.trim()) {
      setSubmitError(
        'Nhập lý do khám, ví dụ triệu chứng và từ khi nào, để bác sĩ nắm tình hình.',
      );
      return;
    }
    sendingRequest.current = true;
    setSaving(true);
    setSubmitError(null);
    try {
      const preferredAt =
        draft.requestType === 'OFFLINE_CLINIC' ? draft.preferredAt : undefined;
      const body = {
        ...draft,
        healthProfileId: profileId,
        familyId: familyId ?? undefined,
        note: draft.note.trim(),
        preferredTimeNote: draft.preferredTimeNote?.trim() || undefined,
        preferredAt,
      };
      const payload = JSON.stringify(body);
      const replay = pendingSubmission.current?.payload === payload;
      // An acknowledged booking may already occupy the last slot. Replay the
      // same key on the server before applying new-request availability checks.
      if (preferredAt && !replay) {
        const date = vietnamDateQueryFromInstant(preferredAt);
        const shift = vietnamShiftForInstant(preferredAt);
        if (!date || !shift) {
          setSubmitError('Chọn lại ngày và giờ khám hợp lệ.');
          return;
        }
        try {
          const capacity = await getBookingCapacity(
            accessToken,
            draft.doctorId,
            date,
          );
          if (remainingForShift(capacity, shift) <= 0) {
            setSubmitError(
              `Buổi ${
                shift === 'morning' ? 'sáng' : 'chiều'
              } đã đủ chỗ. Chọn giờ hoặc ngày khác.`,
            );
            return;
          }
        } catch {
          setSubmitError(
            'Chưa kiểm tra được sức chứa. Hãy thử lại trước khi gửi lịch khám.',
          );
          return;
        }
      }
      if (!replay) {
        pendingSubmission.current = {
          payload,
          key: `rn-${Date.now()}-${Math.random().toString(36).slice(2, 12)}`,
        };
      }
      await createBooking(accessToken, {
        ...body,
        clientRequestId: pendingSubmission.current!.key,
      });
      pendingSubmission.current = null;
      setFormOpen(false);
      setCreated(true);
      scroll.current?.scrollTo({ y: 0, animated: false });
      setDraft(current =>
        current.healthProfileId === profileId ? emptyDraft(profileId) : current,
      );
      await load();
    } catch (requestError) {
      setSubmitError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Chưa nhận được xác nhận. Giữ nguyên thông tin và bấm Gửi yêu cầu để kiểm tra lại.',
      );
    } finally {
      sendingRequest.current = false;
      setSaving(false);
    }
  }

  async function runAction(item: Booking, action: BookingAction) {
    if (actionId !== null) return;
    const input = actionDraft?.bookingId === item.id ? actionDraft : null;
    if (
      (action === 'reject' || action === 'declineReschedule') &&
      (!input?.reason.trim() || input.reason.trim().length > 2000)
    ) {
      setActionError('Nhập lý do (tối đa 2000 ký tự).');
      return;
    }
    if ((action === 'confirm' || action === 'reschedule') && !input) return;
    const scheduledAt =
      (action === 'confirm' || action === 'reschedule') && input
        ? parseVietnamAppointmentDateTime(input.dateTime)
        : action === 'acceptReschedule'
        ? item.rescheduleRequestedAt ?? null
        : null;
    if (
      (action === 'confirm' ||
        action === 'reschedule' ||
        action === 'acceptReschedule') &&
      (!scheduledAt ||
        (action === 'confirm' &&
          item.requestType === 'OFFLINE_CLINIC' &&
          !input?.location.trim()))
    ) {
      setActionError(
        action === 'confirm' && item.requestType === 'OFFLINE_CLINIC'
          ? 'Chọn ngày giờ trong tương lai và nhập địa điểm khám.'
          : 'Chọn ngày giờ trong tương lai.',
      );
      return;
    }
    setActionId(item.id);
    setError(null);
    setActionError(null);
    try {
      if (action === 'approve') await approveBooking(accessToken, item.id);
      else if (action === 'reject')
        await rejectBooking(accessToken, item.id, input!.reason.trim());
      else if (action === 'cancel')
        await cancelBooking(accessToken, item.id, input?.reason.trim());
      else if (
        action === 'confirm' ||
        action === 'reschedule' ||
        action === 'acceptReschedule'
      ) {
        if (item.requestType === 'OFFLINE_CLINIC') {
          const date = vietnamDateQueryFromInstant(scheduledAt!);
          const shift = vietnamShiftForInstant(scheduledAt!);
          if (!date || !shift) {
            setActionError('Chọn lại ngày và giờ khám hợp lệ.');
            return;
          }
          try {
            const capacity = await getBookingCapacity(
              accessToken,
              item.doctorId,
              date,
            );
            if (
              remainingForShift(capacity, shift) <= 0 &&
              !occupiesShift(item, date, shift)
            ) {
              setActionError(
                `Buổi ${
                  shift === 'morning' ? 'sáng' : 'chiều'
                } đã đủ chỗ. Chọn giờ khác hoặc từ chối đề xuất này.`,
              );
              return;
            }
          } catch {
            setActionError(
              'Chưa kiểm tra được sức chứa. Hãy thử lại trước khi xác nhận lịch.',
            );
            return;
          }
        }
        if (action === 'reschedule') {
          await requestBookingReschedule(accessToken, item.id, scheduledAt!);
        } else {
          await confirmBookingSchedule(accessToken, item.id, {
            scheduledAt: scheduledAt!,
            confirmedLocation:
              action === 'acceptReschedule'
                ? item.confirmedLocation
                : input?.location.trim() || undefined,
            confirmedNote:
              action === 'acceptReschedule'
                ? item.confirmedNote
                : input?.note.trim() || undefined,
          });
        }
      } else if (action === 'declineReschedule') {
        await declineBookingReschedule(
          accessToken,
          item.id,
          input!.reason.trim(),
        );
      } else if (action === 'complete')
        await completeBooking(accessToken, item.id);
      else if (action === 'restrict')
        await restrictBooking(accessToken, item.id);
      else await unrestrictBooking(accessToken, item.id);
      Keyboard.dismiss();
      setActionDraft(null);
      setOpenBookingId(null);
      await load();
    } catch (requestError) {
      const message =
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể cập nhật yêu cầu tư vấn.';
      // Errors from an open form show inside it; others at the top.
      if (input) setActionError(message);
      else setError(message);
    } finally {
      setActionId(null);
    }
  }

  if (
    selectedDoctorProfileId !== null &&
    (canCreatePatientBooking || profileIsEntry.current)
  ) {
    return (
      <DoctorProfileScreen
        accessToken={accessToken}
        doctorId={selectedDoctorProfileId}
        colors={colors}
        onBack={() => {
          if (profileIsEntry.current && onBack) {
            onBack();
            return;
          }
          setSelectedDoctorProfileId(null);
        }}
        onSelect={
          canCreatePatientBooking
            ? () => {
                profileIsEntry.current = false;
                setDraft(current => ({
                  ...current,
                  doctorId: selectedDoctorProfileId,
                }));
                setSelectedDoctorProfileId(null);
                setFormOpen(true);
              }
            : undefined
        }
        onOpenArticle={onOpenArticle}
      />
    );
  }

  const tabView = isDoctor ? doctorView : undefined;
  const pendingBookings = bookings.filter(item => item.status === 'PENDING');
  const rescheduleBookings = bookings
    .filter(
      item => item.status === 'APPROVED' && Boolean(item.rescheduleRequestedAt),
    )
    .sort((left, right) =>
      (left.rescheduleRequestedAt ?? '').localeCompare(
        right.rescheduleRequestedAt ?? '',
      ),
    );
  const queueBookings = [...rescheduleBookings, ...pendingBookings];
  const todayBookings = bookings
    .filter(item => isTodayVisit(item))
    .sort(byScheduledAt);
  // A proposed new time waits for an answer, so it is neither folded away nor
  // offered as a visit to complete.
  const settledBookings = bookings.filter(
    item => item.status !== 'PENDING' && !rescheduleBookings.includes(item),
  );
  const overdueBookings = settledBookings
    .filter(item => isOverdueVisit(item))
    .sort(byScheduledAt);
  const upcomingBookings = settledBookings
    .filter(item => isUpcomingVisit(item))
    .sort(byScheduledAt);
  const handledBookings = settledBookings.filter(
    item => !isOverdueVisit(item) && !isUpcomingVisit(item),
  );
  const focused = focusBookingId
    ? bookings.find(item => item.id === focusBookingId)
    : undefined;
  const visibleBookings = focusBookingId
    ? focused
      ? [focused]
      : []
    : tabView === 'queue'
    ? queueBookings
    : tabView === 'schedule'
    ? [...rescheduleBookings, ...settledBookings]
    : isDoctor
    ? [
        ...pendingBookings,
        ...bookings.filter(item => item.status !== 'PENDING'),
      ]
    : bookings;
  const sectionOf = (item: Booking) =>
    item.status === 'PENDING'
      ? 'Cần phản hồi'
      : item.rescheduleRequestedAt
      ? 'Đề xuất đổi lịch'
      : 'Lịch và yêu cầu đã xử lý';

  const formVisible =
    isFormOpen && canCreatePatientBooking && !isLoading && !!profileId;
  const closeForm = () =>
    startWithRequest && onBack ? onBack() : setFormOpen(false);

  const renderRequest = (item: Booking, embedded = false) => (
    <>
      <BookingCard
        booking={item}
        colors={colors}
        embedded={embedded}
        isDoctor={isDoctor}
        canReschedule={
          !isDoctor && canEdit && item.healthProfileId === profileId
        }
        actionId={actionId}
        actionError={actionError}
        onAction={runAction}
        onOpenAction={type => {
          const scheduled = item.scheduledAt
            ? vietnamDateTimeInput(item.scheduledAt)
            : null;
          const proposed = item.rescheduleRequestedAt
            ? vietnamDateTimeInput(item.rescheduleRequestedAt)
            : null;
          const preferred = vietnamDateTimeInputFromNote(
            item.preferredTimeNote,
          );
          setActionError(null);
          setActionDraft({
            bookingId: item.id,
            type,
            reason: '',
            dateTime:
              type === 'reschedule'
                ? defaultVietnamAppointmentDateTime()
                : proposed ||
                  scheduled ||
                  preferred ||
                  defaultVietnamAppointmentDateTime(),
            location: item.confirmedLocation || '',
            note: item.confirmedNote || '',
          });
        }}
        onOpenConsultation={onOpenConsultation}
      />
      {actionDraft?.bookingId === item.id ? (
        <View ref={actionForm} collapsable={false}>
          <BookingActionForm
            colors={colors}
            accessToken={accessToken}
            booking={item}
            draft={actionDraft}
            error={actionError}
            busy={actionId !== null}
            onChange={setActionDraft}
            onCancel={() => setActionDraft(null)}
            onSubmit={() => runAction(item, actionDraft.type)}
          />
        </View>
      ) : null}
    </>
  );
  const toggleRequest = (item: Booking) => {
    setActionDraft(null);
    setActionError(null);
    setOpenBookingId(current => (current === item.id ? null : item.id));
  };
  const renderFoldedList = (items: Booking[]) => (
    <View style={[styles.todayList, cardSurface(colors)]}>
      {items.map((item, index) => {
        const isOpen = openBookingId === item.id;
        return (
          <React.Fragment key={item.id}>
            <CollapsedBookingRow
              colors={colors}
              title={item.healthProfileName || item.patientFullName}
              meta={[
                item.scheduledAt
                  ? shortVietnamDate(item.scheduledAt, isUpcomingVisit(item))
                  : shortVietnamDate(item.createdAt),
                item.note?.trim(),
              ]
                .filter(Boolean)
                .join(' · ')}
              status={bookingStatusText(item, true)}
              statusColor={statusColor(colors, item.status)}
              isOpen={isOpen}
              hint={isOpen ? 'Thu gọn chi tiết' : 'Xem chi tiết'}
              showDivider={isOpen || index < items.length - 1}
              onPress={() => toggleRequest(item)}
            />
            {isOpen ? renderRequest(item, true) : null}
          </React.Fragment>
        );
      })}
    </View>
  );

  return (
    <View
      ref={viewport}
      collapsable={false}
      style={[styles.screen, { backgroundColor: colors.background }]}
    >
      <ScrollView
        ref={scroll}
        contentContainerStyle={[
          styles.content,
          keyboardInset > 0 && { paddingBottom: keyboardInset + spacing.xxl },
        ]}
        onScroll={event => {
          scrollOffset.current = event.nativeEvent.contentOffset.y;
        }}
        scrollEventThrottle={16}
        style={styles.screen}
        keyboardShouldPersistTaps="handled"
        refreshControl={
          <RefreshControl
            refreshing={refreshing}
            onRefresh={() => {
              setRefreshing(true);
              load();
            }}
            colors={[colors.primary]}
          />
        }
      >
        {tabView ? (
          <View style={styles.header}>
            <View style={styles.headerBody}>
              {doctorName ? (
                <Text
                  numberOfLines={1}
                  style={[styles.eyebrow, { color: colors.textSecondary }]}
                >
                  BS. {doctorName.replace(/^(BS\.?|Bác sĩ)\s+/i, '')}
                </Text>
              ) : null}
              <Text
                accessibilityRole="header"
                style={[styles.tabTitle, { color: colors.text }]}
              >
                {tabView === 'queue' ? 'Hàng đợi khám' : 'Lịch làm việc'}
              </Text>
            </View>
            {onOpenNotifications ? (
              <Pressable
                accessibilityLabel="Thông báo"
                accessibilityRole="button"
                onPress={onOpenNotifications}
                style={({ pressed }) => [
                  styles.bellButton,
                  {
                    backgroundColor: colors.surface,
                    borderColor: colors.border,
                  },
                  pressed && styles.pressed,
                ]}
              >
                <Glyph name="bell" color={colors.text} size={22} />
              </Pressable>
            ) : null}
          </View>
        ) : (
          <View style={styles.header}>
            <Pressable
              accessibilityLabel="Quay lại"
              accessibilityRole="button"
              onPress={formVisible ? closeForm : onBack}
              style={styles.backButton}
            >
              <Glyph name="arrowLeft" color={colors.text} size={22} />
            </Pressable>
            <View style={styles.headerBody}>
              <Text style={[styles.title, { color: colors.text }]}>
                {focusBookingId
                  ? focused?.requestType === 'ONLINE_CHAT'
                    ? 'Chi tiết tư vấn'
                    : 'Chi tiết lịch khám'
                  : formVisible
                  ? 'Đặt khám'
                  : isDoctor
                  ? 'Yêu cầu tư vấn'
                  : 'Đặt khám và tư vấn'}
              </Text>
              {!compact && !focusBookingId ? (
                <Text
                  style={[styles.subtitle, { color: colors.textSecondary }]}
                >
                  {formVisible
                    ? 'Chọn bác sĩ và thời gian'
                    : isDoctor
                    ? 'Quản lý yêu cầu khám'
                    : 'Quản lý yêu cầu và lịch hẹn'}
                </Text>
              ) : null}
            </View>
            {canCreatePatientBooking && !focusBookingId && !isFormOpen ? (
              <Pressable
                accessibilityLabel="Tạo yêu cầu tư vấn"
                accessibilityRole="button"
                onPress={() => {
                  if (!canCreatePatientBooking) return;
                  setFormOpen(true);
                  setCreated(false);
                  setError(null);
                }}
                style={[styles.addButton, { backgroundColor: colors.primary }]}
              >
                <Text style={[styles.addText, { color: colors.onPrimary }]}>
                  +
                </Text>
              </Pressable>
            ) : null}
          </View>
        )}
        {tabView === 'queue' && !isLoading ? (
          <View style={styles.statRow}>
            <StatTile
              colors={colors}
              value={queueBookings.length}
              label="Cần phản hồi"
              tone={domainColors.appointment.primary}
            />
            <StatTile
              colors={colors}
              value={todayBookings.length}
              label="Lịch hôm nay"
              tone={colors.primary}
            />
            <StatTile
              colors={colors}
              value={bookings.filter(item => item.status === 'ACTIVE').length}
              label="Đang tư vấn"
              tone={colors.success}
            />
          </View>
        ) : null}
        {!isDoctor &&
        profileId &&
        !canEdit &&
        (!focusBookingId || focused?.healthProfileId === profileId) ? (
          <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
            Bạn chỉ có quyền xem hồ sơ đang chọn.
          </Text>
        ) : null}
        {error ? (
          <RetryBanner colors={colors} message={error} onRetry={load} />
        ) : null}
        {created ? (
          <Text
            accessibilityLiveRegion="polite"
            style={[styles.subtitle, { color: colors.success }]}
          >
            Đã gửi yêu cầu. Bạn sẽ nhận thông báo khi bác sĩ phản hồi.
          </Text>
        ) : null}
        {!profileId && !isDoctor ? (
          <Empty
            colors={colors}
            text="Hoàn tất hồ sơ y tế trước khi gửi yêu cầu tư vấn."
          />
        ) : isLoading ? (
          <ActivityIndicator
            accessibilityLabel="Đang tải yêu cầu tư vấn"
            color={colors.primary}
            style={styles.loader}
          />
        ) : (
          <>
            {isFormOpen && canCreatePatientBooking ? (
              <BookingForm
                colors={colors}
                accessToken={accessToken}
                profileName={profileName}
                familyName={familyName}
                contactName={contactName}
                doctors={doctors}
                suggestedDoctorId={suggestedDoctorId}
                hasMoreDoctors={moreDoctors}
                loadingMore={loadingMore}
                draft={draft}
                onChange={setDraft}
                onChangePerson={onChangePerson}
                onOpenDoctorProfile={setSelectedDoctorProfileId}
                onLoadMoreDoctors={loadMoreDoctors}
              />
            ) : null}
            {!isFormOpen &&
            !error &&
            (focusBookingId ? !focused : !isDoctor && bookings.length > 0) ? (
              <Text
                accessibilityRole="header"
                style={[styles.formTitle, { color: colors.text }]}
              >
                {focusBookingId
                  ? moreBookings
                    ? 'Chưa thấy lịch này. Tải thêm yêu cầu bên dưới.'
                    : 'Không tìm thấy lịch hẹn này.'
                  : 'Yêu cầu của tất cả hồ sơ'}
              </Text>
            ) : null}
            {focused &&
            !isDoctor &&
            focused.status === 'APPROVED' &&
            focused.healthProfileId &&
            focused.healthProfileId !== profileId &&
            onChangePerson ? (
              <Pressable
                accessibilityRole="button"
                onPress={onChangePerson}
                style={styles.actionButton}
              >
                <Text style={[styles.link, { color: colors.primary }]}>
                  {focused.healthProfileName?.trim()
                    ? `Chọn hồ sơ ${focused.healthProfileName.trim()} để đổi giờ hẹn`
                    : 'Chọn đúng hồ sơ để đổi giờ hẹn'}
                </Text>
              </Pressable>
            ) : null}
            {tabView === 'schedule' && overdueBookings.length > 0 ? (
              <>
                <Text
                  accessibilityRole="header"
                  style={[styles.formTitle, { color: colors.text }]}
                >
                  Cần hoàn tất
                </Text>
                {overdueBookings.map(item => (
                  <OverdueVisitCard
                    key={item.id}
                    booking={item}
                    colors={colors}
                    busy={actionId !== null}
                    isOpen={openBookingId === item.id}
                    onComplete={() =>
                      confirmComplete(item, () => runAction(item, 'complete'))
                    }
                    onToggle={() => toggleRequest(item)}
                  >
                    {renderRequest(item, true)}
                  </OverdueVisitCard>
                ))}
              </>
            ) : null}
            {tabView === 'schedule' && rescheduleBookings.length > 0 ? (
              <>
                <Text
                  accessibilityRole="header"
                  style={[styles.formTitle, { color: colors.text }]}
                >
                  Đề xuất đổi lịch
                </Text>
                {rescheduleBookings.map(item => (
                  <React.Fragment key={item.id}>
                    {renderRequest(item)}
                  </React.Fragment>
                ))}
              </>
            ) : null}
            {tabView === 'schedule' && upcomingBookings.length > 0 ? (
              <>
                <Text
                  accessibilityRole="header"
                  style={[styles.formTitle, { color: colors.text }]}
                >
                  Sắp tới
                </Text>
                {renderFoldedList(upcomingBookings)}
              </>
            ) : null}
            {tabView === 'schedule' && handledBookings.length > 0 ? (
              <>
                <Text
                  accessibilityRole="header"
                  style={[styles.formTitle, { color: colors.text }]}
                >
                  Đã xử lý
                </Text>
                {renderFoldedList(handledBookings)}
              </>
            ) : null}
            {!isFormOpen &&
              tabView !== 'schedule' &&
              visibleBookings.map((item, index) => (
                <React.Fragment key={item.id}>
                  {isDoctor &&
                  !focusBookingId &&
                  (index === 0 ||
                    sectionOf(item) !==
                      sectionOf(visibleBookings[index - 1])) ? (
                    <Text
                      accessibilityRole="header"
                      style={[styles.formTitle, { color: colors.text }]}
                    >
                      {sectionOf(item)}
                    </Text>
                  ) : null}
                  {renderRequest(item)}
                </React.Fragment>
              ))}
            {tabView === 'queue' && queueBookings.length === 0 && !error ? (
              <>
                <Text
                  accessibilityRole="header"
                  style={[styles.formTitle, { color: colors.text }]}
                >
                  Cần phản hồi
                </Text>
                <Empty colors={colors} text="Không có yêu cầu đang chờ." />
              </>
            ) : null}
            {tabView === 'queue' && !error ? (
              <>
                <Text
                  accessibilityRole="header"
                  style={[styles.formTitle, { color: colors.text }]}
                >
                  Hôm nay
                </Text>
                {todayBookings.length === 0 ? (
                  <Empty colors={colors} text="Hôm nay chưa có lịch hẹn." />
                ) : (
                  <View style={[styles.todayList, cardSurface(colors)]}>
                    {todayBookings.map((item, index) => (
                      <TodayVisitRow
                        key={item.id}
                        booking={item}
                        colors={colors}
                        showDivider={index < todayBookings.length - 1}
                        onOpenConsultation={onOpenConsultation}
                      />
                    ))}
                  </View>
                )}
              </>
            ) : null}
            {!isFormOpen &&
            !focusBookingId &&
            bookings.length === 0 &&
            !error &&
            !tabView ? (
              <Empty
                colors={colors}
                text={
                  isDoctor
                    ? 'Chưa có yêu cầu tư vấn.'
                    : 'Chưa có yêu cầu tư vấn nào.'
                }
              />
            ) : null}
            {tabView === 'schedule' &&
            visibleBookings.length === 0 &&
            !error ? (
              <Empty
                colors={colors}
                text="Chưa có lịch hẹn hay yêu cầu đã xử lý."
              />
            ) : null}
            {!isFormOpen && moreBookings && !focused ? (
              <Pressable
                accessibilityRole="button"
                accessibilityLabel="Tải thêm yêu cầu tư vấn"
                disabled={loadingMore}
                onPress={loadMoreBookings}
                style={styles.actionButton}
              >
                <Text style={[styles.link, { color: colors.primary }]}>
                  {loadingMore ? 'Đang tải...' : 'Tải thêm yêu cầu'}
                </Text>
              </Pressable>
            ) : null}
          </>
        )}
      </ScrollView>
      {formVisible ? (
        <BookingSubmitBar
          colors={colors}
          draft={draft}
          error={submitError}
          isSaving={isSaving}
          onSave={save}
        />
      ) : null}
    </View>
  );
}

function BookingForm({
  colors,
  accessToken,
  profileName,
  familyName,
  contactName,
  doctors,
  suggestedDoctorId,
  hasMoreDoctors,
  loadingMore,
  draft,
  onChange,
  onChangePerson,
  onOpenDoctorProfile,
  onLoadMoreDoctors,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileName?: string;
  familyName?: string;
  contactName?: string;
  doctors: DoctorSummary[];
  /** This person's most recent doctor, already chosen when the form opens. */
  suggestedDoctorId?: number;
  hasMoreDoctors: boolean;
  loadingMore: boolean;
  draft: CreateBookingRequest;
  onChange: React.Dispatch<React.SetStateAction<CreateBookingRequest>>;
  onChangePerson?: () => void;
  onOpenDoctorProfile: (id: number) => void;
  onLoadMoreDoctors: () => void;
}) {
  const [pickingDoctor, setPickingDoctor] = useState(false);
  const days = useMemo(() => upcomingDays(new Date(), BOOKABLE_DAY_COUNT), []);
  const quickDays = days.slice(0, QUICK_DAY_COUNT);
  const [pickedDayLabel, pickedTime] = splitPreferredTime(
    draft.preferredTimeNote,
    days,
  );
  const pickedDay = days.find(day => day.label === pickedDayLabel);
  const otherDay =
    pickedDay && !quickDays.includes(pickedDay) ? pickedDay : undefined;
  const capacity = useBookingCapacity(
    accessToken,
    draft.doctorId,
    pickedDay?.key,
    draft.requestType === 'OFFLINE_CLINIC',
  );
  const selectedDoctor = doctors.find(doctor => doctor.id === draft.doctorId);
  const shownDoctors =
    selectedDoctor && !pickingDoctor ? [selectedDoctor] : doctors;
  const contactLine = [
    familyName,
    contactName ? `người liên hệ: ${contactName}` : undefined,
  ]
    .filter(Boolean)
    .join(' · ');

  function pickTime(day?: DayOption, time?: string) {
    onChange(current => ({
      ...current,
      preferredTimeNote: preferredTimeNote(day, time),
      preferredAt:
        current.requestType === 'OFFLINE_CLINIC'
          ? preferredAtFromDayAndTime(day, time)
          : undefined,
    }));
  }

  return (
    <View style={styles.formStack}>
      <View style={[styles.forBanner, cardSurface(colors)]}>
        <View
          style={[styles.forAvatar, { backgroundColor: colors.primarySoft }]}
        >
          <Text
            maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
            style={[styles.doctorInitials, { color: colors.primary }]}
          >
            {doctorInitials(profileName || '?')}
          </Text>
        </View>
        <View style={styles.doctorCopy}>
          <Text style={[styles.forEyebrow, { color: colors.textSecondary }]}>
            Khám cho
          </Text>
          <Text style={[styles.doctorName, { color: colors.text }]}>
            {profileName || 'Hồ sơ đang chọn'}
          </Text>
          {contactLine ? (
            <Text style={[styles.doctorMeta, { color: colors.textSecondary }]}>
              {contactLine}
            </Text>
          ) : null}
        </View>
        {onChangePerson ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Đổi người được khám"
            onPress={onChangePerson}
            hitSlop={8}
          >
            <Text style={[styles.link, { color: colors.primary }]}>Đổi</Text>
          </Pressable>
        ) : null}
      </View>

      <View style={styles.formSection}>
        <Text
          accessibilityRole="header"
          style={[styles.formSectionTitle, { color: colors.textSecondary }]}
        >
          Hình thức
        </Text>
        <View
          accessibilityRole="radiogroup"
          style={[styles.segment, { backgroundColor: colors.surfaceMuted }]}
        >
          {(['ONLINE_CHAT', 'OFFLINE_CLINIC'] as const).map(type => {
            const selected = draft.requestType === type;
            return (
              <Pressable
                key={type}
                accessibilityRole="radio"
                accessibilityState={{ selected }}
                accessibilityLabel={requestTypeText(type)}
                onPress={() =>
                  onChange(current => ({
                    ...current,
                    requestType: type,
                    preferredAt:
                      type === 'OFFLINE_CLINIC'
                        ? preferredAtFromDayAndTime(pickedDay, pickedTime)
                        : undefined,
                  }))
                }
                style={[
                  styles.segmentItem,
                  selected && [
                    styles.segmentSelected,
                    { backgroundColor: colors.surface },
                  ],
                ]}
              >
                <Text
                  style={[
                    styles.segmentText,
                    { color: selected ? colors.primary : colors.textSecondary },
                  ]}
                >
                  {requestTypeText(type)}
                </Text>
              </Pressable>
            );
          })}
        </View>
      </View>

      <View style={styles.formSection}>
        <Text
          accessibilityRole="header"
          style={[styles.formSectionTitle, { color: colors.textSecondary }]}
        >
          Bác sĩ
        </Text>
        {shownDoctors.map(doctor => {
          const selected = draft.doctorId === doctor.id;
          return (
            <View
              key={doctor.id}
              style={[
                styles.doctorCard,
                {
                  backgroundColor: selected
                    ? colors.primarySoft
                    : colors.surface,
                  borderColor: selected ? colors.primary : colors.border,
                },
              ]}
            >
              <Pressable
                accessibilityLabel={`Chọn bác sĩ ${doctor.fullName}`}
                accessibilityRole="radio"
                accessibilityState={{ selected }}
                onPress={() => {
                  onChange(current => ({ ...current, doctorId: doctor.id }));
                  setPickingDoctor(false);
                }}
                style={styles.doctorPick}
              >
                <View
                  style={[
                    styles.doctorAvatar,
                    { backgroundColor: colors.surface },
                  ]}
                >
                  <Text
                    maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
                    style={[styles.doctorInitials, { color: colors.primary }]}
                  >
                    {doctorInitials(doctor.fullName)}
                  </Text>
                </View>
                <View style={styles.doctorCopy}>
                  {doctor.id === suggestedDoctorId ? (
                    <Text
                      style={[
                        styles.doctorMeta,
                        { color: colors.textSecondary },
                      ]}
                    >
                      Bác sĩ gần đây nhất
                    </Text>
                  ) : null}
                  <Text style={[styles.doctorName, { color: colors.text }]}>
                    {doctor.fullName}
                  </Text>
                  <Text
                    style={[styles.doctorMeta, { color: colors.textSecondary }]}
                  >
                    {[doctor.specialty, doctor.hospitalName, 'Đã xác minh']
                      .filter(Boolean)
                      .join(' · ')}
                  </Text>
                </View>
                {selected && !pickingDoctor ? null : (
                  <View
                    style={[
                      styles.radio,
                      {
                        borderColor: selected ? colors.primary : colors.outline,
                      },
                    ]}
                  >
                    {selected ? (
                      <View
                        style={[
                          styles.radioDot,
                          { backgroundColor: colors.primary },
                        ]}
                      />
                    ) : null}
                  </View>
                )}
              </Pressable>
              <View style={styles.doctorLinks}>
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel={`Xem hồ sơ bác sĩ ${doctor.fullName}`}
                  onPress={() => onOpenDoctorProfile(doctor.id)}
                  style={styles.profileLink}
                >
                  <Text style={[styles.link, { color: colors.primary }]}>
                    Xem hồ sơ bác sĩ
                  </Text>
                </Pressable>
                {selected && !pickingDoctor && doctors.length > 1 ? (
                  <Pressable
                    accessibilityRole="button"
                    accessibilityLabel="Đổi bác sĩ"
                    onPress={() => setPickingDoctor(true)}
                    style={styles.profileLink}
                  >
                    <Text style={[styles.link, { color: colors.primary }]}>
                      Đổi
                    </Text>
                  </Pressable>
                ) : null}
              </View>
            </View>
          );
        })}
        {hasMoreDoctors && (pickingDoctor || !selectedDoctor) ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Tải thêm bác sĩ"
            disabled={loadingMore}
            onPress={onLoadMoreDoctors}
            style={styles.actionButton}
          >
            <Text style={[styles.link, { color: colors.primary }]}>
              {loadingMore ? 'Đang tải...' : 'Xem thêm bác sĩ'}
            </Text>
          </Pressable>
        ) : null}
      </View>

      <View style={styles.formSection}>
        <Text
          accessibilityRole="header"
          style={[styles.formSectionTitle, { color: colors.textSecondary }]}
        >
          Ngày mong muốn
        </Text>
        {draft.requestType === 'OFFLINE_CLINIC' ? (
          <BookingCapacitySummary
            colors={colors}
            capacity={capacity}
            hasSelectedDay={Boolean(pickedDay)}
          />
        ) : null}
        <View style={styles.timeChips}>
          {quickDays.map(day => {
            const selected = pickedDay?.key === day.key;
            return (
              <ChoiceChip
                key={day.key}
                colors={colors}
                label={`Chọn ngày ${day.label}`}
                selected={selected}
                text={`${day.short} ${day.day}`}
                onPress={() => pickTime(selected ? undefined : day, pickedTime)}
              />
            );
          })}
          <PickerShortcut
            colors={colors}
            label="Chọn ngày khác"
            mode="date"
            format="iso-date"
            value={pickedDay?.key ?? ''}
            minimumDate={localDate(days[0].key)}
            maximumDate={localDate(days[days.length - 1].key)}
            fallbackDate={localDate(days[QUICK_DAY_COUNT].key)}
            chip={{
              text: otherDay
                ? `${otherDay.short} ${otherDay.key.slice(
                    8,
                  )}/${otherDay.key.slice(5, 7)}`
                : 'Khác',
              selected: Boolean(otherDay),
            }}
            onChange={key =>
              pickTime(
                days.find(day => day.key === key),
                pickedTime,
              )
            }
          />
        </View>
        <Text
          accessibilityRole="header"
          style={[styles.formSectionTitle, { color: colors.textSecondary }]}
        >
          Giờ mong muốn
        </Text>
        <View style={styles.timeChips}>
          {preferredTimes.map(time => {
            const selected = pickedTime === time;
            const shift = time < '12:00' ? 'morning' : 'afternoon';
            const remaining = capacity.capacity
              ? remainingForShift(capacity.capacity, shift)
              : null;
            const full =
              draft.requestType === 'OFFLINE_CLINIC' && remaining === 0;
            return (
              <ChoiceChip
                key={time}
                colors={colors}
                label={
                  full
                    ? `Chọn giờ ${time}, buổi ${
                        shift === 'morning' ? 'sáng' : 'chiều'
                      } đã hết chỗ`
                    : `Chọn giờ ${time}`
                }
                selected={selected}
                disabled={full && !selected}
                text={full ? `${time}, hết chỗ` : time}
                onPress={() => pickTime(pickedDay, selected ? undefined : time)}
              />
            );
          })}
        </View>
        <Text style={[styles.fieldHint, { color: colors.textMuted }]}>
          Bác sĩ sẽ xác nhận giờ khám chính thức.
        </Text>
      </View>

      <Field
        colors={colors}
        label="Lý do khám *"
        placeholder="Triệu chứng, thời gian bị, điều bạn muốn hỏi…"
        multiline
        value={draft.note}
        onChangeText={value =>
          onChange(current => ({ ...current, note: value }))
        }
      >
        <View style={styles.timeChips}>
          {bookingReasons.map(reason => {
            const selected = hasReason(draft.note, reason);
            return (
              <ChoiceChip
                key={reason}
                colors={colors}
                label={`${selected ? 'Bỏ' : 'Thêm'} lý do ${reason}`}
                selected={selected}
                text={reason}
                onPress={() =>
                  onChange(current => ({
                    ...current,
                    note: toggleReason(current.note, reason),
                  }))
                }
              />
            );
          })}
        </View>
      </Field>
    </View>
  );
}

function ChoiceChip({
  colors,
  label,
  text,
  selected,
  disabled = false,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  text: string;
  selected: boolean;
  disabled?: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{ selected, disabled }}
      disabled={disabled}
      onPress={onPress}
      style={[
        styles.timeChip,
        {
          backgroundColor: selected
            ? colors.primarySoft
            : disabled
            ? colors.surfaceMuted
            : colors.surface,
          borderColor: selected ? colors.primary : colors.outline,
        },
      ]}
    >
      <Text
        style={[
          styles.timeChipText,
          {
            color: selected
              ? colors.primary
              : disabled
              ? colors.textSecondary
              : colors.text,
          },
        ]}
      >
        {text}
      </Text>
    </Pressable>
  );
}

function BookingSubmitBar({
  colors,
  draft,
  error,
  isSaving,
  onSave,
}: {
  colors: MediCareColors;
  draft: CreateBookingRequest;
  error: string | null;
  isSaving: boolean;
  onSave: () => void;
}) {
  const summary = [draft.preferredTimeNote, requestTypeText(draft.requestType)]
    .filter(Boolean)
    .join(' · ');
  return (
    <View
      style={[
        styles.submitBar,
        { backgroundColor: colors.surface, borderTopColor: colors.border },
      ]}
    >
      <Text
        numberOfLines={1}
        style={[styles.submitSummary, { color: colors.textSecondary }]}
      >
        {summary}
      </Text>
      {error ? (
        <Text
          accessibilityRole="alert"
          accessibilityLiveRegion="polite"
          style={[styles.submitError, { color: colors.error }]}
        >
          {error}
        </Text>
      ) : null}
      <Pressable
        accessibilityLabel="Gửi yêu cầu tư vấn"
        accessibilityRole="button"
        disabled={isSaving}
        onPress={onSave}
        style={[
          styles.submitButton,
          { backgroundColor: colors.primary },
          isSaving && styles.disabled,
        ]}
      >
        {isSaving ? (
          <ActivityIndicator color={colors.onPrimary} />
        ) : (
          <Text style={[styles.saveText, { color: colors.onPrimary }]}>
            Gửi yêu cầu
          </Text>
        )}
      </Pressable>
    </View>
  );
}

function BookingCapacitySummary({
  colors,
  capacity,
  hasSelectedDay,
  holdsSlot = false,
}: {
  colors: MediCareColors;
  capacity: BookingCapacityState;
  hasSelectedDay: boolean;
  holdsSlot?: boolean;
}) {
  if (!hasSelectedDay)
    return (
      <Text style={[styles.fieldHint, { color: colors.textMuted }]}>
        Chọn ngày để xem số chỗ còn lại theo buổi.
      </Text>
    );
  if (capacity.status === 'loading')
    return (
      <View style={styles.capacityMessage}>
        <ActivityIndicator color={colors.primary} size="small" />
        <Text
          accessibilityLiveRegion="polite"
          style={[styles.fieldHint, { color: colors.textSecondary }]}
        >
          Đang kiểm tra số chỗ còn lại…
        </Text>
      </View>
    );
  if (capacity.status === 'error')
    return (
      <View>
        <Text
          accessibilityRole="alert"
          style={[styles.capacityWarning, { color: colors.error }]}
        >
          {capacity.error}
        </Text>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Thử tải lại sức chứa"
          onPress={capacity.retry}
          style={styles.capacityRetry}
        >
          <Text style={[styles.link, { color: colors.primary }]}>Thử lại</Text>
        </Pressable>
      </View>
    );
  if (!capacity.capacity) return null;
  const full =
    capacity.capacity.morningRemaining <= 0 ||
    capacity.capacity.afternoonRemaining <= 0;
  return (
    <View>
      <View
        accessible
        accessibilityLiveRegion="polite"
        accessibilityLabel={`Buổi sáng còn ${capacity.capacity.morningRemaining} trên ${capacity.capacity.capacityPerShift} chỗ. Buổi chiều còn ${capacity.capacity.afternoonRemaining} trên ${capacity.capacity.capacityPerShift} chỗ.`}
      >
        <Text style={[styles.capacityLine, { color: colors.textSecondary }]}>
          Buổi sáng còn {capacity.capacity.morningRemaining}/
          {capacity.capacity.capacityPerShift} chỗ
        </Text>
        <Text style={[styles.capacityLine, { color: colors.textSecondary }]}>
          Buổi chiều còn {capacity.capacity.afternoonRemaining}/
          {capacity.capacity.capacityPerShift} chỗ
        </Text>
      </View>
      {full && holdsSlot ? (
        <Text style={[styles.fieldHint, { color: colors.textSecondary }]}>
          Bạn đã có chỗ trong buổi này. Có thể đổi sang giờ còn trống cùng buổi.
        </Text>
      ) : full ? (
        <Text style={[styles.capacityWarning, { color: colors.error }]}>
          Buổi đã đủ chỗ sẽ không chọn được. Hãy chọn buổi khác hoặc ngày khác.
        </Text>
      ) : null}
    </View>
  );
}

type BookingCapacityState = {
  status: 'idle' | 'loading' | 'ready' | 'error';
  capacity: BookingCapacity | null;
  error: string | null;
  retry: () => void;
};

function useBookingCapacity(
  accessToken: string,
  doctorId: number | undefined,
  dateInput: string | undefined,
  enabled: boolean,
): BookingCapacityState {
  const [capacity, setCapacity] = useState<BookingCapacity | null>(null);
  const [status, setStatus] = useState<BookingCapacityState['status']>('idle');
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const date = dateInput
    ? /^\d{4}-\d{2}-\d{2}$/.test(dateInput)
      ? dateInput
      : vietnamDateQuery(dateInput)
    : null;

  useEffect(() => {
    if (!enabled || !doctorId || !date) {
      setCapacity(null);
      setError(null);
      setStatus('idle');
      return;
    }
    let current = true;
    setCapacity(null);
    setError(null);
    setStatus('loading');
    getBookingCapacity(accessToken, doctorId, date)
      .then(result => {
        if (!current) return;
        setCapacity(result);
        setStatus('ready');
      })
      .catch(() => {
        if (!current) return;
        setError('Không tải được số chỗ. Thử lại để xem sức chứa mới nhất.');
        setStatus('error');
      });
    return () => {
      current = false;
    };
  }, [accessToken, attempt, date, doctorId, enabled]);

  return {
    status,
    capacity,
    error,
    retry: () => setAttempt(value => value + 1),
  };
}

function occupiesShift(
  booking: Booking,
  date: string | null,
  shift: 'morning' | 'afternoon',
) {
  return Boolean(
    date &&
      booking.requestType === 'OFFLINE_CLINIC' &&
      booking.status === 'APPROVED' &&
      booking.scheduledAt &&
      vietnamDateQueryFromInstant(booking.scheduledAt) === date &&
      vietnamShiftForInstant(booking.scheduledAt) === shift,
  );
}

function remainingForShift(
  capacity: BookingCapacity,
  shift: 'morning' | 'afternoon',
) {
  return shift === 'morning'
    ? capacity.morningRemaining
    : capacity.afternoonRemaining;
}

/** Reads the chips back out of the composed preferred-time text. */
function splitPreferredTime(
  note: string | undefined,
  days: DayOption[],
): [string | undefined, string | undefined] {
  if (!note) return [undefined, undefined];
  const parts = note.split(' · ');
  const day = days.some(option => option.label === parts[0])
    ? parts[0]
    : undefined;
  const last = parts[parts.length - 1];
  const time = preferredTimes.includes(last) ? last : undefined;
  return [day, time];
}

/** Red text buttons get a soft red outline, readable but quieter than the fill. */
const dangerOutline = '#E8B4B0';

function isSameLocalDay(left: Date, right: Date) {
  return (
    left.getFullYear() === right.getFullYear() &&
    left.getMonth() === right.getMonth() &&
    left.getDate() === right.getDate()
  );
}
function isTodayVisit(booking: Booking, now = new Date()) {
  if (!booking.scheduledAt) return false;
  if (!['APPROVED', 'ACTIVE'].includes(booking.status)) return false;
  const at = new Date(booking.scheduledAt);
  return !Number.isNaN(at.getTime()) && isSameLocalDay(at, now);
}
/** The agreed time has passed and nobody has closed the visit yet. */
function isOverdueVisit(booking: Booking, now = new Date()) {
  return (
    ['APPROVED', 'ACTIVE', 'RESTRICTED'].includes(booking.status) &&
    Date.parse(booking.scheduledAt ?? '') <= now.getTime()
  );
}
function isUpcomingVisit(booking: Booking, now = new Date()) {
  if (!booking.scheduledAt || isOverdueVisit(booking, now)) return false;
  if (!['APPROVED', 'ACTIVE'].includes(booking.status)) return false;
  return Date.parse(booking.scheduledAt) > now.getTime();
}
function byScheduledAt(left: Booking, right: Booking) {
  return (
    new Date(left.scheduledAt ?? 0).getTime() -
    new Date(right.scheduledAt ?? 0).getTime()
  );
}

function StatTile({
  colors,
  value,
  label,
  tone,
}: {
  colors: MediCareColors;
  value: number;
  label: string;
  tone: string;
}) {
  return (
    <View
      accessible
      accessibilityLabel={`${label}: ${value}`}
      style={[styles.statTile, cardSurface(colors)]}
    >
      <Text style={[styles.statValue, { color: tone }]}>{value}</Text>
      <Text style={[styles.statLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
    </View>
  );
}

function TodayVisitRow({
  booking,
  colors,
  showDivider,
  onOpenConsultation,
}: {
  booking: Booking;
  colors: MediCareColors;
  showDivider: boolean;
  onOpenConsultation: (booking: Booking) => void;
}) {
  const at = new Date(booking.scheduledAt ?? '');
  const time = Number.isNaN(at.getTime())
    ? '--:--'
    : at.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
  const online = booking.requestType === 'ONLINE_CHAT';
  const meta = [
    booking.contactFullName ? `Liên hệ: ${booking.contactFullName}` : null,
    online ? 'Trực tuyến' : booking.confirmedLocation || 'Tại cơ sở',
  ]
    .filter(Boolean)
    .join(' · ');
  return (
    <View
      style={[
        styles.todayRow,
        showDivider && {
          borderBottomColor: colors.divider,
          borderBottomWidth: StyleSheet.hairlineWidth,
        },
      ]}
    >
      <Text style={[styles.todayTime, { color: colors.text }]}>{time}</Text>
      <View style={[styles.todayDivider, { backgroundColor: colors.border }]} />
      <View style={styles.todayBody}>
        <Text style={[styles.link, { color: colors.text }]}>
          {booking.healthProfileName || booking.patientFullName}
        </Text>
        <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
          {meta}
        </Text>
      </View>
      {online ? (
        <Pressable
          accessibilityLabel={`Mở phòng tư vấn ${
            booking.healthProfileName || booking.patientFullName
          }`}
          accessibilityRole="button"
          onPress={() => onOpenConsultation(booking)}
          style={({ pressed }) => [
            styles.todayAction,
            { borderColor: colors.primary },
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.link, { color: colors.primary }]}>Mở phòng</Text>
        </Pressable>
      ) : null}
    </View>
  );
}

function doctorInitials(name: string) {
  const words = name
    .replace(/^(BS\.?|Bác sĩ)\s+/i, '')
    .trim()
    .split(/\s+/);
  const last = words[words.length - 1] ?? '';
  const first = words.length > 1 ? words[words.length - 2] : '';
  return ((first[0] ?? '') + (last[0] ?? '')).toUpperCase() || 'BS';
}

function confirmComplete(booking: Booking, onConfirm: () => void) {
  const online = booking.requestType === 'ONLINE_CHAT';
  Alert.alert(
    online ? 'Hoàn tất tư vấn?' : 'Hoàn tất lịch khám?',
    online
      ? 'Phiên tư vấn sẽ chuyển sang lịch sử.'
      : 'Lịch khám sẽ chuyển sang lịch sử.',
    [
      { text: 'Quay lại', style: 'cancel' },
      { text: 'Hoàn tất', onPress: onConfirm },
    ],
  );
}

function OverdueVisitCard({
  booking,
  colors,
  busy,
  isOpen,
  onComplete,
  onToggle,
  children,
}: {
  booking: Booking;
  colors: MediCareColors;
  busy: boolean;
  isOpen: boolean;
  onComplete: () => void;
  onToggle: () => void;
  /** Full details and actions, shown while open. */
  children: React.ReactNode;
}) {
  const name = booking.healthProfileName || booking.patientFullName;
  const toggleText = isOpen ? 'Thu gọn' : 'Xem chi tiết và đổi giờ';
  return (
    <View style={[styles.card, cardSurface(colors)]}>
      <View style={styles.cardHead}>
        <View style={styles.cardHeadText}>
          <Text style={[styles.cardTitle, { color: colors.text }]}>{name}</Text>
          <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
            {[
              requestTypeLabel(booking.requestType),
              shortVietnamDate(booking.scheduledAt, true),
            ]
              .filter(Boolean)
              .join(' · ')}
          </Text>
        </View>
        <Text
          style={[
            styles.status,
            {
              color: domainColors.warning.primary,
              backgroundColor: domainColors.warning.surface,
            },
          ]}
        >
          Đã qua giờ
        </Text>
      </View>
      {isOpen ? (
        children
      ) : (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Hoàn tất ${
            booking.requestType === 'ONLINE_CHAT' ? 'tư vấn' : 'lịch khám'
          } của ${name}`}
          accessibilityState={{ disabled: busy }}
          disabled={busy}
          onPress={onComplete}
          style={({ pressed }) => [
            styles.primaryDecision,
            { backgroundColor: colors.primary },
            (pressed || busy) && styles.pressed,
          ]}
        >
          <Text style={[styles.link, { color: colors.onPrimary }]}>
            Hoàn tất
          </Text>
        </Pressable>
      )}
      <Pressable
        accessibilityRole="button"
        accessibilityLabel={`${toggleText} của ${name}`}
        accessibilityState={{ expanded: isOpen }}
        onPress={onToggle}
        style={styles.foldButton}
      >
        <Text style={[styles.link, { color: colors.primary }]}>
          {toggleText}
        </Text>
      </Pressable>
    </View>
  );
}

function BookingCard({
  booking,
  colors,
  embedded = false,
  isDoctor,
  canReschedule,
  actionId,
  actionError,
  onAction,
  onOpenAction,
  onOpenConsultation,
}: {
  booking: Booking;
  colors: MediCareColors;
  /** Inside a row that already shows the name and status. */
  embedded?: boolean;
  isDoctor: boolean;
  canReschedule: boolean;
  actionId: number | null;
  actionError: string | null;
  onAction: (booking: Booking, action: BookingAction) => void;
  onOpenAction: (type: BookingActionDraft['type']) => void;
  onOpenConsultation: (booking: Booking) => void;
}) {
  const { fontScale } = useWindowDimensions();
  // A fixed label column leaves one word per line once text is large.
  const stackDetails = fontScale >= 1.3;
  const pending = booking.status === 'PENDING';
  const online = booking.requestType === 'ONLINE_CHAT';
  const approved = booking.status === 'APPROVED';
  const canOpen = online && (approved || booking.status === 'ACTIVE');
  const canViewHistory =
    online && ['RESTRICTED', 'COMPLETED', 'CANCELLED'].includes(booking.status);
  const canComplete =
    isDoctor &&
    (online ||
      Boolean(
        booking.scheduledAt && Date.parse(booking.scheduledAt) <= Date.now(),
      )) &&
    ['APPROVED', 'ACTIVE', 'RESTRICTED'].includes(booking.status);
  const canCancel = ['PENDING', 'APPROVED', 'ACTIVE', 'RESTRICTED'].includes(
    booking.status,
  );
  const hasRescheduleProposal = Boolean(booking.rescheduleRequestedAt);
  const title = isDoctor
    ? booking.healthProfileName || booking.patientFullName
    : booking.doctorFullName || 'Bác sĩ MediCare';
  const sentAt = formatRelativeTime(booking.createdAt);
  const subtitle = isDoctor
    ? sentAt
      ? `Gửi ${sentAt.toLocaleLowerCase('vi-VN')}`
      : requestTypeLabel(booking.requestType)
    : booking.doctorSpecialty ||
      booking.doctorHospitalName ||
      requestTypeLabel(booking.requestType);
  const details = bookingDetails(booking, isDoctor);
  const decisionBusy = actionId !== null;
  return (
    <View
      style={
        embedded ? styles.embeddedCard : [styles.card, cardSurface(colors)]
      }
    >
      {embedded ? null : (
        <View style={styles.cardHead}>
          <View style={styles.cardHeadText}>
            <Text style={[styles.cardTitle, { color: colors.text }]}>
              {title}
            </Text>
            <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
              {subtitle}
            </Text>
          </View>
          <Text
            style={[
              styles.status,
              {
                color: statusColor(colors, booking.status),
                backgroundColor: statusSurface(colors, booking.status),
              },
            ]}
          >
            {bookingStatusText(booking, isDoctor)}
          </Text>
        </View>
      )}
      {details.length > 0 ? (
        <View
          style={[styles.detailBox, { backgroundColor: colors.surfaceLow }]}
        >
          {details.map(detail => (
            <View
              key={detail.label}
              style={[styles.detailRow, stackDetails && styles.detailStacked]}
            >
              <Text
                style={[
                  styles.detailLabel,
                  stackDetails && styles.detailLabelStacked,
                  { color: colors.textMuted },
                ]}
              >
                {detail.label}
              </Text>
              <Text
                style={[
                  styles.detailValue,
                  {
                    color:
                      detail.tone === 'danger' ? colors.error : colors.text,
                  },
                ]}
              >
                {detail.value}
              </Text>
            </View>
          ))}
        </View>
      ) : null}
      {hasRescheduleProposal ? (
        <Text
          accessibilityLiveRegion={isDoctor ? undefined : 'polite'}
          style={[styles.cardMeta, { color: colors.textSecondary }]}
        >
          {isDoctor
            ? `Giờ mới người bệnh đề xuất: ${formatBookingDateTime(
                booking.rescheduleRequestedAt!,
              )}`
            : `Đang chờ bác sĩ xác nhận ${formatBookingDateTime(
                booking.rescheduleRequestedAt!,
              )}. Lịch đã xác nhận vẫn giữ nguyên đến khi bác sĩ đồng ý.`}
        </Text>
      ) : null}
      {!isDoctor &&
      !hasRescheduleProposal &&
      booking.status === 'APPROVED' &&
      booking.rescheduleDeclineReason ? (
        <Text
          accessibilityLiveRegion="polite"
          style={[styles.cardMeta, { color: colors.textSecondary }]}
        >
          Lịch cũ vẫn giữ nguyên. Bạn có thể đề xuất giờ khác.
        </Text>
      ) : null}
      {pending && !isDoctor ? (
        <Text style={[styles.cardMeta, { color: colors.textSecondary }]}>
          Bạn sẽ nhận thông báo khi bác sĩ phản hồi.
        </Text>
      ) : null}
      {pending && isDoctor ? (
        <View style={styles.decision}>
          <Pressable
            accessibilityLabel={
              online ? 'Chấp nhận yêu cầu tư vấn' : 'Xác nhận lịch khám'
            }
            accessibilityRole="button"
            accessibilityState={{ disabled: decisionBusy }}
            disabled={decisionBusy}
            onPress={() =>
              online ? onAction(booking, 'approve') : onOpenAction('confirm')
            }
            style={({ pressed }) => [
              styles.primaryDecision,
              { backgroundColor: colors.primary },
              (pressed || decisionBusy) && styles.pressed,
            ]}
          >
            <Text style={[styles.link, { color: colors.onPrimary }]}>
              {online ? 'Chấp nhận' : 'Xác nhận lịch khám'}
            </Text>
          </Pressable>
          <View style={styles.decisionRow}>
            {online ? (
              <Pressable
                accessibilityLabel="Xác nhận lịch tư vấn"
                accessibilityRole="button"
                disabled={decisionBusy}
                onPress={() => onOpenAction('confirm')}
                style={({ pressed }) => [
                  styles.secondaryDecision,
                  { borderColor: colors.outline },
                  pressed && styles.pressed,
                ]}
              >
                <Text style={[styles.link, { color: colors.text }]}>
                  Hẹn giờ
                </Text>
              </Pressable>
            ) : null}
            <Pressable
              accessibilityLabel={
                online ? 'Từ chối yêu cầu tư vấn' : 'Từ chối lịch khám'
              }
              accessibilityRole="button"
              disabled={decisionBusy}
              onPress={() => onOpenAction('reject')}
              style={({ pressed }) => [
                styles.secondaryDecision,
                { borderColor: dangerOutline },
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.link, { color: colors.error }]}>
                Từ chối
              </Text>
            </Pressable>
          </View>
        </View>
      ) : null}
      {isDoctor && approved && hasRescheduleProposal ? (
        <View style={styles.decision}>
          <Pressable
            accessibilityLabel="Chấp nhận giờ đổi lịch"
            accessibilityRole="button"
            accessibilityState={{ disabled: decisionBusy }}
            disabled={decisionBusy}
            onPress={() => onAction(booking, 'acceptReschedule')}
            style={({ pressed }) => [
              styles.primaryDecision,
              { backgroundColor: colors.primary },
              (pressed || decisionBusy) && styles.pressed,
            ]}
          >
            <Text style={[styles.link, { color: colors.onPrimary }]}>
              Chấp nhận giờ mới
            </Text>
          </Pressable>
          <Pressable
            accessibilityLabel="Từ chối đề xuất đổi lịch"
            accessibilityRole="button"
            disabled={decisionBusy}
            onPress={() => onOpenAction('declineReschedule')}
            style={[styles.secondaryDecision, { borderColor: dangerOutline }]}
          >
            <Text style={[styles.link, { color: colors.error }]}>
              Từ chối đề xuất
            </Text>
          </Pressable>
        </View>
      ) : null}
      {isDoctor && hasRescheduleProposal && actionError ? (
        <Text
          accessibilityRole="alert"
          accessibilityLiveRegion="polite"
          style={[styles.submitError, { color: colors.error }]}
        >
          {actionError}
        </Text>
      ) : null}
      {(canCancel && !(pending && isDoctor)) || canViewHistory ? (
        <View style={styles.actions}>
          {canOpen || canViewHistory ? (
            <Pressable
              accessibilityLabel={
                canOpen ? 'Mở phòng tư vấn' : 'Xem lịch sử tư vấn'
              }
              accessibilityRole="button"
              onPress={() => onOpenConsultation(booking)}
              style={[
                styles.actionButton,
                canOpen && {
                  backgroundColor: colors.primary,
                  borderColor: colors.primary,
                },
              ]}
            >
              <Text
                style={[
                  styles.link,
                  { color: canOpen ? colors.onPrimary : colors.primary },
                ]}
              >
                {canOpen ? 'Mở phòng tư vấn' : 'Xem lịch sử tư vấn'}
              </Text>
            </Pressable>
          ) : null}
          {canReschedule && approved && !hasRescheduleProposal ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Đề xuất đổi lịch"
              onPress={() => onOpenAction('reschedule')}
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                Đề xuất đổi lịch
              </Text>
            </Pressable>
          ) : null}
          {isDoctor && approved && !hasRescheduleProposal ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={
                online ? 'Xác nhận giờ tư vấn' : 'Đổi giờ khám'
              }
              onPress={() => onOpenAction('confirm')}
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                Đổi giờ hẹn
              </Text>
            </Pressable>
          ) : null}
          {isDoctor && canOpen ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Hạn chế nhắn tin tư vấn"
              onPress={() => onAction(booking, 'restrict')}
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                Hạn chế chat
              </Text>
            </Pressable>
          ) : null}
          {isDoctor && online && booking.status === 'RESTRICTED' ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Mở lại nhắn tin tư vấn"
              onPress={() => onAction(booking, 'unrestrict')}
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                Mở lại chat
              </Text>
            </Pressable>
          ) : null}
          {canComplete ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Hoàn tất tư vấn"
              onPress={() =>
                confirmComplete(booking, () => onAction(booking, 'complete'))
              }
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.primary }]}>
                Hoàn tất
              </Text>
            </Pressable>
          ) : null}
          {canCancel && !(pending && isDoctor) ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={
                online ? 'Hủy yêu cầu tư vấn' : 'Hủy lịch khám'
              }
              onPress={() => onOpenAction('cancel')}
              style={styles.actionButton}
            >
              <Text style={[styles.link, { color: colors.error }]}>
                {online ? 'Hủy yêu cầu' : 'Hủy lịch khám'}
              </Text>
            </Pressable>
          ) : null}
        </View>
      ) : null}
    </View>
  );
}

function BookingActionForm({
  colors,
  accessToken,
  booking,
  draft,
  error,
  busy,
  onChange,
  onCancel,
  onSubmit,
}: {
  colors: MediCareColors;
  accessToken: string;
  booking: Booking;
  draft: BookingActionDraft;
  error: string | null;
  busy: boolean;
  onChange: React.Dispatch<React.SetStateAction<BookingActionDraft | null>>;
  onCancel: () => void;
  onSubmit: () => void;
}) {
  const update = (patch: Partial<BookingActionDraft>) =>
    onChange(current => (current ? { ...current, ...patch } : current));
  const choosingTime = draft.type === 'confirm' || draft.type === 'reschedule';
  const capacity = useBookingCapacity(
    accessToken,
    booking.doctorId,
    draft.dateTime.date,
    choosingTime && booking.requestType === 'OFFLINE_CLINIC',
  );
  const date = vietnamDateQuery(draft.dateTime.date);
  const selectedShift = draft.dateTime.time < '12:00' ? 'morning' : 'afternoon';
  const cancelLabel =
    booking.requestType === 'OFFLINE_CLINIC' ? 'Hủy lịch khám' : 'Hủy yêu cầu';
  const holdsSlot = occupiesShift(booking, date, selectedShift);
  const selectedSlotFull =
    choosingTime &&
    !holdsSlot &&
    booking.requestType === 'OFFLINE_CLINIC' &&
    Boolean(date) &&
    capacity.status === 'ready' &&
    Boolean(capacity.capacity) &&
    remainingForShift(capacity.capacity!, selectedShift) <= 0;
  return (
    <View style={[styles.form, cardSurface(colors)]}>
      <Text style={[styles.formTitle, { color: colors.text }]}>
        {draft.type === 'confirm'
          ? booking.requestType === 'OFFLINE_CLINIC'
            ? 'Xác nhận lịch khám'
            : 'Xác nhận lịch tư vấn'
          : draft.type === 'reschedule'
          ? 'Đề xuất đổi lịch'
          : draft.type === 'declineReschedule'
          ? 'Từ chối đề xuất đổi lịch'
          : draft.type === 'reject'
          ? 'Từ chối yêu cầu'
          : cancelLabel}
      </Text>
      {choosingTime ? (
        <>
          {booking.requestType === 'OFFLINE_CLINIC' ? (
            <BookingCapacitySummary
              colors={colors}
              capacity={capacity}
              holdsSlot={holdsSlot}
              hasSelectedDay={Boolean(date)}
            />
          ) : null}
          <PickerShortcut
            colors={colors}
            label={
              draft.type === 'reschedule' ? 'Ngày đề xuất *' : 'Ngày xác nhận *'
            }
            mode="date"
            format="display-date"
            value={draft.dateTime.date}
            minimumDate={new Date(new Date().setHours(0, 0, 0, 0))}
            onChange={pickedDate =>
              update({ dateTime: { ...draft.dateTime, date: pickedDate } })
            }
            onChangeText={value =>
              update({
                dateTime: {
                  ...draft.dateTime,
                  date: maskDisplayDate(value, draft.dateTime.date),
                },
              })
            }
            placeholder="DD/MM/YYYY"
            keyboardType="numeric"
            maxLength={10}
          />
          <PickerShortcut
            colors={colors}
            label={
              draft.type === 'reschedule' ? 'Giờ đề xuất *' : 'Giờ xác nhận *'
            }
            mode="time"
            format="time"
            value={draft.dateTime.time}
            onChange={time => update({ dateTime: { ...draft.dateTime, time } })}
            onChangeText={value =>
              update({
                dateTime: {
                  ...draft.dateTime,
                  time: maskAppointmentTime(value, draft.dateTime.time),
                },
              })
            }
            placeholder="HH:mm"
            keyboardType="numeric"
            maxLength={5}
          />
          {selectedSlotFull ? (
            <Text
              accessibilityRole="alert"
              style={[styles.capacityWarning, { color: colors.error }]}
            >
              Buổi {selectedShift === 'morning' ? 'sáng' : 'chiều'} đã đủ chỗ.
              Chọn giờ khác để tiếp tục.
            </Text>
          ) : null}
          {booking.requestType === 'OFFLINE_CLINIC' &&
          draft.type === 'confirm' ? (
            <Field
              colors={colors}
              label="Địa điểm khám *"
              value={draft.location}
              onChangeText={location => update({ location })}
              maxLength={300}
            />
          ) : null}
          {draft.type === 'confirm' ? (
            <Field
              colors={colors}
              label="Ghi chú xác nhận"
              value={draft.note}
              onChangeText={note => update({ note })}
              multiline
              maxLength={2000}
            />
          ) : null}
        </>
      ) : (
        <Field
          colors={colors}
          label={
            draft.type === 'reject' || draft.type === 'declineReschedule'
              ? 'Lý do từ chối *'
              : 'Lý do hủy (không bắt buộc)'
          }
          value={draft.reason}
          onChangeText={reason => update({ reason })}
          multiline
          maxLength={2000}
        />
      )}
      <View style={styles.formActions}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Quay lại, bỏ thay đổi"
          onPress={onCancel}
          disabled={busy}
          style={styles.actionButton}
        >
          <Text style={[styles.link, { color: colors.textSecondary }]}>
            Quay lại
          </Text>
        </Pressable>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={
            draft.type === 'reschedule'
              ? 'Gửi đề xuất đổi lịch'
              : draft.type === 'declineReschedule'
              ? 'Xác nhận từ chối đề xuất đổi lịch'
              : draft.type === 'reject'
              ? 'Xác nhận từ chối yêu cầu'
              : draft.type === 'confirm'
              ? 'Lưu giờ hẹn'
              : `Xác nhận ${cancelLabel.toLowerCase()}`
          }
          onPress={onSubmit}
          disabled={busy || selectedSlotFull}
          style={[
            styles.saveButton,
            {
              backgroundColor:
                draft.type === 'cancel' ? colors.error : colors.primary,
            },
            (busy || selectedSlotFull) && styles.disabled,
          ]}
        >
          <Text style={[styles.saveText, { color: colors.onPrimary }]}>
            {busy
              ? 'Đang lưu...'
              : draft.type === 'confirm'
              ? 'Xác nhận'
              : draft.type === 'reschedule'
              ? 'Gửi đề xuất đổi lịch'
              : draft.type === 'declineReschedule'
              ? 'Từ chối đề xuất'
              : draft.type === 'reject'
              ? 'Từ chối'
              : cancelLabel}
          </Text>
        </Pressable>
      </View>
      {error ? (
        <Text
          accessibilityRole="alert"
          accessibilityLiveRegion="polite"
          style={[styles.submitError, { color: colors.error }]}
        >
          {error}
        </Text>
      ) : null}
    </View>
  );
}

function Field({
  colors,
  label,
  value,
  onChangeText,
  multiline,
  maxLength,
  placeholder,
  children,
}: {
  colors: MediCareColors;
  label: string;
  placeholder?: string;
  /** Suggestions between the label and the input. */
  children?: React.ReactNode;
  value: string;
  onChangeText: (value: string) => void;
  multiline?: boolean;
  maxLength?: number;
}) {
  return (
    <View style={styles.field}>
      <Text style={[styles.fieldLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
      {children}
      <TextInput
        accessibilityLabel={label}
        multiline={multiline}
        maxLength={maxLength}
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
          multiline && styles.multiline,
        ]}
        value={value}
      />
    </View>
  );
}
function Empty({ colors, text }: { colors: MediCareColors; text: string }) {
  return (
    <View style={[styles.empty, cardSurface(colors)]}>
      <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
        {text}
      </Text>
    </View>
  );
}
/** A picker date for a Vietnam calendar day such as "2026-12-31". */
function localDate(key: string) {
  const [year, month, day] = key.split('-').map(Number);
  return new Date(year, month - 1, day);
}
function emptyDraft(
  profileId?: number | null,
  doctorId?: number,
  note?: string,
): CreateBookingRequest {
  return {
    doctorId: doctorId || 0,
    healthProfileId: profileId || 0,
    requestType: 'ONLINE_CHAT',
    note: note || '',
  };
}
function statusLabel(status: string, isDoctor = false) {
  return status === 'PENDING'
    ? isDoctor
      ? 'Chờ phản hồi'
      : 'Đang chờ'
    : status === 'APPROVED'
    ? 'Đã chấp nhận'
    : status === 'REJECTED'
    ? 'Đã từ chối'
    : status === 'CANCELLED'
    ? 'Đã hủy'
    : status === 'COMPLETED'
    ? 'Đã hoàn tất'
    : status === 'ACTIVE'
    ? 'Đang tư vấn'
    : status === 'RESTRICTED'
    ? 'Đã hạn chế'
    : 'Trạng thái chưa xác định';
}
function bookingStatusText(booking: Booking, isDoctor: boolean) {
  const approved = booking.status === 'APPROVED';
  if (booking.rescheduleRequestedAt)
    return isDoctor ? 'Có đề xuất đổi lịch' : 'Chờ xác nhận đổi lịch';
  if (approved && booking.rescheduleDeclineReason && !isDoctor)
    return 'Đề xuất bị từ chối';
  if (approved && booking.scheduledAt) return 'Đã xác nhận lịch';
  return statusLabel(booking.status, isDoctor);
}
function requestTypeLabel(type: Booking['requestType']) {
  return type === 'ONLINE_CHAT' ? 'Tư vấn trực tuyến' : 'Khám tại cơ sở';
}
function formatBookingDateTime(value: string) {
  const formatted = vietnamDateTimeInput(value);
  return formatted ? `${formatted.date} · ${formatted.time}` : value;
}
type BookingDetail = { label: string; value: string; tone?: 'danger' };
/** Everything about one request in a single label–value box, in reading order. */
export function bookingDetails(
  booking: Booking,
  isDoctor: boolean,
): BookingDetail[] {
  const rows: Array<BookingDetail | null> = [
    isDoctor
      ? booking.contactFullName
        ? { label: 'Người liên hệ', value: booking.contactFullName }
        : null
      : booking.healthProfileName
      ? { label: 'Hồ sơ', value: booking.healthProfileName }
      : null,
    booking.familyName
      ? { label: 'Gia đình', value: booking.familyName }
      : null,
    { label: 'Hình thức', value: requestTypeLabel(booking.requestType) },
    booking.scheduledAt
      ? { label: 'Lịch hẹn', value: formatBookingDateTime(booking.scheduledAt) }
      : booking.preferredTimeNote?.trim()
      ? { label: 'Mong muốn', value: booking.preferredTimeNote.trim() }
      : null,
    booking.queueNumber && booking.queueNumber > 0
      ? { label: 'Số thứ tự', value: String(booking.queueNumber) }
      : null,
    booking.rescheduleRequestedAt
      ? {
          label: 'Giờ đề xuất mới',
          value: formatBookingDateTime(booking.rescheduleRequestedAt),
        }
      : null,
    booking.rescheduleDeclineReason && !booking.rescheduleRequestedAt
      ? {
          label: 'Lý do từ chối đổi lịch',
          value: booking.rescheduleDeclineReason,
          tone: 'danger',
        }
      : null,
    booking.confirmedLocation
      ? { label: 'Địa điểm', value: booking.confirmedLocation }
      : null,
    booking.confirmedNote
      ? { label: 'Ghi chú', value: booking.confirmedNote }
      : null,
    booking.note?.trim()
      ? { label: 'Lý do', value: booking.note.trim() }
      : null,
    booking.rejectReason
      ? { label: 'Lý do từ chối', value: booking.rejectReason, tone: 'danger' }
      : null,
    booking.cancellationReason
      ? { label: 'Lý do hủy', value: booking.cancellationReason }
      : null,
  ];
  return rows.filter((row): row is BookingDetail => row !== null);
}
function statusColor(colors: MediCareColors, status: string) {
  return status === 'REJECTED' || status === 'CANCELLED'
    ? colors.error
    : status === 'COMPLETED'
    ? colors.success
    : status === 'PENDING' || status === 'APPROVED' || status === 'RESTRICTED'
    ? domainColors.appointment.primary
    : domainColors.communication.primary;
}
function statusSurface(colors: MediCareColors, status: string) {
  return status === 'REJECTED' || status === 'CANCELLED'
    ? domainColors.danger.surface
    : status === 'COMPLETED'
    ? domainColors.growth.surface
    : status === 'PENDING' || status === 'APPROVED' || status === 'RESTRICTED'
    ? domainColors.appointment.surface
    : colors.primarySoft;
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  forBanner: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    padding: spacing.md,
  },
  forAvatar: {
    width: 44,
    height: 44,
    borderRadius: 22,
    alignItems: 'center',
    justifyContent: 'center',
  },
  forEyebrow: { ...typography.bodySmall, fontSize: 12, lineHeight: 16 },
  segment: { flexDirection: 'row', borderRadius: radius.md, padding: 4 },
  segmentItem: {
    flex: 1,
    minHeight: 44,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
  },
  segmentSelected: {
    shadowColor: '#000',
    shadowOpacity: 0.08,
    shadowRadius: 4,
    shadowOffset: { width: 0, height: 1 },
    elevation: 1,
  },
  segmentText: { ...typography.label, textAlign: 'center' },
  doctorLinks: { flexDirection: 'row', justifyContent: 'space-between' },
  fieldHint: { ...typography.bodySmall, fontSize: 12, lineHeight: 16 },
  capacityMessage: {
    minHeight: 44,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  capacityLine: { ...typography.bodySmall, lineHeight: 20 },
  capacityWarning: { ...typography.bodySmall, lineHeight: 20 },
  capacityRetry: {
    minHeight: 48,
    justifyContent: 'center',
    alignSelf: 'flex-start',
  },
  submitBar: {
    borderTopWidth: 1,
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.sm,
    paddingBottom: spacing.md,
    gap: spacing.xs,
  },
  submitSummary: { ...typography.bodySmall, textAlign: 'center' },
  submitError: { ...typography.bodySmall, textAlign: 'center' },
  formStack: { gap: spacing.md },
  formSection: { gap: spacing.xs },
  formSectionTitle: { ...typography.label },
  doctorCard: { borderWidth: 1, borderRadius: radius.card, overflow: 'hidden' },
  doctorPick: {
    minHeight: 68,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingHorizontal: spacing.sm,
    paddingTop: spacing.sm,
  },
  doctorAvatar: {
    width: 48,
    height: 48,
    borderRadius: 24,
    alignItems: 'center',
    justifyContent: 'center',
  },
  doctorInitials: { ...typography.label, fontSize: 15 },
  doctorCopy: { flex: 1, gap: 2 },
  radio: {
    width: 24,
    height: 24,
    borderRadius: 12,
    borderWidth: 2,
    alignItems: 'center',
    justifyContent: 'center',
  },
  radioDot: { width: 12, height: 12, borderRadius: 6 },
  timeChips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  timeChip: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
    borderRadius: radius.pill,
    borderWidth: 1,
  },
  timeChipText: { ...typography.bodySmall },
  submitButton: {
    minHeight: 52,
    borderRadius: radius.md,
    alignItems: 'center',
    justifyContent: 'center',
  },
  content: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.md },
  header: {
    minHeight: 56,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  backButton: { width: 48, height: 48, justifyContent: 'center' },
  backText: { fontSize: 36, lineHeight: 40 },
  headerBody: { flex: 1 },
  title: typography.headline,
  subtitle: typography.bodySmall,
  addButton: {
    width: 46,
    height: 46,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  addText: { fontSize: 28, lineHeight: 30 },
  loader: { marginVertical: spacing.xl },
  form: { borderRadius: radius.lg, padding: spacing.md, gap: spacing.sm },
  formTitle: typography.title,
  doctorRow: { gap: spacing.sm },
  doctorOption: { gap: spacing.xs },
  doctorChip: { borderRadius: radius.md, padding: spacing.sm, minWidth: 150 },
  profileLink: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  doctorName: typography.label,
  doctorMeta: { ...typography.bodySmall, marginTop: 2 },
  field: { gap: spacing.xs },
  fieldLabel: typography.label,
  input: {
    minHeight: 48,
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: spacing.sm,
    fontSize: 15,
  },
  multiline: {
    minHeight: 82,
    textAlignVertical: 'top',
    paddingTop: spacing.sm,
  },
  formActions: {
    flexDirection: 'row',
    justifyContent: 'flex-end',
    alignItems: 'center',
    gap: spacing.lg,
    marginTop: spacing.sm,
  },
  saveButton: {
    minHeight: 44,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  saveText: typography.label,
  disabled: { opacity: 0.65 },
  card: {
    padding: spacing.md,
    gap: spacing.xs,
  },
  embeddedCard: { gap: spacing.xs, paddingBottom: spacing.sm },
  foldButton: { minHeight: 48, justifyContent: 'center', alignSelf: 'center' },
  cardHead: { flexDirection: 'row', alignItems: 'flex-start', gap: spacing.sm },
  cardHeadText: { flex: 1, minWidth: 0, gap: 2 },
  cardTitle: { ...typography.title, fontSize: 17, lineHeight: 24 },
  cardMeta: typography.bodySmall,
  status: {
    ...typography.overline,
    overflow: 'hidden',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xxs,
  },
  detailBox: {
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    gap: spacing.xxs,
    marginTop: spacing.xs,
  },
  detailRow: { flexDirection: 'row', gap: spacing.sm },
  detailStacked: { flexDirection: 'column', gap: 0 },
  detailLabel: { ...typography.bodySmall, width: 104 },
  detailLabelStacked: { width: 'auto' },
  detailValue: { ...typography.bodySmall, flex: 1, minWidth: 0 },
  decision: { gap: spacing.xs, marginTop: spacing.sm },
  eyebrow: typography.bodySmall,
  tabTitle: { ...typography.title, fontSize: 24, lineHeight: 32 },
  bellButton: {
    width: 48,
    height: 48,
    borderRadius: radius.md,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  statRow: { flexDirection: 'row', gap: spacing.xs },
  statTile: {
    flex: 1,
    minWidth: 0,
    borderRadius: radius.md,
    padding: spacing.sm,
    gap: 2,
  },
  statValue: { ...typography.title, fontSize: 24, lineHeight: 30 },
  statLabel: typography.bodySmall,
  todayList: { borderRadius: radius.card, paddingHorizontal: spacing.md },
  todayRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingVertical: spacing.sm,
  },
  todayTime: { ...typography.title, fontSize: 17, minWidth: 52 },
  todayDivider: { width: 1, alignSelf: 'stretch' },
  todayBody: { flex: 1, minWidth: 0, gap: 2 },
  todayAction: {
    minHeight: 44,
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  primaryDecision: {
    minHeight: 48,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  decisionRow: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  secondaryDecision: {
    minHeight: 48,
    flexGrow: 1,
    flexBasis: 120,
    borderWidth: 1,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  pressed: { opacity: 0.78 },
  actions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'flex-start',
    gap: spacing.xs,
    marginTop: spacing.xs,
  },
  actionButton: {
    minHeight: 48,
    minWidth: 48,
    flexGrow: 1,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: lightColors.outline,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: lightColors.surface,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  link: typography.label,
  empty: { borderRadius: radius.md, padding: spacing.md },
  emptyTitle: typography.title,
  emptyText: typography.body,
});
