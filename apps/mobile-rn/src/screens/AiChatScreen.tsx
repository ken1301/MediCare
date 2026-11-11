import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Alert,
  ActivityIndicator,
  Linking,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  getAiChatConsent,
  getAiChatMessages,
  getAiChatSessions,
  deleteAiChatSession,
  grantAiChatConsent,
  newAiChatOperationKey,
  revokeAiChatConsent,
  sendAiChatMessage,
  type AiChatConsent,
  type AiChatReply,
} from '../api/aiChat';
import { ApiError } from '../api/http';
import { domainColors, radius, spacing, typography, type MediCareColors } from '../theme/tokens';

type Turn = { id: string; text: string; own: boolean; structured?: AiChatReply['structured'] };

export function AiChatScreen({
  accessToken,
  colors,
  onBack,
}: {
  accessToken: string;
  colors: MediCareColors;
  onBack: () => void;
}) {
  const [consent, setConsent] = useState<AiChatConsent | null>(null);
  const [isLoading, setLoading] = useState(true);
  const [isBusy, setBusy] = useState(false);
  const [draft, setDraft] = useState('');
  const [turns, setTurns] = useState<Turn[]>([]);
  const [error, setError] = useState<string | null>(null);
  const conversationId = useRef<number | undefined>(undefined);
  const pendingSendKey = useRef<string | undefined>();
  const pendingSendText = useRef<string | undefined>();
  const pendingTurnId = useRef<string | undefined>();
  const pendingGrantKey = useRef<string | undefined>();
  const scrollRef = useRef<ScrollView | null>(null);

  const loadConsent = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const activeConsent = await getAiChatConsent(accessToken);
      setConsent(activeConsent);
      const sessions = await getAiChatSessions(accessToken);
      const activeSession = sessions[0];
      conversationId.current = activeSession?.id;
      if (activeConsent.granted && activeSession) {
        const page = await getAiChatMessages(accessToken, activeSession.id);
        setTurns(page.content.slice().reverse().map(message => ({
          id: String(message.id),
          text: message.content,
          own: message.role === 'USER',
          structured: message.structured,
        })));
      } else {
        setTurns([]);
      }
    } catch (caught) {
      setError(errorMessage(caught, 'Không tải được trạng thái đồng ý AI Chat.'));
    } finally {
      setLoading(false);
    }
  }, [accessToken]);

  useEffect(() => {
    void loadConsent();
  }, [loadConsent]);

  async function acceptDisclosure() {
    setBusy(true);
    setError(null);
    try {
      pendingGrantKey.current ??= newAiChatOperationKey();
      const nextConsent = await grantAiChatConsent(accessToken, pendingGrantKey.current);
      pendingGrantKey.current = undefined;
      setConsent(nextConsent);
      if (conversationId.current) {
        const page = await getAiChatMessages(accessToken, conversationId.current);
        setTurns(page.content.slice().reverse().map(message => ({
          id: String(message.id),
          text: message.content,
          own: message.role === 'USER',
          structured: message.structured,
        })));
      }
    } catch (caught) {
      setError(errorMessage(caught, 'Chưa lưu được lựa chọn của bạn.'));
    } finally {
      setBusy(false);
    }
  }

  async function revoke() {
    if (!consent?.id) return;
    setBusy(true);
    setError(null);
    try {
      await revokeAiChatConsent(accessToken, consent.id);
      setConsent({ ...consent, granted: false, revokedAt: new Date().toISOString() });
      setTurns([]);
    } catch (caught) {
      setError(errorMessage(caught, 'Chưa thu hồi được đồng ý.'));
    } finally {
      setBusy(false);
    }
  }

  function confirmDeleteConversation() {
    if (!conversationId.current) return;
    Alert.alert(
      'Xóa lịch sử AI Chat?',
      'Tin nhắn và phản hồi đã lưu trong cuộc trò chuyện này sẽ bị xóa khỏi MediCare.',
      [
        { text: 'Để sau', style: 'cancel' },
        { text: 'Xóa', style: 'destructive', onPress: () => void deleteConversation() },
      ],
    );
  }

  async function deleteConversation() {
    const sessionId = conversationId.current;
    if (!sessionId) return;
    setBusy(true);
    setError(null);
    try {
      await deleteAiChatSession(accessToken, sessionId);
      conversationId.current = undefined;
      setTurns([]);
    } catch (caught) {
      setError(errorMessage(caught, 'Chưa xóa được lịch sử chat.'));
    } finally {
      setBusy(false);
    }
  }

  async function send() {
    const text = draft.trim();
    if (!text || isBusy || !consent?.granted) return;
    if (pendingSendText.current !== text) {
      pendingSendText.current = text;
      pendingSendKey.current = newAiChatOperationKey();
      pendingTurnId.current = `${Date.now()}-${Math.random()}`;
    }
    const turnId = pendingTurnId.current!;
    setBusy(true);
    setError(null);
    setDraft('');
    setTurns(current => current.some(turn => turn.id === turnId)
      ? current
      : [...current, { id: turnId, text, own: true }]);
    try {
      const response = await sendAiChatMessage(
        accessToken,
        text,
        conversationId.current,
        pendingSendKey.current,
      );
      pendingSendKey.current = undefined;
      pendingSendText.current = undefined;
      pendingTurnId.current = undefined;
      conversationId.current = response.conversationId ?? conversationId.current;
      setTurns(current => [...current, {
        id: `${turnId}-reply`,
        text: response.reply,
        own: false,
        structured: response.structured,
      }]);
    } catch (caught) {
      setDraft(text);
      setError(errorMessage(caught, 'Không gửi được câu hỏi. Nội dung vẫn được giữ lại.'));
    } finally {
      setBusy(false);
    }
  }

  return (
    <View style={[styles.container, { backgroundColor: colors.background }]}>
      <View style={[styles.header, { borderBottomColor: colors.outline }]}>
        <Pressable accessibilityRole="button" accessibilityLabel="Quay lại" onPress={onBack} style={styles.back}>
          <Text style={[styles.backText, { color: colors.primary }]}>‹</Text>
        </Pressable>
        <View style={styles.headerCopy}>
          <Text style={[styles.title, { color: colors.text }]}>Hỏi AI sức khỏe</Text>
          <Text style={[styles.subtitle, { color: colors.textMuted }]}>Chế độ chung · Không đọc hồ sơ sức khỏe</Text>
        </View>
      </View>

      {isLoading ? (
        <ActivityIndicator color={colors.primary} style={styles.loader} />
      ) : !consent?.granted ? (
        <ScrollView contentContainerStyle={styles.disclosure}>
          <View style={[styles.noticeIcon, { backgroundColor: domainColors.ai.surface }]}>
            <Text style={[styles.noticeIconText, { color: domainColors.ai.primary }]}>AI</Text>
          </View>
          <Text style={[styles.disclosureTitle, { color: colors.text }]}>Trước khi bắt đầu</Text>
          <Text style={[styles.body, { color: colors.textSecondary }]}>Khi bạn đồng ý, câu hỏi và tối đa 8 tin nhắn gần nhất trong cùng cuộc trò chuyện có thể được gửi đến nhà cung cấp AI để tạo câu trả lời. Chế độ này không truy cập hồ sơ sức khỏe MediCare.</Text>
          <View style={[styles.policyBox, { backgroundColor: colors.surface }]}>
            <Text style={[styles.policyTitle, { color: colors.text }]}>Thông tin xử lý</Text>
            <Text style={[styles.policyText, { color: colors.textSecondary }]}>Nhà cung cấp: {consent?.providerName ?? 'Chưa tải được'}</Text>
            <Text style={[styles.policyText, { color: colors.textSecondary }]}>Vùng xử lý: {consent?.providerProcessingRegion ?? 'Chưa tải được'}</Text>
            <Text style={[styles.policyText, { color: colors.textSecondary }]}>Lưu ở MediCare: tối đa {consent?.historyRetentionDays ?? '—'} ngày không hoạt động.</Text>
            <Text style={[styles.policyText, { color: colors.textSecondary }]}>Lưu tại nhà cung cấp: {consent?.providerRetentionNotice ?? 'Chưa tải được'}</Text>
          </View>
          <Text style={[styles.body, { color: colors.textSecondary }]}>AI có thể trả lời sai; đây không phải chẩn đoán hay đơn thuốc. Không nhập thông tin định danh. Nếu có dấu hiệu cấp cứu, hãy gọi cấp cứu hoặc đến cơ sở y tế ngay.</Text>
          <Text style={[styles.body, { color: colors.textSecondary }]}>Đồng ý có hiệu lực 24 giờ và bạn có thể thu hồi bất cứ lúc nào. MediCare tự xóa lịch sử sau {consent?.historyRetentionDays ?? 30} ngày không hoạt động; bạn cũng có thể xóa bất cứ lúc nào.</Text>
          {conversationId.current ? (
            <Pressable accessibilityRole="button" disabled={isBusy} onPress={confirmDeleteConversation} style={styles.deleteButton}>
              <Text style={[styles.revokeText, { color: colors.error }]}>Xóa lịch sử chat đã lưu</Text>
            </Pressable>
          ) : null}
          <Pressable accessibilityRole="button" disabled={!consent || isBusy} onPress={acceptDisclosure} style={[styles.primaryButton, { backgroundColor: colors.primary }, (!consent || isBusy) && styles.disabled]}>
            {isBusy ? <ActivityIndicator color={colors.onPrimary} /> : <Text style={[styles.primaryButtonText, { color: colors.onPrimary }]}>Tôi đã đọc và đồng ý</Text>}
          </Pressable>
        </ScrollView>
      ) : (
        <>
          <ScrollView
            ref={scrollRef}
            contentContainerStyle={styles.transcript}
            keyboardShouldPersistTaps="handled"
            onContentSizeChange={() => scrollRef.current?.scrollToEnd({ animated: true })}
          >
            <View style={styles.historyActions}>
              <Pressable accessibilityRole="button" disabled={isBusy} onPress={confirmDeleteConversation} style={styles.revokeButton}>
                <Text style={[styles.revokeText, { color: colors.error }]}>Xóa lịch sử</Text>
              </Pressable>
              <Pressable accessibilityRole="button" disabled={isBusy} onPress={revoke} style={styles.revokeButton}>
                <Text style={[styles.revokeText, { color: colors.primary }]}>Thu hồi đồng ý</Text>
              </Pressable>
            </View>
            {turns.length === 0 ? <Text style={[styles.empty, { color: colors.textMuted }]}>Bạn có thể hỏi về sức khỏe nói chung, triệu chứng hoặc cách chăm sóc an toàn.</Text> : null}
            {turns.map(turn => (
              <View key={turn.id} style={[styles.turn, turn.own ? styles.ownTurn : styles.aiTurn, { backgroundColor: turn.own ? colors.primary : colors.surface }]}>
                <Text style={[styles.turnText, { color: turn.own ? colors.onPrimary : colors.text }]}>{turn.text}</Text>
                {!turn.own && turn.structured ? <StructuredAnswer structured={turn.structured} colors={colors} /> : null}
              </View>
            ))}
            {isBusy ? <ActivityIndicator color={colors.primary} style={styles.replyLoader} /> : null}
          </ScrollView>
          <View style={[styles.composer, { backgroundColor: colors.surface }]}>
            <TextInput
              accessibilityLabel="Câu hỏi cho AI sức khỏe"
              editable={!isBusy}
              maxLength={4000}
              multiline
              onChangeText={setDraft}
              placeholder="Nhập câu hỏi..."
              placeholderTextColor={colors.textMuted}
              style={[styles.input, { backgroundColor: colors.background, borderColor: colors.outline, color: colors.text }]}
              value={draft}
            />
            <Pressable accessibilityRole="button" accessibilityLabel="Gửi câu hỏi" disabled={!draft.trim() || isBusy} onPress={send} style={[styles.primaryButton, styles.sendButton, { backgroundColor: colors.primary }, (!draft.trim() || isBusy) && styles.disabled]}>
              <Text style={[styles.primaryButtonText, { color: colors.onPrimary }]}>Gửi</Text>
            </Pressable>
          </View>
        </>
      )}
      {error ? <Text accessibilityRole="alert" style={[styles.error, { color: colors.error }]}>{error}</Text> : null}
    </View>
  );
}

function StructuredAnswer({ structured, colors }: { structured: NonNullable<AiChatReply['structured']>; colors: MediCareColors }) {
  const risk = structured.riskLevel === 'emergency' || structured.riskLevel === 'high' ? colors.error : colors.textSecondary;
  return (
    <View style={[styles.structured, { borderTopColor: colors.outline }]}>
      <Text style={[styles.risk, { color: risk }]}>Mức độ: {riskLabel(structured.riskLevel)}</Text>
      {structured.advice.map((item, index) => <Text key={`advice-${index}`} style={[styles.advice, { color: colors.text }]}>• {item}</Text>)}
      {structured.safety.needsEmergency ? (
        <View style={[styles.emergencyBox, { backgroundColor: domainColors.danger.surface }]}>
          <Text accessibilityRole="alert" style={[styles.emergencyText, { color: colors.error }]}>CÓ THỂ LÀ TÌNH TRẠNG KHẨN CẤP</Text>
          <Text style={[styles.safety, { color: colors.error }]}>Hãy liên hệ cấp cứu hoặc đến cơ sở y tế ngay. Đừng chờ thêm câu trả lời từ AI.</Text>
        </View>
      ) : null}
      {structured.safety.needsDoctor && !structured.safety.needsEmergency ? <Text style={[styles.safety, { color: colors.textSecondary }]}>Nên trao đổi với nhân viên y tế.</Text> : null}
      <Text style={[styles.disclaimer, { color: colors.textMuted }]}>{structured.safety.disclaimer}</Text>
      {structured.recommendedActions.map((action, index) => <Text key={`action-${index}`} style={[styles.action, { color: colors.primary }]}>{action.label}</Text>)}
      {structured.sources?.length ? (
        <View style={styles.sources}>
          <Text style={[styles.disclaimer, { color: colors.textMuted }]}>Nguồn tham khảo</Text>
          {structured.sources.map(source => (
            <Pressable key={source.ref} accessibilityRole="link" onPress={() => void openKnowledgeSource(source.url)}>
              <Text style={[styles.sourceLink, { color: colors.primary }]}>{source.title} · rà soát {source.reviewedAt}</Text>
            </Pressable>
          ))}
        </View>
      ) : null}
    </View>
  );
}

function riskLabel(level: string) {
  return ({ low: 'thấp', medium: 'trung bình', high: 'cao', emergency: 'khẩn cấp' } as Record<string, string>)[level] ?? level;
}

function errorMessage(error: unknown, fallback: string) {
  if (error instanceof ApiError) return error.message;
  return fallback;
}

async function openKnowledgeSource(url: string) {
  try {
    const parsed = new URL(url);
    const allowedHost = ['medlineplus.gov', 'who.int'].some(
      host => parsed.hostname === host || parsed.hostname.endsWith(`.${host}`),
    );
    if (parsed.protocol === 'https:' && allowedHost) {
      await Linking.openURL(parsed.toString());
    }
  } catch {
    // Ignore unsupported or non-allowlisted reference URLs.
  }
}

const styles = StyleSheet.create({
  container: { flex: 1 },
  header: { minHeight: 68, flexDirection: 'row', alignItems: 'center', paddingHorizontal: spacing.md, gap: spacing.sm, borderBottomWidth: StyleSheet.hairlineWidth },
  back: { width: 44, height: 48, justifyContent: 'center' },
  backText: { fontSize: 36, lineHeight: 42 },
  headerCopy: { flex: 1 },
  title: typography.title,
  subtitle: typography.bodySmall,
  loader: { marginTop: spacing.xxl },
  disclosure: { padding: spacing.lg, gap: spacing.md },
  noticeIcon: { width: 56, height: 56, borderRadius: radius.md, alignItems: 'center', justifyContent: 'center' },
  noticeIconText: { ...typography.title, fontWeight: '700' },
  policyBox: { padding: spacing.md, borderRadius: radius.sm, gap: spacing.xs },
  policyTitle: typography.label,
  policyText: typography.bodySmall,
  disclosureTitle: typography.headline,
  body: typography.body,
  primaryButton: { minHeight: 50, borderRadius: radius.md, paddingHorizontal: spacing.lg, alignItems: 'center', justifyContent: 'center' },
  primaryButtonText: typography.label,
  disabled: { opacity: 0.55 },
  transcript: { padding: spacing.md, gap: spacing.sm, flexGrow: 1 },
  revokeButton: { minHeight: 40, alignSelf: 'flex-end', justifyContent: 'center' },
  historyActions: { flexDirection: 'row', justifyContent: 'space-between' },
  deleteButton: { minHeight: 48, justifyContent: 'center' },
  revokeText: typography.label,
  empty: { marginTop: spacing.xl, textAlign: 'center', ...typography.body },
  turn: { maxWidth: '90%', borderRadius: radius.md, padding: spacing.md, gap: spacing.xs },
  ownTurn: { alignSelf: 'flex-end' },
  aiTurn: { alignSelf: 'flex-start' },
  turnText: typography.body,
  structured: { borderTopWidth: StyleSheet.hairlineWidth, marginTop: spacing.xs, paddingTop: spacing.sm, gap: spacing.xs },
  risk: typography.label,
  advice: typography.bodySmall,
  safety: typography.label,
  emergencyBox: { borderRadius: radius.sm, padding: spacing.sm, gap: spacing.xs },
  emergencyText: { ...typography.label, fontWeight: '700' },
  disclaimer: typography.bodySmall,
  action: typography.bodySmall,
  sources: { gap: spacing.xs, marginTop: spacing.xs },
  sourceLink: typography.bodySmall,
  replyLoader: { alignSelf: 'flex-start', padding: spacing.sm },
  composer: { padding: spacing.sm, flexDirection: 'row', alignItems: 'flex-end', gap: spacing.sm },
  input: { flex: 1, minHeight: 48, maxHeight: 120, borderWidth: 1, borderRadius: radius.md, paddingHorizontal: spacing.sm, paddingTop: spacing.sm, fontSize: 15, textAlignVertical: 'top' },
  sendButton: { minWidth: 64 },
  error: { paddingHorizontal: spacing.md, paddingBottom: spacing.xs, ...typography.bodySmall },
});
