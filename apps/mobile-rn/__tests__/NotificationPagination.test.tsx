import React from 'react';
import { FlatList } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import { getNotifications } from '../src/api/notifications';
import { NotificationScreen } from '../src/screens/NotificationScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/notifications', () => ({
  getNotifications: jest.fn(),
  markAllNotificationsRead: jest.fn(),
  markNotificationRead: jest.fn(),
}));

const item = (id: number) => ({
  id,
  title: `Thông báo ${id}`,
  message: `Nội dung ${id}`,
  type: 'SYSTEM',
  isRead: false,
  createdAt: '2026-10-04T00:00:00Z',
});

describe('NotificationScreen pagination', () => {
  afterEach(() => jest.clearAllMocks());

  it('loads subsequent pages once and deduplicates overlapping items', async () => {
    (getNotifications as jest.Mock)
      .mockResolvedValueOnce({ content: [item(1), item(2)], last: false })
      .mockResolvedValueOnce({ content: [item(2), item(3)], last: true });

    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <NotificationScreen
          colors={getColors('light')}
          accessToken="local-test-token"
          onBack={jest.fn()}
        />,
      );
    });
    expect(getNotifications).toHaveBeenCalledWith('local-test-token', 0);

    const list = () => renderer!.root.findByType(FlatList);
    await ReactTestRenderer.act(async () => {
      await list().props.onEndReached();
    });
    expect(getNotifications).toHaveBeenCalledWith('local-test-token', 1);
    expect(list().props.data.map((entry: { id: number }) => entry.id)).toEqual([
      1, 2, 3,
    ]);

    await ReactTestRenderer.act(async () => {
      await list().props.onEndReached();
    });
    expect(getNotifications).toHaveBeenCalledTimes(2);

    await ReactTestRenderer.act(async () => renderer!.unmount());
  });
});
