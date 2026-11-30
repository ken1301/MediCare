import React from 'react';
import { Alert, Text, TextInput } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import {
  getCommunityGroupPreview,
  getMyCommunityGroups,
} from '../src/api/community';
import {
  getGroupChatMessages,
  GroupChatSocket,
  reportGroupChatMessage,
  sendGroupChatMessage,
  type GroupChatMessage,
} from '../src/api/groupChat';
import { GroupChatScreen } from '../src/screens/GroupChatScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/community', () => ({
  getMyCommunityGroups: jest.fn(),
  getCommunityGroupPreview: jest.fn(),
}));

jest.mock('../src/api/groupChat', () => ({
  getGroupChatMessages: jest.fn(),
  GroupChatSocket: jest.fn(),
  reportGroupChatMessage: jest.fn(),
  sendGroupChatMessage: jest.fn(),
}));

const firstGroup = {
  id: 3,
  name: 'Nhóm gia đình',
  memberCount: 5,
  joined: true,
};
const otherGroup = {
  id: 9,
  name: 'Nhóm cộng đồng',
  memberCount: 3,
  joined: true,
};
const message = (id: number, text: string, userId = 8): GroupChatMessage => ({
  id,
  text,
  createdAt: new Date(1760000000000 + id * 400000).toISOString(),
  user: { id: userId, name: userId === 7 ? 'Người gửi' : 'Thành viên' },
});
const page = <T,>(content: T[], last = true, number = 0) => ({
  content,
  page: number,
  size: 50,
  totalElements: content.length,
  totalPages: last ? number + 1 : number + 2,
  last,
});

describe('Group chat interaction flow', () => {
  let renderer: ReactTestRenderer.ReactTestRenderer;
  let handlers: Parameters<GroupChatSocket['connect']>[2];
  const disconnect = jest.fn();

  beforeEach(() => {
    jest.clearAllMocks();
    jest.mocked(getGroupChatMessages).mockReset();
    jest.mocked(sendGroupChatMessage).mockReset();
    jest.mocked(reportGroupChatMessage).mockReset();
    jest.mocked(getCommunityGroupPreview).mockReset();
    jest
      .mocked(getMyCommunityGroups)
      .mockResolvedValue(page([firstGroup, otherGroup]));
    jest.mocked(GroupChatSocket).mockImplementation(
      () =>
        ({
          connect: jest.fn((_token, _group, wiredHandlers) => {
            handlers = wiredHandlers;
          }),
          disconnect,
        } as unknown as GroupChatSocket),
    );
  });

  afterEach(async () => {
    if (renderer) await ReactTestRenderer.act(() => renderer.unmount());
    jest.restoreAllMocks();
  });

  async function open(initialGroupId?: number) {
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <GroupChatScreen
          accessToken="synthetic-token"
          colors={getColors('light')}
          currentUserId={7}
          initialGroupId={initialGroupId}
        />,
      );
    });
  }

  function press(label: string) {
    const button = renderer.root.findAll(
      node =>
        node.props.accessibilityLabel === label &&
        typeof node.props.onPress === 'function',
    )[0];
    expect(button).toBeDefined();
    expect(button?.props.disabled).not.toBe(true);
    return button?.props.onPress();
  }

  function text(value: string) {
    return renderer.root
      .findAllByType(Text)
      .filter(node => node.props.children === value);
  }

  it('keeps group switching available behind a compact, labeled control', async () => {
    jest.mocked(getGroupChatMessages).mockResolvedValue(page([]));
    await open();

    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Chọn nhóm chat ' + otherGroup.name,
      }),
    ).toHaveLength(0);
    expect(
      renderer.root.findByProps({ accessibilityLabel: 'Đổi nhóm chat' })
        .props.accessibilityState,
    ).toEqual(expect.objectContaining({ expanded: false }));

    await ReactTestRenderer.act(async () => press('Đổi nhóm chat'));
    expect(
      renderer.root.findByProps({
        accessibilityLabel: 'Chọn nhóm chat ' + otherGroup.name,
      }),
    ).toBeDefined();
    await ReactTestRenderer.act(async () =>
      press('Chọn nhóm chat ' + otherGroup.name),
    );

    expect(getGroupChatMessages).toHaveBeenLastCalledWith(
      'synthetic-token',
      otherGroup.id,
    );
    expect(text(otherGroup.name)).toHaveLength(1);
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Chọn nhóm chat ' + otherGroup.name,
      }),
    ).toHaveLength(0);
  });

  it('loads older messages without duplicates and saves the draft only after acknowledgement', async () => {
    const latest = message(31, 'Tin mới nhất');
    const older = message(29, 'Tin nhắn cũ');
    const sent = message(32, 'Tin nhắn của tôi', 7);
    jest
      .mocked(getGroupChatMessages)
      .mockResolvedValueOnce(page([latest], false))
      .mockRejectedValueOnce(new Error('network'))
      .mockResolvedValueOnce(page([latest, older], true, 1));
    jest
      .mocked(sendGroupChatMessage)
      .mockRejectedValueOnce(new Error('network'))
      .mockResolvedValueOnce(sent);
    await open();

    await ReactTestRenderer.act(async () => press('Tải tin nhắn nhóm cũ hơn'));
    expect(text('Không thể tải tin nhắn cũ.')).toHaveLength(1);
    await ReactTestRenderer.act(async () => press('Tải tin nhắn nhóm cũ hơn'));
    expect(getGroupChatMessages).toHaveBeenLastCalledWith(
      'synthetic-token',
      3,
      1,
    );
    expect(text(latest.text)).toHaveLength(1);
    expect(text(older.text)).toHaveLength(1);

    const input = () => renderer.root.findByType(TextInput);
    await ReactTestRenderer.act(() => input().props.onChangeText(sent.text));
    await ReactTestRenderer.act(async () => press('Gửi tin nhắn nhóm'));
    expect(input().props.value).toBe(sent.text);
    expect(text(sent.text)).toHaveLength(0);
    await ReactTestRenderer.act(async () => press('Gửi tin nhắn nhóm'));
    expect(sendGroupChatMessage).toHaveBeenLastCalledWith(
      'synthetic-token',
      3,
      sent.text,
    );
    expect(input().props.value).toBe('');
    await ReactTestRenderer.act(() => handlers.onMessage(sent));
    expect(text(sent.text)).toHaveLength(1);
  });

  it('backfills history when reconnecting and reports the restored message by ID', async () => {
    const initial = message(25, 'Tin trước khi mất mạng');
    const missed = message(26, 'Tin gửi trong lúc mất mạng');
    jest
      .mocked(getGroupChatMessages)
      .mockResolvedValueOnce(page([initial]))
      .mockResolvedValueOnce(page([missed, initial]));
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    await open();
    await ReactTestRenderer.act(() => handlers.onDisconnected());
    expect(text('Mất kết nối trực tiếp')).toHaveLength(1);
    await ReactTestRenderer.act(async () => press('Kết nối lại chat nhóm'));
    expect(getGroupChatMessages).toHaveBeenCalledTimes(2);
    expect(text(missed.text)).toHaveLength(1);

    await ReactTestRenderer.act(() => press('Báo cáo tin nhắn của Thành viên'));
    const actions = alert.mock.calls.at(-1)?.[2];
    await ReactTestRenderer.act(async () => actions?.[1]?.onPress?.());
    expect(reportGroupChatMessage).toHaveBeenCalledWith(
      'synthetic-token',
      26,
      'Spam hoặc quảng cáo',
    );
    expect(text('Đã gửi báo cáo tin nhắn.')).toHaveLength(1);
  });

  it('opens a notification for a joined group outside the first page', async () => {
    jest
      .mocked(getCommunityGroupPreview)
      .mockResolvedValue({ id: 52, name: 'Nhóm từ thông báo', joined: true });
    jest.mocked(getGroupChatMessages).mockResolvedValue(page([]));
    await open(52);
    expect(getCommunityGroupPreview).toHaveBeenCalledWith(
      'synthetic-token',
      52,
    );
    expect(getGroupChatMessages).toHaveBeenCalledWith('synthetic-token', 52);
    expect(getGroupChatMessages).not.toHaveBeenCalledWith(
      'synthetic-token',
      firstGroup.id,
    );
  });
});
