import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  getFamilyDetail,
  getFamilyJoinCode,
  getSentFamilyInvitations,
  inviteFamilyMember,
} from '../src/api/family';
import { FamilyManagementScreen } from '../src/screens/FamilyManagementScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/family', () => ({
  getFamilyDetail: jest.fn(),
  getFamilyJoinCode: jest.fn(),
  getSentFamilyInvitations: jest.fn(),
  inviteFamilyMember: jest.fn(),
  cancelFamilyInvitation: jest.fn(),
  leaveFamily: jest.fn(),
  removeFamilyMember: jest.fn(),
  rotateFamilyJoinCode: jest.fn(),
  transferFamilyOwnership: jest.fn(),
  updateFamilyMemberRole: jest.fn(),
}));
jest.mock('../src/api/healthProfile', () => ({
  createDependentHealthProfile: jest.fn(),
}));

const detail = {
  id: 4,
  name: 'Gia đình Test',
  ownerId: 7,
  members: [
    {
      id: 11,
      user: { id: 7, email: 'owner@example.test' },
      fullName: 'Chủ hộ',
      role: 'OWNER',
    },
    {
      id: 12,
      user: { id: 8, email: 'member@example.test' },
      fullName: 'Thành viên',
      role: 'MEMBER',
    },
  ],
};
const emptySent = {
  content: [],
  page: 0,
  size: 30,
  totalElements: 0,
  totalPages: 0,
  last: true,
};

beforeEach(() => {
  jest.mocked(getFamilyDetail).mockResolvedValue(detail);
  jest.mocked(getSentFamilyInvitations).mockResolvedValue(emptySent);
  jest
    .mocked(getFamilyJoinCode)
    .mockResolvedValue({ id: 4, name: 'Gia đình Test', joinCode: 'TEST123' });
  jest.mocked(inviteFamilyMember).mockResolvedValue();
});
afterEach(() => jest.clearAllMocks());

it('shows the backend QR image alongside the join code', async () => {
  jest.mocked(getFamilyJoinCode).mockResolvedValue({
    id: 4,
    name: 'Gia đình Test',
    joinCode: 'TEST123',
    qrCodeBase64: 'aGVsbG8=',
  });
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <FamilyManagementScreen
        accessToken="token"
        colors={getColors('light')}
        familyId={4}
        currentUserId={7}
        onBack={jest.fn()}
        onLeft={jest.fn()}
      />,
    );
  });
  const qr = renderer.root.findByProps({
    accessibilityLabel: 'Mã QR tham gia gia đình',
  });
  expect(qr.props.source.uri).toBe('data:image/png;base64,aGVsbG8=');
});

it('lets the owner invite a member without offering the silently downgraded ADMIN invite role', async () => {
  let renderer: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <FamilyManagementScreen
        accessToken="token"
        colors={getColors('light')}
        familyId={4}
        currentUserId={7}
        onBack={jest.fn()}
        onLeft={jest.fn()}
      />,
    );
  });
  expect(
    renderer!.root.findAllByProps({ accessibilityLabel: 'Quản trị' }),
  ).toHaveLength(0);
  await ReactTestRenderer.act(async () => {
    renderer!.root
      .findByProps({ accessibilityLabel: 'Email người được mời' })
      .props.onChangeText('person@example.test');
  });
  await ReactTestRenderer.act(async () => {
    await renderer!.root
      .findByProps({ accessibilityLabel: 'Gửi lời mời' })
      .props.onPress();
  });
  expect(inviteFamilyMember).toHaveBeenCalledWith(
    'token',
    4,
    'person@example.test',
    'MEMBER',
  );
});

it('hides owner controls from ordinary family members', async () => {
  let renderer: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <FamilyManagementScreen
        accessToken="token"
        colors={getColors('light')}
        familyId={4}
        currentUserId={8}
        onBack={jest.fn()}
        onLeft={jest.fn()}
      />,
    );
  });
  expect(
    renderer!.root.findAllByProps({ accessibilityLabel: 'Gửi lời mời' }),
  ).toHaveLength(0);
  expect(
    renderer!.root.findAllByProps({ accessibilityLabel: 'Rời gia đình' })
      .length,
  ).toBeGreaterThan(0);
});
