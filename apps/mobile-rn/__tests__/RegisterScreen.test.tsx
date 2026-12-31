import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { register } from '../src/api/auth';
import { ApiError } from '../src/api/http';
import { saveSession, SecureStorageError } from '../src/auth/session';
import { RegisterScreen } from '../src/screens/RegisterScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/auth', () => ({ register: jest.fn() }));
jest.mock('../src/auth/google', () => ({
  GoogleSignInError: class GoogleSignInError extends Error {},
  signInWithGoogle: jest.fn(),
}));
jest.mock('../src/auth/session', () => ({
  SecureStorageError: class extends Error {},
  saveSession: jest.fn(),
}));

const session = {
  accessToken: 'synthetic-access',
  refreshToken: 'synthetic-refresh',
  user: { id: 5, email: 'new@example.test', role: 'USER' as const },
  profileId: 9,
  isProfileComplete: false,
};

async function submitForm() {
  const onAuthenticated = jest.fn();
  const onBack = jest.fn();
  let view!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    view = ReactTestRenderer.create(
      <RegisterScreen
        colors={getColors('light')}
        onBack={onBack}
        onAuthenticated={onAuthenticated}
      />,
    );
  });
  const type = (accessibilityLabel: string, value: string) =>
    view.root
      .findAll(
        node =>
          node.props.accessibilityLabel === accessibilityLabel &&
          typeof node.props.onChangeText === 'function',
      )[0]
      .props.onChangeText(value);
  await ReactTestRenderer.act(async () => {
    type('Họ và tên', 'Người Mới');
    type('Email', ' new@example.test ');
    type('Mật khẩu', 'synthetic-pass');
    view.root
      .findByProps({
        accessibilityLabel: 'Đã đọc thông tin sử dụng dữ liệu bản demo',
      })
      .props.onPress();
  });
  await ReactTestRenderer.act(async () => {
    const press = view.root.findByProps({ accessibilityLabel: 'Đăng ký' }).props
      .onPress;
    await Promise.all([press(), press()]);
  });
  return { view, onAuthenticated, onBack };
}

const alertText = (view: ReactTestRenderer.ReactTestRenderer) =>
  view.root
    .findAll(node => node.props.accessibilityRole === 'alert')
    .map(node => node.props.children)
    .join(' ');

afterEach(() => jest.resetAllMocks());

it('signs the new account in with the session the server returned', async () => {
  jest.mocked(register).mockResolvedValue(session);
  const { onAuthenticated, onBack } = await submitForm();

  // A second press while the first is running must not register twice.
  expect(register).toHaveBeenCalledTimes(1);
  expect(saveSession).toHaveBeenCalledWith(session);
  expect(onAuthenticated).toHaveBeenCalledWith(session);
  expect(onBack).not.toHaveBeenCalled();
});

it('says the account exists when only saving the session failed', async () => {
  jest.mocked(register).mockResolvedValue(session);
  jest
    .mocked(saveSession)
    .mockRejectedValue(new (SecureStorageError as never as typeof Error)('x'));
  const { view, onAuthenticated } = await submitForm();

  expect(onAuthenticated).not.toHaveBeenCalled();
  expect(alertText(view)).toContain('Đã tạo tài khoản');
  expect(alertText(view)).toContain('đăng nhập');
});

it('keeps the form and shows the server message when registration fails', async () => {
  jest
    .mocked(register)
    .mockRejectedValue(
      new ApiError('Email đã được sử dụng.', 409, '/auth/register'),
    );
  const { view, onAuthenticated } = await submitForm();

  expect(saveSession).not.toHaveBeenCalled();
  expect(onAuthenticated).not.toHaveBeenCalled();
  expect(alertText(view)).toContain('Email đã được sử dụng.');
});
