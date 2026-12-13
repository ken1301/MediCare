import { getConsultationContactName } from './consultationContact';
import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  AppState,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  getConsultationMessages,
  provisionConsultationThread,
  ConsultationSocket,
  type ConsultationMessage,
  type ConsultationThread,
} from '../api/consultation';
import {
  completeBooking,
  getDoctorBookings,
  getPatientBookings,
  type Booking,
} from '../api/booking';
import { ApiError } from '../api/http';
import type { AuthSession } from '../api/auth';
import {
  cardSurface,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { formatDisplayDate } from './localCalendarDate';

export function ConsultationScreen({
  colors,
  accessToken,
  bookingId,
  booking,
  currentUserId,
  role,
  onBack,
}: {
  colors: MediCareColors;
  accessToken: string;
  bookingId: number;
  booking?: Booking;
  currentUserId?: number;
  role: AuthSession['user']['role'];
  onBack: () => void;
}) {
  const [fallbackBooking, setFallbackBooking] = useState<Booking | null>(null);
  const bookingContext =
    booking?.id === bookingId
      ? booking
      : fallbackBooking?.id === bookingId
      ? fallbackBooking
      : null;
  const [thread, setThread] = useState<ConsultationThread | null>(null);
  const [messages, setMessages] = useState<ConsultationMessage[]>([]);
  const [isReadOnly, setReadOnly] = useState(false);
  const [isLoadingOlder, setLoadingOlder] = useState(false);
  const [hasOlderMessages, setHasOlderMessages] = useState(false);
  const [nextOlderPage, setNextOlderPage] = useState(1);
  const [isLoading, setLoading] = useState(true);
  const [isConnected, setConnected] = useState(false);
  const [isSending, setSending] = useState(false);
  const pending = useRef<string | null>(null);
  const finishSend = useCallback(() => {
    pending.current = null;
    setSending(false);
  }, []);
  useEffect(() => {
    if (!isSending) return;
    const timer = setTimeout(() => {
      finishSend();
      setError(
        'Chưa xác nhận được tin nhắn. Kiểm tra lịch sử trước khi gửi lại.',
      );
    }, 15000);
    return () => clearTimeout(timer);
  }, [isSending, finishSend]);
  useEffect(() => {
    setDraft('');
    finishSend();
  }, [bookingId, finishSend]);
  const [draft, setDraft] = useState('');
  const [error, setError] = useState<string | null>(null);
  const socketRef = useRef<ConsultationSocket | null>(null);
  const needsSync = useRef(false);
  const reconnectAttempt = useRef(0);
  const reconnectTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const connectionGeneration = useRef(0);
  const liveThread = useRef<ConsultationThread | null>(null);
  const isConnectedRef = useRef(false);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let active = true;
    if (booking?.id === bookingId) {
      setFallbackBooking(null);
      return () => {
        active = false;
      };
    }
    setFallbackBooking(null);
    const loadBookingContext = async () => {
      try {
        const getBookings =
          role === 'DOCTOR' ? getDoctorBookings : getPatientBookings;
        for (let pageNumber = 0; active; pageNumber += 1) {
          const page = await getBookings(accessToken, pageNumber);
          if (!active) return;
          const match = page.content.find(item => item.id === bookingId);
          if (match) {
            setFallbackBooking(match);
            return;
          }
          if (page.last !== false || pageNumber + 1 >= page.totalPages) break;
        }
      } catch {
        if (active) setFallbackBooking(null);
      }
    };
    loadBookingContext();
    return () => {
      active = false;
    };
  }, [accessToken, booking, bookingId, role]);

  const connect = useCallback(
    (nextThread: ConsultationThread, generation: number) => {
      if (generation !== connectionGeneration.current) return;
      if (reconnectTimer.current) clearTimeout(reconnectTimer.current);
      reconnectTimer.current = null;
      socketRef.current?.disconnect();
      const socket = new ConsultationSocket();
      socketRef.current = socket;
      socket.connect(accessToken, nextThread.id, {
        onConnected: () => {
          if (generation !== connectionGeneration.current) return;
          const reconnecting =
            liveThread.current === nextThread && needsSync.current;
          needsSync.current = false;
          if (reconnecting) {
            getConsultationMessages(accessToken, nextThread.id)
              .then(page => {
                if (socketRef.current !== socket) return;
                setMessages(current => {
                  const byId = new Map(current.map(item => [item.id, item]));
                  page.content.forEach(item => byId.set(item.id, item));
                  return [...byId.values()].sort((a, b) => a.id - b.id);
                });
              })
              .catch(() => {
                if (socketRef.current === socket)
                  setError(
                    'Không thể đồng bộ tin mới. Mở lại phòng để tải lịch sử.',
                  );
              });
          }
          reconnectAttempt.current = 0;
          isConnectedRef.current = true;
          setConnected(true);
          setError(null);
        },
        onDisconnected: () => {
          if (generation !== connectionGeneration.current) return;
          needsSync.current = true;
          finishSend();
          isConnectedRef.current = false;
          setConnected(false);
          // Keep trying while the room is open: quick retries first, then
          // every 30 seconds, so the room comes back once the network does.
          setError(
            reconnectAttempt.current >= 5
              ? 'Chưa kết nối được phòng tư vấn. Ứng dụng vẫn tự thử lại.'
              : 'Mất kết nối. Đang thử lại...',
          );
          const delay = Math.min(30000, 1000 * 2 ** reconnectAttempt.current);
          reconnectAttempt.current += 1;
          reconnectTimer.current = setTimeout(
            () => connect(nextThread, generation),
            delay,
          );
        },
        onMessage: message => {
          if (generation !== connectionGeneration.current) return;
          if (
            pending.current === message.content &&
            message.senderId === currentUserId
          ) {
            setDraft(current =>
              current.trim() === message.content ? '' : current,
            );
            finishSend();
          }
          setMessages(current =>
            current.some(item => item.id === message.id)
              ? current
              : [...current, message],
          );
        },
        onError: message => {
          if (generation !== connectionGeneration.current) return;
          finishSend();
          setError(message);
        },
      });
    },
    [accessToken, currentUserId, finishSend],
  );

  useEffect(() => {
    let active = true;
    const generation = ++connectionGeneration.current;
    reconnectAttempt.current = 0;
    isConnectedRef.current = false;
    liveThread.current = null;
    setLoading(true);
    setConnected(false);
    setReadOnly(false);
    setError(null);
    async function load() {
      if (bookingId <= 0) {
        setError('Yêu cầu tư vấn không hợp lệ.');
        setLoading(false);
        return;
      }
      try {
        const nextThread = await provisionConsultationThread(
          accessToken,
          bookingId,
        );
        const page = await getConsultationMessages(accessToken, nextThread.id);
        if (!active || generation !== connectionGeneration.current) return;
        setThread(nextThread);
        setReadOnly(nextThread.readOnly === true);
        setMessages([...page.content].reverse());
        setHasOlderMessages(page.page + 1 < page.totalPages);
        setNextOlderPage(page.page + 1);
        setLoading(false);
        if (nextThread.readOnly !== true) {
          liveThread.current = nextThread;
          connect(nextThread, generation);
        }
      } catch (requestError) {
        if (!active || generation !== connectionGeneration.current) return;
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : 'Không thể mở phòng tư vấn.',
        );
        setLoading(false);
      }
    }
    load();
    return () => {
      active = false;
      connectionGeneration.current += 1;
      if (reconnectTimer.current) clearTimeout(reconnectTimer.current);
      reconnectTimer.current = null;
      socketRef.current?.disconnect();
      socketRef.current = null;
    };
  }, [accessToken, bookingId, connect, reloadKey]);

  const reconnectNow = useCallback(() => {
    const current = liveThread.current;
    if (!current) {
      setReloadKey(key => key + 1);
      return;
    }
    if (isConnectedRef.current) return;
    reconnectAttempt.current = 0;
    setError('Đang kết nối lại...');
    connect(current, connectionGeneration.current);
  }, [connect]);

  useEffect(() => {
    const subscription = AppState.addEventListener('change', state => {
      if (state === 'active' && liveThread.current && !isConnectedRef.current)
        reconnectNow();
    });
    return () => subscription.remove();
  }, [reconnectNow]);

  async function loadOlderMessages() {
    if (!thread || isLoadingOlder || !hasOlderMessages) return;
    setLoadingOlder(true);
    try {
      const page = await getConsultationMessages(
        accessToken,
        thread.id,
        nextOlderPage,
      );
      setMessages(current => {
        const existingIds = new Set(current.map(message => message.id));
        const older = [...page.content]
          .reverse()
          .filter(message => !existingIds.has(message.id));
        return [...older, ...current];
      });
      setHasOlderMessages(page.page + 1 < page.totalPages);
      setNextOlderPage(page.page + 1);
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải thêm lịch sử tư vấn.',
      );
    } finally {
      setLoadingOlder(false);
    }
  }

  const [closing, setClosing] = useState(false);
  const canFinish =
    role === 'DOCTOR' &&
    !isLoading &&
    !isReadOnly &&
    thread?.doctorId === currentUserId &&
    thread?.bookingRequestId === bookingId &&
    (thread.status === 'ACTIVE' || thread.status === 'APPROVED');
  function confirmFinish() {
    if (!canFinish || closing || isSending) return;
    const generation = connectionGeneration.current;
    Alert.alert(
      'Hoàn tất tư vấn?',
      draft.trim()
        ? 'Tin nhắn đang soạn chưa được gửi. Hoàn tất và chuyển sang lịch sử?'
        : 'Hai bên sẽ chỉ có thể xem lại lịch sử.',
      [
        { text: 'Quay lại', style: 'cancel' },
        {
          text: 'Hoàn tất',
          onPress: async () => {
            if (generation !== connectionGeneration.current) return;
            setClosing(true);
            try {
              await completeBooking(accessToken, bookingId);
              if (generation !== connectionGeneration.current) return;
              setReadOnly(true);
              setDraft('');
              setReloadKey(key => key + 1);
            } catch (cause) {
              if (generation === connectionGeneration.current)
                setError(
                  cause instanceof ApiError
                    ? cause.message
                    : 'Chưa thể hoàn tất. Hãy kiểm tra kết nối và thử lại.',
                );
            } finally {
              setClosing(false);
            }
          },
        },
      ],
    );
  }

  function send() {
    const content = draft.trim();
    if (closing || !thread || !content || !isConnected || isSending) return;
    if (pending.current !== null) return;
    pending.current = content;
    setSending(true);
    setError(null);
    try {
      if (socketRef.current?.send(thread.id, content)) return;
    } catch {
      // Socket may close between checking readyState and sending.
    }
    finishSend();
    setError('Phòng tư vấn chưa sẵn sàng để gửi tin nhắn.');
  }

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
      style={[styles.container, { backgroundColor: colors.background }]}
    >
      <View style={styles.header}>
        <Pressable
          accessibilityLabel="Quay lại"
          accessibilityRole="button"
          onPress={onBack}
          style={styles.backButton}
        >
          <Glyph name="arrowLeft" color={colors.text} size={22} />
        </Pressable>
        <View style={styles.headerBody}>
          <Text
            accessibilityRole="header"
            style={[styles.title, { color: colors.text }]}
          >
            Phòng tư vấn
          </Text>
          <Text
            style={[
              styles.subtitle,
              { color: isConnected ? colors.success : colors.textSecondary },
            ]}
          >
            {isReadOnly
              ? 'Chỉ xem'
              : isConnected
              ? 'Đã kết nối'
              : error
              ? 'Chưa kết nối'
              : 'Đang kết nối...'}
          </Text>
        </View>
        {canFinish ? (
          <Pressable
            accessibilityLabel="Hoàn tất tư vấn"
            accessibilityRole="button"
            disabled={closing || isSending}
            onPress={confirmFinish}
            style={styles.finishButton}
          >
            <Text style={[styles.loadOlderText, { color: colors.primary }]}>
              {closing ? 'Đang lưu…' : 'Hoàn tất'}
            </Text>
          </Pressable>
        ) : null}
      </View>
      {error ? (
        <View style={styles.errorRow}>
          <Text
            accessibilityRole="alert"
            style={[styles.error, { color: colors.error }]}
          >
            {error}
          </Text>
          {!isConnected && !isReadOnly ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Kết nối lại phòng tư vấn"
              onPress={reconnectNow}
              style={styles.retryButton}
            >
              <Text style={[styles.loadOlderText, { color: colors.primary }]}>
                Kết nối lại
              </Text>
            </Pressable>
          ) : null}
        </View>
      ) : null}
      {bookingContext ? (
        <View
          accessible
          accessibilityLabel="Ngữ cảnh cuộc tư vấn"
          accessibilityHint={[
            `Hồ sơ được tư vấn: ${
              bookingContext.healthProfileName || 'Chưa ghi nhận hồ sơ sức khỏe'
            }`,
            bookingContext.familyName
              ? `Gia đình: ${bookingContext.familyName}`
              : null,
            `${role === 'DOCTOR' ? 'Người liên hệ' : 'Bác sĩ'}: ${
              role === 'DOCTOR'
                ? getConsultationContactName(bookingContext)
                : bookingContext.doctorFullName || 'Bác sĩ MediCare'
            }`,
          ]
            .filter(Boolean)
            .join('. ')}
          accessibilityRole="summary"
          style={[styles.contextCard, { backgroundColor: colors.surface }]}
        >
          <Text style={[styles.contextLabel, { color: colors.textMuted }]}>
            HỒ SƠ ĐƯỢC TƯ VẤN
          </Text>
          <Text style={[styles.contextName, { color: colors.text }]}>
            {bookingContext.healthProfileName || 'Chưa ghi nhận hồ sơ sức khỏe'}
          </Text>
          {bookingContext.familyName ? (
            <Text
              style={[styles.contextDetail, { color: colors.textSecondary }]}
            >
              Gia đình · {bookingContext.familyName}
            </Text>
          ) : null}
          <Text style={[styles.contextDetail, { color: colors.textSecondary }]}>
            {role === 'DOCTOR' ? 'Người liên hệ' : 'Bác sĩ'} ·{' '}
            {role === 'DOCTOR'
              ? getConsultationContactName(bookingContext)
              : bookingContext.doctorFullName || 'Bác sĩ MediCare'}
          </Text>
        </View>
      ) : null}
      {isLoading ? (
        <ActivityIndicator color={colors.primary} style={styles.loader} />
      ) : !thread ? (
        <Empty colors={colors} role={role} />
      ) : (
        <>
          {isReadOnly ? (
            <Text
              style={[styles.readOnlyNotice, { color: colors.textSecondary }]}
            >
              Lịch sử tư vấn ở chế độ chỉ xem.
            </Text>
          ) : null}
          <ScrollView
            contentContainerStyle={styles.messageList}
            keyboardShouldPersistTaps="handled"
          >
            {hasOlderMessages ? (
              <Pressable
                accessibilityRole="button"
                accessibilityLabel="Tải tin nhắn cũ hơn"
                disabled={isLoadingOlder}
                onPress={loadOlderMessages}
                style={styles.loadOlderButton}
              >
                <Text style={[styles.loadOlderText, { color: colors.primary }]}>
                  {isLoadingOlder ? 'Đang tải…' : 'Tải tin nhắn cũ hơn'}
                </Text>
              </Pressable>
            ) : null}
            {messages.length === 0 ? (
              <Empty colors={colors} role={role} />
            ) : (
              messages.map((message, index) => {
                const previous = messages[index - 1];
                const next = messages[index + 1];
                const groupedWithPrevious = previous
                  ? areMessagesGrouped(
                      previous.senderId === message.senderId,
                      previous.createdAt,
                      message.createdAt,
                    )
                  : false;
                const groupedWithNext = next
                  ? areMessagesGrouped(
                      message.senderId === next.senderId,
                      message.createdAt,
                      next.createdAt,
                    )
                  : false;
                return (
                  <MessageBubble
                    key={message.id}
                    colors={colors}
                    message={message}
                    own={message.senderId === currentUserId}
                    groupedWithPrevious={groupedWithPrevious}
                    groupedWithNext={groupedWithNext}
                  />
                );
              })
            )}
          </ScrollView>
          {!isReadOnly ? (
            <View
              style={[styles.composer, { backgroundColor: colors.surface }]}
            >
              <TextInput
                accessibilityLabel="Nội dung tin nhắn"
                accessibilityHint="Nhập nội dung tin nhắn để gửi trong phòng tư vấn"
                multiline
                value={draft}
                onChangeText={setDraft}
                placeholder="Nhập tin nhắn..."
                placeholderTextColor={colors.textMuted}
                style={[
                  styles.input,
                  {
                    backgroundColor: colors.background,
                    borderColor: colors.outline,
                    color: colors.text,
                  },
                ]}
              />
              <Pressable
                accessibilityLabel="Gửi tin nhắn"
                accessibilityRole="button"
                accessibilityState={{
                  disabled: !isConnected || !draft.trim() || isSending,
                }}
                disabled={!isConnected || !draft.trim() || isSending}
                onPress={send}
                style={[
                  styles.sendButton,
                  { backgroundColor: colors.primary },
                  (!isConnected || !draft.trim() || isSending) &&
                    styles.disabled,
                ]}
              >
                <Text style={[styles.sendText, { color: colors.onPrimary }]}>
                  Gửi
                </Text>
              </Pressable>
            </View>
          ) : null}
        </>
      )}
    </KeyboardAvoidingView>
  );
}

function MessageBubble({
  colors,
  message,
  own,
  groupedWithPrevious,
  groupedWithNext,
}: {
  colors: MediCareColors;
  message: ConsultationMessage;
  own: boolean;
  groupedWithPrevious: boolean;
  groupedWithNext: boolean;
}) {
  return (
    <View
      style={[
        styles.message,
        own ? styles.ownMessage : styles.otherMessage,
        { backgroundColor: own ? colors.primary : colors.surface },
        groupedWithPrevious &&
          (own ? styles.groupedPreviousOwn : styles.groupedPreviousOther),
        groupedWithNext &&
          (own ? styles.groupedNextOwn : styles.groupedNextOther),
      ]}
    >
      {!own && !groupedWithPrevious ? (
        <Text style={[styles.sender, { color: colors.textSecondary }]}>
          {message.senderName}
        </Text>
      ) : null}
      <Text
        accessibilityLabel={`${
          own ? 'Bạn' : message.senderName
        }, ${formatMessageTime(message.createdAt)}: ${message.content}`}
        style={[
          styles.messageText,
          { color: own ? colors.onPrimary : colors.text },
        ]}
      >
        {message.content}
      </Text>
      {!groupedWithNext ? (
        <Text
          style={[
            styles.timestamp,
            { color: own ? colors.primarySoft : colors.textMuted },
          ]}
        >
          {formatMessageTime(message.createdAt)}
        </Text>
      ) : null}
    </View>
  );
}

function areMessagesGrouped(
  sameSender: boolean,
  previousCreatedAt: string,
  currentCreatedAt: string,
) {
  if (!sameSender) return false;
  const elapsed = Date.parse(currentCreatedAt) - Date.parse(previousCreatedAt);
  return Number.isFinite(elapsed) && elapsed >= 0 && elapsed <= 5 * 60 * 1000;
}

function formatMessageTime(value: string) {
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? value
    : `${date.toLocaleTimeString('vi-VN', {
        hour: '2-digit',
        minute: '2-digit',
      })} · ${formatDisplayDate(date)}`;
}

function Empty({
  colors,
  role,
}: {
  colors: MediCareColors;
  role: AuthSession['user']['role'];
}) {
  return (
    <View style={[styles.empty, cardSurface(colors)]}>
      <Text style={[styles.emptyTitle, { color: colors.text }]}>
        Chưa có tin nhắn
      </Text>
      <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
        {role === 'DOCTOR'
          ? 'Gửi lời chào và hỏi thêm về tình trạng của người bệnh.'
          : 'Bắt đầu cuộc trò chuyện với bác sĩ.'}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  header: {
    minHeight: 70,
    paddingHorizontal: spacing.lg,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  backButton: {
    width: 48,
    minHeight: 48,
    justifyContent: 'center',
    alignItems: 'center',
  },
  backText: { fontSize: 36, lineHeight: 40 },
  finishButton: { minHeight: 48, justifyContent: 'center', maxWidth: '40%' },
  headerBody: { flex: 1, minWidth: 0 },
  title: typography.headline,
  subtitle: typography.bodySmall,
  contextCard: {
    marginHorizontal: spacing.md,
    marginBottom: spacing.xs,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
    gap: spacing.xxs,
  },
  contextLabel: typography.overline,
  contextName: typography.label,
  contextDetail: typography.bodySmall,
  errorRow: {
    flexDirection: 'row',
    alignItems: 'center',
    flexWrap: 'wrap',
    paddingRight: spacing.lg,
  },
  retryButton: {
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  error: {
    flex: 1,
    paddingHorizontal: spacing.lg,
    paddingBottom: spacing.sm,
    ...typography.bodySmall,
  },
  readOnlyNotice: {
    paddingHorizontal: spacing.lg,
    paddingBottom: spacing.xs,
    ...typography.bodySmall,
  },
  loadOlderButton: { alignItems: 'center', paddingVertical: spacing.sm },
  loadOlderText: typography.label,
  loader: { marginTop: spacing.xxl },
  messageList: {
    padding: spacing.lg,
    gap: 0,
    flexGrow: 1,
    justifyContent: 'flex-end',
  },
  message: {
    maxWidth: '84%',
    minWidth: 0,
    borderRadius: radius.md,
    padding: spacing.sm,
    gap: 2,
    marginBottom: spacing.sm,
  },
  groupedPreviousOwn: { borderTopRightRadius: 6 },
  groupedPreviousOther: { borderTopLeftRadius: 6 },
  groupedNextOwn: { borderBottomRightRadius: 6, marginBottom: 2 },
  groupedNextOther: { borderBottomLeftRadius: 6, marginBottom: 2 },
  ownMessage: { alignSelf: 'flex-end' },
  otherMessage: { alignSelf: 'flex-start' },
  sender: typography.bodySmall,
  messageText: typography.body,
  timestamp: { ...typography.bodySmall, fontSize: 12, alignSelf: 'flex-end' },
  composer: {
    padding: spacing.sm,
    flexDirection: 'row',
    alignItems: 'flex-end',
    gap: spacing.sm,
  },
  input: {
    flex: 1,
    minHeight: 48,
    maxHeight: 120,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.sm,
    paddingTop: spacing.sm,
    fontSize: 15,
    textAlignVertical: 'top',
    minWidth: 0,
  },
  sendButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
    justifyContent: 'center',
  },
  sendText: typography.label,
  disabled: { opacity: 0.5 },
  empty: { borderRadius: radius.md, padding: spacing.lg, margin: spacing.lg },
  emptyTitle: typography.title,
  emptyText: { ...typography.body, marginTop: spacing.xs },
});
