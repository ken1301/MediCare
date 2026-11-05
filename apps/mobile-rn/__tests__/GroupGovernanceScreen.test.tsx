import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  getGroupAudit,
  getGroupMembers,
  updateGroupRole,
} from '../src/api/groupGovernance';
import { GroupGovernanceScreen } from '../src/screens/GroupGovernanceScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/groupGovernance', () => ({
  getGroupAudit: jest.fn(),
  getGroupMembers: jest.fn(),
  updateGroupRole: jest.fn(),
  removeGroupMember: jest.fn(),
  leaveGroup: jest.fn(),
}));
const colors = getColors('light');
beforeEach(() => {
  jest.clearAllMocks();
  (getGroupMembers as jest.Mock).mockResolvedValue({
    content: [
      { userId: 1, fullName: 'Host', role: 'HOST', active: true },
      { userId: 2, fullName: 'Thành viên thử', role: 'MEMBER', active: true },
    ],
    last: true,
  });
  (getGroupAudit as jest.Mock).mockResolvedValue({ content: [], last: true });
  (updateGroupRole as jest.Mock).mockResolvedValue({});
});
async function render(groupRole: 'HOST' | 'MODERATOR') {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <GroupGovernanceScreen
        accessToken="test-token"
        colors={colors}
        groupId={7}
        groupName="Nhóm thử"
        currentUserId={1}
        groupRole={groupRole}
        systemRole="DOCTOR"
        onBack={jest.fn()}
        onLeft={jest.fn()}
      />,
    );
  });
  return renderer;
}
async function press(
  renderer: ReactTestRenderer.ReactTestRenderer,
  label: string,
) {
  await ReactTestRenderer.act(async () =>
    renderer.root.findByProps({ accessibilityLabel: label }).props.onPress(),
  );
}

it('requires a reason before a host promotes another member', async () => {
  const renderer = await render('HOST');
  await press(renderer, 'Đổi vai trò Thành viên thử');
  expect(
    renderer.root.findByProps({ accessibilityLabel: 'Xác nhận quản trị nhóm' })
      .props.disabled,
  ).toBe(true);
  await ReactTestRenderer.act(async () =>
    renderer.root
      .findByProps({ accessibilityLabel: 'Lý do quản trị nhóm' })
      .props.onChangeText('Phụ trách bài viết'),
  );
  await press(renderer, 'Xác nhận quản trị nhóm');
  expect(updateGroupRole).toHaveBeenCalledWith(
    'test-token',
    7,
    2,
    'MODERATOR',
    'Phụ trách bài viết',
  );
  expect(
    renderer.root.findAllByProps({ accessibilityLabel: 'Đổi vai trò Host' }),
  ).toHaveLength(0);
});

it('keeps moderator management and audit controls hidden', async () => {
  const renderer = await render('MODERATOR');
  expect(getGroupAudit).not.toHaveBeenCalled();
  expect(
    renderer.root.findAllByProps({
      accessibilityLabel: 'Đổi vai trò Thành viên thử',
    }),
  ).toHaveLength(0);
  expect(
    renderer.root.findByProps({ accessibilityLabel: 'Rời nhóm cộng đồng' }),
  ).toBeTruthy();
});
