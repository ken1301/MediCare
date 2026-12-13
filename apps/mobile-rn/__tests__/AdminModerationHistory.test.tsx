import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { Text } from 'react-native';
import { getAdminReports } from '../src/api/adminModeration';
import { AdminModerationScreen } from '../src/screens/AdminModerationScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/adminModeration', () => ({
  getAdminReports: jest.fn(),
  dismissAdminReport: jest.fn(),
  deleteReportedContent: jest.fn(),
}));

it('shows the same resolved report in read-only history after its content disappears', async () => {
  jest.mocked(getAdminReports).mockImplementation(async (_token, status) => ({
    page: 0,
    size: 30,
    totalElements: 1,
    totalPages: 1,
    last: true,
    content: [
      {
        id: 32,
        resolvedByName: status === 'RESOLVED' ? 'QA Admin' : undefined,
        resolvedAt: status === 'RESOLVED' ? '2026-12-14T12:30:00' : undefined,
        status: status ?? 'PENDING',
        contentType: 'MESSAGE',
        messageId: status === 'PENDING' ? 5 : undefined,
        reason: 'Nội dung kiểm thử',
      },
    ],
  }));
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <AdminModerationScreen
        colors={getColors('light')}
        accessToken="synthetic"
        onBack={jest.fn()}
      />,
    );
  });
  expect(
    renderer.root.findAllByProps({
      accessibilityLabel: 'Gỡ nội dung bị báo cáo 32',
    }),
  ).not.toHaveLength(0);
  await ReactTestRenderer.act(async () => {
    renderer.root
      .findByProps({ accessibilityLabel: 'Đã xử lý' })
      .props.onPress();
  });
  expect(getAdminReports).toHaveBeenLastCalledWith(
    'synthetic',
    'RESOLVED',
    0,
    30,
  );
  expect(
    renderer.root.findAllByProps({
      accessibilityLabel: 'Gỡ nội dung bị báo cáo 32',
    }),
  ).toHaveLength(0);
  expect(
    renderer.root.findAllByProps({ children: 'Nội dung không còn hiển thị.' }),
  ).not.toHaveLength(0);
  expect(
    renderer.root.findAllByProps({
      accessibilityLabel: 'Lý do báo cáo: Nội dung kiểm thử',
    }),
  ).not.toHaveLength(0);
  expect(JSON.stringify(renderer.toJSON())).toContain(
    'QA Admin · 12:30 · 14/12/2026',
  );
  await ReactTestRenderer.act(() => renderer.unmount());
});

it('labels Cẩm nang reports and keeps the label after the article is removed', async () => {
  jest.mocked(getAdminReports).mockImplementation(async (_token, status) => ({
    page: 0,
    size: 30,
    totalElements: 1,
    totalPages: 1,
    last: true,
    content: [
      {
        id: 40,
        status: status ?? 'PENDING',
        contentType: 'ARTICLE',
        articleId: 5,
        articleTitle: 'Lịch tiêm mùa đông',
        contentRemoved: status === 'RESOLVED',
        previewText: 'Nội dung bài',
        reason: 'Thông tin sai lệch',
      },
    ],
  }));
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <AdminModerationScreen
        colors={getColors('light')}
        accessToken="synthetic"
        onBack={jest.fn()}
      />,
    );
  });
  const texts = () =>
    renderer.root
      .findAllByType(Text)
      .map(node => [node.props.children].flat().join(''));
  expect(texts()).toEqual(
    expect.arrayContaining([
      'Bài cẩm nang · Báo cáo #40',
      'Bài: Lịch tiêm mùa đông',
    ]),
  );

  await ReactTestRenderer.act(async () => {
    renderer.root
      .findByProps({ accessibilityLabel: 'Đã xử lý' })
      .props.onPress();
  });
  expect(texts()).toContain('Bài cẩm nang · Báo cáo #40');
  expect(texts()).toContain('Nội dung không còn hiển thị.');
  expect(
    renderer.root.findAllByProps({
      accessibilityLabel: 'Gỡ nội dung bị báo cáo 40',
    }),
  ).toHaveLength(0);
  await ReactTestRenderer.act(() => renderer.unmount());
});
