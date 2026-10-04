import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import {
  deleteReportedContent,
  dismissAdminReport,
  getAdminReports,
  type AdminReport,
} from '../api/adminModeration';
import { ApiError } from '../api/http';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export function AdminModerationScreen({
  colors,
  accessToken,
  onBack,
}: {
  colors: MediCareColors;
  accessToken: string;
  onBack: () => void;
}) {
  const [reports, setReports] = useState<AdminReport[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [busyReportId, setBusyReportId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const page = await getAdminReports(accessToken);
      setReports(page.content);
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải danh sách báo cáo.',
      );
    } finally {
      setLoading(false);
    }
  }, [accessToken]);

  useEffect(() => {
    load();
  }, [load]);

  async function dismiss(report: AdminReport) {
    setBusyReportId(report.id);
    setError(null);
    try {
      await dismissAdminReport(accessToken, report.id);
      setReports(current => current.filter(item => item.id !== report.id));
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

  return (
    <ScrollView
      contentContainerStyle={styles.content}
      style={{ backgroundColor: colors.background }}
    >
      <Pressable
        accessibilityLabel="Quay lại khu vực quản trị"
        accessibilityRole="button"
        onPress={onBack}
        style={({ pressed }) => [styles.backButton, pressed && styles.pressed]}
      >
        <Text style={[styles.backText, { color: colors.text }]}>‹</Text>
      </Pressable>
      <Text style={[styles.title, { color: colors.text }]}>
        Kiểm duyệt báo cáo
      </Text>
      <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
        Báo cáo đang chờ xử lý từ cộng đồng
      </Text>
      {error ? (
        <Text style={[styles.feedback, { color: colors.error }]}>{error}</Text>
      ) : null}
      {isLoading ? (
        <ActivityIndicator color={colors.primary} style={styles.loader} />
      ) : reports.length === 0 ? (
        <View style={[styles.empty, { backgroundColor: colors.surface }]}>
          <Text style={[styles.emptyTitle, { color: colors.text }]}>
            Không có báo cáo chờ xử lý
          </Text>
          <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
            Danh sách sẽ cập nhật khi có báo cáo mới.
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
            isBusy={busyReportId === report.id}
            onDismiss={() => dismiss(report)}
            onDelete={() => removeContent(report)}
          />
        ))
      )}
    </ScrollView>
  );
}

function ReportCard({
  colors,
  report,
  isBusy,
  onDismiss,
  onDelete,
}: {
  colors: MediCareColors;
  report: AdminReport;
  isBusy: boolean;
  onDismiss: () => void;
  onDelete: () => void;
}) {
  return (
    <View style={[styles.card, { backgroundColor: colors.surface }]}>
      <View style={styles.cardHeader}>
        <Text style={[styles.type, { color: colors.primary }]}>
          {report.contentType}
        </Text>
        <Text style={[styles.reportId, { color: colors.textMuted }]}>
          #{report.id}
        </Text>
      </View>
      <Text style={[styles.preview, { color: colors.text }]}>
        {report.previewText || 'Không có nội dung xem trước.'}
      </Text>
      <Text style={[styles.meta, { color: colors.textSecondary }]}>
        Người đăng: {report.contentAuthorName || 'Không rõ'}
      </Text>
      <Text style={[styles.meta, { color: colors.textSecondary }]}>
        Người báo cáo:{' '}
        {report.reporterName || report.reporterEmail || 'Không rõ'}
      </Text>
      <Text style={[styles.reason, { color: colors.textSecondary }]}>
        Lý do: {report.reason || 'Không có lý do'}
      </Text>
      <View style={styles.actions}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Bỏ qua báo cáo ${report.id}`}
          disabled={isBusy}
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
          disabled={isBusy}
          onPress={onDelete}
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
    </View>
  );
}

const styles = StyleSheet.create({
  content: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.md },
  backButton: { width: 48, height: 48, justifyContent: 'center' },
  backText: { fontSize: 36, lineHeight: 40 },
  title: typography.headline,
  subtitle: typography.body,
  feedback: typography.bodySmall,
  loader: { marginVertical: spacing.xl },
  empty: { borderRadius: radius.lg, padding: spacing.lg, gap: spacing.sm },
  emptyTitle: typography.title,
  emptyText: typography.body,
  card: { borderRadius: radius.lg, padding: spacing.md, gap: spacing.sm },
  cardHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  type: typography.label,
  reportId: typography.bodySmall,
  preview: typography.body,
  meta: typography.bodySmall,
  reason: { ...typography.bodySmall, marginTop: spacing.xs },
  actions: {
    flexDirection: 'row',
    justifyContent: 'flex-end',
    gap: spacing.sm,
    marginTop: spacing.sm,
  },
  secondaryButton: {
    minHeight: 46,
    borderWidth: 1,
    borderRadius: radius.pill,
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  secondaryButtonText: typography.label,
  dangerButton: {
    minHeight: 46,
    minWidth: 110,
    borderRadius: radius.pill,
    justifyContent: 'center',
    alignItems: 'center',
    paddingHorizontal: spacing.lg,
  },
  dangerButtonText: typography.label,
  pressed: { opacity: 0.78 },
  disabled: { opacity: 0.55 },
});
