import React, { useRef, useState } from 'react';
import { Linking, ScrollView, StyleSheet, Text, View } from 'react-native';
import {
  createChatConsent,
  type ChatCapabilities,
  type ChatDataCategory,
} from '../api/aiChat';
import { ApiError } from '../api/http';
import { CareButton, CareNotice, CheckRow } from '../components/CareCardParts';
import { SafetyActions } from '../components/SafetyActions';
import {
  cardSurface,
  domainColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

/** Only what the agent's tools really read. */
const CATEGORIES: { value: ChatDataCategory; label: string }[] = [
  { value: 'MEDICATION_SCHEDULE', label: 'Lịch thuốc đang dùng' },
  { value: 'MEDICATION_LOG', label: 'Lịch sử uống thuốc' },
  {
    value: 'BASIC_HEALTH',
    label: 'Dị ứng thuốc và thông tin sức khỏe cơ bản',
  },
  { value: 'DOCTOR_AVAILABILITY', label: 'Bác sĩ còn chỗ khám' },
];

/** Asks once for everything the agent needs; one press grants both consents. */
export function AgentConsent({
  colors,
  accessToken,
  profileId,
  familyId,
  profileName,
  capabilities,
  hasMessageConsent,
  notice,
  onGranted,
  onOpenGeneral,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId: number;
  familyId?: number | null;
  profileName: string;
  capabilities: ChatCapabilities;
  /** The consent to process messages is already live. */
  hasMessageConsent: boolean;
  notice?: string;
  onGranted: () => void;
  onOpenGeneral: () => void;
}) {
  const [chosen, setChosen] = useState(CATEGORIES.map(item => item.value));
  const [isBusy, setBusy] = useState(false);
  const [error, setError] = useState<string>();
  const isMessageGranted = useRef(hasMessageConsent);
  const isGranting = useRef(false);
  /** The same choice keeps its key, so a lost answer cannot grant twice. */
  const keys = useRef<Record<string, string>>({});

  function keyFor(request: string) {
    keys.current[request] ??= `rn-agent-consent-${Date.now().toString(
      36,
    )}-${Math.random().toString(36).slice(2, 10)}`;
    return keys.current[request];
  }

  async function grant() {
    if (isGranting.current) return;
    isGranting.current = true;
    setBusy(true);
    setError(undefined);
    const noticeVersion = capabilities.noticeVersion!;
    try {
      if (!isMessageGranted.current) {
        await createChatConsent(
          accessToken,
          {
            purpose: 'AI_CHAT_MESSAGE_PROCESSING',
            profileId: null,
            dataCategories: [],
            noticeVersion,
            acknowledged: true,
          },
          keyFor('message'),
          familyId,
        );
        isMessageGranted.current = true;
      }
      await createChatConsent(
        accessToken,
        {
          purpose: 'AI_AGENT_ASSIST',
          profileId,
          dataCategories: chosen,
          noticeVersion,
          acknowledged: true,
        },
        keyFor(chosen.join()),
        familyId,
      );
      onGranted();
    } catch (cause) {
      setError(
        cause instanceof ApiError && cause.status >= 400 && cause.status < 500
          ? cause.message
          : 'Chưa lưu được lựa chọn. Kiểm tra kết nối rồi thử lại.',
      );
    }
    isGranting.current = false;
    setBusy(false);
  }

  const toggle = (value: ChatDataCategory) =>
    setChosen(current =>
      CATEGORIES.map(item => item.value).filter(item =>
        item === value ? !current.includes(item) : current.includes(item),
      ),
    );

  const small = [styles.small, { color: colors.textSecondary }];
  return (
    <View style={styles.root}>
      <ScrollView contentContainerStyle={styles.content}>
        {notice ? (
          <CareNotice colors={colors} tone="plain">
            {notice}
          </CareNotice>
        ) : null}
        <View style={[styles.card, cardSurface(colors)]}>
          <Text style={[styles.heading, { color: colors.text }]}>
            {`Trợ lý được xem gì của ${profileName}?`}
          </Text>
          {CATEGORIES.map(item => (
            <CheckRow
              key={item.value}
              colors={colors}
              label={item.label}
              checked={chosen.includes(item.value)}
              disabled={isBusy}
              onPress={() => toggle(item.value)}
            />
          ))}
          <Text style={small}>
            {chosen.length > 0
              ? 'Bỏ tick mục bạn không muốn cho xem.'
              : 'Chọn ít nhất một mục.'}
          </Text>
        </View>
        <View style={[styles.card, cardSurface(colors)]}>
          <Text style={small}>
            {`Câu hỏi và các mục trên được gửi tới ${capabilities.provider} (${capabilities.region}). Thời gian lưu: ${capabilities.retention}. App không gửi họ tên trong hồ sơ. Quyền hết hạn sau 24 giờ và dừng được bất cứ lúc nào.`}
          </Text>
          <CareButton
            colors={colors}
            label="Chính sách riêng tư"
            variant="link"
            fillsRow
            onPress={() =>
              Linking.openURL(capabilities.privacyPolicyUrl!).catch(() => {})
            }
          />
        </View>
        <EmergencyNote colors={colors} />
      </ScrollView>
      <View style={[styles.footer, { backgroundColor: colors.surface }]}>
        {error ? (
          <Text
            accessibilityRole="alert"
            style={[styles.small, { color: colors.error }]}
          >
            {error}
          </Text>
        ) : null}
        <CareButton
          colors={colors}
          label="Đồng ý và bắt đầu"
          disabled={chosen.length === 0}
          busy={isBusy}
          onPress={grant}
        />
        <CareButton
          colors={colors}
          label="Hỏi chung, không dùng hồ sơ"
          variant="outline"
          disabled={isBusy}
          onPress={onOpenGeneral}
        />
      </View>
    </View>
  );
}

/** Help that needs neither consent nor a connection. */
export function EmergencyNote({ colors }: { colors: MediCareColors }) {
  return (
    <View
      style={[styles.card, { backgroundColor: domainColors.danger.surface }]}
    >
      <Text style={[styles.heading, { color: domainColors.danger.primary }]}>
        Khó thở, đau ngực, co giật: gọi 115 ngay.
      </Text>
      <SafetyActions actions={['go_emergency']} colors={colors} />
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  content: { padding: spacing.md, gap: spacing.sm },
  card: { padding: spacing.md, gap: spacing.xs, borderRadius: radius.card },
  footer: { padding: spacing.md, gap: spacing.xs },
  heading: typography.section,
  small: typography.bodySmall,
});
