import React from 'react';
import { Alert } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import { deleteCurrentUser } from '../src/api/auth';
import { logoutStoredSession } from '../src/auth/sessionManager';
import { ProfileScreen } from '../src/screens/ProfileScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/auth', () => ({
  deleteCurrentUser: jest.fn(),
  updateCurrentUser: jest.fn(),
}));
jest.mock('../src/auth/sessionManager', () => ({
  logoutStoredSession: jest.fn(),
}));
jest.mock('../src/auth/session', () => ({
  loadSession: jest.fn(),
  saveSession: jest.fn(),
}));

const colors = getColors('light');
const session = {
  accessToken: 'test-token',
  refreshToken: 'refresh',
  user: {
    id: 4,
    email: 'demo@example.test',
    fullName: 'Demo',
    role: 'USER' as const,
  },
};

it('requires XÓA and a second confirmation before deleting an account', async () => {
  (deleteCurrentUser as jest.Mock).mockResolvedValue(undefined);
  (logoutStoredSession as jest.Mock).mockResolvedValue(undefined);
  const onLoggedOut = jest.fn();
  const alert = jest
    .spyOn(Alert, 'alert')
    .mockImplementation((_title, _message, buttons) => {
      buttons?.find(button => button.text === 'Xóa tài khoản')?.onPress?.();
    });
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <ProfileScreen
        colors={colors}
        session={session}
        onLoggedOut={onLoggedOut}
        onOpenMedicalProfile={jest.fn()}
        onOpenBooking={jest.fn()}
        onOpenDoctorVerification={jest.fn()}
      />,
    );
  });
  await ReactTestRenderer.act(async () =>
    renderer.root
      .findByProps({ accessibilityLabel: 'Yêu cầu xóa tài khoản' })
      .props.onPress(),
  );
  await ReactTestRenderer.act(async () => {
    renderer.root
      .findByProps({ accessibilityLabel: 'Xác nhận xóa tài khoản' })
      .props.onPress();
  });
  expect(alert).not.toHaveBeenCalled();
  expect(
    renderer.root.findAllByProps({
      children: 'Nhập chữ XÓA vào ô xác nhận để tiếp tục.',
    }),
  ).not.toHaveLength(0);
  await ReactTestRenderer.act(async () => {
    renderer.root
      .findByProps({ accessibilityLabel: 'Nhập XÓA để xác nhận' })
      .props.onChangeText('xoa');
    renderer.root
      .findByProps({ accessibilityLabel: 'Mật khẩu hiện tại để xóa tài khoản' })
      .props.onChangeText('synthetic-password');
  });
  await ReactTestRenderer.act(async () => {
    renderer.root
      .findByProps({ accessibilityLabel: 'Xác nhận xóa tài khoản' })
      .props.onPress();
  });
  expect(deleteCurrentUser).toHaveBeenCalledWith(
    'test-token',
    'synthetic-password',
  );
  expect(onLoggedOut).toHaveBeenCalled();
  alert.mockRestore();
});
