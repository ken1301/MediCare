import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { KeyboardAvoidingView, Text } from 'react-native';
import { getFamilyChatMessages } from '../src/api/familyChat';
import { FamilyChatScreen } from '../src/screens/FamilyChatScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/familyChat', () => ({
  getFamilyChatMessages: jest.fn(),
  FamilyChatSocket: jest.fn().mockImplementation(() => ({
    connect: jest.fn(),
    disconnect: jest.fn(),
    send: jest.fn(),
  })),
}));

const colors = getColors('light');
const message = (id: number) => ({
  id,
  text: `Tin ${id}`,
  createdAt: '2026-11-05T08:00:00Z',
  user: { id: 2, name: 'Thành viên' },
});

afterEach(() => jest.clearAllMocks());

it('loads older family messages without losing the latest page', async () => {
  (getFamilyChatMessages as jest.Mock)
    .mockResolvedValueOnce({ content: [message(52), message(51)], last: false })
    .mockResolvedValueOnce({ content: [message(50), message(49)], last: true });
  let renderer: ReactTestRenderer.ReactTestRenderer;

  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <FamilyChatScreen
        accessToken="test-token"
        colors={colors}
        currentUserId={1}
        familyId={7}
        familyName="Gia đình thử nghiệm"
        onBack={jest.fn()}
      />,
    );
  });

  const loadOlder = renderer!.root.findByProps({
    accessibilityLabel: 'Tải thêm tin nhắn cũ',
  });
  await ReactTestRenderer.act(async () => loadOlder.props.onPress());

  expect(getFamilyChatMessages).toHaveBeenNthCalledWith(1, 'test-token', 7);
  expect(getFamilyChatMessages).toHaveBeenNthCalledWith(2, 'test-token', 7, 1);
  expect(
    renderer!.root.findAll(
      node => node.type === Text && node.props.children === 'Tin 49',
    ),
  ).toHaveLength(1);
  expect(
    renderer!.root.findAll(
      node => node.type === Text && node.props.children === 'Tin 52',
    ),
  ).toHaveLength(1);
  expect(
    renderer!.root.findAllByProps({
      accessibilityLabel: 'Tải thêm tin nhắn cũ',
    }),
  ).toHaveLength(0);
});

it('keeps the message box above the keyboard', async () => {
  (getFamilyChatMessages as jest.Mock).mockResolvedValue({
    content: [],
    last: true,
  });
  let renderer: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <FamilyChatScreen
        accessToken="test-token"
        colors={colors}
        currentUserId={1}
        familyId={7}
        familyName="Gia đình thử nghiệm"
        onBack={jest.fn()}
      />,
    );
  });

  const [avoider] = renderer!.root.findAllByType(KeyboardAvoidingView);
  expect(avoider).toBeDefined();
  expect(
    avoider.findAllByProps({ accessibilityLabel: 'Gửi tin nhắn gia đình' }),
  ).not.toHaveLength(0);
});
