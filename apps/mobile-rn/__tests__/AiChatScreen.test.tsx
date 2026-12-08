import React from 'react';
import { BackHandler, Text, TextInput } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import {
  getChatCapabilities,
  getChatConsents,
  revokeChatConsent,
  sendChatMessage,
  type ChatSendResponse,
} from '../src/api/aiChat';
import {
  AiChatScreen,
  isSafeResponse,
  profileSourceTitle,
  sourceDate,
} from '../src/screens/AiChatScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/aiChat', () => ({
  getChatCapabilities: jest.fn(),
  getChatConsents: jest.fn(),
  revokeChatConsent: jest.fn(),
  sendChatMessage: jest.fn(),
  createChatConsent: jest.fn(),
}));

const mockGetCapabilities = getChatCapabilities as jest.Mock;
const mockGetConsents = getChatConsents as jest.Mock;
const mockRevokeConsent = revokeChatConsent as jest.Mock;
const mockSendMessage = sendChatMessage as jest.Mock;
const colors = getColors('light');
let mountedRenderers: ReactTestRenderer.ReactTestRenderer[] = [];

const baseProps: React.ComponentProps<typeof AiChatScreen> = {
  accessToken: 'user-token',
  colors,
  familyId: null,
  familyName: 'Hồ sơ cá nhân',
  profileId: 11,
  profileName: 'Hồ sơ của tôi',
  canEditProfile: true,
  role: 'USER' as const,
  clientFeatureEnabled: false,
  onBack: jest.fn(),
};

async function renderScreen(
  props: React.ComponentProps<typeof AiChatScreen> = baseProps,
) {
  let renderer: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(<AiChatScreen {...props} />);
    await new Promise<void>(resolve => setTimeout(resolve, 60));
  });
  mountedRenderers.push(renderer!);
  return renderer!;
}

function visibleText(renderer: ReactTestRenderer.ReactTestRenderer) {
  return renderer.root
    .findAllByType(Text)
    .map(node => node.props.children)
    .flat(Infinity)
    .filter(value => typeof value === 'string')
    .join(' ');
}

describe('AI Chat RN foundation', () => {
  beforeEach(() => jest.clearAllMocks());
  afterEach(async () => {
    await ReactTestRenderer.act(async () => {
      mountedRenderers.forEach(renderer => renderer.unmount());
      mountedRenderers = [];
    });
    jest.restoreAllMocks();
  });

  it('rejects malformed or cross-profile chat.v2 responses before rendering', () => {
    const valid: ChatSendResponse = {
      conversationId: 1,
      messageId: 2,
      modeApplied: 'GENERAL',
      contextProfileId: null,
      reply: 'Thông tin chung.',
      structured: {
        schemaVersion: 'chat.v2',
        intent: 'general',
        summary: 'Thông tin chung.',
        advice: [],
        riskLevel: 'low',
        followUpQuestions: [],
        recommendedActions: [],
        safety: {
          needsDoctor: false,
          needsEmergency: false,
          disclaimer: 'Không thay thế bác sĩ.',
        },
        sourceRefs: [],
      },
      sources: [],
    };
    expect(isSafeResponse(valid, 'GENERAL', null)).toBe(true);
    expect(
      isSafeResponse(
        {
          ...valid,
          sources: [{ ref: 'profile:1', kind: 'PROFILE', title: 'Hồ sơ' }],
        },
        'GENERAL',
        null,
      ),
    ).toBe(false);
    expect(
      isSafeResponse(
        { ...valid, sources: undefined } as unknown as ChatSendResponse,
        'GENERAL',
        null,
      ),
    ).toBe(false);
    expect(
      isSafeResponse(
        {
          ...valid,
          structured: { ...valid.structured, schemaVersion: 'chat.v1' },
        } as unknown as ChatSendResponse,
        'GENERAL',
        null,
      ),
    ).toBe(false);
  });

  it('keeps the local-flag-off screen on static FAQ and never sends an AI request', async () => {
    mockGetConsents.mockResolvedValue([]);
    const renderer = await renderScreen();

    expect(visibleText(renderer)).toContain('Trợ lý sức khỏe chưa sẵn sàng');
    expect(visibleText(renderer)).toContain('Khi nào câu hỏi được gửi đến AI?');
    expect(visibleText(renderer)).toContain('câu hỏi không được gửi đến AI');
    expect(renderer.root.findAllByType(TextInput)).toHaveLength(0);
    expect(mockGetCapabilities).not.toHaveBeenCalled();
    expect(mockGetConsents).toHaveBeenCalled();
    expect(mockSendMessage).not.toHaveBeenCalled();
  });

  it('fails closed when the server feature state is off, even if the client flag is on', async () => {
    mockGetCapabilities.mockResolvedValue({
      featureEnabled: false,
      noticeVersion: 'ai-chat-notice.v1',
    });
    mockGetConsents.mockResolvedValue([]);
    const renderer = await renderScreen({
      ...baseProps,
      clientFeatureEnabled: true,
    });

    expect(visibleText(renderer)).toContain('AI chưa được bật trên máy chủ');
    expect(renderer.root.findAllByType(TextInput)).toHaveLength(0);
    expect(mockGetConsents).toHaveBeenCalled();
    expect(mockSendMessage).not.toHaveBeenCalled();
  });

  it('still allows withdrawal of an old notice consent when the client flag is off', async () => {
    mockGetConsents.mockResolvedValue([
      {
        id: 31,
        purpose: 'AI_CHAT_MESSAGE_PROCESSING',
        profileId: null,
        dataCategories: [],
        grantedAt: '2026-11-12T00:00:00Z',
        expiresAt: '2099-01-01T00:00:00Z',
        revokedAt: null,
        noticeVersion: 'ai-chat-notice.v0',
      },
    ]);
    mockRevokeConsent.mockResolvedValue(undefined);
    const renderer = await renderScreen({
      ...baseProps,
      clientFeatureEnabled: false,
    });
    const privacyButton = renderer.root.find(
      node =>
        node.props.accessibilityLabel === 'Quyền riêng tư và quyền đồng ý',
    );
    await ReactTestRenderer.act(async () => privacyButton.props.onPress());
    const revokeButton = renderer.root.find(
      node => node.props.accessibilityLabel === 'Rút lại quyền xử lý tin nhắn',
    );
    await ReactTestRenderer.act(async () => revokeButton.props.onPress());

    expect(mockRevokeConsent).toHaveBeenCalledWith(
      'user-token',
      31,
      null,
      expect.anything(),
    );
    expect(mockGetCapabilities).not.toHaveBeenCalled();
    expect(mockSendMessage).not.toHaveBeenCalled();
  });

  it('does not display a late AI response after consent is revoked', async () => {
    mockGetCapabilities.mockResolvedValue({
      featureEnabled: true,
      noticeVersion: 'ai-chat-notice.v1',
      availableModes: ['GENERAL'],
      provider: 'Synthetic provider',
      region: 'Local test',
      retention: 'Synthetic only',
      privacyPolicyUrl: 'https://example.test/privacy',
    });
    mockGetConsents.mockResolvedValue([
      {
        id: 32,
        purpose: 'AI_CHAT_MESSAGE_PROCESSING',
        profileId: null,
        dataCategories: [],
        grantedAt: '2026-11-12T00:00:00Z',
        expiresAt: '2099-01-01T00:00:00Z',
        revokedAt: null,
        noticeVersion: 'ai-chat-notice.v1',
      },
    ]);
    mockRevokeConsent.mockResolvedValue(undefined);
    let resolveSend!: (response: ChatSendResponse) => void;
    mockSendMessage.mockImplementation(
      () =>
        new Promise(resolve => {
          resolveSend = resolve;
        }),
    );
    const renderer = await renderScreen({
      ...baseProps,
      clientFeatureEnabled: true,
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByType(TextInput)
        .props.onChangeText('Câu hỏi synthetic');
    });
    const sendButton = renderer.root.find(
      node => node.props.accessibilityLabel === 'Gửi câu hỏi',
    );
    ReactTestRenderer.act(() => {
      sendButton.props.onPress();
    });
    const privacyButton = renderer.root.find(
      node =>
        node.props.accessibilityLabel === 'Quyền riêng tư và quyền đồng ý',
    );
    await ReactTestRenderer.act(async () => privacyButton.props.onPress());
    const revokeButton = renderer.root.find(
      node => node.props.accessibilityLabel === 'Rút lại quyền xử lý tin nhắn',
    );
    await ReactTestRenderer.act(async () => revokeButton.props.onPress());
    await ReactTestRenderer.act(async () =>
      resolveSend({
        conversationId: 1,
        messageId: 2,
        modeApplied: 'GENERAL',
        contextProfileId: null,
        reply: 'Phản hồi đến muộn',
        structured: {
          schemaVersion: 'chat.v2',
          intent: 'general_health',
          summary: 'Phản hồi đến muộn',
          advice: [],
          riskLevel: 'low',
          followUpQuestions: [],
          recommendedActions: [],
          safety: {
            needsDoctor: false,
            needsEmergency: false,
            disclaimer: 'Test',
          },
          sourceRefs: [],
        },
        sources: [],
      }),
    );

    expect(visibleText(renderer)).not.toContain('Phản hồi đến muộn');
  });

  it('isolates non-USER roles from AI Chat requests', async () => {
    const renderer = await renderScreen({
      ...baseProps,
      role: 'DOCTOR',
      clientFeatureEnabled: true,
    });

    expect(visibleText(renderer)).toContain(
      'Trợ lý sức khỏe chỉ dành cho tài khoản người dùng.',
    );
    expect(mockGetCapabilities).not.toHaveBeenCalled();
    expect(mockGetConsents).not.toHaveBeenCalled();
    expect(mockSendMessage).not.toHaveBeenCalled();
  });

  it('uses Android back to close the consent screen before leaving chat', async () => {
    let backHandler: (() => boolean | null | undefined) | null = null;
    jest
      .spyOn(BackHandler, 'addEventListener')
      .mockImplementation((_eventName, handler) => {
        backHandler = () =>
          handler({ type: 'hardwareBackPress', timeStamp: Date.now() });
        return { remove: jest.fn() };
      });
    const renderer = await renderScreen();
    const privacyButton = renderer.root.find(
      node =>
        node.props.accessibilityLabel === 'Quyền riêng tư và quyền đồng ý',
    );
    await ReactTestRenderer.act(async () => privacyButton.props.onPress());
    expect(visibleText(renderer)).toContain('Quyền riêng tư');

    let consumed = false;
    await ReactTestRenderer.act(async () => {
      consumed = backHandler?.() ?? false;
    });

    expect(consumed).toBe(true);
    expect(visibleText(renderer)).toContain('Khi nào câu hỏi được gửi đến AI?');
    expect(visibleText(renderer)).not.toContain('AI sẽ xử lý gì');
  });
});

describe('profile source labels', () => {
  it('shows the backend fact labels in Vietnamese', () => {
    expect(profileSourceTitle('Saved medication schedule')).toBe(
      'Lịch thuốc đã lưu',
    );
    expect(profileSourceTitle('Reported allergies')).toBe('Dị ứng đã khai báo');
    expect(profileSourceTitle('Something new')).toBe('Something new');
  });

  it('formats source dates as DD/MM/YYYY', () => {
    expect(sourceDate('2026-12-07')).toBe('07/12/2026');
    expect(sourceDate('2026-12-07T05:00:00Z')).toMatch(/^\d{2}\/12\/2026$/);
    expect(sourceDate(undefined)).toBe('');
  });
});
