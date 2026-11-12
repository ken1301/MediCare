import React from 'react';
import { BackHandler, Text, TextInput } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import {
  getChatCapabilities,
  getChatConsents,
  sendChatMessage,
} from '../src/api/aiChat';
import { AiChatScreen } from '../src/screens/AiChatScreen';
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

  it('keeps the local-flag-off screen on static FAQ and never sends an AI request', async () => {
    const renderer = await renderScreen();

    expect(visibleText(renderer)).toContain('Trợ lý sức khỏe chưa sẵn sàng');
    expect(visibleText(renderer)).toContain('Trợ lý có đang hoạt động không?');
    expect(visibleText(renderer)).toContain('câu hỏi không được gửi đến AI');
    expect(renderer.root.findAllByType(TextInput)).toHaveLength(0);
    expect(mockGetCapabilities).not.toHaveBeenCalled();
    expect(mockGetConsents).not.toHaveBeenCalled();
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
    expect(visibleText(renderer)).toContain('Trợ lý có đang hoạt động không?');
    expect(visibleText(renderer)).not.toContain('AI sẽ xử lý gì');
  });
});
