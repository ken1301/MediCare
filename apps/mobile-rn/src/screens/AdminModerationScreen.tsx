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
import { domainColors } from '../theme/tokens';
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
  onBack,
}: {
  colors: MediCareColors;
  accessToken: string;
  onBack: () => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compactFilters = width < 350 || fontScale >= 1.3;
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
      <View style={styles.headerRow}>
        <Pressable
          accessibilityLabel="Quay lại khu vực quản trị"
          accessibilityRole="button"
          onPress={onBack}
          style={({ pressed }) => [
            styles.backButton,
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.backText, { color: colors.text }]}>‹</Text>
        </Pressable>
        <Text style={[styles.title, { color: colors.text }]}>Báo cáo</Text>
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
      <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
        Kiểm duyệt nội dung được cộng đồng báo cáo.
      </Text>
      <View style={styles.tabs}>
        {reportTabs.map(tab => (
          <Pressable
            key={tab.status}
            accessibilityRole="tab"
            accessibilityLabel={tab.label}
            accessibilityState={{
              selected: status === tab.status,
              disabled: busyReportId !== null,
            }}
            disabled={busyReportId !== null}
            onPress={() => selectStatus(tab.status)}
            style={[
              styles.tab,
              compactFilters && styles.tabCompact,
              {
                borderColor:
                  status === tab.status ? colors.primary : colors.outline,
                backgroundColor:
                  status === tab.status ? colors.primarySoft : colors.surface,
              },
            ]}
          >
            <Text
              style={[
                styles.tabLabel,
                {
                  color:
                    status === tab.status ? colors.primaryStrong : colors.text,
                },
              ]}
            >
              {tab.label}
            </Text>
          </Pressable>
        ))}
      </View>
      {!isLoading && reports.length > 0 ? (
        <Text
          accessibilityLiveRegion="polite"
          style={[styles.queueSummary, { color: colors.primaryStrong }]}
        >
          {totalCount ?? reports.length} báo cáo ·{' '}
          {statusLabel.toLocaleLowerCase('vi-VN')}
        </Text>
      ) : null}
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
        <View style={[styles.empty, { backgroundColor: colors.surface }]}>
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
  const hasTarget = Boolean(
    report.postId || report.messageId || report.commentId,
  );
  const kind = hasTarget ? report.contentType.toUpperCase() : '';
  const kindLabel =
    kind === 'POST'
      ? 'Bài viết'
      : kind === 'COMMENT'
      ? 'Bình luận'
      : kind === 'MESSAGE'
      ? 'Tin nhắn'
      : 'Nội dung';
  const badge =
    kind === 'COMMENT'
      ? domainColors.community
      : kind === 'MESSAGE'
      ? domainColors.warning
      : domainColors.brand;
  return (
    <View style={[styles.card, { backgroundColor: colors.surface }]}>
      <View style={styles.cardHeader}>
        <View
          style={[
            styles.reportIcon,
            { backgroundColor: domainColors.danger.surface },
          ]}
        >
          <Glyph name="flag" color={colors.error} size={22} />
        </View>
        <View style={styles.reporterCopy}>
          <Text style={[styles.reporterName, { color: colors.text }]}>
            {report.reporterName || 'Người dùng MediCare'}
          </Text>
          <Text
            numberOfLines={1}
            style={[styles.reportId, { color: colors.textMuted }]}
          >
            Báo cáo #{report.id}
          </Text>
        </View>
        <View style={[styles.typeBadge, { backgroundColor: badge.surface }]}>
          <Text style={[styles.type, { color: badge.primary }]}>
            {kindLabel}
          </Text>
        </View>
      </View>
      <Text style={[styles.eyebrow, { color: colors.textMuted }]}>
        LÝ DO BÁO CÁO
      </Text>
      <ExpandableText
        colors={colors}
        label="Lý do báo cáo"
        lines={3}
        style={styles.reason}
        textColor={colors.error}
        value={report.reason || 'Không có lý do'}
      />
      {hasTarget ? (
        <View
          style={[styles.previewBox, { backgroundColor: colors.surfaceLow }]}
        >
          <Text style={[styles.eyebrow, { color: colors.textMuted }]}>
            NỘI DUNG {kindLabel.toLocaleUpperCase('vi-VN')}
          </Text>
          <ExpandableText
            colors={colors}
            label={`Nội dung ${kindLabel.toLocaleLowerCase('vi-VN')}`}
            lines={4}
            style={styles.preview}
            textColor={colors.text}
            value={report.previewText || 'Không có nội dung xem trước.'}
          />
        </View>
      ) : (
        <Text style={[styles.meta, { color: colors.textSecondary }]}>
          {report.status === 'RESOLVED'
            ? 'Nội dung không còn hiển thị.'
            : 'Nội dung không còn khả dụng.'}
        </Text>
      )}
      {report.contentAuthorName ? (
        <Text style={[styles.meta, { color: colors.textSecondary }]}>
          Tác giả: {report.contentAuthorName}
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
    flexGrow: 1,
    flexBasis: 88,
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
    paddingVertical: spacing.xs,
  },
  tabCompact: { flexBasis: 128 },
  tabLabel: { ...typography.label, textAlign: 'center' },
  content: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.sm },
  headerRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  backButton: { width: 48, height: 48, justifyContent: 'center' },
  backText: { fontSize: 36, lineHeight: 40 },
  title: { ...typography.title, flex: 1, minWidth: 0, flexShrink: 1 },
  refreshButton: {
    width: 48,
    height: 48,
    borderWidth: 1,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  refreshText: { fontSize: 25, lineHeight: 30 },
  subtitle: typography.bodySmall,
  queueSummary: { ...typography.label, marginTop: spacing.xxs },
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
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: spacing.sm,
  },
  reportIcon: {
    width: 42,
    height: 42,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  reporterCopy: { flex: 1, minWidth: 0 },
  reporterName: typography.label,
  typeBadge: {
    flexShrink: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xxs,
  },
  type: { ...typography.label, flexShrink: 1, textAlign: 'center' },
  reportId: typography.bodySmall,
  eyebrow: typography.overline,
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
    borderRadius: radius.pill,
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
    borderRadius: radius.pill,
    justifyContent: 'center',
    alignItems: 'center',
    paddingHorizontal: spacing.sm,
  },
  dangerButtonText: typography.label,
  pressed: { opacity: 0.78 },
  disabled: { opacity: 0.55 },
});
