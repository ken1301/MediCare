import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  FlatList,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import {
  getNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  type NotificationItem,
} from '../api/notifications';
import { ApiError } from '../api/http';
import { Glyph } from '../ui/Glyph';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { formatDisplayDateTime } from './localCalendarDate';

export function NotificationScreen({
  colors,
  accessToken,
  onBack,
  onOpenReference,
}: {
  colors: MediCareColors;
  accessToken: string;
  onBack: () => void;
  onOpenReference?: (item: NotificationItem) => void;
}) {
  const [items, setItems] = useState<NotificationItem[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [isMarkingAll, setMarkingAll] = useState(false);
  const [isLoadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const generation = useRef(0);
  const nextPage = useRef(1);
  const hasMore = useRef(false);
  const initialLoadInFlight = useRef(false);
  const loadMoreInFlight = useRef(false);

  const load = useCallback(async () => {
    const requestGeneration = ++generation.current;
    initialLoadInFlight.current = true;
    loadMoreInFlight.current = false;
    hasMore.current = false;
    nextPage.current = 1;
    setLoading(true);
    setLoadingMore(false);
    setError(null);
    try {
      const page = await getNotifications(accessToken, 0);
      if (requestGeneration !== generation.current) return;
      setItems(page.content);
      hasMore.current = !page.last && page.content.length > 0;
    } catch (requestError) {
      if (requestGeneration !== generation.current) return;
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải thông báo.',
      );
    } finally {
      if (requestGeneration === generation.current) {
        initialLoadInFlight.current = false;
        setLoading(false);
      }
    }
  }, [accessToken]);

  const loadMore = useCallback(async () => {
    if (
      initialLoadInFlight.current ||
      loadMoreInFlight.current ||
      !hasMore.current
    ) {
      return;
    }
    const requestGeneration = generation.current;
    const pageNumber = nextPage.current;
    loadMoreInFlight.current = true;
    setLoadingMore(true);
    try {
      const page = await getNotifications(accessToken, pageNumber);
      if (requestGeneration !== generation.current) return;
      setItems(current => {
        const knownIds = new Set(current.map(item => item.id));
        return [
          ...current,
          ...page.content.filter(item => !knownIds.has(item.id)),
        ];
      });
      nextPage.current = pageNumber + 1;
      hasMore.current = !page.last && page.content.length > 0;
      setError(null);
    } catch (requestError) {
      if (requestGeneration !== generation.current) return;
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải thêm thông báo.',
      );
    } finally {
      if (requestGeneration === generation.current) {
        loadMoreInFlight.current = false;
        setLoadingMore(false);
      }
    }
  }, [accessToken]);

  useEffect(() => {
    load();
    return () => {
      generation.current += 1;
    };
  }, [load]);

  async function markAllRead() {
    setMarkingAll(true);
    try {
      await markAllNotificationsRead(accessToken);
      setItems(current => current.map(item => ({ ...item, isRead: true })));
    } catch {
      setError('Không thể đánh dấu tất cả là đã đọc.');
    } finally {
      setMarkingAll(false);
    }
  }

  async function markRead(item: NotificationItem) {
    if (item.isRead) {
      onOpenReference?.(item);
      return;
    }
    setItems(current =>
      current.map(candidate =>
        candidate.id === item.id ? { ...candidate, isRead: true } : candidate,
      ),
    );
    try {
      await markNotificationRead(accessToken, item.id);
      onOpenReference?.(item);
    } catch {
      setItems(current =>
        current.map(candidate =>
          candidate.id === item.id
            ? { ...candidate, isRead: false }
            : candidate,
        ),
      );
      setError('Không thể đánh dấu thông báo.');
    }
  }

  return (
    <View style={[styles.root, { backgroundColor: colors.background }]}>
      <View style={styles.header}>
        <Pressable
          accessibilityLabel="Quay lại"
          accessibilityRole="button"
          onPress={onBack}
          style={styles.backButton}
        >
          <Glyph name="arrowLeft" color={colors.text} size={22} />
        </Pressable>
        <Text
          accessibilityRole="header"
          style={[styles.title, { color: colors.primaryStrong }]}
        >
          Trung tâm thông báo
        </Text>
        <Pressable
          accessibilityLabel="Làm mới thông báo"
          accessibilityRole="button"
          disabled={isLoading || isMarkingAll}
          onPress={load}
          style={({ pressed }) => [
            styles.headerAction,
            pressed && styles.pressed,
            (isLoading || isMarkingAll) && styles.disabled,
          ]}
        >
          <Text style={[styles.refreshText, { color: colors.primary }]}>↻</Text>
        </Pressable>
      </View>

      {items.some(item => !item.isRead) ? (
        <Pressable
          accessibilityLabel="Đánh dấu tất cả đã đọc"
          accessibilityRole="button"
          accessibilityState={{ disabled: isMarkingAll }}
          disabled={isMarkingAll}
          onPress={markAllRead}
          style={({ pressed }) => [
            styles.markAllButton,
            pressed && styles.pressed,
            isMarkingAll && styles.disabled,
          ]}
        >
          <Text style={[styles.markAll, { color: colors.primary }]}>
            {isMarkingAll ? '...' : 'Đọc hết'}
          </Text>
        </Pressable>
      ) : null}

      {error ? (
        <Text
          accessibilityRole="alert"
          style={[styles.error, { color: colors.error }]}
        >
          {error}
        </Text>
      ) : null}
      {isLoading ? (
        <ActivityIndicator
          accessibilityLabel="Đang tải thông báo"
          color={colors.primary}
          style={styles.loader}
        />
      ) : (
        <FlatList
          data={items}
          keyExtractor={item => String(item.id)}
          contentContainerStyle={items.length ? styles.list : styles.emptyList}
          onRefresh={load}
          refreshing={isLoading}
          onEndReached={loadMore}
          onEndReachedThreshold={0.4}
          ListFooterComponent={
            isLoadingMore ? (
              <ActivityIndicator
                accessibilityLabel="Đang tải thêm thông báo"
                color={colors.primary}
                style={styles.loader}
              />
            ) : undefined
          }
          renderItem={({ item }) => (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={`${item.title}. ${item.message}`}
              accessibilityHint={
                item.isRead
                  ? 'Đã đọc. Mở nội dung liên quan'
                  : 'Chưa đọc. Đánh dấu đã đọc và mở nội dung liên quan'
              }
              onPress={() => markRead(item)}
              style={({ pressed }) => [
                styles.card,
                {
                  backgroundColor: colors.surface,
                  borderBottomColor: colors.surfaceMuted,
                },
                !item.isRead && {
                  borderLeftColor: colors.primary,
                  borderLeftWidth: 4,
                },
                pressed && styles.pressed,
              ]}
            >
              <View
                accessible={false}
                style={[styles.icon, { backgroundColor: colors.primarySoft }]}
              >
                <Glyph name="bell" color={colors.primary} size={22} />
              </View>
              <View style={styles.cardBody}>
                <Text style={[styles.cardTitle, { color: colors.text }]}>
                  {item.title}
                </Text>
                <Text style={[styles.message, { color: colors.textSecondary }]}>
                  {item.message}
                </Text>
                <Text style={[styles.time, { color: colors.textMuted }]}>
                  {formatTime(item.createdAt)}
                </Text>
              </View>
              {!item.isRead ? (
                <View
                  accessible={false}
                  style={[styles.dot, { backgroundColor: colors.primary }]}
                />
              ) : null}
            </Pressable>
          )}
          ListEmptyComponent={
            <View style={styles.empty}>
              <Glyph name="bell" color={colors.outline} size={80} />
              <Text style={[styles.emptyTitle, { color: colors.textMuted }]}>
                Không có thông báo nào
              </Text>
              <Text style={[styles.emptyText, { color: colors.outline }]}>
                MediCare sẽ cập nhật tại đây khi có lịch hẹn, lời mời gia đình
                hoặc nhắc nhở mới.
              </Text>
            </View>
          }
        />
      )}
    </View>
  );
}

function formatTime(value: string) {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : formatDisplayDateTime(date);
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    minHeight: 72,
    paddingHorizontal: spacing.sm,
    gap: spacing.xs,
  },
  backButton: {
    width: 48,
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  title: {
    ...typography.title,
    flex: 1,
    minWidth: 0,
    flexShrink: 1,
    fontSize: 18,
  },
  headerAction: {
    width: 48,
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  refreshText: { fontSize: 26, lineHeight: 32, fontWeight: '500' },
  markAllButton: {
    alignSelf: 'flex-end',
    minHeight: 48,
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  markAll: typography.label,
  error: {
    ...typography.bodySmall,
    marginHorizontal: spacing.md,
    marginVertical: spacing.sm,
  },
  loader: { marginTop: spacing.xxl },
  list: { paddingBottom: spacing.xxl },
  emptyList: { flexGrow: 1, alignItems: 'center', justifyContent: 'center' },
  card: {
    minHeight: 94,
    flexDirection: 'row',
    alignItems: 'flex-start',
    padding: spacing.md,
    gap: spacing.md,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  icon: {
    width: 48,
    height: 48,
    flexShrink: 0,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  cardBody: { flex: 1, minWidth: 0 },
  cardTitle: typography.label,
  message: { ...typography.bodySmall, marginTop: 2 },
  time: { ...typography.overline, marginTop: spacing.xs },
  dot: {
    width: 9,
    height: 9,
    borderRadius: radius.pill,
    flexShrink: 0,
    marginTop: spacing.xs,
  },
  empty: {
    maxWidth: 340,
    alignItems: 'center',
    paddingHorizontal: spacing.lg,
  },
  emptyTitle: {
    ...typography.title,
    fontSize: 18,
    marginTop: spacing.md,
    textAlign: 'center',
  },
  emptyText: {
    ...typography.bodySmall,
    marginTop: spacing.xs,
    textAlign: 'center',
  },
  disabled: { opacity: 0.5 },
  pressed: { opacity: 0.78 },
});
