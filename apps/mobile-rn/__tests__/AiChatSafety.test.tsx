import React from 'react';
import { Linking, Text, TextInput } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import {
  getChatCapabilities,
  getChatConsents,
  revokeChatConsent,
  sendChatMessage,
  type ChatConsent,
  type ChatSendResponse,
} from '../src/api/aiChat';
import { AiChatScreen } from '../src/screens/AiChatScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/aiChat', () => ({
  getChatCapabilities: jest.fn(),
  getChatConsents: jest.fn(),
  revokeChatConsent: jest.fn(),
  sendChatMessage: jest.fn(),
  createChatConsent: jest.fn(),
  getChatKnowledge: jest.fn().mockResolvedValue({ items: [] }),
  sendChatFeedback: jest.fn().mockResolvedValue({}),
}));

const mockGetCapabilities = getChatCapabilities as jest.Mock;
const mockGetConsents = getChatConsents as jest.Mock;
const mockRevokeConsent = revokeChatConsent as jest.Mock;
const mockSendMessage = sendChatMessage as jest.Mock;
const colors = getColors('light');
let mounted: ReactTestRenderer.ReactTestRenderer[] = [];

const NOTICE = 'ai-chat-notice.v1';

const baseProps: React.ComponentProps<typeof AiChatScreen> = {
  accessToken: 'user-token',
  colors,
  familyId: 3,
  familyName: 'Gia đình demo',
  profileId: 11,
  profileName: 'Bé An',
  canEditProfile: true,
  role: 'USER',
  clientFeatureEnabled: true,
  onBack: jest.fn(),
};

function consent(
  id: number,
  purpose: ChatConsent['purpose'],
  profileId: number | null,
): ChatConsent {
  return {
    id,
    purpose,
    profileId,
    dataCategories:
      purpose === 'AI_CHAT_PROFILE_CONTEXT'
        ? ['MEDICATION_SCHEDULE', 'GROWTH_RECORD']
        : [],
    grantedAt: '2026-12-01T00:00:00Z',
    expiresAt: '2099-01-01T00:00:00Z',
    revokedAt: null,
    noticeVersion: NOTICE,
  } as ChatConsent;
}

function answer(
  overrides: Partial<ChatSendResponse['structured']> = {},
  modeApplied: 'GENERAL' | 'PROFILE' = 'GENERAL',
): ChatSendResponse {
  return {
    conversationId: 1,
    messageId: 2,
    modeApplied,
    contextProfileId: modeApplied === 'PROFILE' ? 11 : null,
    reply: 'Hãy gọi 115 hoặc đến cơ sở y tế gần nhất ngay.',
    structured: {
      schemaVersion: 'chat.v2',
      intent: 'symptom_triage',
      summary: 'Có dấu hiệu cần cấp cứu.',
      advice: [],
      riskLevel: 'emergency',
      followUpQuestions: [],
      recommendedActions: ['go_emergency', 'book_doctor'],
      safety: {
        needsDoctor: true,
        needsEmergency: true,
        disclaimer: 'AI không chẩn đoán.',
      },
      sourceRefs: [],
      ...overrides,
    },
    sources: [],
  } as ChatSendResponse;
}

async function render(props = baseProps) {
  let renderer: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(<AiChatScreen {...props} />);
    await new Promise<void>(resolve => setTimeout(resolve, 60));
  });
  mounted.push(renderer!);
  return renderer!;
}

function text(renderer: ReactTestRenderer.ReactTestRenderer) {
  return renderer.root
    .findAllByType(Text)
    .map(node => node.props.children)
    .flat(Infinity)
    .filter(value => typeof value === 'string')
    .join(' ');
}

function buttons(renderer: ReactTestRenderer.ReactTestRenderer, label: string) {
  return renderer.root.findAll(
    node =>
      node.props.accessibilityLabel === label &&
      typeof node.props.onPress === 'function' &&
      typeof node.type !== 'string',
  );
}

function press(renderer: ReactTestRenderer.ReactTestRenderer, label: string) {
  const [button] = buttons(renderer, label);
  if (!button) throw new Error(`No button labelled ${label}`);
  return ReactTestRenderer.act(async () => {
    await button.props.onPress();
  });
}

async function ask(renderer: ReactTestRenderer.ReactTestRenderer, q: string) {
  await ReactTestRenderer.act(async () => {
    renderer.root.findByType(TextInput).props.onChangeText(q);
  });
  await press(renderer, 'Gửi câu hỏi');
}

function readyServer(modes: Array<'GENERAL' | 'PROFILE'> = ['GENERAL']) {
  mockGetCapabilities.mockResolvedValue({
    featureEnabled: true,
    noticeVersion: NOTICE,
    availableModes: modes,
    provider: 'Synthetic provider',
    region: 'Local test',
    retention: 'Synthetic only',
    privacyPolicyUrl: 'https://example.test/privacy',
  });
}

describe('AI chat safety actions', () => {
  let openURL: jest.SpyInstance;

  beforeEach(() => {
    jest.clearAllMocks();
    openURL = jest.spyOn(Linking, 'openURL').mockResolvedValue(undefined);
  });
  afterEach(async () => {
    await ReactTestRenderer.act(async () => {
      mounted.forEach(renderer => renderer.unmount());
      mounted = [];
    });
    jest.restoreAllMocks();
  });

  it('shows warning signs, a 115 call and booking on the FAQ screen without consent', async () => {
    readyServer();
    mockGetConsents.mockResolvedValue([]);
    const onOpenBooking = jest.fn();
    const renderer = await render({ ...baseProps, onOpenBooking });

    expect(text(renderer)).toContain('Cần bạn đồng ý trước khi hỏi AI');
    expect(text(renderer)).not.toContain('chưa sẵn sàng');
    expect(text(renderer)).toContain('Gọi 115 ngay khi có dấu hiệu');
    expect(text(renderer)).toContain('Đau hoặc tức ngực');
    expect(renderer.root.findAllByType(TextInput)).toHaveLength(0);

    await press(renderer, 'Gọi cấp cứu 115');
    expect(openURL).toHaveBeenCalledWith('tel:115');
    await press(renderer, 'Đặt lịch khám với bác sĩ');
    expect(onOpenBooking).toHaveBeenCalledTimes(1);
    expect(mockSendMessage).not.toHaveBeenCalled();
  });

  it('turns the server emergency actions into call and booking buttons', async () => {
    readyServer();
    mockGetConsents.mockResolvedValue([
      consent(31, 'AI_CHAT_MESSAGE_PROCESSING', null),
    ]);
    mockSendMessage.mockResolvedValue(answer());
    const onOpenBooking = jest.fn();
    const renderer = await render({ ...baseProps, onOpenBooking });

    await ask(renderer, 'Bé bị co giật');

    expect(text(renderer)).toContain('Cần hỗ trợ y tế khẩn cấp');
    await press(renderer, 'Gọi cấp cứu 115');
    expect(openURL).toHaveBeenCalledWith('tel:115');
    await press(renderer, 'Đặt lịch khám với bác sĩ');
    expect(onOpenBooking).toHaveBeenCalledTimes(1);
  });

  it('offers only booking for a non-emergency answer that needs a doctor', async () => {
    readyServer();
    mockGetConsents.mockResolvedValue([
      consent(31, 'AI_CHAT_MESSAGE_PROCESSING', null),
    ]);
    mockSendMessage.mockResolvedValue(
      answer({
        riskLevel: 'medium',
        recommendedActions: ['book_doctor'],
        safety: {
          needsDoctor: true,
          needsEmergency: false,
          disclaimer: 'AI không chẩn đoán.',
        },
      }),
    );
    const renderer = await render({ ...baseProps, onOpenBooking: jest.fn() });

    await ask(renderer, 'Ho đã hai tuần');

    expect(buttons(renderer, 'Đặt lịch khám với bác sĩ')).toHaveLength(1);
    expect(buttons(renderer, 'Gọi cấp cứu 115')).toHaveLength(0);
  });

  it('lets the profile consent include growth measurements', async () => {
    readyServer(['GENERAL', 'PROFILE']);
    mockGetConsents.mockResolvedValue([
      consent(31, 'AI_CHAT_MESSAGE_PROCESSING', null),
    ]);
    const renderer = await render();

    await press(renderer, 'Xin quyền dùng hồ sơ của Bé An');

    expect(text(renderer)).toContain('Số đo tăng trưởng');
    expect(buttons(renderer, 'Số đo tăng trưởng')).toHaveLength(1);
  });

  it('returns to general advice after the profile consent is revoked', async () => {
    readyServer(['GENERAL', 'PROFILE']);
    const messageConsent = consent(31, 'AI_CHAT_MESSAGE_PROCESSING', null);
    const profileConsent = consent(41, 'AI_CHAT_PROFILE_CONTEXT', 11);
    mockGetConsents.mockResolvedValue([messageConsent, profileConsent]);
    mockRevokeConsent.mockResolvedValue(undefined);
    mockSendMessage.mockResolvedValue(
      answer(
        {
          riskLevel: 'low',
          recommendedActions: [],
          safety: {
            needsDoctor: false,
            needsEmergency: false,
            disclaimer: 'AI không chẩn đoán.',
          },
        },
        'GENERAL',
      ),
    );
    const renderer = await render();

    await press(renderer, 'Xin quyền dùng hồ sơ của Bé An');
    expect(text(renderer)).toContain('Dựa trên hồ sơ của Bé An');

    await press(renderer, 'Dừng dùng hồ sơ và thu hồi quyền');
    expect(mockRevokeConsent).toHaveBeenCalled();
    expect(mockRevokeConsent.mock.calls[0]).toContain(41);
    expect(text(renderer)).toContain('Tư vấn chung');
    expect(text(renderer)).not.toContain('Dựa trên hồ sơ của Bé An');

    await ask(renderer, 'Uống nước thế nào cho đủ?');
    expect(mockSendMessage).toHaveBeenCalledTimes(1);
    const request = mockSendMessage.mock.calls[0][1];
    expect(request.mode).toBe('GENERAL');
    expect(request).not.toHaveProperty('profileId');
  });
});
