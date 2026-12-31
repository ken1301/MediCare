import React, { useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import {
  getChatCapabilities,
  getChatConsents,
  revokeChatConsent,
  type ChatCapabilities,
} from '../api/aiChat';
import { ApiError } from '../api/http';
import { CareButton } from '../components/CareCardParts';
import { ScreenHeader } from '../components/ScreenHeader';
import { spacing, typography, type MediCareColors } from '../theme/tokens';
import { AgentConsent, EmergencyNote } from './AgentConsent';
import { AgentConversation } from './AgentConversation';
import { isChatCapabilitiesReady, isLiveConsent } from './chatConsent';

type Status =
  | 'checking'
  | 'offline'
  | 'no-access'
  | 'consent'
  | 'ready'
  | 'stopping'
  | 'stop-failed';

/**
 * The care agent for one profile: it looks things up and prepares drafts, and
 * the user confirms them. Asking without the profile stays in the general chat.
 */
export function CareAgentScreen({
  colors,
  accessToken,
  profileId,
  familyId,
  profileName,
  prescriptionDraftId,
  onPrescriptionDraft,
  onBack,
  onOpenGeneral,
  onOpenBooking,
  onOpenSchedule,
  onEditPrescription,
  onMedicationSaved,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId: number;
  familyId?: number | null;
  profileName: string;
  /** A checked scan the user asked about. */
  prescriptionDraftId?: number;
  /** The draft that now stands for that scan, or none any more. */
  onPrescriptionDraft: (draftId: number | undefined) => void;
  onBack: () => void;
  onOpenGeneral: () => void;
  onOpenBooking: () => void;
  onOpenSchedule: () => void;
  onEditPrescription?: (draftId: number) => void;
  onMedicationSaved: () => void;
}) {
  const [status, setStatus] = useState<Status>('checking');
  const [attempt, setAttempt] = useState(0);
  const [capabilities, setCapabilities] = useState<ChatCapabilities>();
  const [hasMessageConsent, setMessageConsent] = useState(false);
  const [notice, setNotice] = useState<string>();
  /** Every live grant for this profile; another phone may have made one. */
  const grants = useRef<number[]>([]);
  /** The server refused a question; a live consent then means no access. */
  const wasRefused = useRef(false);
  // A renewed access token must not start the screen over.
  const latest = useRef({ accessToken, onOpenGeneral });
  latest.current = { accessToken, onOpenGeneral };

  useEffect(() => {
    let active = true;
    setStatus('checking');
    const token = latest.current.accessToken;
    Promise.all([
      getChatCapabilities(token),
      getChatConsents(token, undefined, familyId),
    ])
      .then(([server, consents]) => {
        if (!active) return;
        if (!isChatCapabilitiesReady(server, 'AGENT')) {
          latest.current.onOpenGeneral();
          return;
        }
        const version = server.noticeVersion!;
        const canSend = consents.some(consent =>
          isLiveConsent(consent, 'AI_CHAT_MESSAGE_PROCESSING', version, null),
        );
        grants.current = consents
          .filter(consent =>
            isLiveConsent(consent, 'AI_AGENT_ASSIST', version, profileId),
          )
          .map(consent => consent.id);
        setCapabilities(server);
        setMessageConsent(canSend);
        const isGranted = canSend && grants.current.length > 0;
        setStatus(
          !isGranted ? 'consent' : wasRefused.current ? 'no-access' : 'ready',
        );
      })
      .catch(cause => {
        if (!active) return;
        const isRefused = cause instanceof ApiError && cause.status === 403;
        setStatus(isRefused ? 'no-access' : 'offline');
      });
    return () => {
      active = false;
    };
  }, [profileId, familyId, attempt]);

  const reload = () => setAttempt(count => count + 1);

  async function stopUsingProfile() {
    // The conversation closes first, whatever the server answers.
    setStatus('stopping');
    try {
      while (grants.current.length > 0) {
        await revokeChatConsent(
          latest.current.accessToken,
          grants.current[0],
          familyId,
        );
        grants.current = grants.current.slice(1);
      }
      setNotice('Đã dừng. Trợ lý không còn xem hồ sơ này.');
      setStatus('consent');
    } catch {
      setStatus('stop-failed');
    }
  }

  const message = (text: string, retryLabel?: string, onRetry?: () => void) => (
    <View style={styles.message}>
      <Text
        accessibilityRole="alert"
        style={[styles.body, { color: colors.text }]}
      >
        {text}
      </Text>
      {retryLabel && onRetry ? (
        <CareButton colors={colors} label={retryLabel} onPress={onRetry} />
      ) : null}
      <CareButton
        colors={colors}
        label="Hỏi chung, không dùng hồ sơ"
        variant="outline"
        onPress={onOpenGeneral}
      />
      <EmergencyNote colors={colors} />
    </View>
  );

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
      style={[styles.root, { backgroundColor: colors.background }]}
    >
      <ScreenHeader
        colors={colors}
        title="Trợ lý sức khỏe"
        subtitle={`Đang hỗ trợ: ${profileName}${
          prescriptionDraftId ? ' · kèm đơn vừa quét' : ''
        }`}
        onBack={onBack}
      />
      {status === 'ready' ? (
        <>
          <View
            style={[
              styles.links,
              {
                backgroundColor: colors.surface,
                borderBottomColor: colors.border,
              },
            ]}
          >
            <View style={styles.link}>
              <CareButton
                colors={colors}
                label="Hỏi chung"
                accessibilityLabel="Hỏi chung, không dùng hồ sơ"
                variant="link"
                fillsRow
                onPress={onOpenGeneral}
              />
            </View>
            <View style={styles.link}>
              <CareButton
                colors={colors}
                label="Dừng dùng hồ sơ"
                accessibilityLabel="Dừng dùng hồ sơ và thu hồi quyền"
                variant="link"
                fillsRow
                onPress={stopUsingProfile}
              />
            </View>
          </View>
          <AgentConversation
            colors={colors}
            accessToken={accessToken}
            profileId={profileId}
            familyId={familyId}
            profileName={profileName}
            prescriptionDraftId={prescriptionDraftId}
            onPrescriptionDraft={onPrescriptionDraft}
            onConsentLost={() => {
              wasRefused.current = true;
              setNotice(
                'Quyền xem hồ sơ đã kết thúc. Bạn đồng ý lại để hỏi tiếp.',
              );
              reload();
            }}
            onOpenBooking={onOpenBooking}
            onOpenSchedule={onOpenSchedule}
            onEditPrescription={onEditPrescription}
            onMedicationSaved={onMedicationSaved}
          />
        </>
      ) : status === 'consent' && capabilities ? (
        <AgentConsent
          colors={colors}
          accessToken={accessToken}
          profileId={profileId}
          familyId={familyId}
          profileName={profileName}
          capabilities={capabilities}
          hasMessageConsent={hasMessageConsent}
          notice={notice}
          onGranted={() => {
            wasRefused.current = false;
            setNotice(undefined);
            reload();
          }}
          onOpenGeneral={onOpenGeneral}
        />
      ) : status === 'offline' ? (
        message(
          'Chưa kết nối được với trợ lý. Kiểm tra mạng rồi thử lại.',
          'Thử lại',
          reload,
        )
      ) : status === 'no-access' ? (
        message(
          'Bạn không còn quyền sửa hồ sơ này nên trợ lý không xem được. Bạn vẫn hỏi chung được.',
        )
      ) : status === 'stop-failed' ? (
        message(
          'Đã đóng cuộc trò chuyện nhưng chưa dừng được quyền xem hồ sơ trên máy chủ.',
          'Thử dừng lại',
          stopUsingProfile,
        )
      ) : (
        <ActivityIndicator
          accessibilityLabel="Đang kiểm tra quyền"
          color={colors.primary}
          style={styles.message}
        />
      )}
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  links: {
    flexDirection: 'row',
    columnGap: spacing.md,
    paddingHorizontal: spacing.md,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  // Android clips a label that sizes its own button.
  link: { flex: 1 },
  message: { padding: spacing.md, gap: spacing.sm },
  body: typography.body,
});
