import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  useWindowDimensions,
  View,
} from 'react-native';
import {
  getGroupChatMessages,
  GroupChatSocket,
  reportGroupChatMessage,
  sendGroupChatMessage,
  type GroupChatMessage,
} from '../api/groupChat';
import { getMyCommunityGroups, type CommunityGroup } from '../api/community';
import { ApiError } from '../api/http';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export function GroupChatScreen({
  colors,
  accessToken,
  currentUserId,
  initialGroupId,
}: {
  colors: MediCareColors;
  accessToken: string;
  currentUserId?: number;
  initialGroupId?: number;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compactHeader = width <= 380 || (fontScale >= 1.3 && width <= 480);
  const [groups, setGroups] = useState<CommunityGroup[]>([]);
  const [selectedGroup, setSelectedGroup] = useState<CommunityGroup | null>(
    null,
  );
  const [messages, setMessages] = useState<GroupChatMessage[]>([]);
  const [isGroupsLoading, setGroupsLoading] = useState(true);
  const [isMessagesLoading, setMessagesLoading] = useState(false);
  const [isConnected, setConnected] = useState(false);
  const [isSending, setSending] = useState(false);
  const [draft, setDraft] = useState('');
  const [error, setError] = useState<string | null>(null);
  const socketRef = useRef<GroupChatSocket | null>(null);
  const reconnectAttempt = useRef(0);
  const reconnectTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const connectionGeneration = useRef(0);

  const loadGroups = useCallback(async () => {
    setGroupsLoading(true);
    setError(null);
    try {
      const page = await getMyCommunityGroups(accessToken);
      const joinedGroups = page.content.filter(group => group.joined);
      setGroups(joinedGroups);
      setSelectedGroup(current =>
        initialGroupId &&
        joinedGroups.some(group => group.id === initialGroupId)
          ? joinedGroups.find(group => group.id === initialGroupId) || null
          : current && joinedGroups.some(group => group.id === current.id)
          ? current
          : joinedGroups[0] || null,
      );
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải danh sách nhóm chat.',
      );
    } finally {
      setGroupsLoading(false);
    }
  }, [accessToken, initialGroupId]);

  useEffect(() => {
    loadGroups();
  }, [loadGroups]);

  const connect = useCallback(
    (groupId: number, generation: number) => {
      socketRef.current?.disconnect();
      const socket = new GroupChatSocket();
      socketRef.current = socket;
      socket.connect(accessToken, groupId, {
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
          reconnectTimer.current = setTimeout(
            () => connect(groupId, generation),
            delay,
          );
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
    [accessToken],
  );

  useEffect(() => {
    const group = selectedGroup;
    if (!group) {
      setMessages([]);
      setConnected(false);
      return;
    }
    const groupId = group.id;
    const generation = ++connectionGeneration.current;
    let active = true;
    reconnectAttempt.current = 0;
    if (reconnectTimer.current) clearTimeout(reconnectTimer.current);
    socketRef.current?.disconnect();
    setMessages([]);
    setConnected(false);
    setMessagesLoading(true);
    setError(null);

    async function loadRoom() {
      try {
        const page = await getGroupChatMessages(accessToken, groupId);
        if (!active || generation !== connectionGeneration.current) return;
        setMessages(page.content.slice().reverse());
        connect(groupId, generation);
      } catch (requestError) {
        if (!active || generation !== connectionGeneration.current) return;
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : 'Không thể tải lịch sử chat nhóm.',
        );
      } finally {
        if (active && generation === connectionGeneration.current) {
          setMessagesLoading(false);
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
  }, [accessToken, connect, selectedGroup]);

  useEffect(
    () => () => {
      connectionGeneration.current += 1;
      if (reconnectTimer.current) clearTimeout(reconnectTimer.current);
      socketRef.current?.disconnect();
      socketRef.current = null;
    },
    [],
  );

  async function send() {
    const content = draft.trim();
    if (!selectedGroup || !content || isSending) return;
    if (content.length > 2000) {
      setError('Tin nhắn không được vượt quá 2000 ký tự.');
      return;
    }
    setSending(true);
    setError(null);
    const queued = socketRef.current?.send(selectedGroup.id, content) ?? false;
    if (queued) {
      setDraft('');
      setSending(false);
      return;
    }
    try {
      const message = await sendGroupChatMessage(
        accessToken,
        selectedGroup.id,
        content,
      );
      setMessages(current =>
        current.some(item => item.id === message.id)
          ? current
          : [...current, message],
      );
      setDraft('');
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể gửi tin nhắn nhóm.',
      );
    } finally {
      setSending(false);
    }
  }

  function reportMessage(message: GroupChatMessage) {
    Alert.alert('Báo cáo tin nhắn', 'Chọn lý do báo cáo', [
      { text: 'Hủy', style: 'cancel' },
      {
        text: 'Spam hoặc quảng cáo',
        onPress: () => submitMessageReport(message.id, 'Spam hoặc quảng cáo'),
      },
      {
        text: 'Nội dung không phù hợp',
        onPress: () =>
          submitMessageReport(message.id, 'Nội dung không phù hợp'),
      },
    ]);
  }

  async function submitMessageReport(messageId: number, reason: string) {
    setError(null);
    try {
      await reportGroupChatMessage(accessToken, messageId, reason);
      setError('Đã gửi báo cáo tin nhắn.');
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể gửi báo cáo tin nhắn.',
      );
    }
  }

  return (
    <View style={[styles.container, { backgroundColor: colors.background }]}>
      <View style={styles.header}>
        <View style={styles.headerBody}>
          <Text
            accessibilityRole="header"
            style={[styles.title, { color: colors.text }]}
          >
            Tin nhắn
          </Text>
          <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
            Trò chuyện trong cộng đồng
          </Text>
          {compactHeader ? (
            <Text
              style={[
                styles.connection,
                { color: isConnected ? colors.success : colors.textSecondary },
              ]}
            >
              {isConnected
                ? 'Đã kết nối'
                : selectedGroup
                ? 'Đang kết nối...'
                : ''}
            </Text>
          ) : null}
        </View>
        {!compactHeader ? (
          <Text
            style={[
              styles.connection,
              { color: isConnected ? colors.success : colors.textSecondary },
            ]}
          >
            {isConnected
              ? 'Đã kết nối'
              : selectedGroup
              ? 'Đang kết nối...'
              : ''}
          </Text>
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
          <Pressable
            accessibilityLabel="Thử lại"
            accessibilityRole="button"
            onPress={loadGroups}
            style={styles.retryButton}
          >
            <Text style={[styles.retryText, { color: colors.primary }]}>
              Thử lại
            </Text>
          </Pressable>
        </View>
      ) : null}
      {isGroupsLoading ? (
        <ActivityIndicator color={colors.primary} style={styles.loader} />
      ) : groups.length === 0 ? (
        <Empty colors={colors} />
      ) : (
        <>
          <ScrollView
            horizontal
            showsHorizontalScrollIndicator={false}
            contentContainerStyle={styles.groupRow}
          >
            {groups.map(group => (
              <Pressable
                key={group.id}
                accessibilityLabel={`Chọn nhóm chat ${group.name}`}
                accessibilityRole="button"
                accessibilityState={{
                  selected: selectedGroup?.id === group.id,
                }}
                onPress={() => setSelectedGroup(group)}
                style={[
                  styles.groupChip,
                  {
                    backgroundColor:
                      selectedGroup?.id === group.id
                        ? colors.primarySoft
                        : colors.surface,
                  },
                ]}
              >
                <Text style={[styles.groupName, { color: colors.text }]}>
                  {group.name}
                </Text>
                <Text
                  style={[styles.groupMeta, { color: colors.textSecondary }]}
                >
                  {group.memberCount} thành viên
                </Text>
              </Pressable>
            ))}
          </ScrollView>
          <View style={styles.roomHeader}>
            <Text style={[styles.roomTitle, { color: colors.text }]}>
              {selectedGroup?.name || 'Chọn một nhóm'}
            </Text>
            <Text style={[styles.roomMeta, { color: colors.textSecondary }]}>
              Tin nhắn nhóm
            </Text>
          </View>
          {isMessagesLoading ? (
            <ActivityIndicator color={colors.primary} style={styles.loader} />
          ) : (
            <>
              <ScrollView
                contentContainerStyle={styles.messageList}
                keyboardShouldPersistTaps="handled"
                maintainVisibleContentPosition={{ minIndexForVisible: 0 }}
              >
                {messages.length === 0 ? (
                  <Empty colors={colors} />
                ) : (
                  messages.map((message, index) => {
                    const previous = messages[index - 1];
                    const next = messages[index + 1];
                    const groupedWithPrevious = previous
                      ? areMessagesGrouped(
                          previous.user.id === message.user.id,
                          previous.createdAt,
                          message.createdAt,
                        )
                      : false;
                    const groupedWithNext = next
                      ? areMessagesGrouped(
                          message.user.id === next.user.id,
                          message.createdAt,
                          next.createdAt,
                        )
                      : false;
                    return (
                      <MessageBubble
                        key={message.id}
                        colors={colors}
                        message={message}
                        own={message.user.id === currentUserId}
                        groupedWithPrevious={groupedWithPrevious}
                        groupedWithNext={groupedWithNext}
                        onReport={reportMessage}
                      />
                    );
                  })
                )}
              </ScrollView>
              <View
                style={[styles.composer, { backgroundColor: colors.surface }]}
              >
                <TextInput
                  accessibilityLabel="Nội dung tin nhắn nhóm"
                  accessibilityHint="Nhập tin nhắn để gửi vào nhóm"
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
                  accessibilityLabel="Gửi tin nhắn nhóm"
                  accessibilityRole="button"
                  accessibilityState={{ disabled: !draft.trim() || isSending }}
                  disabled={!draft.trim() || isSending}
                  accessibilityHint="Gửi tin nhắn vào nhóm"
                  onPress={send}
                  style={[
                    styles.sendButton,
                    { backgroundColor: colors.primary },
                    (!draft.trim() || isSending) && styles.disabled,
                  ]}
                >
                  <Text style={[styles.sendText, { color: colors.onPrimary }]}>
                    Gửi
                  </Text>
                </Pressable>
              </View>
            </>
          )}
        </>
      )}
    </View>
  );
}

function MessageBubble({
  colors,
  message,
  own,
  groupedWithPrevious,
  groupedWithNext,
  onReport,
}: {
  colors: MediCareColors;
  message: GroupChatMessage;
  own: boolean;
  groupedWithPrevious: boolean;
  groupedWithNext: boolean;
  onReport: (message: GroupChatMessage) => void;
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
          {message.user.name}
        </Text>
      ) : null}
      <Text
        accessibilityLabel={`${
          own ? 'Bạn' : message.user.name
        }, ${formatMessageTime(message.createdAt)}: ${message.text}`}
        style={[
          styles.messageText,
          { color: own ? colors.onPrimary : colors.text },
        ]}
      >
        {message.text}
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
      {!own ? (
        <Pressable
          accessibilityLabel={`Báo cáo tin nhắn của ${message.user.name}`}
          accessibilityRole="button"
          hitSlop={{ top: 2, bottom: 2, left: 2, right: 2 }}
          onPress={() => onReport(message)}
          style={styles.reportButton}
        >
          <Text style={[styles.reportText, { color: colors.textSecondary }]}>
            Báo cáo
          </Text>
        </Pressable>
      ) : null}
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
        Gửi tin nhắn đầu tiên cho cộng đồng này.
      </Text>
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
      })} · ${date.toLocaleDateString('vi-VN')}`;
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
  headerBody: { flex: 1, minWidth: 0 },
  title: typography.headline,
  subtitle: typography.bodySmall,
  connection: typography.bodySmall,
  errorRow: {
    paddingHorizontal: spacing.lg,
    paddingBottom: spacing.sm,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  error: { ...typography.bodySmall, flex: 1 },
  retryButton: { minHeight: 44, justifyContent: 'center' },
  retryText: typography.label,
  loader: { marginVertical: spacing.xl },
  groupRow: {
    gap: spacing.sm,
    paddingHorizontal: spacing.lg,
    paddingBottom: spacing.md,
  },
  groupChip: {
    minWidth: 190,
    maxWidth: 280,
    minHeight: 64,
    borderRadius: radius.md,
    padding: spacing.md,
    justifyContent: 'center',
    gap: spacing.xs,
  },
  groupName: { ...typography.label, minWidth: 0, flexShrink: 1 },
  groupMeta: { ...typography.bodySmall, minWidth: 0, flexShrink: 1 },
  roomHeader: {
    paddingHorizontal: spacing.lg,
    paddingBottom: spacing.sm,
    gap: spacing.xs,
  },
  roomTitle: { ...typography.title, minWidth: 0 },
  roomMeta: typography.bodySmall,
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
  timestamp: {
    ...typography.bodySmall,
    fontSize: 12,
    alignSelf: 'flex-end',
  },
  reportButton: {
    minHeight: 44,
    justifyContent: 'center',
    alignSelf: 'flex-start',
  },
  reportText: typography.bodySmall,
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
