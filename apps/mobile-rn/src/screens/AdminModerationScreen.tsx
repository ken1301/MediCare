import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
  type StyleProp,
  type TextStyle,
} from 'react-native';
import {
  deleteReportedContent,
  dismissAdminReport,
  getAdminReports,
  type AdminReport,
  type ReportStatus,
} from '../api/adminModeration';
import { ApiError } from '../api/http';
import { Glyph } from '../ui/Glyph';
import { formatDisplayDateTime } from './localCalendarDate';
import { formatRelativeTime } from '../ui/relativeTime';
import { cardSurface, domainColors } from '../theme/tokens';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

const reportTabs: { status: ReportStatus; label: string }[] = [
  { status: 'PENDING', label: 'Chờ xử lý' },
  { status: 'RESOLVED', label: 'Đã xử lý' },
  { status: 'DISMISSED', label: 'Đã bỏ qua' },
];

export function AdminModerationScreen({
  colors,
  accessToken,
}: {
  colors: MediCareColors;
  accessToken: string;
  /** Kept for callers; the admin tab bar handles leaving this screen. */
  onBack?: () => void;
}) {
  const [reports, setReports] = useState<AdminReport[]>([]);
  const [status, setStatus] = useState<ReportStatus>('PENDING');
  const [totalCount, setTotalCount] = useState<number | null>(null);
  const [pageNumber, setPageNumber] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [isLoading, setLoading] = useState(true);
  const [isLoadingMore, setLoadingMore] = useState(false);
  const [busyReportId, setBusyReportId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const requestGeneration = useRef(0);
  const statusLabel =
    reportTabs.find(tab => tab.status === status)?.label ?? '';

  const load = useCallback(async () => {
    const generation = ++requestGeneration.current;
    setLoading(true);
    setLoadingMore(false);
    setError(null);
    try {
      const page = await getAdminReports(accessToken, status, 0, 30);
      if (generation !== requestGeneration.current) return;
      setReports(page.content);
      setTotalCount(page.totalElements);
      setPageNumber(page.page);
      setHasMore(!page.last);
    } catch (requestError) {
      if (generation !== requestGeneration.current) return;
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải danh sách báo cáo.',
      );
    } finally {
      if (generation === requestGeneration.current) setLoading(false);
    }
  }, [accessToken, status]);

  useEffect(() => {
    load();
    return () => {
      requestGeneration.current += 1;
    };
  }, [load]);

  function selectStatus(next: ReportStatus) {
    if (status === next || busyReportId !== null) return;
    requestGeneration.current += 1;
    setStatus(next);
    setReports([]);
    setTotalCount(null);
    setHasMore(false);
    setLoading(true);
  }

  async function dismiss(report: AdminReport) {
    setBusyReportId(report.id);
    setError(null);
    try {
      await dismissAdminReport(accessToken, report.id);
      setReports(current => current.filter(item => item.id !== report.id));
      setTotalCount(current =>
        current === null ? null : Math.max(0, current - 1),
      );
      setPageNumber(0);
      setHasMore(false);
      await load();
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể bỏ qua báo cáo.',
      );
    } finally {
      setBusyReportId(null);
    }
  }

  async function removeContent(report: AdminReport) {
    setBusyReportId(report.id);
    setError(null);
    try {
      await deleteReportedContent(accessToken, report);
      setReports(current => current.filter(item => item.id !== report.id));
      setTotalCount(current =>
        current === null ? null : Math.max(0, current - 1),
      );
      setPageNumber(0);
      setHasMore(false);
      await load();
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể gỡ nội dung vi phạm.',
      );
    } finally {
      setBusyReportId(null);
    }
  }

  const loadMore = useCallback(async () => {
    if (isLoading || isLoadingMore || !hasMore || busyReportId !== null) return;

    setLoadingMore(true);
    setError(null);
    const generation = requestGeneration.current;
    try {
      const nextPage = await getAdminReports(
        accessToken,
        status,
        pageNumber + 1,
        30,
      );
      if (generation !== requestGeneration.current) return;
      setReports(current => {
        const existingIds = new Set(current.map(report => report.id));
        return [
          ...current,
          ...nextPage.content.filter(report => !existingIds.has(report.id)),
        ];
      });
      setTotalCount(nextPage.totalElements);
      setPageNumber(nextPage.page);
      setHasMore(!nextPage.last);
    } catch (requestError) {
      if (generation !== requestGeneration.current) return;
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải thêm báo cáo.',
      );
    } finally {
      if (generation === requestGeneration.current) setLoadingMore(false);
    }
  }, [
    accessToken,
    busyReportId,
    hasMore,
    isLoading,
    isLoadingMore,
    pageNumber,
    status,
  ]);

  return (
    <ScrollView
      contentContainerStyle={styles.content}
      style={{ backgroundColor: colors.background }}
    >
      <View style={styles.tabs}>
        {reportTabs.map(tab => {
          const selected = status === tab.status;
          const count =
            selected && !isLoading && totalCount !== null
              ? ` · ${totalCount > 99 ? '99+' : totalCount}`
              : '';
          return (
            <Pressable
              key={tab.status}
              accessibilityRole="tab"
              accessibilityLabel={tab.label}
              accessibilityState={{
                selected,
                disabled: busyReportId !== null,
              }}
              disabled={busyReportId !== null}
              onPress={() => selectStatus(tab.status)}
              style={({ pressed }) => [
                styles.tab,
                {
                  borderColor: selected ? colors.primary : colors.border,
                  backgroundColor: selected ? colors.primary : colors.surface,
                },
                pressed && styles.pressed,
              ]}
            >
              <Text
                style={[
                  styles.tabLabel,
                  { color: selected ? colors.onPrimary : colors.text },
                ]}
              >
                {tab.label}
                {count}
              </Text>
            </Pressable>
          );
        })}
      </View>
      <View style={styles.headerRow}>
        <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
          Nội dung cộng đồng bị báo cáo. Gỡ khi vi phạm, bỏ qua khi không.
        </Text>
        <Pressable
          accessibilityLabel="Làm mới báo cáo"
          accessibilityRole="button"
          accessibilityState={{
            disabled: isLoading || isLoadingMore || busyReportId !== null,
          }}
          disabled={isLoading || isLoadingMore || busyReportId !== null}
          onPress={load}
          style={({ pressed }) => [
            styles.refreshButton,
            { borderColor: colors.outline },
            pressed && styles.pressed,
            isLoading && styles.disabled,
          ]}
        >
          {isLoading ? (
            <ActivityIndicator color={colors.primary} size="small" />
          ) : (
            <Text style={[styles.refreshText, { color: colors.primary }]}>
              ↻
            </Text>
          )}
        </Pressable>
      </View>
      {error && reports.length > 0 ? (
        <Text
          accessibilityRole="alert"
          style={[styles.feedback, { color: colors.error }]}
        >
          {error}
        </Text>
      ) : null}
      {isLoading ? (
        <ActivityIndicator color={colors.primary} style={styles.loader} />
      ) : reports.length === 0 ? (
        <View style={[styles.empty, cardSurface(colors)]}>
          <View
            style={[
              styles.emptyIcon,
              {
                backgroundColor: error
                  ? domainColors.danger.surface
                  : colors.primarySoft,
              },
            ]}
          >
            <Glyph
              name={error ? 'flag' : 'check'}
              color={error ? colors.error : colors.primary}
              size={24}
            />
          </View>
          <Text style={[styles.emptyTitle, { color: colors.text }]}>
            {error
              ? 'Chưa tải được báo cáo'
              : `Không có báo cáo ${statusLabel.toLocaleLowerCase('vi-VN')}`}
          </Text>
          <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
            {error
              ? 'Kiểm tra kết nối rồi thử lại.'
              : status === 'PENDING'
              ? 'Danh sách sẽ cập nhật khi có báo cáo mới.'
              : 'Những báo cáo đã được xử lý sẽ xuất hiện tại đây.'}
          </Text>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Tải lại báo cáo"
            onPress={load}
            style={({ pressed }) => [
              styles.secondaryButton,
              { borderColor: colors.primary },
              pressed && styles.pressed,
            ]}
          >
            <Text
              style={[styles.secondaryButtonText, { color: colors.primary }]}
            >
              Tải lại
            </Text>
          </Pressable>
        </View>
      ) : (
        reports.map(report => (
          <ReportCard
            key={report.id}
            colors={colors}
            report={report}
            canReview={status === 'PENDING' && report.status === 'PENDING'}
            isBusy={busyReportId === report.id}
            actionsDisabled={busyReportId !== null || isLoadingMore}
            onDismiss={() => dismiss(report)}
            onDelete={() => removeContent(report)}
          />
        ))
      )}
      {!isLoading && hasMore && reports.length > 0 ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Tải thêm báo cáo"
          accessibilityState={{
            disabled: isLoadingMore || busyReportId !== null,
          }}
          disabled={isLoadingMore || busyReportId !== null}
          onPress={loadMore}
          style={({ pressed }) => [
            styles.loadMoreButton,
            { borderColor: colors.primary },
            (isLoadingMore || busyReportId !== null) && styles.disabled,
            pressed && styles.pressed,
          ]}
        >
          {isLoadingMore ? (
            <ActivityIndicator color={colors.primary} size="small" />
          ) : (
            <Text
              style={[styles.secondaryButtonText, { color: colors.primary }]}
            >
              Tải thêm báo cáo
            </Text>
          )}
        </Pressable>
      ) : null}
    </ScrollView>
  );
}

function ReportCard({
  colors,
  report,
  canReview,
  isBusy,
  actionsDisabled,
  onDismiss,
  onDelete,
}: {
  colors: MediCareColors;
  report: AdminReport;
  canReview: boolean;
  isBusy: boolean;
  actionsDisabled: boolean;
  onDismiss: () => void;
  onDelete: () => void;
}) {
  const hasTarget =
    !report.contentRemoved &&
    Boolean(
      report.postId ||
        report.messageId ||
        report.commentId ||
        report.articleId ||
        report.articleCommentId,
    );
  // Removed Cẩm nang content still says what it was in the history.
  const kind =
    hasTarget || report.contentRemoved ? report.contentType.toUpperCase() : '';
  const kindLabel =
    kind === 'POST'
      ? 'Bài viết'
      : kind === 'COMMENT'
      ? 'Bình luận'
      : kind === 'MESSAGE'
      ? 'Tin nhắn'
      : kind === 'ARTICLE'
      ? 'Bài cẩm nang'
      : kind === 'ARTICLE_COMMENT'
      ? 'Bình luận cẩm nang'
      : 'Nội dung';
  const reportedAt = formatRelativeTime(report.createdAt);
  const resolved = report.resolvedAt ? new Date(report.resolvedAt) : null;
  const resolution = [
    report.resolvedByName ||
      (report.resolvedById ? 'ADMIN #' + report.resolvedById : ''),
    resolved && Number.isFinite(resolved.getTime())
      ? formatDisplayDateTime(resolved)
      : '',
  ]
    .filter(Boolean)
    .join(' · ');
  return (
    <View style={[styles.card, cardSurface(colors)]}>
      <View style={styles.cardHeader}>
        <Text
          numberOfLines={1}
          style={[styles.kind, { color: colors.textSecondary }]}
        >
          {kindLabel} · Báo cáo #{report.id}
        </Text>
        {reportedAt ? (
          <Text style={[styles.reportId, { color: colors.textMuted }]}>
            {reportedAt}
          </Text>
        ) : null}
      </View>
      {hasTarget ? (
        <View
          style={[styles.previewBox, { backgroundColor: colors.surfaceLow }]}
        >
          <ExpandableText
            colors={colors}
            label={`Nội dung ${kindLabel.toLocaleLowerCase('vi-VN')}`}
            lines={4}
            style={styles.preview}
            textColor={colors.text}
            value={
              report.previewText
                ? `“${report.previewText}”`
                : 'Không có nội dung xem trước.'
            }
          />
          {report.articleTitle ? (
            <Text
              numberOfLines={2}
              style={[styles.meta, { color: colors.textSecondary }]}
            >
              Bài: {report.articleTitle}
            </Text>
          ) : null}
          {report.contentAuthorName ? (
            <Text style={[styles.meta, { color: colors.textSecondary }]}>
              Tác giả: {report.contentAuthorName}
            </Text>
          ) : null}
        </View>
      ) : (
        <Text style={[styles.meta, { color: colors.textSecondary }]}>
          {report.status === 'RESOLVED'
            ? 'Nội dung không còn hiển thị.'
            : 'Nội dung không còn khả dụng.'}
        </Text>
      )}
      <View style={[styles.reasonChip, { backgroundColor: colors.surfaceLow }]}>
        <ExpandableText
          colors={colors}
          label="Lý do báo cáo"
          lines={3}
          style={styles.reason}
          textColor={colors.text}
          value={report.reason || 'Không có lý do'}
        />
      </View>
      <Text style={[styles.meta, { color: colors.textMuted }]}>
        Người báo cáo: {report.reporterName || 'Người dùng MediCare'}
      </Text>
      {!canReview && resolution ? (
        <Text style={[styles.meta, { color: colors.textSecondary }]}>
          {report.status === 'DISMISSED' ? 'Đã bỏ qua' : 'Đã xử lý'} ·{' '}
          {resolution}
        </Text>
      ) : null}
      {canReview ? (
        <View style={styles.actions}>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={`Bỏ qua báo cáo ${report.id}`}
            accessibilityState={{ disabled: actionsDisabled }}
            disabled={actionsDisabled}
            onPress={onDismiss}
            style={({ pressed }) => [
              styles.secondaryButton,
              { borderColor: colors.outline },
              isBusy && styles.disabled,
              pressed && styles.pressed,
            ]}
          >
            <Text
              style={[
                styles.secondaryButtonText,
                { color: colors.textSecondary },
              ]}
            >
              Bỏ qua
            </Text>
          </Pressable>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={`Gỡ nội dung bị báo cáo ${report.id}`}
            accessibilityState={{ disabled: actionsDisabled }}
            disabled={actionsDisabled}
            onPress={() =>
              Alert.alert(
                `Gỡ ${kindLabel.toLocaleLowerCase('vi-VN')}`,
                `Nội dung của ${
                  report.contentAuthorName || 'người dùng'
                } sẽ bị gỡ. Bạn muốn tiếp tục?`,
                [
                  { text: 'Hủy', style: 'cancel' },
                  {
                    text: 'Gỡ nội dung',
                    style: 'destructive',
                    onPress: onDelete,
                  },
                ],
              )
            }
            style={({ pressed }) => [
              styles.dangerButton,
              { backgroundColor: colors.error },
              isBusy && styles.disabled,
              pressed && styles.pressed,
            ]}
          >
            {isBusy ? (
              <ActivityIndicator color={colors.onPrimary} />
            ) : (
              <Text
                style={[styles.dangerButtonText, { color: colors.onPrimary }]}
              >
                Gỡ nội dung
              </Text>
            )}
          </Pressable>
        </View>
      ) : null}
    </View>
  );
}

function ExpandableText({
  colors,
  label,
  lines,
  style,
  textColor,
  value,
}: {
  colors: MediCareColors;
  label: string;
  lines: number;
  style: StyleProp<TextStyle>;
  textColor: string;
  value: string;
}) {
  const { fontScale } = useWindowDimensions();
  const [expanded, setExpanded] = useState(false);
  const minimumLengthForDisclosure = Math.floor(
    (lines === 3 ? 96 : 136) / fontScale,
  );
  const canExpand = value.length > minimumLengthForDisclosure;

  return (
    <>
      <Text
        accessibilityLabel={`${label}: ${value}`}
        numberOfLines={expanded ? undefined : lines}
        style={[style, { color: textColor }]}
      >
        {value}
      </Text>
      {canExpand ? (
        <Pressable
          accessibilityLabel={`${
            expanded ? 'Thu gọn' : 'Xem đầy đủ'
          } ${label.toLocaleLowerCase('vi-VN')}`}
          accessibilityRole="button"
          accessibilityState={{ expanded }}
          onPress={() => setExpanded(current => !current)}
          style={({ pressed }) => [
            styles.disclosure,
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.disclosureText, { color: colors.primary }]}>
            {expanded ? 'Thu gọn' : 'Xem đầy đủ'}
          </Text>
        </Pressable>
      ) : null}
    </>
  );
}

const styles = StyleSheet.create({
  tabs: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  tab: {
    minHeight: 44,
    borderWidth: 1,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  tabLabel: { ...typography.label, textAlign: 'center' },
  content: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.sm },
  headerRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  refreshButton: {
    width: 44,
    height: 44,
    borderWidth: 1,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  refreshText: { fontSize: 25, lineHeight: 30 },
  subtitle: { ...typography.bodySmall, flex: 1, minWidth: 0 },
  feedback: typography.bodySmall,
  loadMoreButton: {
    minHeight: 48,
    alignSelf: 'center',
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.lg,
    alignItems: 'center',
    justifyContent: 'center',
  },
  loader: { marginVertical: spacing.xl },
  empty: { borderRadius: radius.lg, padding: spacing.lg, gap: spacing.xs },
  emptyIcon: {
    width: 48,
    height: 48,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  emptyTitle: typography.title,
  emptyText: typography.body,
  card: { borderRadius: radius.lg, padding: spacing.md, gap: spacing.sm },
  cardHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
  kind: { ...typography.bodySmall, flex: 1, minWidth: 0 },
  reportId: typography.bodySmall,
  reasonChip: {
    alignSelf: 'flex-start',
    maxWidth: '100%',
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xxs,
  },
  previewBox: {
    borderRadius: radius.sm,
    padding: spacing.sm,
    gap: spacing.xxs,
  },
  preview: typography.body,
  meta: typography.bodySmall,
  reason: typography.label,
  disclosure: {
    minHeight: 44,
    alignSelf: 'flex-start',
    justifyContent: 'center',
  },
  disclosureText: typography.label,
  actions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'space-between',
    gap: spacing.sm,
    marginTop: spacing.sm,
  },
  secondaryButton: {
    minHeight: 48,
    flexGrow: 1,
    flexBasis: 108,
    minWidth: 0,
    borderWidth: 1,
    borderRadius: radius.sm,
    justifyContent: 'center',
    alignItems: 'center',
    paddingHorizontal: spacing.sm,
  },
  secondaryButtonText: typography.label,
  dangerButton: {
    minHeight: 48,
    flexGrow: 1,
    flexBasis: 108,
    minWidth: 0,
    borderRadius: radius.sm,
    justifyContent: 'center',
    alignItems: 'center',
    paddingHorizontal: spacing.sm,
  },
  dangerButtonText: typography.label,
  pressed: { opacity: 0.78 },
  disabled: { opacity: 0.55 },
});
