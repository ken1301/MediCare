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
  getDoctorPublicProfile,
  type DoctorPublicProfile,
} from '../api/booking';
import { getArticles, type Article } from '../api/articles';
import { ApiError } from '../api/http';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { formatDisplayDate } from './localCalendarDate';

export function DoctorProfileScreen({
  accessToken,
  doctorId,
  colors,
  onBack,
  onSelect,
  onOpenArticle,
}: {
  accessToken: string;
  doctorId: number;
  colors: MediCareColors;
  onBack: () => void;
  onSelect?: () => void;
  /** Shows the doctor's latest articles; tapping one opens it in Cẩm nang. */
  onOpenArticle?: (articleId: number) => void;
}) {
  const [doctor, setDoctor] = useState<DoctorPublicProfile | null>(null);
  const [articles, setArticles] = useState<Article[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setDoctor(await getDoctorPublicProfile(accessToken, doctorId));
    } catch (cause) {
      setDoctor(null);
      setError(
        cause instanceof ApiError
          ? cause.message
          : 'Không thể tải hồ sơ bác sĩ.',
      );
    } finally {
      setLoading(false);
    }
  }, [accessToken, doctorId]);
  useEffect(() => {
    load();
  }, [load]);
  useEffect(() => {
    let active = true;
    // The articles are extra context: the profile still works without them.
    getArticles(accessToken, 0, doctorId)
      .then(page => {
        if (active) setArticles(page.content.slice(0, 3));
      })
      .catch(() => {
        if (active) setArticles([]);
      });
    return () => {
      active = false;
    };
  }, [accessToken, doctorId]);

  return (
    <ScrollView
      style={{ backgroundColor: colors.background }}
      contentContainerStyle={styles.content}
    >
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Quay lại chọn bác sĩ"
        onPress={onBack}
        style={styles.back}
      >
        <Text style={[styles.link, { color: colors.primary }]}>← Quay lại</Text>
      </Pressable>
      {loading ? (
        <ActivityIndicator
          accessibilityLabel="Đang tải hồ sơ bác sĩ"
          color={colors.primary}
        />
      ) : null}
      {error ? (
        <View style={styles.feedback}>
          <Text
            accessibilityRole="alert"
            style={[styles.body, { color: colors.error }]}
          >
            {error}
          </Text>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Tải lại hồ sơ bác sĩ"
            onPress={load}
            style={styles.back}
          >
            <Text style={[styles.link, { color: colors.primary }]}>
              Thử lại
            </Text>
          </Pressable>
        </View>
      ) : null}
      {doctor ? (
        <>
          <View
            style={[
              styles.hero,
              {
                backgroundColor: colors.surface,
                borderColor: colors.border,
              },
            ]}
          >
            <View
              style={[styles.avatar, { backgroundColor: colors.primarySoft }]}
            >
              <Glyph name="profile" color={colors.primary} size={28} />
            </View>
            <View style={styles.heroCopy}>
              <Text style={[styles.title, { color: colors.text }]}>
                {doctor.fullName}
              </Text>
              <Text style={[styles.specialty, { color: colors.primaryStrong }]}>
                {doctor.specialty || 'Bác sĩ'}
              </Text>
              <Text
                style={[
                  styles.status,
                  {
                    color: doctor.isVerified ? colors.success : colors.error,
                  },
                ]}
              >
                {doctor.isVerified
                  ? 'Đã được MediCare duyệt hồ sơ'
                  : 'Chưa được duyệt hồ sơ'}
              </Text>
            </View>
          </View>
          <View
            style={[
              styles.card,
              {
                backgroundColor: colors.surface,
                borderColor: colors.border,
              },
            ]}
          >
            <Text style={[styles.section, { color: colors.text }]}>
              Thông tin hành nghề
            </Text>
            <Row label="Chuyên khoa" value={doctor.specialty} colors={colors} />
            <Row
              label="Đơn vị/cơ sở"
              value={doctor.hospitalName}
              colors={colors}
            />
            <Row
              label="Số chứng chỉ"
              value={doctor.certificationNumber}
              colors={colors}
            />
            {doctor.verifiedAt ? (
              <Row
                label="Ngày duyệt hồ sơ"
                value={formatDisplayDate(new Date(doctor.verifiedAt))}
                colors={colors}
              />
            ) : null}
          </View>
          {articles.length ? (
            <View
              style={[
                styles.card,
                {
                  backgroundColor: colors.surface,
                  borderColor: colors.border,
                },
              ]}
            >
              <Text
                accessibilityRole="header"
                style={[styles.section, { color: colors.text }]}
              >
                Bài cẩm nang của bác sĩ
              </Text>
              {articles.map(article => (
                <Pressable
                  key={article.id}
                  accessibilityRole="button"
                  accessibilityLabel={`Đọc bài ${article.title}`}
                  disabled={!onOpenArticle}
                  onPress={() => onOpenArticle?.(article.id)}
                  style={({ pressed }) => [
                    styles.articleRow,
                    { borderTopColor: colors.divider },
                    pressed && styles.pressed,
                  ]}
                >
                  <Glyph name="book" color={colors.primary} size={20} />
                  <View style={styles.heroCopy}>
                    <Text
                      numberOfLines={2}
                      style={[styles.articleTitle, { color: colors.text }]}
                    >
                      {article.title}
                    </Text>
                    {article.createdAt ? (
                      <Text
                        style={[
                          styles.status,
                          { color: colors.textSecondary },
                        ]}
                      >
                        {formatDisplayDate(new Date(article.createdAt))}
                      </Text>
                    ) : null}
                  </View>
                </Pressable>
              ))}
            </View>
          ) : null}
          {onSelect && doctor.isVerified ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={`Chọn bác sĩ ${doctor.fullName} để tư vấn`}
              onPress={onSelect}
              style={[styles.selectButton, { backgroundColor: colors.primary }]}
            >
              <Text style={[styles.selectText, { color: colors.onPrimary }]}>
                Chọn bác sĩ này
              </Text>
            </Pressable>
          ) : null}
        </>
      ) : null}
    </ScrollView>
  );
}

function Row({
  label,
  value,
  colors,
}: {
  label: string;
  value?: string;
  colors: MediCareColors;
}) {
  return (
    <View style={styles.row}>
      <Text style={[styles.rowLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <Text style={[styles.rowValue, { color: colors.text }]}>
        {value?.trim() || 'Chưa cập nhật'}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  content: {
    flexGrow: 1,
    padding: spacing.lg,
    paddingBottom: spacing.xl,
    gap: spacing.md,
  },
  back: { minHeight: 48, alignSelf: 'flex-start', justifyContent: 'center' },
  link: typography.label,
  feedback: { gap: spacing.xs },
  body: typography.body,
  hero: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  heroCopy: { flex: 1, minWidth: 0, gap: spacing.xxs },
  avatar: {
    width: 56,
    height: 56,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  title: typography.title,
  specialty: typography.label,
  status: typography.bodySmall,
  card: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.sm,
  },
  section: typography.section,
  row: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'space-between',
    gap: spacing.xs,
  },
  rowLabel: typography.bodySmall,
  rowValue: { ...typography.bodySmall, textAlign: 'right', flexShrink: 1 },
  selectButton: {
    minHeight: 52,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  selectText: typography.label,
  articleRow: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    borderTopWidth: StyleSheet.hairlineWidth,
    paddingTop: spacing.xs,
  },
  articleTitle: { ...typography.label, flexShrink: 1 },
  pressed: { opacity: 0.7 },
});
