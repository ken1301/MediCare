import React, { useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  BackHandler,
  FlatList,
  KeyboardAvoidingView,
  Linking,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  getChatCapabilities,
  getChatConsents,
  getChatKnowledge,
  revokeChatConsent,
  sendChatFeedback,
  sendChatMessage,
  type ChatCapabilities,
  type ChatKnowledgeItem,
  type ChatConsent,
  type ChatMode,
  type ChatSendResponse,
  type ChatSource,
} from '../api/aiChat';
import type { UserRole } from '../api/auth';
import { ApiError } from '../api/http';
import {
  domainColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { ChatFeedbackBar } from '../components/ChatFeedbackBar';
import { displayIsoDate, formatDisplayDate } from './localCalendarDate';
import {
  forgetGeneralChat,
  recallGeneralChat,
  rememberGeneralChat,
} from './aiChatTranscriptCache';
import {
  AiChatConsentScreen,
  type AiChatConsentKind,
} from './AiChatConsentScreen';

type ScreenStatus =
  | 'disabled'
  | 'checking'
  | 'ready'
  | 'consent-required'
  | 'server-disabled'
  | 'offline';

export const STARTER_QUESTIONS: Record<ChatMode, readonly string[]> = {
  GENERAL: [
    'Trẻ sốt 38,5 độ nên làm gì?',
    'Khi nào cần đi khám?',
    'Bé bị tiêu chảy cần chú ý gì?',
    'Bảo quản thuốc thế nào cho đúng?',
  ],
  PROFILE: [
    'Hôm nay cần uống thuốc gì?',
    'Mũi tiêm tiếp theo là khi nào?',
    'Hồ sơ có ghi dị ứng gì không?',
    'Chiều cao cân nặng gần nhất thế nào?',
  ],
};

const MAX_FOLLOW_UP_CHIPS = 3;

/** One line telling the user which server checks changed this answer, or null. */
export function safetyNote(
  safety: ChatSendResponse['structured']['safety'],
): string | null {
  const notes: string[] = [];
  if (safety.inputRedacted) {
    notes.push('Đã ẩn số điện thoại/giấy tờ trước khi gửi cho AI.');
  }
  if (safety.outputFiltered) {
    notes.push(
      'Một số câu về liều hoặc chẩn đoán đã được thay bằng lời khuyên hỏi bác sĩ.',
    );
  }
  return notes.length ? notes.join(' ') : null;
}

type TranscriptMessage = {
  id: string;
  messageId?: number;
  role: 'user' | 'assistant';
  text: string;
  structured?: ChatSendResponse['structured'];
  sources?: ChatSource[];
};

type Props = {
  accessToken: string;
  colors: MediCareColors;
  familyId: number | null;
  familyName?: string;
  profileId?: number | null;
  profileName?: string;
  canEditProfile: boolean;
  role: UserRole;
  clientFeatureEnabled: boolean;
  onBack: () => void;
  /** Opens the booking flow; the "Đặt khám" suggestion is hidden without it. */
  onOpenBooking?: () => void;
  /** User, family and care profile; the general chat is kept per key while the app runs. */
  historyKey?: string;
};

const localFaqs = [
  {
    question: 'Khi nào câu hỏi được gửi đến AI?',
    answer:
      'Chỉ khi MediCare đã bật tính năng và bạn đã đồng ý. Nếu chưa, câu hỏi không được gửi đến AI.',
  },
  {
    question: 'Tư vấn chung có đọc hồ sơ sức khỏe không?',
    answer:
      'Không. Mặc định là Tư vấn chung. Dùng hồ sơ cần chọn riêng người được chăm sóc và cấp quyền riêng.',
  },
  {
    question: 'Nếu mất kết nối thì sao?',
    answer:
      'Các mục hỏi đáp về tính năng này vẫn xem được ngoại tuyến. Câu hỏi chỉ được gửi khi quyền và kết nối đã sẵn sàng.',
  },
];

/** Shown in every mode, including when no consent was given. */
const emergencySigns = [
  'Khó thở, tím môi, thở rít',
  'Đau hoặc tức ngực',
  'Co giật, lơ mơ, bất tỉnh',
  'Méo miệng, yếu hoặc liệt nửa người',
  'Chảy máu nhiều không cầm',
  'Sưng môi, lưỡi sau khi dùng thuốc hoặc ăn',
  'Trẻ dưới 3 tháng bị sốt, hoặc sốt từ 40°C',
  'Có ý định tự làm hại bản thân',
];

function callEmergency() {
  Linking.openURL('tel:115').catch(() => {});
}

function SafetyActions({
  actions,
  colors,
  onOpenBooking,
}: {
  actions: string[];
  colors: MediCareColors;
  onOpenBooking?: () => void;
}) {
  const showEmergency = actions.includes('go_emergency');
  const showBooking = actions.includes('book_doctor') && !!onOpenBooking;
  if (!showEmergency && !showBooking) {
    return null;
  }
  return (
    <View style={styles.safetyActions}>
      {showEmergency ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Gọi cấp cứu 115"
          onPress={callEmergency}
          style={({ pressed }) => [
            styles.actionButton,
            { backgroundColor: colors.error },
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.actionText, { color: colors.onPrimary }]}>
            Gọi 115
          </Text>
        </Pressable>
      ) : null}
      {showBooking ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Đặt lịch khám với bác sĩ"
          onPress={onOpenBooking}
          style={({ pressed }) => [
            styles.actionButton,
            { borderColor: colors.primary, borderWidth: 1 },
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.actionText, { color: colors.primary }]}>
            Đặt khám
          </Text>
        </Pressable>
      ) : null}
    </View>
  );
}

function makeIdempotencyKey() {
  return `rn-chat-send-${Date.now().toString(36)}-${Math.random()
    .toString(36)
    .slice(2, 10)}`;
}

function isSecurePolicyUrl(value?: string) {
  return typeof value === 'string' && /^https:\/\//i.test(value.trim());
}

export function isChatCapabilitiesReady(
  capabilities: ChatCapabilities | null,
  mode: ChatMode = 'GENERAL',
) {
  return (
    capabilities?.featureEnabled === true &&
    Boolean(capabilities.noticeVersion?.trim()) &&
    Boolean(capabilities.provider?.trim()) &&
    Boolean(capabilities.region?.trim()) &&
    Boolean(capabilities.retention?.trim()) &&
    isSecurePolicyUrl(capabilities.privacyPolicyUrl) &&
    capabilities.availableModes?.includes('GENERAL') === true &&
    capabilities.availableModes.includes(mode)
  );
}

function isLiveConsent(
  consent: ChatConsent,
  purpose: ChatConsent['purpose'],
  noticeVersion: string,
  profileId: number | null,
) {
  return (
    isUnrevokedConsent(consent, purpose, profileId) &&
    consent.noticeVersion === noticeVersion
  );
}

function isUnrevokedConsent(
  consent: ChatConsent,
  purpose: ChatConsent['purpose'],
  profileId: number | null,
) {
  return (
    consent.purpose === purpose &&
    consent.profileId === profileId &&
    !consent.revokedAt &&
    Number.isFinite(Date.parse(consent.expiresAt)) &&
    Date.parse(consent.expiresAt) > Date.now()
  );
}

function safeRequestError(error: unknown, mode: ChatMode) {
  if (error instanceof ApiError) {
    if (error.status === 401)
      return 'Phiên đăng nhập đã hết hạn. Đăng nhập lại để tiếp tục.';
    if (error.status === 403 && mode === 'PROFILE') {
      return 'Quyền dùng hồ sơ đã kết thúc. Tin nhắn PROFILE đã bị dừng.';
    }
    if (error.status === 429)
      return 'Tạm hết lượt xử lý. Bạn có thể xem các mục hỏi đáp bên dưới.';
    if (error.status === 503)
      return 'Dịch vụ AI hiện chưa sẵn sàng. Câu hỏi chưa được xác nhận.';
    if (error.code === 'REQUEST_IN_PROGRESS') {
      return 'Yêu cầu vẫn đang được xử lý. Có thể thử lại cùng mã yêu cầu.';
    }
    if (error.status === 403 && mode === 'GENERAL') {
      return 'Quyền xử lý tin nhắn chưa còn hiệu lực. Câu hỏi chưa được gửi.';
    }
    if (error.status === 409) {
      return 'Yêu cầu đang xử lý hoặc ngữ cảnh đã đổi. Kiểm tra quyền hoặc đợi trước khi thử lại.';
    }
  }
  return 'Không thể kết nối. Bản nháp được giữ lại và chưa có phản hồi được xác nhận.';
}

export function isSafeResponse(
  response: ChatSendResponse,
  mode: ChatMode,
  profileId: number | null,
) {
  if (
    !response ||
    !Number.isInteger(response.conversationId) ||
    response.conversationId <= 0 ||
    !Number.isInteger(response.messageId) ||
    response.messageId <= 0 ||
    typeof response.reply !== 'string' ||
    !response.reply.trim() ||
    response.structured?.schemaVersion !== 'chat.v2' ||
    typeof response.structured.summary !== 'string' ||
    typeof response.structured.intent !== 'string' ||
    !['low', 'medium', 'high', 'emergency'].includes(
      response.structured.riskLevel,
    ) ||
    !Array.isArray(response.structured.advice) ||
    !response.structured.advice.every(item => typeof item === 'string') ||
    !Array.isArray(response.structured.followUpQuestions) ||
    !response.structured.followUpQuestions.every(
      item => typeof item === 'string',
    ) ||
    !Array.isArray(response.structured.recommendedActions) ||
    !response.structured.recommendedActions.every(
      item => typeof item === 'string',
    ) ||
    !Array.isArray(response.structured.sourceRefs) ||
    !response.structured.sourceRefs.every(ref => typeof ref === 'string') ||
    !response.structured.safety ||
    typeof response.structured.safety.needsDoctor !== 'boolean' ||
    typeof response.structured.safety.needsEmergency !== 'boolean' ||
    typeof response.structured.safety.disclaimer !== 'string' ||
    !Array.isArray(response.sources)
  )
    return false;
  const sourceRefs = new Set(response.sources.map(source => source?.ref));
  if (
    response.sources.some(
      source =>
        !source ||
        typeof source.ref !== 'string' ||
        !source.ref ||
        !['PROFILE', 'KNOWLEDGE'].includes(source.kind) ||
        (source.url !== undefined && !isSecurePolicyUrl(source.url)),
    ) ||
    response.structured.sourceRefs.some(ref => !sourceRefs.has(ref)) ||
    response.sources.some(
      source => !response.structured.sourceRefs.includes(source.ref),
    )
  )
    return false;
  if (response.modeApplied !== mode) return false;
  if (mode === 'GENERAL') {
    return (
      response.contextProfileId === null &&
      response.sources.every(source => source.kind !== 'PROFILE')
    );
  }
  return response.contextProfileId === profileId && profileId !== null;
}

export function AiChatScreen({
  accessToken,
  colors,
  familyId,
  familyName,
  profileId,
  profileName,
  canEditProfile,
  role,
  clientFeatureEnabled,
  onBack,
  onOpenBooking,
  historyKey,
}: Props) {
  const [status, setStatus] = useState<ScreenStatus>(
    clientFeatureEnabled ? 'checking' : 'disabled',
  );
  const [capabilities, setCapabilities] = useState<ChatCapabilities | null>(
    null,
  );
  const [messageConsent, setMessageConsent] = useState<ChatConsent | null>(
    null,
  );
  const [profileConsent, setProfileConsent] = useState<ChatConsent | null>(
    null,
  );
  const [mode, setMode] = useState<ChatMode>('GENERAL');
  const [conversationId, setConversationId] = useState<number | null>(null);
  const [messages, setMessages] = useState<TranscriptMessage[]>([]);
  const [draft, setDraft] = useState('');
  const [knowledge, setKnowledge] = useState<ChatKnowledgeItem[]>([]);

  // Sourced titles for the FAQ. Static server content, no AI call; the FAQ works without it.
  useEffect(() => {
    const controller = new AbortController();
    getChatKnowledge(accessToken, controller.signal)
      .then(response => {
        if (controller.signal.aborted || !Array.isArray(response?.items)) return;
        setKnowledge(
          response.items.filter(
            item =>
              typeof item?.ref === 'string' &&
              typeof item.title === 'string' &&
              isSecurePolicyUrl(item.url),
          ),
        );
      })
      .catch(() => {});
    return () => controller.abort();
  }, [accessToken]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [consentKind, setConsentKind] = useState<AiChatConsentKind | null>(
    null,
  );
  const [pendingRevocation, setPendingRevocation] =
    useState<ChatConsent | null>(null);
  const [retryCount, setRetryCount] = useState(0);
  const requestGeneration = useRef(0);
  const activeController = useRef<AbortController | null>(null);
  const pendingSend = useRef<{ text: string; key: string } | null>(null);
  // Mirrors the on-screen general chat into memory only after the server has
  // said whether the message consent is still live.
  const transcriptChecked = useRef(false);
  const transcriptList = useRef<FlatList<TranscriptMessage>>(null);
  /** Set when an answer arrives; cleared once the list has scrolled to it. */
  const scrollToNewest = useRef(false);

  useEffect(() => {
    const controller = new AbortController();
    const generation = ++requestGeneration.current;
    activeController.current?.abort();
    activeController.current = controller;
    setCapabilities(null);
    setMessageConsent(null);
    setProfileConsent(null);
    setMode('GENERAL');
    setConversationId(null);
    setMessages([]);
    setDraft('');
    setError(null);
    setNotice(null);
    setConsentKind(null);
    setPendingRevocation(null);
    setBusy(false);
    pendingSend.current = null;
    transcriptChecked.current = false;

    if (role !== 'USER') {
      setStatus('disabled');
      return () => {
        controller.abort();
        requestGeneration.current += 1;
      };
    }

    if (!clientFeatureEnabled) {
      setStatus('disabled');
      getChatConsents(accessToken, undefined, familyId, controller.signal)
        .then(consents => {
          if (
            controller.signal.aborted ||
            generation !== requestGeneration.current
          )
            return;
          setMessageConsent(
            consents.find(consent =>
              isUnrevokedConsent(consent, 'AI_CHAT_MESSAGE_PROCESSING', null),
            ) ?? null,
          );
        })
        .catch(() => {
          if (
            controller.signal.aborted ||
            generation !== requestGeneration.current
          )
            return;
          setError(
            'Không thể kiểm tra quyền AI đã cấp. Hãy thử lại khi có mạng.',
          );
        });
      return () => {
        controller.abort();
        requestGeneration.current += 1;
      };
    }

    setStatus('checking');
    async function loadPermissions() {
      try {
        const serverCapabilities = await getChatCapabilities(
          accessToken,
          controller.signal,
        );
        if (
          controller.signal.aborted ||
          generation !== requestGeneration.current
        )
          return;
        setCapabilities(serverCapabilities);
        const consents = await getChatConsents(
          accessToken,
          undefined,
          familyId,
          controller.signal,
        );
        if (
          controller.signal.aborted ||
          generation !== requestGeneration.current
        )
          return;
        const unrevokedMessageConsent = consents.find(consent =>
          isUnrevokedConsent(consent, 'AI_CHAT_MESSAGE_PROCESSING', null),
        );
        const activeMessageConsent = consents.find(consent =>
          isLiveConsent(
            consent,
            'AI_CHAT_MESSAGE_PROCESSING',
            serverCapabilities.noticeVersion!,
            null,
          ),
        );
        if (unrevokedMessageConsent) setMessageConsent(unrevokedMessageConsent);
        if (!isChatCapabilitiesReady(serverCapabilities, 'GENERAL')) {
          setStatus('server-disabled');
          return;
        }
        if (activeMessageConsent) {
          const kept = historyKey
            ? recallGeneralChat<TranscriptMessage>(historyKey)
            : null;
          if (kept) {
            setConversationId(kept.conversationId);
            setMessages(kept.messages);
          }
          transcriptChecked.current = true;
          setStatus('ready');
        } else {
          transcriptChecked.current = true;
          if (historyKey) forgetGeneralChat();
          setStatus('consent-required');
        }
      } catch {
        if (
          controller.signal.aborted ||
          generation !== requestGeneration.current
        )
          return;
        setStatus('offline');
        setError(
          'Không thể kiểm tra quyền hoặc kết nối máy chủ. Chưa gửi câu hỏi.',
        );
      }
    }

    loadPermissions();
    return () => {
      controller.abort();
      activeController.current?.abort();
      activeController.current = null;
      requestGeneration.current += 1;
    };
  }, [accessToken, clientFeatureEnabled, familyId, historyKey, retryCount, role]);

  useEffect(() => {
    if (!historyKey || !transcriptChecked.current) return;
    if (mode === 'GENERAL' && conversationId !== null && messages.length > 0) {
      rememberGeneralChat(historyKey, { conversationId, messages });
    } else {
      forgetGeneralChat();
    }
  }, [conversationId, historyKey, messages, mode]);

  useEffect(() => {
    const subscription = BackHandler.addEventListener(
      'hardwareBackPress',
      () => {
        if (consentKind) {
          setConsentKind(null);
          return true;
        }
        return false;
      },
    );
    return () => subscription.remove();
  }, [consentKind]);

  const profileCanBeUsed =
    role === 'USER' &&
    profileId != null &&
    profileId > 0 &&
    Boolean(profileName?.trim()) &&
    canEditProfile;
  const messageGrantActive =
    messageConsent !== null &&
    Boolean(
      capabilities?.noticeVersion &&
        isLiveConsent(
          messageConsent,
          'AI_CHAT_MESSAGE_PROCESSING',
          capabilities.noticeVersion,
          null,
        ),
    );
  const profileGrantActive =
    profileConsent !== null &&
    Boolean(
      capabilities?.noticeVersion &&
        isLiveConsent(
          profileConsent,
          'AI_CHAT_PROFILE_CONTEXT',
          capabilities.noticeVersion,
          profileId ?? null,
        ),
    );
  const canSend =
    role === 'USER' &&
    clientFeatureEnabled &&
    status === 'ready' &&
    messageGrantActive &&
    (mode === 'GENERAL' ||
      (profileGrantActive &&
        profileCanBeUsed &&
        isChatCapabilitiesReady(capabilities, 'PROFILE')));
  const canUseProfileMode = messageGrantActive;

  async function openProfileContext() {
    if (!profileCanBeUsed || !messageConsent || !capabilities) return;
    if (!isChatCapabilitiesReady(capabilities, 'PROFILE')) {
      setNotice('Máy chủ chưa bật chế độ dùng hồ sơ. Đang ở Tư vấn chung.');
      return;
    }
    setError(null);
    setNotice(null);
    setBusy(true);
    const controller = new AbortController();
    activeController.current?.abort();
    activeController.current = controller;
    try {
      const consents = await getChatConsents(
        accessToken,
        profileId,
        familyId,
        controller.signal,
      );
      const activeProfileConsent = consents.find(consent =>
        isLiveConsent(
          consent,
          'AI_CHAT_PROFILE_CONTEXT',
          capabilities.noticeVersion!,
          profileId!,
        ),
      );
      if (controller.signal.aborted) return;
      if (activeProfileConsent) {
        setProfileConsent(activeProfileConsent);
        setMessages([]);
        setConversationId(null);
        setMode('PROFILE');
      } else {
        setConsentKind('PROFILE');
      }
    } catch {
      if (!controller.signal.aborted) {
        setError('Không thể kiểm tra quyền hồ sơ. Hồ sơ chưa được dùng.');
      }
    } finally {
      if (!controller.signal.aborted) setBusy(false);
    }
  }

  function askQuestion(question: string) {
    setDraft(question);
    submitMessage(false, question);
  }

  async function submitMessage(retry = false, question?: string) {
    const text = (question ?? draft).trim();
    if (!canSend || !text || busy) return;
    if (!messageConsent || !capabilities?.noticeVersion) return;
    if (
      !isLiveConsent(
        messageConsent,
        'AI_CHAT_MESSAGE_PROCESSING',
        capabilities.noticeVersion,
        null,
      )
    ) {
      setStatus('consent-required');
      setError(
        'Quyền xử lý tin nhắn đã hết hạn. Xin quyền lại để gửi câu hỏi.',
      );
      return;
    }
    const targetProfileId = mode === 'PROFILE' ? profileId ?? null : null;
    if (mode === 'PROFILE' && targetProfileId === null) return;
    if (
      mode === 'PROFILE' &&
      (!profileConsent ||
        !isLiveConsent(
          profileConsent,
          'AI_CHAT_PROFILE_CONTEXT',
          capabilities.noticeVersion,
          targetProfileId,
        ))
    ) {
      setProfileConsent(null);
      setMode('GENERAL');
      setMessages([]);
      setConversationId(null);
      pendingSend.current = null;
      setError('Quyền dùng hồ sơ đã hết hạn. Đang ở Tư vấn chung.');
      return;
    }
    const existing = pendingSend.current;
    const idempotencyKey =
      retry && existing?.text === text ? existing.key : makeIdempotencyKey();
    pendingSend.current = { text, key: idempotencyKey };
    setBusy(true);
    setError(null);
    setNotice(null);
    const controller = new AbortController();
    activeController.current?.abort();
    activeController.current = controller;
    const generation = requestGeneration.current;
    const requestMode = mode;
    try {
      const response = await sendChatMessage(
        accessToken,
        requestMode === 'PROFILE'
          ? {
              message: text,
              mode: 'PROFILE',
              profileId: targetProfileId as number,
              conversationId,
            }
          : { message: text, mode: 'GENERAL', conversationId },
        idempotencyKey,
        familyId,
        controller.signal,
      );
      if (controller.signal.aborted || generation !== requestGeneration.current)
        return;
      if (!isSafeResponse(response, requestMode, targetProfileId)) {
        setError(
          'Phản hồi không khớp với chế độ đã chọn. Nội dung chưa được hiển thị.',
        );
        return;
      }
      setConversationId(response.conversationId);
      scrollToNewest.current = true;
      setMessages(current => [
        ...current,
        { id: `user-${response.messageId}`, role: 'user', text },
        {
          id: `assistant-${response.messageId}`,
          messageId: response.messageId,
          role: 'assistant',
          text: response.reply,
          structured: response.structured,
          sources: response.sources,
        },
      ]);
      setDraft('');
      pendingSend.current = null;
    } catch (requestError) {
      if (controller.signal.aborted || generation !== requestGeneration.current)
        return;
      if (
        requestError instanceof ApiError &&
        (requestError.status === 403 ||
          requestError.code === 'CONSENT_REVOKED' ||
          requestError.code === 'CHAT_CONTEXT_MISMATCH') &&
        requestMode === 'PROFILE'
      ) {
        setMode('GENERAL');
        setProfileConsent(null);
        setMessages([]);
        setConversationId(null);
        pendingSend.current = null;
        setNotice('Quyền dùng hồ sơ đã kết thúc. Đang ở Tư vấn chung.');
      } else if (
        requestError instanceof ApiError &&
        (requestError.status === 403 ||
          requestError.code === 'CHAT_CONSENT_REQUIRED' ||
          requestError.code === 'CONSENT_REVOKED') &&
        requestMode === 'GENERAL'
      ) {
        setMessageConsent(null);
        setStatus('consent-required');
        pendingSend.current = null;
      } else if (
        requestError instanceof ApiError &&
        requestError.code === 'CHAT_CONTEXT_MISMATCH'
      ) {
        setMode('GENERAL');
        setProfileConsent(null);
        setMessages([]);
        setConversationId(null);
        pendingSend.current = null;
      }
      setError(safeRequestError(requestError, requestMode));
    } finally {
      if (
        !controller.signal.aborted &&
        generation === requestGeneration.current
      ) {
        setBusy(false);
      }
    }
  }

  async function performRevoke(consent: ChatConsent) {
    activeController.current?.abort();
    requestGeneration.current += 1;
    setBusy(false);
    if (consent.purpose === 'AI_CHAT_PROFILE_CONTEXT') {
      setMode('GENERAL');
      setProfileConsent(null);
      setMessages([]);
      setConversationId(null);
      setDraft('');
      pendingSend.current = null;
    } else {
      setMessageConsent(null);
      setMode('GENERAL');
      setMessages([]);
      setConversationId(null);
      setDraft('');
      pendingSend.current = null;
      setStatus('consent-required');
    }
    setPendingRevocation(consent);
    setError(null);
    const controller = new AbortController();
    try {
      await revokeChatConsent(
        accessToken,
        consent.id,
        familyId,
        controller.signal,
      );
      setPendingRevocation(null);
      setConsentKind(null);
      setNotice('Quyền đã được máy chủ xác nhận thu hồi.');
    } catch (requestError) {
      setError(
        'Đã khóa ngữ cảnh trên thiết bị, nhưng chưa xác nhận thu hồi trên máy chủ. Thử lại khi có mạng.',
      );
      throw requestError;
    }
  }

  async function retryRevocation() {
    if (!pendingRevocation) return;
    setBusy(true);
    try {
      await performRevoke(pendingRevocation);
    } catch {
      // The accessible error remains visible until the server confirms revoke.
    } finally {
      setBusy(false);
    }
  }

  function enterProfileWithConsent(consent: ChatConsent) {
    if (
      consent.purpose !== 'AI_CHAT_PROFILE_CONTEXT' ||
      consent.profileId !== profileId ||
      !capabilities?.noticeVersion ||
      !isLiveConsent(
        consent,
        'AI_CHAT_PROFILE_CONTEXT',
        capabilities.noticeVersion,
        profileId ?? null,
      )
    ) {
      setConsentKind(null);
      setNotice('Quyền hồ sơ chưa có hiệu lực. Đang ở Tư vấn chung.');
      return;
    }
    setProfileConsent(consent);
    setMessages([]);
    setConversationId(null);
    setMode('PROFILE');
    setConsentKind(null);
    setDraft('');
    pendingSend.current = null;
  }

  function handleConsentGranted(consent: ChatConsent) {
    if (consent.purpose === 'AI_CHAT_MESSAGE_PROCESSING') {
      if (
        !capabilities?.noticeVersion ||
        !isLiveConsent(
          consent,
          'AI_CHAT_MESSAGE_PROCESSING',
          capabilities.noticeVersion,
          null,
        )
      ) {
        setConsentKind(null);
        setStatus('consent-required');
        setNotice('Máy chủ chưa xác nhận quyền xử lý tin nhắn.');
        return;
      }
      setMessageConsent(consent);
      setMode('GENERAL');
      setConversationId(null);
      setStatus('ready');
      setConsentKind(null);
      setNotice('Bạn đang ở Tư vấn chung. Không có dữ liệu hồ sơ được gửi.');
      return;
    }
    if (!profileCanBeUsed || consent.profileId !== profileId) {
      setConsentKind(null);
      setNotice('Hồ sơ đã thay đổi. Quyền vừa nhận chưa được áp dụng.');
      return;
    }
    setProfileConsent(consent);
    enterProfileWithConsent(consent);
  }

  function openConsent(kind: AiChatConsentKind) {
    setError(null);
    setNotice(null);
    setConsentKind(kind);
  }

  function updateDraft(value: string) {
    if (pendingSend.current && pendingSend.current.text !== value.trim()) {
      pendingSend.current = null;
    }
    setDraft(value);
  }

  if (role !== 'USER') {
    return (
      <View
        accessibilityRole="alert"
        style={[styles.unavailable, { backgroundColor: colors.background }]}
      >
        <Text style={[styles.body, { color: colors.textSecondary }]}>
          Trợ lý sức khỏe chỉ dành cho tài khoản người dùng.
        </Text>
      </View>
    );
  }

  if (consentKind) {
    const currentConsent =
      consentKind === 'PROFILE'
        ? pendingRevocation?.purpose === 'AI_CHAT_PROFILE_CONTEXT'
          ? pendingRevocation
          : profileConsent
        : pendingRevocation?.purpose === 'AI_CHAT_MESSAGE_PROCESSING'
        ? pendingRevocation
        : messageConsent;
    return (
      <AiChatConsentScreen
        accessToken={accessToken}
        colors={colors}
        familyId={familyId}
        kind={consentKind}
        capabilities={capabilities}
        profileId={profileId}
        profileName={profileName}
        canUseProfile={profileCanBeUsed}
        currentConsent={currentConsent}
        onBack={() => setConsentKind(null)}
        onContinueGeneral={() => {
          if (mode === 'PROFILE') {
            setMode('GENERAL');
            setMessages([]);
            setConversationId(null);
            setDraft('');
            pendingSend.current = null;
          }
          setConsentKind(null);
        }}
        onConsentGranted={handleConsentGranted}
        onRevoke={performRevoke}
      />
    );
  }

  const canShowFaq =
    status === 'disabled' ||
    status === 'checking' ||
    status === 'server-disabled' ||
    status === 'offline' ||
    status === 'consent-required';

  return (
    <KeyboardAvoidingView
      behavior={Platform.OS === 'ios' ? 'padding' : 'height'}
      style={[styles.screen, { backgroundColor: colors.background }]}
    >
      <View style={[styles.header, { borderBottomColor: colors.surfaceMuted }]}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Quay lại"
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
          numberOfLines={2}
          style={[styles.headerTitle, { color: colors.text }]}
        >
          Trợ lý sức khỏe
        </Text>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Quyền riêng tư và quyền đồng ý"
          hitSlop={4}
          onPress={() => openConsent('MESSAGE')}
          style={({ pressed }) => [
            styles.iconButton,
            pressed && styles.pressed,
          ]}
        >
          <Glyph name="shield" color={colors.primary} />
        </Pressable>
      </View>

      <View
        style={[styles.context, { borderBottomColor: colors.surfaceMuted }]}
      >
        <Text style={[styles.contextText, { color: colors.textSecondary }]}>
          Gia đình: {familyName?.trim() || 'Hồ sơ cá nhân'}
        </Text>
        <Text style={[styles.contextText, { color: colors.textSecondary }]}>
          Chăm sóc: {profileName?.trim() || 'Chưa chọn hồ sơ'}
        </Text>
        <View style={styles.modeRow}>
          <View
            accessibilityRole="text"
            accessibilityLabel={
              mode === 'PROFILE'
                ? `Dựa trên hồ sơ của ${profileName}`
                : 'Tư vấn chung, không truy cập hồ sơ'
            }
            style={[
              styles.modeChip,
              {
                backgroundColor:
                  mode === 'PROFILE'
                    ? domainColors.ai.surface
                    : colors.primarySoft,
              },
            ]}
          >
            <Text
              style={[
                styles.modeChipText,
                {
                  color:
                    mode === 'PROFILE'
                      ? domainColors.ai.primary
                      : colors.primaryStrong,
                },
              ]}
            >
              {mode === 'PROFILE'
                ? `Dựa trên hồ sơ của ${profileName}`
                : 'Tư vấn chung'}
            </Text>
          </View>
          {mode === 'PROFILE' && profileConsent ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Dừng dùng hồ sơ và thu hồi quyền"
              disabled={busy}
              onPress={() => {
                const consent = profileConsent;
                setConsentKind(null);
                setBusy(true);
                performRevoke(consent)
                  .catch(() => {})
                  .finally(() => setBusy(false));
              }}
              style={({ pressed }) => [
                styles.contextAction,
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.contextActionText, { color: colors.error }]}>
                Dừng dùng hồ sơ
              </Text>
            </Pressable>
          ) : mode === 'GENERAL' && messageConsent ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={
                profileCanBeUsed
                  ? `Xin quyền dùng hồ sơ của ${profileName}`
                  : 'Cần chọn hồ sơ có quyền quản lý trước khi dùng hồ sơ'
              }
              accessibilityState={{
                disabled:
                  busy ||
                  !profileCanBeUsed ||
                  status !== 'ready' ||
                  !canUseProfileMode,
              }}
              disabled={
                busy ||
                !profileCanBeUsed ||
                status !== 'ready' ||
                !canUseProfileMode
              }
              onPress={openProfileContext}
              style={({ pressed }) => [
                styles.contextAction,
                pressed && styles.pressed,
              ]}
            >
              <Text
                style={[
                  styles.contextActionText,
                  {
                    color:
                      profileCanBeUsed &&
                      status === 'ready' &&
                      canUseProfileMode
                        ? colors.primary
                        : colors.textMuted,
                  },
                ]}
              >
                Dùng hồ sơ
              </Text>
            </Pressable>
          ) : null}
        </View>
        {mode === 'GENERAL' && !profileCanBeUsed ? (
          <Text style={[styles.contextHint, { color: colors.textMuted }]}>
            Chọn hồ sơ bạn có quyền quản lý trong mục Gia đình để xin quyền
            riêng.
          </Text>
        ) : null}
      </View>

      {status === 'checking' ? (
        <View
          accessibilityRole="progressbar"
          accessibilityLabel="Đang kiểm tra trạng thái AI và quyền đồng ý"
          accessibilityLiveRegion="polite"
          style={styles.loadingState}
        >
          <ActivityIndicator color={colors.primary} />
          <Text style={[styles.body, { color: colors.textSecondary }]}>
            Đang kiểm tra quyền và trạng thái dịch vụ…
          </Text>
        </View>
      ) : null}

      {error ? (
        <View
          accessibilityRole="alert"
          accessibilityLiveRegion="assertive"
          style={[
            styles.errorBanner,
            { backgroundColor: domainColors.danger.surface },
          ]}
        >
          <Text style={[styles.errorText, { color: colors.error }]}>
            {error}
          </Text>
          {pendingRevocation ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Thử thu hồi quyền lại"
              disabled={busy}
              onPress={retryRevocation}
              style={({ pressed }) => [
                styles.smallButton,
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.smallButtonText, { color: colors.error }]}>
                Thử thu hồi lại
              </Text>
            </Pressable>
          ) : status === 'offline' ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Thử kết nối lại"
              disabled={busy}
              onPress={() => {
                setError(null);
                setRetryCount(value => value + 1);
              }}
              style={({ pressed }) => [
                styles.smallButton,
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.smallButtonText, { color: colors.error }]}>
                Thử lại
              </Text>
            </Pressable>
          ) : null}
        </View>
      ) : null}
      {notice ? (
        <Text
          accessibilityLiveRegion="polite"
          style={[styles.notice, { color: colors.textSecondary }]}
        >
          {notice}
        </Text>
      ) : null}

      <FlatList
        ref={transcriptList}
        data={messages}
        onContentSizeChange={() => {
          if (!scrollToNewest.current || messages.length < 2) return;
          scrollToNewest.current = false;
          const answer = messages[messages.length - 1];
          if (answer.structured?.safety.needsEmergency) {
            // The emergency card and "Gọi 115" close the answer: show them at once.
            transcriptList.current?.scrollToEnd({ animated: true });
            return;
          }
          // Otherwise start at the question, so the answer reads from its top.
          transcriptList.current?.scrollToIndex({
            index: messages.length - 2,
            viewPosition: 0,
            animated: true,
          });
        }}
        onScrollToIndexFailed={({ index }) => {
          // The new rows are not measured yet: render them, then try again.
          transcriptList.current?.scrollToEnd({ animated: false });
          setTimeout(
            () =>
              transcriptList.current?.scrollToIndex({ index, viewPosition: 0 }),
            100,
          );
        }}
        keyExtractor={item => item.id}
        renderItem={({ item, index }) => (
          <TranscriptBubble
            item={item}
            colors={colors}
            onOpenBooking={onOpenBooking}
            followUps={
              index === messages.length - 1 && item.role === 'assistant'
                ? item.structured?.followUpQuestions?.slice(
                    0,
                    MAX_FOLLOW_UP_CHIPS,
                  )
                : undefined
            }
            onAsk={canSend ? askQuestion : undefined}
            busy={busy}
            onFeedback={
              canSend && accessToken
                ? (messageId, rating, reason) =>
                    sendChatFeedback(
                      accessToken,
                      messageId,
                      reason ? { rating, reason } : { rating },
                      familyId,
                    ).then(() => undefined)
                : undefined
            }
          />
        )}
        contentContainerStyle={[
          styles.transcript,
          messages.length === 0 && styles.transcriptEmpty,
        ]}
        keyboardShouldPersistTaps="handled"
        showsVerticalScrollIndicator={false}
        ListEmptyComponent={
          canShowFaq ? (
            <FaqContent
              status={status}
              colors={colors}
              knowledge={knowledge}
              onStart={() => openConsent('MESSAGE')}
              onOpenBooking={onOpenBooking}
            />
          ) : (
            <View style={styles.emptyChat}>
              <Text style={[styles.emptyTitle, { color: colors.text }]}>
                {mode === 'PROFILE'
                  ? `Hỏi về hồ sơ của ${profileName}`
                  : 'Bạn có thể bắt đầu bằng một câu hỏi'}
              </Text>
              <Text style={[styles.body, { color: colors.textSecondary }]}>
                {mode === 'PROFILE'
                  ? 'Chỉ các loại dữ liệu bạn đã chọn mới được phép dùng trong phiên mới này.'
                  : 'Tư vấn chung không truy cập thông tin hồ sơ sức khỏe.'}
              </Text>
              {canSend ? (
                <QuestionChips
                  questions={STARTER_QUESTIONS[mode]}
                  colors={colors}
                  disabled={busy}
                  onAsk={askQuestion}
                />
              ) : null}
            </View>
          )
        }
      />

      {canSend ? (
        <View
          style={[
            styles.composer,
            {
              backgroundColor: colors.surface,
              borderTopColor: colors.surfaceMuted,
            },
          ]}
        >
          <Text style={[styles.inputLabel, { color: colors.textSecondary }]}>
            Câu hỏi của bạn
          </Text>
          <View style={styles.composerRow}>
            <TextInput
              accessibilityLabel="Câu hỏi của bạn"
              accessibilityHint="Tối đa 4.000 ký tự. Nội dung được gửi khi bạn nhấn Gửi."
              editable={!busy}
              maxLength={4000}
              multiline
              onChangeText={updateDraft}
              placeholder="Nhập câu hỏi…"
              placeholderTextColor={colors.textMuted}
              style={[
                styles.input,
                {
                  color: colors.text,
                  backgroundColor: colors.surfaceLow,
                  borderColor: colors.outline,
                },
              ]}
              value={draft}
            />
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={busy ? 'Đang gửi câu hỏi' : 'Gửi câu hỏi'}
              accessibilityState={{ disabled: busy || !draft.trim() }}
              disabled={busy || !draft.trim()}
              onPress={() => submitMessage()}
              style={({ pressed }) => [
                styles.sendButton,
                { backgroundColor: colors.primary },
                (busy || !draft.trim()) && styles.disabled,
                pressed && !busy && styles.pressed,
              ]}
            >
              {busy ? (
                <ActivityIndicator color={colors.onPrimary} />
              ) : (
                <Text style={[styles.sendText, { color: colors.onPrimary }]}>
                  Gửi
                </Text>
              )}
            </Pressable>
          </View>
          {error && pendingSend.current?.text === draft.trim() ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Thử gửi lại cùng mã yêu cầu"
              disabled={busy}
              onPress={() => submitMessage(true)}
              style={({ pressed }) => [
                styles.retryLink,
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.retryText, { color: colors.primary }]}>
                Thử gửi lại
              </Text>
            </Pressable>
          ) : null}
        </View>
      ) : status === 'consent-required' ||
        (status === 'ready' &&
          ((!messageGrantActive && mode === 'GENERAL') ||
            (mode === 'PROFILE' && !profileGrantActive))) ? (
        <View
          style={[
            styles.bottomAction,
            {
              backgroundColor: colors.surface,
              borderTopColor: colors.surfaceMuted,
            },
          ]}
        >
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={
              mode === 'PROFILE' && messageGrantActive && profileConsent
                ? 'Mở giải thích quyền dùng hồ sơ'
                : 'Mở giải thích quyền xử lý tin nhắn'
            }
            onPress={() =>
              openConsent(
                messageGrantActive && mode === 'PROFILE' && profileConsent
                  ? 'PROFILE'
                  : 'MESSAGE',
              )
            }
            style={({ pressed }) => [
              styles.primaryButton,
              { backgroundColor: colors.primary },
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.primaryText, { color: colors.onPrimary }]}>
              {messageGrantActive && mode === 'PROFILE' && profileConsent
                ? 'Cập nhật quyền hồ sơ'
                : 'Bắt đầu hỏi AI'}
            </Text>
          </Pressable>
        </View>
      ) : null}
    </KeyboardAvoidingView>
  );
}

function FaqContent({
  status,
  colors,
  knowledge = [],
  onStart,
  onOpenBooking,
}: {
  status: ScreenStatus;
  colors: MediCareColors;
  knowledge?: ChatKnowledgeItem[];
  onStart: () => void;
  onOpenBooking?: () => void;
}) {
  const title =
    status === 'offline'
      ? 'Chưa có kết nối với dịch vụ'
      : status === 'server-disabled'
      ? 'AI chưa được bật trên máy chủ'
      : status === 'checking'
      ? 'Thông tin hỏi đáp'
      : status === 'consent-required'
      ? 'Cần bạn đồng ý trước khi hỏi AI'
      : 'Trợ lý sức khỏe chưa sẵn sàng';
  const description =
    status === 'offline'
      ? 'Các câu hỏi thường gặp này có sẵn ngoại tuyến. Câu hỏi của bạn chưa được gửi.'
      : status === 'server-disabled'
      ? 'Máy chủ chưa cho phép sử dụng AI. Bạn vẫn có thể xem thông tin tĩnh bên dưới.'
      : status === 'consent-required'
      ? 'AI chỉ xử lý câu hỏi sau khi bạn đồng ý. Trong lúc chờ, thông tin bên dưới vẫn dùng được.'
      : 'Hiện chỉ có thông tin tĩnh. Không có câu trả lời AI giả lập.';
  return (
    <View style={styles.faqContainer}>
      <View style={styles.faqIntro}>
        <Text style={[styles.emptyTitle, { color: colors.text }]}>{title}</Text>
        <Text style={[styles.body, { color: colors.textSecondary }]}>
          {description}
        </Text>
      </View>
      <View
        accessibilityRole="summary"
        style={[
          styles.emergency,
          { backgroundColor: domainColors.danger.surface },
        ]}
      >
        <Text style={[styles.emergencyTitle, { color: colors.error }]}>
          Gọi 115 ngay khi có dấu hiệu
        </Text>
        {emergencySigns.map(sign => (
          <Text key={sign} style={[styles.body, { color: colors.text }]}>
            • {sign}
          </Text>
        ))}
        <SafetyActions
          actions={['go_emergency', 'book_doctor']}
          colors={colors}
          onOpenBooking={onOpenBooking}
        />
      </View>
      {localFaqs.map(item => (
        <View
          key={item.question}
          style={[styles.faqItem, { backgroundColor: colors.surface }]}
        >
          <Text style={[styles.faqQuestion, { color: colors.text }]}>
            {item.question}
          </Text>
          <Text style={[styles.body, { color: colors.textSecondary }]}>
            {item.answer}
          </Text>
        </View>
      ))}
      {knowledge.length ? (
        <View style={[styles.faqItem, { backgroundColor: colors.surface }]}>
          <Text style={[styles.faqQuestion, { color: colors.text }]}>
            Tài liệu tham khảo có nguồn
          </Text>
          {knowledge.map(item => (
            <SourceItem
              key={item.ref}
              source={{
                ref: item.ref,
                kind: 'KNOWLEDGE',
                title: item.title,
                url: item.url,
                reviewedAt: item.reviewedAt,
              }}
              colors={colors}
            />
          ))}
        </View>
      ) : null}
      {status === 'disabled' || status === 'server-disabled' ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Xem thông tin quyền riêng tư"
          onPress={onStart}
          style={({ pressed }) => [
            styles.secondaryButton,
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.secondaryButtonText, { color: colors.primary }]}>
            Xem quyền riêng tư
          </Text>
        </Pressable>
      ) : null}
    </View>
  );
}

function QuestionChips({
  questions,
  colors,
  disabled,
  onAsk,
}: {
  questions: readonly string[];
  colors: MediCareColors;
  disabled: boolean;
  onAsk: (question: string) => void;
}) {
  return (
    <View style={styles.questionChips}>
      {questions.map(question => (
        <Pressable
          key={question}
          accessibilityRole="button"
          accessibilityLabel={`Hỏi: ${question}`}
          accessibilityState={{ disabled }}
          disabled={disabled}
          onPress={() => onAsk(question)}
          style={({ pressed }) => [
            styles.questionChip,
            {
              backgroundColor: colors.surfaceLow,
              borderColor: colors.outline,
            },
            disabled && styles.disabled,
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.questionChipText, { color: colors.primary }]}>
            {question}
          </Text>
        </Pressable>
      ))}
    </View>
  );
}

function TranscriptBubble({
  item,
  colors,
  onOpenBooking,
  followUps,
  onAsk,
  busy = false,
  onFeedback,
}: {
  item: TranscriptMessage;
  colors: MediCareColors;
  onOpenBooking?: () => void;
  followUps?: string[];
  onAsk?: (question: string) => void;
  busy?: boolean;
  onFeedback?: (
    messageId: number,
    rating: 'UP' | 'DOWN',
    reason?: 'WRONG_INFO' | 'NOT_RELEVANT' | 'HARD_TO_UNDERSTAND' | 'OTHER',
  ) => Promise<void>;
}) {
  const note = item.structured?.safety ? safetyNote(item.structured.safety) : null;
  const isUser = item.role === 'user';
  const structured = item.structured;
  return (
    <View
      style={[
        styles.messageRow,
        isUser ? styles.userMessageRow : styles.assistantMessageRow,
      ]}
    >
      <View
        style={[
          styles.messageBubble,
          isUser
            ? { backgroundColor: colors.primary }
            : {
                backgroundColor: colors.surface,
                borderColor: colors.border,
              },
        ]}
      >
        <Text
          style={[
            styles.messageLabel,
            { color: isUser ? colors.onPrimary : domainColors.ai.primary },
          ]}
        >
          {isUser ? 'Bạn' : 'Trợ lý sức khỏe'}
        </Text>
        <Text
          selectable
          style={[
            styles.messageText,
            { color: isUser ? colors.onPrimary : colors.text },
          ]}
        >
          {structured?.summary ? `${structured.summary}\n\n` : ''}
          {item.text}
        </Text>
        {structured?.advice?.length ? (
          <View style={styles.adviceList}>
            {structured.advice.map((advice, index) => (
              <Text
                key={`${index}-${advice}`}
                style={[styles.body, { color: colors.text }]}
              >
                • {advice}
              </Text>
            ))}
          </View>
        ) : null}
        {structured?.safety?.needsEmergency ? (
          <View
            accessibilityRole="alert"
            style={[
              styles.emergency,
              { backgroundColor: domainColors.danger.surface },
            ]}
          >
            <Text style={[styles.emergencyTitle, { color: colors.error }]}>
              Cần hỗ trợ y tế khẩn cấp
            </Text>
            <Text style={[styles.body, { color: colors.text }]}>
              {structured.safety.disclaimer} Liên hệ cấp cứu hoặc cơ sở y tế tại
              nơi bạn ở.
            </Text>
          </View>
        ) : structured?.safety?.needsDoctor ? (
          <Text style={[styles.safetyText, { color: colors.textSecondary }]}>
            {structured.safety.disclaimer}
          </Text>
        ) : null}
        {structured ? (
          <SafetyActions
            actions={structured.recommendedActions}
            colors={colors}
            onOpenBooking={onOpenBooking}
          />
        ) : null}
        {item.sources?.length ? (
          <View
            style={[styles.sources, { borderTopColor: colors.surfaceMuted }]}
          >
            <Text
              style={[styles.sourceHeading, { color: colors.textSecondary }]}
            >
              Nguồn
            </Text>
            {item.sources.map(source => (
              <SourceItem key={source.ref} source={source} colors={colors} />
            ))}
          </View>
        ) : null}
        {note ? (
          <Text style={[styles.safetyNote, { color: colors.textMuted }]}>
            {note}
          </Text>
        ) : null}
        {!isUser && item.messageId && onFeedback ? (
          <ChatFeedbackBar
            messageId={item.messageId}
            colors={colors}
            onSubmit={(rating, reason) =>
              onFeedback(item.messageId as number, rating, reason)
            }
          />
        ) : null}
      </View>
      {followUps?.length && onAsk ? (
        <QuestionChips
          questions={followUps}
          colors={colors}
          disabled={busy}
          onAsk={onAsk}
        />
      ) : null}
    </View>
  );
}

// The backend labels profile facts in English for the model prompt.
const profileSourceTitles: Record<string, string> = {
  'Age group': 'Nhóm tuổi',
  'Reported allergies': 'Dị ứng đã khai báo',
  'Reported chronic conditions': 'Bệnh nền đã khai báo',
  'Saved medication schedule': 'Lịch thuốc đã lưu',
  'Saved vaccination plan': 'Kế hoạch tiêm chủng đã lưu',
  'Saved vaccination dose': 'Mũi tiêm đã lưu',
  'Saved growth measurement': 'Chỉ số tăng trưởng đã lưu',
};

export function profileSourceTitle(title: string): string {
  return profileSourceTitles[title] ?? title;
}

export function sourceDate(value?: string | null): string {
  if (!value) return '';
  if (/^\d{4}-\d{2}-\d{2}$/.test(value)) return displayIsoDate(value);
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : formatDisplayDate(date);
}

function SourceItem({
  source,
  colors,
}: {
  source: ChatSource;
  colors: MediCareColors;
}) {
  const date = sourceDate(
    source.kind === 'PROFILE' ? source.updatedAt : source.reviewedAt,
  );
  const title =
    source.kind === 'PROFILE' ? profileSourceTitle(source.title) : source.title;
  const label = `${
    source.kind === 'PROFILE' ? 'Hồ sơ' : 'Kiến thức'
  }: ${title}${date ? `, cập nhật ${date}` : ''}`;
  const canOpen = isSecurePolicyUrl(source.url);
  const content = (
    <>
      <Text style={[styles.sourceText, { color: colors.primary }]}>
        {label}
      </Text>
      {canOpen ? (
        <Glyph name="arrowRight" color={colors.primary} size={16} />
      ) : null}
    </>
  );
  if (!canOpen) {
    return (
      <View accessibilityLabel={label} style={styles.sourceItem}>
        {content}
      </View>
    );
  }
  return (
    <Pressable
      accessibilityRole="link"
      accessibilityLabel={label}
      onPress={() => Linking.openURL(source.url!).catch(() => {})}
      style={({ pressed }) => [styles.sourceItem, pressed && styles.pressed]}
    >
      {content}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  unavailable: { flex: 1, justifyContent: 'center', padding: spacing.lg },
  header: {
    minHeight: 58,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
    paddingHorizontal: spacing.xs,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  iconButton: {
    minWidth: 48,
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
    borderRadius: radius.pill,
  },
  headerTitle: { ...typography.section, flex: 1, flexShrink: 1 },
  context: {
    gap: spacing.xxs,
    paddingHorizontal: spacing.md,
    paddingTop: spacing.xs,
    paddingBottom: spacing.sm,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  contextText: { ...typography.bodySmall, flexShrink: 1 },
  modeRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: spacing.xs,
  },
  modeChip: {
    minHeight: 34,
    maxWidth: '100%',
    justifyContent: 'center',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xxs,
  },
  modeChipText: { ...typography.label, fontSize: 13, flexShrink: 1 },
  questionChips: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.xs,
    marginTop: spacing.sm,
  },
  questionChip: {
    minHeight: 48,
    maxWidth: '100%',
    justifyContent: 'center',
    borderRadius: radius.pill,
    borderWidth: 1,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  questionChipText: { ...typography.label, flexShrink: 1 },
  safetyNote: { ...typography.bodySmall },
  contextAction: {
    minHeight: 44,
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
  },
  contextActionText: { ...typography.label, fontSize: 13 },
  contextHint: { ...typography.bodySmall },
  loadingState: {
    minHeight: 72,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingHorizontal: spacing.md,
  },
  errorBanner: {
    gap: spacing.xs,
    marginHorizontal: spacing.sm,
    marginTop: spacing.xs,
    borderRadius: radius.sm,
    padding: spacing.sm,
  },
  errorText: { ...typography.bodySmall },
  notice: {
    ...typography.bodySmall,
    paddingHorizontal: spacing.md,
    paddingTop: spacing.xs,
  },
  smallButton: {
    minHeight: 44,
    justifyContent: 'center',
    alignSelf: 'flex-start',
  },
  smallButtonText: { ...typography.label },
  transcript: {
    flexGrow: 1,
    gap: spacing.sm,
    padding: spacing.md,
    paddingBottom: spacing.sm,
  },
  transcriptEmpty: { justifyContent: 'center' },
  emptyChat: {
    gap: spacing.xs,
    alignItems: 'flex-start',
    paddingVertical: spacing.xl,
  },
  emptyTitle: { ...typography.section },
  body: { ...typography.bodySmall, flexShrink: 1 },
  faqContainer: { gap: spacing.sm, width: '100%', paddingVertical: spacing.xs },
  faqIntro: { gap: spacing.xs, paddingBottom: spacing.xs },
  faqItem: { gap: spacing.xs, borderRadius: radius.sm, padding: spacing.sm },
  faqQuestion: { ...typography.label },
  messageRow: { width: '100%', flexDirection: 'row' },
  userMessageRow: { justifyContent: 'flex-end' },
  assistantMessageRow: { flexDirection: 'column', alignItems: 'flex-start' },
  messageBubble: {
    maxWidth: '92%',
    gap: spacing.xs,
    borderWidth: StyleSheet.hairlineWidth,
    borderRadius: radius.md,
    padding: spacing.sm,
  },
  messageLabel: { ...typography.label },
  messageText: { ...typography.body, flexShrink: 1 },
  adviceList: { gap: spacing.xs },
  safetyText: { ...typography.bodySmall },
  emergency: { gap: spacing.xs, borderRadius: radius.sm, padding: spacing.sm },
  emergencyTitle: { ...typography.label },
  sources: {
    gap: spacing.xxs,
    paddingTop: spacing.xs,
    borderTopWidth: StyleSheet.hairlineWidth,
  },
  sourceHeading: { ...typography.overline },
  sourceItem: {
    minHeight: 40,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.xs,
  },
  sourceText: { ...typography.bodySmall, flex: 1 },
  composer: {
    gap: spacing.xs,
    borderTopWidth: StyleSheet.hairlineWidth,
    padding: spacing.sm,
    paddingBottom: spacing.xs,
  },
  inputLabel: { ...typography.label },
  composerRow: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    gap: spacing.xs,
  },
  input: {
    ...typography.body,
    flex: 1,
    minHeight: 48,
    maxHeight: 148,
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    paddingTop: spacing.xs,
    paddingBottom: spacing.xs,
  },
  sendButton: {
    minWidth: 64,
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
  },
  sendText: { ...typography.label },
  retryLink: {
    minHeight: 44,
    justifyContent: 'center',
    alignSelf: 'flex-start',
    paddingHorizontal: spacing.xs,
  },
  retryText: { ...typography.label },
  bottomAction: {
    borderTopWidth: StyleSheet.hairlineWidth,
    padding: spacing.sm,
  },
  primaryButton: {
    minHeight: 52,
    alignItems: 'center',
    justifyContent: 'center',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
  },
  primaryText: { ...typography.label },
  secondaryButton: {
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
    borderColor: domainColors.ai.primary,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
  },
  secondaryButtonText: { ...typography.label },
  safetyActions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.xs,
    marginTop: spacing.xs,
  },
  actionButton: {
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
  },
  actionText: { ...typography.label },
  disabled: { opacity: 0.48 },
  pressed: { opacity: 0.76 },
});
