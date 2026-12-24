import React from 'react';
import { BackHandler, FlatList, Text, TextInput } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import {
  getChatCapabilities,
  getChatConsents,
  getChatKnowledge,
  revokeChatConsent,
  sendChatFeedback,
  sendChatMessage,
  type ChatSendResponse,
} from '../src/api/aiChat';
import {
  AiChatScreen,
  STARTER_QUESTIONS,
  isSafeResponse,
  profileSourceTitle,
  safetyNote,
  sourceDate,
} from '../src/screens/AiChatScreen';
import { forgetGeneralChat } from '../src/screens/aiChatTranscriptCache';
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
const mockGetKnowledge = getChatKnowledge as jest.Mock;
const mockSendFeedback = sendChatFeedback as jest.Mock;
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

function readyGeneralChat() {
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
}

function generalReply(
  messageId: number,
  overrides: Partial<ChatSendResponse['structured']> = {},
): ChatSendResponse {
  return {
    conversationId: 1,
    messageId,
    modeApplied: 'GENERAL',
    contextProfileId: null,
    reply: `Trả lời ${messageId}`,
    structured: {
      schemaVersion: 'chat.v2',
      intent: 'general_health',
      summary: 'Tóm tắt',
      advice: [],
      riskLevel: 'low',
      followUpQuestions: [],
      recommendedActions: [],
      safety: { needsDoctor: false, needsEmergency: false, disclaimer: 'Test' },
      sourceRefs: [],
      ...overrides,
    },
    sources: [],
  };
}

function byLabel(renderer: ReactTestRenderer.ReactTestRenderer, label: string) {
  return renderer.root.findAll(
    node =>
      node.props.accessibilityLabel === label &&
      typeof node.props.onPress === 'function',
  );
}

describe('question chips', () => {
  beforeEach(() => jest.clearAllMocks());
  afterEach(async () => {
    await ReactTestRenderer.act(async () => {
      mountedRenderers.forEach(renderer => renderer.unmount());
      mountedRenderers = [];
    });
  });

  it('shows four starter questions before the first message and sends one on tap', async () => {
    readyGeneralChat();
    mockSendMessage.mockResolvedValue(generalReply(2));
    const renderer = await renderScreen({ ...baseProps, clientFeatureEnabled: true });

    for (const question of STARTER_QUESTIONS.GENERAL) {
      expect(byLabel(renderer, `Hỏi: ${question}`)).toHaveLength(1);
    }
    await ReactTestRenderer.act(async () => {
      byLabel(renderer, 'Hỏi: Khi nào cần đi khám?')[0].props.onPress();
    });

    expect(mockSendMessage).toHaveBeenCalledWith(
      'user-token',
      expect.objectContaining({ message: 'Khi nào cần đi khám?', mode: 'GENERAL' }),
      expect.any(String),
      null,
      expect.anything(),
    );
    expect(byLabel(renderer, 'Hỏi: Khi nào cần đi khám?')).toHaveLength(0);
  });

  it('shows up to three follow-up questions of the latest answer and sends one on tap', async () => {
    readyGeneralChat();
    mockSendMessage
      .mockResolvedValueOnce(
        generalReply(2, {
          followUpQuestions: ['Câu một?', 'Câu hai?', 'Câu ba?', 'Câu bốn?'],
        }),
      )
      .mockResolvedValueOnce(generalReply(4, { followUpQuestions: ['Câu năm?'] }));
    const renderer = await renderScreen({ ...baseProps, clientFeatureEnabled: true });
    await ReactTestRenderer.act(async () => {
      byLabel(renderer, `Hỏi: ${STARTER_QUESTIONS.GENERAL[0]}`)[0].props.onPress();
    });

    expect(byLabel(renderer, 'Hỏi: Câu ba?')).toHaveLength(1);
    expect(byLabel(renderer, 'Hỏi: Câu bốn?')).toHaveLength(0);

    await ReactTestRenderer.act(async () => {
      byLabel(renderer, 'Hỏi: Câu một?')[0].props.onPress();
    });

    expect(mockSendMessage).toHaveBeenLastCalledWith(
      'user-token',
      expect.objectContaining({ message: 'Câu một?' }),
      expect.any(String),
      null,
      expect.anything(),
    );
    // Only the newest answer keeps its chips.
    expect(byLabel(renderer, 'Hỏi: Câu hai?')).toHaveLength(0);
    expect(byLabel(renderer, 'Hỏi: Câu năm?')).toHaveLength(1);
  });

  it('scrolls to the newest question once its answer is laid out', async () => {
    readyGeneralChat();
    mockSendMessage
      .mockResolvedValueOnce(generalReply(2, { followUpQuestions: ['Câu một?'] }))
      .mockResolvedValueOnce(generalReply(4));
    const scrollToIndex = jest
      .spyOn(FlatList.prototype, 'scrollToIndex')
      .mockImplementation(() => undefined);
    const renderer = await renderScreen({ ...baseProps, clientFeatureEnabled: true });
    const layOut = () =>
      ReactTestRenderer.act(async () => {
        renderer.root.findByType(FlatList).props.onContentSizeChange(400, 900);
      });
    for (const question of [STARTER_QUESTIONS.GENERAL[0], 'Câu một?']) {
      await ReactTestRenderer.act(async () => {
        byLabel(renderer, `Hỏi: ${question}`)[0].props.onPress();
      });
      await layOut();
    }

    expect(scrollToIndex).toHaveBeenLastCalledWith(
      expect.objectContaining({ index: 2, viewPosition: 0 }),
    );

    // Later size changes, such as opening the feedback reasons, must not move the list.
    const calls = scrollToIndex.mock.calls.length;
    await layOut();
    expect(scrollToIndex).toHaveBeenCalledTimes(calls);
    scrollToIndex.mockRestore();
  });

  it('scrolls to the emergency card and call button of an emergency answer', async () => {
    readyGeneralChat();
    mockSendMessage.mockResolvedValue(
      generalReply(2, {
        safety: { needsDoctor: true, needsEmergency: true, disclaimer: 'Test' },
      }),
    );
    const scrollToEnd = jest
      .spyOn(FlatList.prototype, 'scrollToEnd')
      .mockImplementation(() => undefined);
    const renderer = await renderScreen({ ...baseProps, clientFeatureEnabled: true });
    await ReactTestRenderer.act(async () => {
      byLabel(renderer, `Hỏi: ${STARTER_QUESTIONS.GENERAL[0]}`)[0].props.onPress();
    });
    await ReactTestRenderer.act(async () => {
      renderer.root.findByType(FlatList).props.onContentSizeChange(400, 900);
    });

    expect(scrollToEnd).toHaveBeenCalledTimes(1);
    scrollToEnd.mockRestore();
  });
});

describe('answer safety notes and feedback', () => {
  beforeEach(() => jest.clearAllMocks());
  afterEach(async () => {
    await ReactTestRenderer.act(async () => {
      mountedRenderers.forEach(renderer => renderer.unmount());
      mountedRenderers = [];
    });
  });

  it('describes which server checks changed the answer', () => {
    const base = { needsDoctor: false, needsEmergency: false, disclaimer: 'x' };
    expect(safetyNote(base)).toBeNull();
    expect(safetyNote({ ...base, inputRedacted: true })).toBe(
      'Đã ẩn số điện thoại/giấy tờ trước khi gửi cho AI.',
    );
    expect(safetyNote({ ...base, outputFiltered: true })).toBe(
      'Một số câu về liều hoặc chẩn đoán đã được thay bằng lời khuyên hỏi bác sĩ.',
    );
    expect(safetyNote({ ...base, inputRedacted: true, outputFiltered: true })).toBe(
      'Đã ẩn số điện thoại/giấy tờ trước khi gửi cho AI. Một số câu về liều hoặc chẩn đoán đã được thay bằng lời khuyên hỏi bác sĩ.',
    );
  });

  it('shows the safety note under a filtered answer and sends feedback for it', async () => {
    readyGeneralChat();
    mockSendMessage.mockResolvedValue(
      generalReply(9, {
        safety: {
          needsDoctor: true,
          needsEmergency: false,
          disclaimer: 'Test',
          outputFiltered: true,
        },
      }),
    );
    const renderer = await renderScreen({ ...baseProps, clientFeatureEnabled: true });
    await ReactTestRenderer.act(async () => {
      byLabel(renderer, `Hỏi: ${STARTER_QUESTIONS.GENERAL[0]}`)[0].props.onPress();
    });

    expect(visibleText(renderer)).toContain(
      'Một số câu về liều hoặc chẩn đoán đã được thay bằng lời khuyên hỏi bác sĩ.',
    );
    await ReactTestRenderer.act(async () => {
      byLabel(renderer, 'Câu trả lời hữu ích')[0].props.onPress();
    });
    expect(mockSendFeedback).toHaveBeenCalledWith('user-token', 9, { rating: 'UP' }, null);
  });

  it('lists sourced knowledge titles as links on the FAQ', async () => {
    mockGetKnowledge.mockResolvedValue({
      version: '2026-12-19',
      items: [
        { ref: 'kb:fever-child', title: 'Sốt ở trẻ em', kind: 'KNOWLEDGE', url: 'https://www.who.int/a' },
        { ref: 'kb:antibiotics', title: 'Kháng sinh: không tự dùng', kind: 'KNOWLEDGE', url: 'https://www.who.int/b' },
      ],
    });
    const renderer = await renderScreen();

    const links = renderer.root.findAll(
      node =>
        node.props.accessibilityRole === 'link' &&
        typeof node.props.onPress === 'function',
    );
    expect(links.map(link => link.props.accessibilityLabel)).toEqual([
      expect.stringContaining('Sốt ở trẻ em'),
      expect.stringContaining('Kháng sinh: không tự dùng'),
    ]);
  });

  it('keeps the static FAQ when the knowledge list cannot be loaded', async () => {
    mockGetKnowledge.mockRejectedValue(new Error('offline'));
    const renderer = await renderScreen();

    expect(visibleText(renderer)).toContain('Gọi 115 ngay khi có dấu hiệu');
    expect(
      renderer.root.findAll(node => node.props.accessibilityRole === 'link'),
    ).toHaveLength(0);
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

describe('transcript kept while the app is open', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    forgetGeneralChat();
  });
  afterEach(async () => {
    await ReactTestRenderer.act(async () => {
      mountedRenderers.forEach(renderer => renderer.unmount());
      mountedRenderers = [];
    });
  });

  async function askAndLeave(historyKey: string) {
    readyGeneralChat();
    mockSendMessage.mockResolvedValue(generalReply(2));
    const first = await renderScreen({
      ...baseProps,
      clientFeatureEnabled: true,
      historyKey,
    });
    await ReactTestRenderer.act(async () => {
      byLabel(first, 'Hỏi: Khi nào cần đi khám?')[0].props.onPress();
    });
    expect(visibleText(first)).toContain('Trả lời 2');
    await ReactTestRenderer.act(async () => first.unmount());
    mountedRenderers = mountedRenderers.filter(item => item !== first);
  }

  it('shows the general conversation again after leaving and reopening the screen', async () => {
    await askAndLeave('u1-f1-p11');

    const reopened = await renderScreen({
      ...baseProps,
      clientFeatureEnabled: true,
      historyKey: 'u1-f1-p11',
    });

    expect(visibleText(reopened)).toContain('Trả lời 2');
    mockSendMessage.mockResolvedValue(generalReply(4));
    await ReactTestRenderer.act(async () => {
      reopened.root.findByType(TextInput).props.onChangeText('Câu tiếp');
    });
    await ReactTestRenderer.act(async () => {
      byLabel(reopened, 'Gửi câu hỏi')[0].props.onPress();
    });
    expect(mockSendMessage).toHaveBeenLastCalledWith(
      'user-token',
      expect.objectContaining({ message: 'Câu tiếp', conversationId: 1 }),
      expect.any(String),
      null,
      expect.anything(),
    );
  });

  it('does not show the conversation for another user, family or profile', async () => {
    await askAndLeave('u1-f1-p11');

    const other = await renderScreen({
      ...baseProps,
      clientFeatureEnabled: true,
      historyKey: 'u2-f1-p11',
    });

    expect(visibleText(other)).not.toContain('Trả lời 2');
  });

  it('drops the conversation when the message consent is no longer live', async () => {
    await askAndLeave('u1-f1-p11');
    mockGetConsents.mockResolvedValue([]);

    const reopened = await renderScreen({
      ...baseProps,
      clientFeatureEnabled: true,
      historyKey: 'u1-f1-p11',
    });
    expect(visibleText(reopened)).not.toContain('Trả lời 2');

    readyGeneralChat();
    const again = await renderScreen({
      ...baseProps,
      clientFeatureEnabled: true,
      historyKey: 'u1-f1-p11',
    });
    expect(visibleText(again)).not.toContain('Trả lời 2');
  });
});
