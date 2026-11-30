import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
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
  await ReactTestRenderer.act(() => renderer.unmount());
});
