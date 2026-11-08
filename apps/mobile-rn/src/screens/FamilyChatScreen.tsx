import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  FamilyChatSocket,
  getFamilyChatMessages,
  type FamilyChatMessage,
} from '../api/familyChat';
import { ApiError } from '../api/http';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export function FamilyChatScreen({
  colors,
  accessToken,
  familyId,
  familyName,
  currentUserId,
  onBack,
}: {
  colors: MediCareColors;
  accessToken: string;
  familyId: number;
  familyName: string;
  currentUserId?: number;
  onBack: () => void;
}) {
  const [messages, setMessages] = useState<FamilyChatMessage[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [isConnected, setConnected] = useState(false);
  const [isSending, setSending] = useState(false);
  const [nextHistoryPage, setNextHistoryPage] = useState<number | null>(null);
  const [isLoadingHistory, setLoadingHistory] = useState(false);
  const [historyError, setHistoryError] = useState<string | null>(null);
  const [draft, setDraft] = useState('');
  const [error, setError] = useState<string | null>(null);
  const socketRef = useRef<FamilyChatSocket | null>(null);
  const reconnectAttempt = useRef(0);
  const reconnectTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const connectionGeneration = useRef(0);

  const connect = useCallback(
    (generation: number) => {
      socketRef.current?.disconnect();
      const socket = new FamilyChatSocket();
      socketRef.current = socket;
      socket.connect(accessToken, familyId, {
        onConnected: () => {
          if (generation !== connectionGeneration.current) return;
          reconnectAttempt.current = 0;
          setConnected(true);
          setError(null);
        },
        onDisconnected: () => {
          if (generation !== connectionGeneration.current) return;
          setConnected(false);
          if (reconnectAttempt.current >= 5) return;
          const delay = 1000 * 2 ** reconnectAttempt.current;
          reconnectAttempt.current += 1;
          reconnectTimer.current = setTimeout(() => connect(generation), delay);
        },
        onMessage: message => {
          if (generation !== connectionGeneration.current) return;
          setMessages(current =>
            current.some(item => item.id === message.id)
              ? current
              : [...current, message],
          );
        },
        onError: message => {
          if (generation === connectionGeneration.current) setError(message);
        },
      });
    },
    [accessToken, familyId],
  );

  useEffect(() => {
    const generation = ++connectionGeneration.current;
    let active = true;
    reconnectAttempt.current = 0;
    if (reconnectTimer.current) clearTimeout(reconnectTimer.current);
    setLoading(true);
    setConnected(false);
    setError(null);
    setMessages([]);
    setNextHistoryPage(null);
    setHistoryError(null);

    async function loadRoom() {
      try {
        const page = await getFamilyChatMessages(accessToken, familyId);
        if (!active || generation !== connectionGeneration.current) return;
        setMessages(page.content.slice().reverse());
        setNextHistoryPage(page.last === false ? 1 : null);
        connect(generation);
      } catch (requestError) {
        if (!active || generation !== connectionGeneration.current) return;
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : 'Không thể tải lịch sử chat gia đình.',
        );
      } finally {
        if (active && generation === connectionGeneration.current) {
          setLoading(false);
        }
      }
    }
    loadRoom();
    return () => {
      active = false;
      connectionGeneration.current += 1;
      if (reconnectTimer.current) clearTimeout(reconnectTimer.current);
      socketRef.current?.disconnect();
      socketRef.current = null;
      setConnected(false);
    };
  }, [accessToken, connect, familyId]);

  useEffect(
    () => () => {
      connectionGeneration.current += 1;
      if (reconnectTimer.current) clearTimeout(reconnectTimer.current);
      socketRef.current?.disconnect();
      socketRef.current = null;
    },
    [],
  );

  async function loadOlderMessages() {
    if (nextHistoryPage === null || isLoadingHistory) return;
    const pageNumber = nextHistoryPage;
    const generation = connectionGeneration.current;
    setLoadingHistory(true);
    setHistoryError(null);
    try {
      const page = await getFamilyChatMessages(
        accessToken,
        familyId,
        pageNumber,
      );
      if (generation !== connectionGeneration.current) return;
      setMessages(current => {
        const known = new Set(current.map(message => message.id));
        const older = page.content
          .slice()
          .reverse()
          .filter(message => !known.has(message.id));
        return [...older, ...current];
      });
      setNextHistoryPage(page.last === false ? pageNumber + 1 : null);
    } catch (requestError) {
      if (generation !== connectionGeneration.current) return;
      setHistoryError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải tin nhắn cũ.',
      );
    } finally {
      if (generation === connectionGeneration.current) setLoadingHistory(false);
    }
  }

  function send() {
    const content = draft.trim();
    if (!content || isSending) return;
    if (content.length > 2000) {
      setError('Tin nhắn không được vượt quá 2000 ký tự.');
      return;
    }
    setSending(true);
    setError(null);
    const queued = socketRef.current?.send(familyId, content) ?? false;
    if (!queued) {
      setError('Chat gia đình chưa sẵn sàng để gửi tin nhắn.');
    } else {
      setDraft('');
    }
    setSending(false);
  }

  return (
    <View style={[styles.container, { backgroundColor: colors.background }]}>
      <View style={styles.header}>
        <Pressable
          accessibilityLabel="Quay lại"
          accessibilityRole="button"
          onPress={onBack}
          style={styles.backButton}
        >
          <Text style={[styles.backText, { color: colors.text }]}>‹</Text>
        </Pressable>
        <View style={styles.headerBody}>
          <Text style={[styles.title, { color: colors.text }]}>
            Chat gia đình
          </Text>
          <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
            {familyName}
          </Text>
        </View>
        <Text
          style={[
            styles.connection,
            { color: isConnected ? colors.success : colors.textSecondary },
          ]}
        >
          {isConnected ? 'Đã kết nối' : 'Đang kết nối...'}
        </Text>
      </View>
      {error ? (
        <Text style={[styles.error, { color: colors.error }]}>{error}</Text>
      ) : null}
      {isLoading ? (
        <ActivityIndicator color={colors.primary} style={styles.loader} />
      ) : (
        <>
          <ScrollView
            contentContainerStyle={styles.messageList}
            keyboardShouldPersistTaps="handled"
            maintainVisibleContentPosition={{ minIndexForVisible: 0 }}
          >
            {nextHistoryPage !== null ? (
              <Pressable
                accessibilityLabel="Tải thêm tin nhắn cũ"
                accessibilityRole="button"
                disabled={isLoadingHistory}
                onPress={loadOlderMessages}
                style={styles.historyButton}
              >
                {isLoadingHistory ? (
                  <ActivityIndicator color={colors.primary} size="small" />
                ) : (
                  <Text style={[styles.historyText, { color: colors.primary }]}>
                    Tải tin nhắn cũ
                  </Text>
                )}
              </Pressable>
            ) : null}
            {historyError ? (
              <Text
                accessibilityRole="alert"
                style={[styles.error, { color: colors.error }]}
              >
                {historyError}
              </Text>
            ) : null}
            {messages.length === 0 ? (
              <Empty colors={colors} />
            ) : (
              messages.map(message => (
                <MessageBubble
                  key={message.id}
                  colors={colors}
                  message={message}
                  own={message.user.id === currentUserId}
                />
              ))
            )}
          </ScrollView>
          <View style={[styles.composer, { backgroundColor: colors.surface }]}>
            <TextInput
              accessibilityLabel="Nội dung chat gia đình"
              maxLength={2000}
              multiline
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
              value={draft}
            />
            <Pressable
              accessibilityLabel="Gửi tin nhắn gia đình"
              accessibilityRole="button"
              disabled={!draft.trim() || !isConnected || isSending}
              onPress={send}
              style={[
                styles.sendButton,
                { backgroundColor: colors.primary },
                (!draft.trim() || !isConnected || isSending) && styles.disabled,
              ]}
            >
              <Text style={[styles.sendText, { color: colors.onPrimary }]}>
                Gửi
              </Text>
            </Pressable>
          </View>
        </>
      )}
    </View>
  );
}

function MessageBubble({
  colors,
  message,
  own,
}: {
  colors: MediCareColors;
  message: FamilyChatMessage;
  own: boolean;
}) {
  return (
    <View
      style={[
        styles.message,
        own ? styles.ownMessage : styles.otherMessage,
        { backgroundColor: own ? colors.primary : colors.surface },
      ]}
    >
      <Text
        style={[
          styles.sender,
          { color: own ? colors.primarySoft : colors.textSecondary },
        ]}
      >
        {message.user.name}
      </Text>
      <Text
        style={[
          styles.messageText,
          { color: own ? colors.onPrimary : colors.text },
        ]}
      >
        {message.text}
      </Text>
      <Text
        style={[
          styles.timestamp,
          { color: own ? colors.primarySoft : colors.textMuted },
        ]}
      >
        {formatDate(message.createdAt)}
      </Text>
    </View>
  );
}

function Empty({ colors }: { colors: MediCareColors }) {
  return (
    <View style={[styles.empty, { backgroundColor: colors.surface }]}>
      <Text style={[styles.emptyTitle, { color: colors.text }]}>
        Chưa có tin nhắn
      </Text>
      <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
        Hãy gửi lời chào tới các thành viên trong gia đình.
      </Text>
    </View>
  );
}

function formatDate(value?: string) {
  if (!value) return 'vừa xong';
  const parsed = Date.parse(value);
  return Number.isFinite(parsed)
    ? new Date(parsed).toLocaleDateString('vi-VN')
    : value;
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
  backButton: { width: 44, height: 44, justifyContent: 'center' },
  backText: { fontSize: 36, lineHeight: 40 },
  headerBody: { flex: 1 },
  title: typography.headline,
  subtitle: typography.bodySmall,
  connection: typography.bodySmall,
  error: {
    paddingHorizontal: spacing.lg,
    paddingBottom: spacing.sm,
    ...typography.bodySmall,
  },
  loader: { marginTop: spacing.xxl },
  messageList: {
    padding: spacing.lg,
    gap: spacing.sm,
    flexGrow: 1,
    justifyContent: 'flex-end',
  },
  historyButton: {
    minHeight: 48,
    alignSelf: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  historyText: typography.label,
  message: {
    maxWidth: '84%',
    borderRadius: radius.md,
    padding: spacing.sm,
    gap: 2,
  },
  ownMessage: { alignSelf: 'flex-end' },
  otherMessage: { alignSelf: 'flex-start' },
  sender: typography.bodySmall,
  messageText: typography.body,
  timestamp: { ...typography.bodySmall, fontSize: 12 },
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
