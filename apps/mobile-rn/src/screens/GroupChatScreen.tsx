import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  AppState,
  FlatList,
  KeyboardAvoidingView,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  getGroupChatMessages,
  GroupChatSocket,
  reportGroupChatMessage,
  sendGroupChatMessage,
  type GroupChatMessage,
} from '../api/groupChat';
import {
  getCommunityGroupPreview,
  getMyCommunityGroups,
  type CommunityGroup,
} from '../api/community';
import { ApiError } from '../api/http';
import { Glyph } from '../ui/Glyph';
import {
  cardSurface,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { formatDisplayDate } from './localCalendarDate';

type ChatGroup = Pick<CommunityGroup, 'id' | 'name' | 'isFrozen'> &
  Partial<Pick<CommunityGroup, 'memberCount'>>;

export function GroupChatScreen({
  colors,
  accessToken,
  currentUserId,
  initialGroupId,
  onBack,
}: {
  colors: MediCareColors;
  accessToken: string;
  currentUserId?: number;
  initialGroupId?: number;
  onBack?: () => void;
}) {
  const [groups, setGroups] = useState<ChatGroup[]>([]);
  const [selectedId, setSelectedId] = useState<number>();
  const [groupPickerOpen, setGroupPickerOpen] = useState(false);
  const [nextPage, setNextPage] = useState<number | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const generation = useRef(0);
  const loadingPage = useRef(false);

  const loadGroups = useCallback(async () => {
    const request = ++generation.current;
    setLoading(true);
    setError(null);
    setGroupPickerOpen(false);
    setSelectedId(undefined);
    setNextPage(null);
    loadingPage.current = false;
    setLoadingMore(false);
    try {
      const page = await getMyCommunityGroups(accessToken);
      const joined: ChatGroup[] = page.content.filter(group => group.joined);
      let initialError = null;
      if (
        initialGroupId &&
        !joined.some(group => group.id === initialGroupId)
      ) {
        try {
          const preview = await getCommunityGroupPreview(
            accessToken,
            initialGroupId,
          );
          if (preview.joined) joined.unshift(preview);
          else initialError = 'Bạn chưa tham gia nhóm của thông báo này.';
        } catch {
          initialError = 'Không thể mở nhóm của thông báo này.';
        }
      }
      if (generation.current !== request) return;
      setGroups(joined);
      setNextPage(page.last ? null : 1);
      setSelectedId(initialError ? undefined : initialGroupId ?? joined[0]?.id);
      setGroupPickerOpen(Boolean(initialError));
      setError(initialError);
    } catch (cause) {
      if (generation.current !== request) return;
      setGroups([]);
      setError(errorMessage(cause, 'Không thể tải danh sách nhóm chat.'));
    } finally {
      if (generation.current === request) setLoading(false);
    }
  }, [accessToken, initialGroupId]);

  useEffect(() => {
    loadGroups();
    return () => {
      generation.current += 1;
    };
  }, [loadGroups]);

  async function loadMoreGroups() {
    if (nextPage === null || loadingPage.current) return;
    const request = generation.current;
    loadingPage.current = true;
    setLoadingMore(true);
    setError(null);
    try {
      const page = await getMyCommunityGroups(accessToken, nextPage);
      if (generation.current !== request) return;
      setGroups(current => {
        const known = new Set(current.map(group => group.id));
        return [
          ...current,
          ...page.content.filter(group => group.joined && !known.has(group.id)),
        ];
      });
      setNextPage(page.last ? null : nextPage + 1);
    } catch (cause) {
      if (generation.current === request)
        setError(errorMessage(cause, 'Không thể tải thêm nhóm.'));
    } finally {
      if (generation.current === request) {
        loadingPage.current = false;
        setLoadingMore(false);
      }
    }
  }

  const selected = groups.find(group => group.id === selectedId);
  return (
    <View style={[styles.container, { backgroundColor: colors.background }]}>
      <View style={styles.header}>
        {onBack ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Quay lại"
            onPress={onBack}
            style={styles.backButton}
          >
            <Glyph name="arrowLeft" color={colors.text} size={22} />
          </Pressable>
        ) : null}
        <Text
          accessibilityRole="header"
          style={[styles.title, { color: colors.text }]}
        >
          Tin nhắn nhóm
        </Text>
      </View>
      {error ? (
        <ChatFeedback
          colors={colors}
          message={error}
          onRetry={groups.length ? undefined : loadGroups}
        />
      ) : null}
      {loading ? (
        <ActivityIndicator
          accessibilityLabel="Đang tải danh sách nhóm"
          color={colors.primary}
          style={styles.loader}
        />
      ) : (
        <>
          {groupPickerOpen && (groups.length > 0 || nextPage !== null) ? (
            <View>
              <ScrollView
                keyboardShouldPersistTaps="handled"
                horizontal
                contentContainerStyle={styles.groupRow}
                showsHorizontalScrollIndicator={false}
              >
                {groups.map(group => (
                  <Pressable
                    key={group.id}
                    accessibilityLabel={'Chọn nhóm chat ' + group.name}
                    accessibilityRole="button"
                    accessibilityState={{ selected: selectedId === group.id }}
                    onPress={() => {
                      setError(null);
                      setSelectedId(group.id);
                      setGroupPickerOpen(false);
                    }}
                    style={[
                      styles.groupChip,
                      {
                        backgroundColor:
                          selectedId === group.id
                            ? colors.primarySoft
                            : colors.surface,
                      },
                    ]}
                  >
                    <Text style={[styles.groupName, { color: colors.text }]}>
                      {group.name}
                    </Text>
                  </Pressable>
                ))}
                {nextPage !== null ? (
                  <Pressable
                    accessibilityRole="button"
                    accessibilityLabel="Tải thêm nhóm chat"
                    disabled={loadingMore}
                    accessibilityState={{
                      busy: loadingMore,
                      disabled: loadingMore,
                    }}
                    onPress={loadMoreGroups}
                    style={styles.retryButton}
                  >
                    <Text style={[styles.retryText, { color: colors.primary }]}>
                      {loadingMore ? 'Đang tải…' : 'Tải thêm nhóm'}
                    </Text>
                  </Pressable>
                ) : null}
              </ScrollView>
            </View>
          ) : null}
          {selected ? (
            <GroupChatRoom
              key={selected.id}
              colors={colors}
              group={selected}
              accessToken={accessToken}
              currentUserId={currentUserId}
              canChangeGroup={groups.length > 1 || nextPage !== null}
              groupPickerOpen={groupPickerOpen}
              onToggleGroupPicker={() => setGroupPickerOpen(open => !open)}
            />
          ) : (
            <Text
              style={[
                styles.emptyText,
                styles.empty,
                { color: colors.textSecondary },
              ]}
            >
              {groups.length
                ? 'Chọn một nhóm để xem tin nhắn.'
                : 'Bạn chưa tham gia nhóm chat nào.'}
            </Text>
          )}
        </>
      )}
    </View>
  );
}

function GroupChatRoom({
  group,
  colors,
  accessToken,
  currentUserId,
  canChangeGroup,
  groupPickerOpen,
  onToggleGroupPicker,
}: {
  group: ChatGroup;
  colors: MediCareColors;
  accessToken: string;
  currentUserId?: number;
  canChangeGroup: boolean;
  groupPickerOpen: boolean;
  onToggleGroupPicker: () => void;
}) {
  const roomRef = useRef<React.ComponentRef<typeof View>>(null);
  const [keyboardOffset, setKeyboardOffset] = useState(0);
  const [messages, setMessages] = useState<GroupChatMessage[]>([]);
  const [loading, setLoading] = useState(true);
  const [ready, setReady] = useState(false);
  const [connection, setConnection] = useState<
    'connecting' | 'live' | 'offline'
  >('connecting');
  const [nextPage, setNextPage] = useState<number | null>(null);
  const [loadingHistory, setLoadingHistory] = useState(false);
  const [historyError, setHistoryError] = useState<string | null>(null);
  const [syncError, setSyncError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [draft, setDraft] = useState('');
  const [sending, setSending] = useState(false);
  const [reportingId, setReportingId] = useState<number | null>(null);
  const [reconnectVersion, setReconnectVersion] = useState(0);
  const lifetime = useRef(0);
  const historyGeneration = useRef(0);
  const refreshing = useRef(false);
  const historyInFlight = useRef(false);
  const sendInFlight = useRef(false);
  const reportInFlight = useRef(false);
  const latestMessages = useRef(messages);
  latestMessages.current = messages;
  const groupId = group.id;

  const refreshLatest = useCallback(
    async (generation: number, resetHistory = false) => {
      if (refreshing.current || lifetime.current !== generation) return;
      refreshing.current = true;
      setSyncError(null);
      historyGeneration.current += 1;
      historyInFlight.current = false;
      setLoadingHistory(false);
      setHistoryError(null);
      const previouslyLoaded = new Set(
        latestMessages.current.map(item => item.id),
      );
      try {
        const page = await getGroupChatMessages(accessToken, groupId);
        if (generation !== lifetime.current) return;
        setMessages(current => {
          const ids = new Set(page.content.map(item => item.id));
          // If the latest page has no overlap, reload the window and let pagination reopen older history.
          const receivedDuringLoad = current.filter(
            item => !previouslyLoaded.has(item.id),
          );
          const hasOverlap = Array.from(previouslyLoaded).some(id =>
            ids.has(id),
          );
          const oldest = page.content.at(-1);
          const olderHistory =
            !resetHistory && !page.last && hasOverlap && oldest
              ? current.filter(item => compareNewestFirst(item, oldest) > 0)
              : [];
          return mergeMessages(
            [...olderHistory, ...receivedDuringLoad],
            page.content,
          );
        });
        setNextPage(page.last ? null : 1);
        setReady(true);
      } catch (cause) {
        if (generation !== lifetime.current) return;
        if (
          cause instanceof ApiError &&
          [401, 403, 404].includes(cause.status)
        ) {
          setMessages([]);
          setNextPage(null);
          setReady(false);
        }
        setSyncError(errorMessage(cause, 'Không thể tải tin nhắn mới nhất.'));
      } finally {
        if (generation === lifetime.current) {
          refreshing.current = false;
          setLoading(false);
        }
      }
    },
    [accessToken, groupId],
  );

  useEffect(() => {
    const generation = ++lifetime.current;
    refreshing.current = false;
    historyInFlight.current = false;
    sendInFlight.current = false;
    reportInFlight.current = false;
    setSending(false);
    setReportingId(null);
    let socket: GroupChatSocket | undefined;
    let reconnectTimer: ReturnType<typeof setTimeout> | undefined;
    let connectDeadline: ReturnType<typeof setTimeout> | undefined;
    let attempts = 0;

    function connect() {
      if (generation !== lifetime.current) return;
      setConnection('connecting');
      socket?.disconnect();
      const current = new GroupChatSocket();
      socket = current;
      function reconnect() {
        if (generation !== lifetime.current || socket !== current) return;
        clearTimeout(connectDeadline);
        current.disconnect();
        socket = undefined;
        setConnection('offline');
        if (attempts < 5) {
          reconnectTimer = setTimeout(connect, 1000 * 2 ** attempts);
          attempts += 1;
        }
      }
      connectDeadline = setTimeout(reconnect, 8000);
      try {
        current.connect(accessToken, groupId, {
          onConnected: () => {
            if (generation !== lifetime.current || socket !== current) return;
            clearTimeout(connectDeadline);
            attempts = 0;
            setConnection('live');
            // The HTTP history fills gaps while the socket was disconnected.
            refreshLatest(generation);
          },
          onDisconnected: reconnect,
          onMessage: message => {
            if (generation !== lifetime.current || socket !== current) return;
            setMessages(previous => mergeMessages(previous, [message]));
          },
          onError: message => {
            if (generation === lifetime.current && socket === current)
              setSyncError(message);
          },
        });
      } catch {
        reconnect();
      }
    }

    refreshLatest(generation);
    connect();
    const appState = AppState.addEventListener('change', state => {
      if (state !== 'active') return;
      clearTimeout(reconnectTimer);
      clearTimeout(connectDeadline);
      attempts = 0;
      connect();
    });
    return () => {
      lifetime.current += 1;
      historyGeneration.current += 1;
      clearTimeout(reconnectTimer);
      clearTimeout(connectDeadline);
      appState.remove();
      socket?.disconnect();
    };
  }, [accessToken, groupId, reconnectVersion, refreshLatest]);

  async function loadOlder() {
    if (nextPage === null || refreshing.current || historyInFlight.current)
      return;
    const request = ++historyGeneration.current;
    historyInFlight.current = true;
    setLoadingHistory(true);
    setHistoryError(null);
    try {
      const page = await getGroupChatMessages(accessToken, groupId, nextPage);
      if (request !== historyGeneration.current) return;
      setMessages(current => mergeMessages(current, page.content));
      setNextPage(page.last ? null : nextPage + 1);
    } catch (cause) {
      if (request === historyGeneration.current)
        setHistoryError(errorMessage(cause, 'Không thể tải tin nhắn cũ.'));
    } finally {
      if (request === historyGeneration.current) {
        historyInFlight.current = false;
        setLoadingHistory(false);
      }
    }
  }

  async function send() {
    const content = draft.trim();
    if (!content || !ready || group.isFrozen || sendInFlight.current) return;
    const generation = lifetime.current;
    sendInFlight.current = true;
    setSending(true);
    setActionError(null);
    setNotice(null);
    try {
      const saved = await sendGroupChatMessage(accessToken, groupId, content);
      if (generation !== lifetime.current) return;
      setMessages(current => mergeMessages(current, [saved]));
      setDraft(current => (current.trim() === content ? '' : current));
    } catch (cause) {
      if (generation === lifetime.current)
        setActionError(
          errorMessage(
            cause,
            'Chưa xác nhận được tin đã gửi. Bản nháp vẫn được giữ.',
          ),
        );
    } finally {
      if (generation === lifetime.current) {
        sendInFlight.current = false;
        setSending(false);
      }
    }
  }

  function reportMessage(message: GroupChatMessage) {
    const generation = lifetime.current;
    async function report(reason: string) {
      if (generation !== lifetime.current || reportInFlight.current) return;
      reportInFlight.current = true;
      setReportingId(message.id);
      setActionError(null);
      setNotice(null);
      try {
        await reportGroupChatMessage(accessToken, message.id, reason);
        if (generation === lifetime.current)
          setNotice('Đã gửi báo cáo tin nhắn.');
      } catch (cause) {
        if (generation === lifetime.current)
          setActionError(
            errorMessage(cause, 'Không thể gửi báo cáo tin nhắn.'),
          );
      } finally {
        if (generation === lifetime.current) {
          reportInFlight.current = false;
          setReportingId(null);
        }
      }
    }
    Alert.alert('Báo cáo tin nhắn', 'Chọn lý do báo cáo', [
      { text: 'Hủy', style: 'cancel' },
      {
        text: 'Spam hoặc quảng cáo',
        onPress: () => report('Spam hoặc quảng cáo'),
      },
      {
        text: 'Nội dung không phù hợp',
        onPress: () => report('Nội dung không phù hợp'),
      },
    ]);
  }

  const sendDisabled =
    !ready || Boolean(group.isFrozen) || !draft.trim() || sending;
  return (
    <View
      ref={roomRef}
      style={styles.container}
      onLayout={() =>
        roomRef.current?.measureInWindow((_x, y) => setKeyboardOffset(y))
      }
    >
      <KeyboardAvoidingView
        behavior="padding"
        keyboardVerticalOffset={keyboardOffset}
        style={styles.container}
      >
        <View style={styles.roomHeader}>
          <View style={styles.roomHeadingRow}>
            <Text
              accessibilityRole="header"
              style={[styles.roomTitle, { color: colors.text }]}
            >
              {group.name}
            </Text>
            {canChangeGroup ? (
              <Pressable
                accessibilityRole="button"
                accessibilityLabel="Đổi nhóm chat"
                accessibilityState={{ expanded: groupPickerOpen }}
                onPress={onToggleGroupPicker}
                style={styles.roomAction}
              >
                <Text style={[styles.retryText, { color: colors.primary }]}>
                  Đổi nhóm
                </Text>
                <Glyph name="chevronDown" color={colors.primary} size={16} />
              </Pressable>
            ) : null}
          </View>
          <View style={styles.roomMetaRow}>
            <Text
              accessibilityLiveRegion="polite"
              style={[
                styles.connection,
                {
                  color:
                    connection === 'live'
                      ? colors.success
                      : colors.textSecondary,
                },
              ]}
            >
              {connection === 'live'
                ? 'Đã kết nối'
                : connection === 'offline'
                ? 'Mất kết nối trực tiếp'
                : 'Đang kết nối…'}
            </Text>
            {ready ? (
              <Pressable
                accessibilityRole="button"
                accessibilityLabel="Làm mới tin nhắn nhóm"
                onPress={() => refreshLatest(lifetime.current, true)}
                style={styles.roomAction}
              >
                <Text style={[styles.retryText, { color: colors.primary }]}>
                  Làm mới
                </Text>
              </Pressable>
            ) : null}
            {connection === 'offline' ? (
              <Pressable
                accessibilityRole="button"
                accessibilityLabel="Kết nối lại chat nhóm"
                onPress={() => setReconnectVersion(version => version + 1)}
                style={styles.roomAction}
              >
                <Text style={[styles.retryText, { color: colors.primary }]}>
                  Kết nối lại
                </Text>
              </Pressable>
            ) : null}
          </View>
        </View>
        {syncError ? (
          <ChatFeedback
            colors={colors}
            message={syncError}
            onRetry={() => refreshLatest(lifetime.current)}
          />
        ) : null}
        {actionError ? (
          <ChatFeedback colors={colors} message={actionError} />
        ) : null}
        {notice ? (
          <Text
            accessibilityLiveRegion="polite"
            style={[
              styles.roomMeta,
              styles.feedback,
              { color: colors.success },
            ]}
          >
            {notice}
          </Text>
        ) : null}
        {loading ? (
          <ActivityIndicator
            accessibilityLabel="Đang tải tin nhắn nhóm"
            color={colors.primary}
            style={styles.loader}
          />
        ) : !ready && messages.length === 0 ? (
          <View style={styles.container} />
        ) : (
          <FlatList
            inverted={messages.length > 0}
            data={messages}
            keyExtractor={message => String(message.id)}
            style={styles.container}
            contentContainerStyle={styles.messageList}
            keyboardShouldPersistTaps="handled"
            maintainVisibleContentPosition={visibleMessagePosition}
            ListEmptyComponent={<Empty colors={colors} />}
            ListFooterComponent={
              nextPage !== null ? (
                <View style={styles.history}>
                  {historyError ? (
                    <Text
                      accessibilityRole="alert"
                      style={[styles.roomMeta, { color: colors.error }]}
                    >
                      {historyError}
                    </Text>
                  ) : null}
                  <Pressable
                    accessibilityRole="button"
                    accessibilityLabel="Tải tin nhắn nhóm cũ hơn"
                    accessibilityState={{ disabled: loadingHistory }}
                    onPress={loadOlder}
                    disabled={loadingHistory}
                    style={styles.retryButton}
                  >
                    <Text style={[styles.retryText, { color: colors.primary }]}>
                      {loadingHistory
                        ? 'Đang tải…'
                        : historyError
                        ? 'Thử tải lại tin cũ'
                        : 'Tải tin cũ hơn'}
                    </Text>
                  </Pressable>
                </View>
              ) : undefined
            }
            renderItem={({ item, index }) => (
              <MessageBubble
                colors={colors}
                message={item}
                own={item.user.id === currentUserId}
                groupedWithPrevious={sameMessageGroup(
                  messages[index + 1],
                  item,
                )}
                groupedWithNext={sameMessageGroup(item, messages[index - 1])}
                reportDisabled={reportingId !== null}
                onReport={reportMessage}
              />
            )}
          />
        )}
        {group.isFrozen ? (
          <Text
            style={[
              styles.roomMeta,
              styles.feedback,
              { color: colors.textSecondary },
            ]}
          >
            Nhóm đang tạm khóa. Bạn vẫn có thể xem tin nhắn.
          </Text>
        ) : (
          <View style={[styles.composer, { backgroundColor: colors.surface }]}>
            <TextInput
              accessibilityLabel="Nội dung tin nhắn nhóm"
              maxLength={2000}
              multiline
              editable={!sending}
              onChangeText={setDraft}
              placeholder="Nhập tin nhắn…"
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
              accessibilityState={{ disabled: sendDisabled, busy: sending }}
              disabled={sendDisabled}
              onPress={send}
              style={[
                styles.sendButton,
                { backgroundColor: colors.primary },
                sendDisabled && styles.disabled,
              ]}
            >
              <Text style={[styles.sendText, { color: colors.onPrimary }]}>
                {sending ? 'Đang gửi…' : 'Gửi'}
              </Text>
            </Pressable>
          </View>
        )}
      </KeyboardAvoidingView>
    </View>
  );
}

const visibleMessagePosition = {
  minIndexForVisible: 0,
  autoscrollToTopThreshold: 48,
};

function errorMessage(cause: unknown, fallback: string) {
  return cause instanceof ApiError ? cause.message : fallback;
}

function mergeMessages(
  current: GroupChatMessage[],
  incoming: GroupChatMessage[],
) {
  const byId = new Map(current.map(message => [message.id, message]));
  incoming.forEach(message => byId.set(message.id, message));
  return [...byId.values()].sort(compareNewestFirst);
}

function compareNewestFirst(a: GroupChatMessage, b: GroupChatMessage) {
  return Date.parse(b.createdAt) - Date.parse(a.createdAt) || b.id - a.id;
}

function sameMessageGroup(
  earlier?: GroupChatMessage,
  later?: GroupChatMessage,
) {
  return Boolean(
    earlier &&
      later &&
      areMessagesGrouped(
        earlier.user.id === later.user.id,
        earlier.createdAt,
        later.createdAt,
      ),
  );
}

function ChatFeedback({
  colors,
  message,
  onRetry,
}: {
  colors: MediCareColors;
  message: string;
  onRetry?: () => void;
}) {
  return (
    <View style={styles.errorRow}>
      <Text
        accessibilityRole="alert"
        style={[styles.error, { color: colors.error }]}
      >
        {message}
      </Text>
      {onRetry ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Thử tải lại"
          onPress={onRetry}
          style={styles.retryButton}
        >
          <Text style={[styles.retryText, { color: colors.primary }]}>
            Thử lại
          </Text>
        </Pressable>
      ) : null}
    </View>
  );
}

function MessageBubble({
  colors,
  message,
  own,
  groupedWithPrevious,
  groupedWithNext,
  reportDisabled,
  onReport,
}: {
  colors: MediCareColors;
  message: GroupChatMessage;
  own: boolean;
  groupedWithPrevious: boolean;
  groupedWithNext: boolean;
  reportDisabled: boolean;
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
          accessibilityState={{ disabled: reportDisabled }}
          disabled={reportDisabled}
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
    <View style={[styles.empty, cardSurface(colors)]}>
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
      })} · ${formatDisplayDate(date)}`;
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  header: {
    minHeight: 52,
    paddingHorizontal: spacing.lg,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  title: typography.title,
  backButton: {
    minWidth: 48,
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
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
    paddingBottom: spacing.xs,
  },
  groupChip: {
    minWidth: 160,
    maxWidth: 280,
    minHeight: 48,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
    justifyContent: 'center',
  },
  groupName: { ...typography.label, minWidth: 0, flexShrink: 1 },
  roomHeader: {
    paddingHorizontal: spacing.lg,
    paddingBottom: spacing.xs,
    gap: spacing.xxs,
  },
  roomHeadingRow: {
    flexDirection: 'row',
    alignItems: 'center',
    flexWrap: 'wrap',
    gap: spacing.xs,
  },
  roomTitle: { ...typography.section, flex: 1, minWidth: 0 },
  roomMetaRow: {
    flexDirection: 'row',
    alignItems: 'center',
    flexWrap: 'wrap',
    gap: spacing.xxs,
  },
  roomAction: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xxs,
    paddingHorizontal: spacing.xs,
  },
  roomMeta: typography.bodySmall,
  feedback: { paddingHorizontal: spacing.lg, paddingBottom: spacing.xs },
  history: { alignItems: 'center', paddingVertical: spacing.xs },
  messageList: {
    padding: spacing.lg,
    flexGrow: 1,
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
