import React, { useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Linking,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import {
  createChatConsent,
  type ChatCapabilities,
  type ChatConsent,
  type ChatConsentRequest,
  type ChatDataCategory,
} from '../api/aiChat';
import { ApiError } from '../api/http';
import {
  cardSurface,
  domainColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';

export type AiChatConsentKind = 'MESSAGE' | 'PROFILE';

const categories: Array<{
  value: ChatDataCategory;
  label: string;
  detail: string;
}> = [
  {
    value: 'BASIC_HEALTH',
    label: 'Thông tin sức khỏe cơ bản',
    detail: 'Tuổi theo năm, dị ứng hoặc bệnh nền khi câu hỏi cần.',
  },
  {
    value: 'MEDICATION_SCHEDULE',
    label: 'Lịch dùng thuốc',
    detail: 'Lịch thuốc đã lưu trong MediCare.',
  },
  {
    value: 'VACCINATION_SCHEDULE',
    label: 'Lịch tiêm chủng',
    detail: 'Lịch tiêm chủng đã lưu trong MediCare.',
  },
  {
    value: 'GROWTH_RECORD',
    label: 'Số đo tăng trưởng',
    detail: 'Chiều cao, cân nặng gần nhất, không kèm ghi chú.',
  },
];

type Props = {
  accessToken: string;
  colors: MediCareColors;
  familyId: number | null;
  kind: AiChatConsentKind;
  capabilities: ChatCapabilities | null;
  profileId?: number | null;
  profileName?: string;
  canUseProfile: boolean;
  currentConsent?: ChatConsent | null;
  onBack: () => void;
  onContinueGeneral: () => void;
  onConsentGranted: (consent: ChatConsent) => void;
  onRevoke: (consent: ChatConsent) => Promise<void>;
};

function makeIdempotencyKey() {
  return `rn-chat-consent-${Date.now().toString(36)}-${Math.random()
    .toString(36)
    .slice(2, 10)}`;
}

function isSecurePolicyUrl(value?: string) {
  return typeof value === 'string' && /^https:\/\//i.test(value.trim());
}

function consentErrorMessage(error: unknown) {
  if (error instanceof ApiError && error.status === 401) {
    return 'Phiên đăng nhập đã hết hạn. Đăng nhập lại để tiếp tục.';
  }
  if (error instanceof ApiError && error.status === 403) {
    return 'Máy chủ chưa cho phép cấp quyền này. Hồ sơ vẫn chưa được dùng.';
  }
  return 'Không thể xác nhận quyền lúc này. Bạn có thể thử lại khi có mạng.';
}

export function AiChatConsentScreen({
  accessToken,
  colors,
  familyId,
  kind,
  capabilities,
  profileId,
  profileName,
  canUseProfile,
  currentConsent,
  onBack,
  onContinueGeneral,
  onConsentGranted,
  onRevoke,
}: Props) {
  const [acknowledged, setAcknowledged] = useState(false);
  const [selectedCategories, setSelectedCategories] = useState<
    ChatDataCategory[]
  >([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const keyRef = useRef<string | null>(null);
  const mounted = useRef(true);
  const grantController = useRef<AbortController | null>(null);

  useEffect(
    () => () => {
      mounted.current = false;
      grantController.current?.abort();
    },
    [],
  );

  useEffect(() => {
    grantController.current?.abort();
    keyRef.current = null;
    setAcknowledged(false);
    setSelectedCategories([]);
  }, [kind, profileId, familyId, capabilities?.noticeVersion]);

  const featureReady =
    capabilities?.featureEnabled === true &&
    Boolean(capabilities.noticeVersion?.trim()) &&
    Boolean(capabilities.provider?.trim()) &&
    Boolean(capabilities.region?.trim()) &&
    Boolean(capabilities.retention?.trim()) &&
    isSecurePolicyUrl(capabilities.privacyPolicyUrl) &&
    capabilities.availableModes?.includes('GENERAL') === true &&
    (kind === 'MESSAGE' ||
      capabilities.availableModes?.includes('PROFILE') === true);
  const profileReady =
    kind !== 'PROFILE' ||
    (Number.isInteger(profileId) &&
      (profileId ?? 0) > 0 &&
      Boolean(profileName?.trim()) &&
      canUseProfile);
  const hasActiveConsent = Boolean(
    currentConsent &&
      !currentConsent.revokedAt &&
      Number.isFinite(Date.parse(currentConsent.expiresAt)) &&
      Date.parse(currentConsent.expiresAt) > Date.now(),
  );
  const canGrant =
    featureReady &&
    profileReady &&
    acknowledged &&
    (kind === 'MESSAGE' || selectedCategories.length > 0) &&
    !hasActiveConsent;

  function toggleCategory(category: ChatDataCategory) {
    if (busy) return;
    keyRef.current = null;
    setSelectedCategories(current =>
      current.includes(category)
        ? current.filter(value => value !== category)
        : [...current, category],
    );
  }

  async function grant() {
    if (!canGrant || !capabilities?.noticeVersion) return;
    setBusy(true);
    setError(null);
    const controller = new AbortController();
    grantController.current?.abort();
    grantController.current = controller;
    keyRef.current ??= makeIdempotencyKey();
    const body: ChatConsentRequest =
      kind === 'MESSAGE'
        ? {
            purpose: 'AI_CHAT_MESSAGE_PROCESSING',
            profileId: null,
            dataCategories: [],
            noticeVersion: capabilities.noticeVersion,
            acknowledged: true,
          }
        : {
            purpose: 'AI_CHAT_PROFILE_CONTEXT',
            profileId: profileId as number,
            dataCategories: selectedCategories,
            noticeVersion: capabilities.noticeVersion,
            acknowledged: true,
          };

    try {
      const consent = await createChatConsent(
        accessToken,
        body,
        keyRef.current,
        familyId,
        controller.signal,
      );
      keyRef.current = null;
      onConsentGranted(consent);
    } catch (requestError) {
      if (!controller.signal.aborted && mounted.current) {
        setError(consentErrorMessage(requestError));
      }
    } finally {
      if (mounted.current) setBusy(false);
    }
  }

  async function revoke() {
    if (!currentConsent) return;
    setBusy(true);
    setError(null);
    try {
      await onRevoke(currentConsent);
    } catch (requestError) {
      if (mounted.current) setError(consentErrorMessage(requestError));
    } finally {
      if (mounted.current) setBusy(false);
    }
  }

  async function openPrivacyPolicy() {
    const url = capabilities?.privacyPolicyUrl;
    if (!isSecurePolicyUrl(url)) return;
    try {
      await Linking.openURL(url!);
    } catch {
      setError('Không thể mở chính sách quyền riêng tư trên thiết bị này.');
    }
  }

  return (
    <View style={[styles.screen, { backgroundColor: colors.background }]}>
      <View style={[styles.header, { borderBottomColor: colors.surfaceMuted }]}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Quay lại trò chuyện"
          hitSlop={4}
          onPress={onBack}
          style={({ pressed }) => [
            styles.iconButton,
            pressed && styles.pressed,
          ]}
        >
          <Glyph name="arrowLeft" color={colors.text} />
        </Pressable>
        <Text
          accessibilityRole="header"
          style={[styles.headerTitle, { color: colors.text }]}
        >
          Quyền riêng tư
        </Text>
        <View style={styles.headerSpacer} />
      </View>

      <ScrollView
        contentContainerStyle={styles.content}
        keyboardShouldPersistTaps="handled"
      >
        <Text style={[styles.title, { color: colors.text }]}>
          {kind === 'PROFILE' ? 'Dùng thông tin hồ sơ' : 'Trò chuyện với AI'}
        </Text>
        {kind === 'PROFILE' ? (
          <Text
            style={[styles.profileName, { color: domainColors.ai.primary }]}
          >
            {profileName?.trim() || 'Chưa chọn người được chăm sóc'}
          </Text>
        ) : null}

        <Section title="AI sẽ xử lý gì" colors={colors}>
          <Text style={[styles.body, { color: colors.textSecondary }]}>
            {kind === 'PROFILE'
              ? 'AI sẽ nhận câu hỏi bạn nhập cùng những loại dữ liệu hồ sơ bạn chọn bên dưới. Chỉ các loại đã chọn mới được yêu cầu.'
              : 'AI sẽ xử lý nội dung câu hỏi bạn nhập để tạo phản hồi. Tư vấn chung không gửi thông tin hồ sơ sức khỏe.'}
          </Text>
          {kind === 'PROFILE' ? (
            <View style={styles.categoryList}>
              {categories.map(category => {
                const checked = selectedCategories.includes(category.value);
                return (
                  <Pressable
                    key={category.value}
                    accessibilityRole="checkbox"
                    accessibilityLabel={category.label}
                    accessibilityHint={category.detail}
                    accessibilityState={{ checked, disabled: busy }}
                    disabled={busy}
                    onPress={() => toggleCategory(category.value)}
                    style={({ pressed }) => [
                      styles.category,
                      {
                        backgroundColor: colors.surface,
                        borderColor: checked ? colors.primary : colors.outline,
                      },
                      pressed && !busy && styles.pressed,
                    ]}
                  >
                    <View
                      style={[
                        styles.checkbox,
                        {
                          backgroundColor: checked
                            ? colors.primary
                            : colors.surface,
                          borderColor: checked
                            ? colors.primary
                            : colors.outline,
                        },
                      ]}
                    >
                      {checked ? (
                        <Glyph
                          name="check"
                          color={colors.onPrimary}
                          size={16}
                        />
                      ) : null}
                    </View>
                    <View style={styles.categoryText}>
                      <Text
                        style={[styles.categoryTitle, { color: colors.text }]}
                      >
                        {category.label}
                      </Text>
                      <Text
                        style={[
                          styles.categoryDetail,
                          { color: colors.textSecondary },
                        ]}
                      >
                        {category.detail}
                      </Text>
                    </View>
                  </Pressable>
                );
              })}
            </View>
          ) : null}
        </Section>

        <Section title="AI sẽ không làm gì" colors={colors}>
          <Text style={[styles.body, { color: colors.textSecondary }]}>
            AI không tự truy cập hồ sơ, không thay đổi dữ liệu y tế và không
            thay thế bác sĩ. Chế độ tư vấn chung không dùng lịch sử hồ sơ để
            chọn người được chăm sóc.
          </Text>
        </Section>

        <Section title="Đơn vị xử lý và lưu trữ" colors={colors}>
          <InfoRow
            label="Đơn vị xử lý"
            value={
              capabilities?.provider?.trim() || 'Chưa được máy chủ công bố'
            }
            colors={colors}
          />
          <InfoRow
            label="Khu vực xử lý"
            value={capabilities?.region?.trim() || 'Chưa được máy chủ công bố'}
            colors={colors}
          />
          <InfoRow
            label="Thời hạn lưu trữ"
            value={
              capabilities?.retention?.trim() || 'Chưa được máy chủ công bố'
            }
            colors={colors}
          />
          {isSecurePolicyUrl(capabilities?.privacyPolicyUrl) ? (
            <Pressable
              accessibilityRole="link"
              accessibilityLabel="Mở chính sách quyền riêng tư"
              onPress={openPrivacyPolicy}
              style={({ pressed }) => [
                styles.policyLink,
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.policyText, { color: colors.primary }]}>
                Xem chính sách quyền riêng tư
              </Text>
              <Glyph name="arrowRight" color={colors.primary} size={18} />
            </Pressable>
          ) : null}
        </Section>

        <Section title="Quyền của bạn" colors={colors}>
          <Text style={[styles.body, { color: colors.textSecondary }]}>
            Bạn có thể rút lại quyền bất cứ lúc nào. Khi rút quyền hồ sơ, ứng
            dụng xóa ngữ cảnh và nội dung PROFILE khỏi màn hình ngay; yêu cầu
            thu hồi máy chủ sẽ được xác nhận riêng.
          </Text>
        </Section>

        {!featureReady ? (
          <View
            accessibilityRole="alert"
            style={[
              styles.notice,
              {
                backgroundColor: domainColors.warning.surface,
                borderColor: domainColors.warning.primary,
              },
            ]}
          >
            <Text style={[styles.noticeText, { color: colors.text }]}>
              Máy chủ chưa bật AI hoặc chưa công bố đủ thông tin xử lý. Chưa thể
              cấp quyền hay gửi câu hỏi.
            </Text>
          </View>
        ) : null}
        {!profileReady ? (
          <View
            accessibilityRole="alert"
            style={[
              styles.notice,
              {
                backgroundColor: domainColors.warning.surface,
                borderColor: domainColors.warning.primary,
              },
            ]}
          >
            <Text style={[styles.noticeText, { color: colors.text }]}>
              Hồ sơ này chưa sẵn sàng để cấp quyền. Chọn hồ sơ bạn có quyền quản
              lý rồi thử lại.
            </Text>
          </View>
        ) : null}

        {kind === 'PROFILE' &&
        featureReady &&
        profileReady &&
        !hasActiveConsent ? (
          <Pressable
            accessibilityRole="checkbox"
            accessibilityLabel="Tôi đã đọc và đồng ý dùng các loại dữ liệu đã chọn"
            accessibilityState={{ checked: acknowledged, disabled: busy }}
            disabled={busy}
            onPress={() => setAcknowledged(value => !value)}
            style={({ pressed }) => [
              styles.acknowledgement,
              pressed && styles.pressed,
            ]}
          >
            <View
              style={[
                styles.checkbox,
                {
                  backgroundColor: acknowledged
                    ? colors.primary
                    : colors.surface,
                  borderColor: acknowledged ? colors.primary : colors.outline,
                },
              ]}
            >
              {acknowledged ? (
                <Glyph name="check" color={colors.onPrimary} size={16} />
              ) : null}
            </View>
            <Text style={[styles.categoryTitle, { color: colors.text }]}>
              Tôi đồng ý dùng hồ sơ theo các lựa chọn trên.
            </Text>
          </Pressable>
        ) : null}
        {kind === 'MESSAGE' && !hasActiveConsent ? (
          <Pressable
            accessibilityRole="checkbox"
            accessibilityLabel="Tôi đồng ý xử lý nội dung câu hỏi đã nhập"
            accessibilityState={{ checked: acknowledged, disabled: busy }}
            disabled={busy}
            onPress={() => setAcknowledged(value => !value)}
            style={({ pressed }) => [
              styles.acknowledgement,
              pressed && styles.pressed,
            ]}
          >
            <View
              style={[
                styles.checkbox,
                {
                  backgroundColor: acknowledged
                    ? colors.primary
                    : colors.surface,
                  borderColor: acknowledged ? colors.primary : colors.outline,
                },
              ]}
            >
              {acknowledged ? (
                <Glyph name="check" color={colors.onPrimary} size={16} />
              ) : null}
            </View>
            <Text style={[styles.categoryTitle, { color: colors.text }]}>
              Tôi đồng ý xử lý nội dung câu hỏi đã nhập.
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

        {hasActiveConsent ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={`Rút lại quyền ${
              kind === 'PROFILE' ? 'dùng hồ sơ' : 'xử lý tin nhắn'
            }`}
            disabled={busy}
            onPress={revoke}
            style={({ pressed }) => [
              styles.secondaryButton,
              { borderColor: colors.error },
              busy && styles.disabled,
              pressed && !busy && styles.pressed,
            ]}
          >
            {busy ? (
              <ActivityIndicator color={colors.error} />
            ) : (
              <Text
                style={[styles.secondaryButtonText, { color: colors.error }]}
              >
                Rút lại quyền
              </Text>
            )}
          </Pressable>
        ) : (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={
              kind === 'PROFILE'
                ? 'Đồng ý dùng hồ sơ'
                : 'Đồng ý xử lý nội dung và bắt đầu hỏi AI'
            }
            accessibilityState={{ disabled: !canGrant || busy }}
            disabled={!canGrant || busy}
            onPress={grant}
            style={({ pressed }) => [
              styles.primaryButton,
              { backgroundColor: colors.primary },
              (!canGrant || busy) && styles.disabled,
              pressed && canGrant && !busy && styles.pressed,
            ]}
          >
            {busy ? (
              <ActivityIndicator color={colors.onPrimary} />
            ) : (
              <Text
                style={[styles.primaryButtonText, { color: colors.onPrimary }]}
              >
                {kind === 'PROFILE'
                  ? 'Đồng ý dùng hồ sơ'
                  : 'Đồng ý xử lý nội dung'}
              </Text>
            )}
          </Pressable>
        )}

        {kind === 'PROFILE' ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Tiếp tục tư vấn chung"
            disabled={busy}
            onPress={onContinueGeneral}
            style={({ pressed }) => [
              styles.secondaryButton,
              { borderColor: colors.outline },
              busy && styles.disabled,
              pressed && !busy && styles.pressed,
            ]}
          >
            <Text style={[styles.secondaryButtonText, { color: colors.text }]}>
              Tiếp tục tư vấn chung
            </Text>
          </Pressable>
        ) : null}
      </ScrollView>
    </View>
  );
}

function Section({
  title,
  colors,
  children,
}: {
  title: string;
  colors: MediCareColors;
  children: React.ReactNode;
}) {
  return (
    <View style={[styles.section, cardSurface(colors)]}>
      <Text style={[styles.sectionTitle, { color: colors.text }]}>{title}</Text>
      {children}
    </View>
  );
}

function InfoRow({
  label,
  value,
  colors,
}: {
  label: string;
  value: string;
  colors: MediCareColors;
}) {
  return (
    <View style={styles.infoRow}>
      <Text style={[styles.infoLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <Text style={[styles.infoValue, { color: colors.text }]}>{value}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  header: {
    minHeight: 58,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingHorizontal: spacing.sm,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  iconButton: {
    minWidth: 48,
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
    borderRadius: radius.pill,
  },
  headerTitle: { ...typography.section, flex: 1 },
  headerSpacer: { width: 48 },
  content: { gap: spacing.md, padding: spacing.md, paddingBottom: spacing.xl },
  title: { ...typography.title, marginBottom: -spacing.xs },
  profileName: { ...typography.label },
  section: { gap: spacing.sm, borderRadius: radius.md, padding: spacing.md },
  sectionTitle: { ...typography.label },
  body: { ...typography.bodySmall },
  categoryList: { gap: spacing.xs },
  category: {
    minHeight: 64,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    borderWidth: 1,
    borderRadius: radius.sm,
    padding: spacing.sm,
  },
  checkbox: {
    width: 24,
    height: 24,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1.5,
    borderRadius: 6,
  },
  categoryText: { flex: 1, gap: spacing.xxs },
  categoryTitle: { ...typography.label, flexShrink: 1 },
  categoryDetail: { ...typography.bodySmall, fontSize: 13, lineHeight: 19 },
  infoRow: { gap: spacing.xxs },
  infoLabel: { ...typography.overline },
  infoValue: { ...typography.bodySmall, flexShrink: 1 },
  policyLink: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  policyText: { ...typography.label, flexShrink: 1 },
  notice: { borderWidth: 1, borderRadius: radius.sm, padding: spacing.sm },
  noticeText: { ...typography.bodySmall },
  acknowledgement: {
    minHeight: 56,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingVertical: spacing.xs,
  },
  primaryButton: {
    minHeight: 52,
    alignItems: 'center',
    justifyContent: 'center',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
  },
  primaryButtonText: { ...typography.label, textAlign: 'center' },
  secondaryButton: {
    minHeight: 52,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
  },
  secondaryButtonText: { ...typography.label, textAlign: 'center' },
  error: { ...typography.bodySmall },
  disabled: { opacity: 0.48 },
  pressed: { opacity: 0.75 },
});
