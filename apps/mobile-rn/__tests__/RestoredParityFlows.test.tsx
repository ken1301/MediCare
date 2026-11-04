import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { updateCurrentUser } from '../src/api/auth';
import type { AuthSession } from '../src/api/auth';
import { loadSession, saveSession } from '../src/auth/session';
import { ProfileScreen } from '../src/screens/ProfileScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/auth', () => ({ updateCurrentUser: jest.fn() }));
jest.mock('../src/auth/session', () => ({
  loadSession: jest.fn(),
  saveSession: jest.fn(),
}));
jest.mock('../src/auth/sessionManager', () => ({
  logoutStoredSession: jest.fn(),
}));

const session: AuthSession = {
  accessToken: 'old-access',
  refreshToken: 'old-refresh',
  user: {
    id: 7,
    email: 'synthetic@example.test',
    fullName: 'Tên cũ',
    role: 'USER',
  },
};

it('restores account editing and persists the latest rotated session', async () => {
  const updated = { ...session.user, fullName: 'Tên mới', phone: '0900000000' };
  jest.mocked(updateCurrentUser).mockResolvedValue(updated);
  jest.mocked(loadSession).mockResolvedValue({
    ...session,
    accessToken: 'rotated-access',
    refreshToken: 'rotated-refresh',
  });
  jest.mocked(saveSession).mockResolvedValue();
  const onUserUpdated = jest.fn();
  let renderer: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <ProfileScreen
        colors={getColors('light')}
        session={session}
        onLoggedOut={jest.fn()}
        onOpenMedicalProfile={jest.fn()}
        onOpenBooking={jest.fn()}
        onOpenDoctorVerification={jest.fn()}
        onUserUpdated={onUserUpdated}
      />,
    );
  });
  await ReactTestRenderer.act(async () => {
    renderer!.root
      .findByProps({ accessibilityLabel: 'Sửa thông tin tài khoản' })
      .props.onPress();
  });
  await ReactTestRenderer.act(async () => {
    renderer!.root
      .findByProps({ accessibilityLabel: 'Họ và tên' })
      .props.onChangeText('Tên mới');
    renderer!.root
      .findByProps({ accessibilityLabel: 'Số điện thoại' })
      .props.onChangeText('0900000000');
  });
  await ReactTestRenderer.act(async () => {
    await renderer!.root
      .findByProps({ accessibilityLabel: 'Lưu thông tin tài khoản' })
      .props.onPress();
  });
  expect(updateCurrentUser).toHaveBeenCalledWith(
    'old-access',
    expect.objectContaining({ fullName: 'Tên mới', phone: '0900000000' }),
  );
  expect(saveSession).toHaveBeenCalledWith(
    expect.objectContaining({
      accessToken: 'rotated-access',
      refreshToken: 'rotated-refresh',
      user: updated,
    }),
  );
  expect(onUserUpdated).toHaveBeenCalledWith(updated);
});
