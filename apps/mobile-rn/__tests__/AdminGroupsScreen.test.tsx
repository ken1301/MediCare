import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  getAdminGroupRequests,
  rejectAdminGroupRequest,
} from '../src/api/adminGroups';
import { AdminGroupsScreen } from '../src/screens/AdminGroupsScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/adminGroups', () => ({
  getAdminGroupRequests: jest.fn(),
  getGroupsForAdmin: jest.fn(),
  approveAdminGroupRequest: jest.fn(),
  rejectAdminGroupRequest: jest.fn(),
  setAdminGroupFrozen: jest.fn(),
}));

const page = {
  content: [
    { id: 12, requesterId: 9, name: 'Nhóm chăm sóc', status: 'PENDING' },
  ],
  page: 0,
  size: 30,
  totalElements: 1,
  totalPages: 1,
  last: true,
};

it('requires a reason before an admin rejects a group request', async () => {
  jest.mocked(getAdminGroupRequests).mockResolvedValue(page);
  jest.mocked(rejectAdminGroupRequest).mockResolvedValue();
  let renderer: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <AdminGroupsScreen
        accessToken="synthetic-token"
        colors={getColors('light')}
        onBack={jest.fn()}
      />,
    );
  });
  await ReactTestRenderer.act(async () => {
    renderer!.root
      .findByProps({ accessibilityLabel: 'Từ chối' })
      .props.onPress();
  });
  expect(
    renderer!.root.findByProps({ accessibilityLabel: 'Xác nhận' }).props
      .accessibilityState,
  ).toEqual({ disabled: true });
  await ReactTestRenderer.act(async () => {
    renderer!.root
      .findByProps({ accessibilityLabel: 'Lý do xử lý hội nhóm' })
      .props.onChangeText('Không đủ thông tin');
  });
  await ReactTestRenderer.act(async () => {
    await renderer!.root
      .findByProps({ accessibilityLabel: 'Xác nhận' })
      .props.onPress();
  });
  expect(rejectAdminGroupRequest).toHaveBeenCalledWith(
    'synthetic-token',
    12,
    'Không đủ thông tin',
  );
});
