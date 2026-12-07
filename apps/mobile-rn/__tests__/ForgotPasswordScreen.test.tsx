import React from 'react';
import { Text, TextInput } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import { requestPasswordReset, resetPassword } from '../src/api/auth';
import { ApiError } from '../src/api/http';
import { ForgotPasswordScreen } from '../src/screens/ForgotPasswordScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/auth', () => ({
  requestPasswordReset: jest.fn(),
  resetPassword: jest.fn(),
}));

const SENT = 'Mã OTP đã được gửi. Kiểm tra email để tiếp tục.';

function texts(renderer: ReactTestRenderer.ReactTestRenderer) {
  return renderer.root
    .findAllByType(Text)
    .map(node => node.props.children)
    .flat(Infinity)
    .filter(value => typeof value === 'string');
}

function input(renderer: ReactTestRenderer.ReactTestRenderer, label: string) {
  return renderer.root
    .findAllByType(TextInput)
    .find(node => node.props.accessibilityLabel === label)!;
}

async function press(
  renderer: ReactTestRenderer.ReactTestRenderer,
  label: string,
) {
  const [button] = renderer.root.findAll(
    node =>
      node.props.accessibilityLabel === label &&
      typeof node.props.onPress === 'function' &&
      typeof node.type !== 'string',
  );
  await ReactTestRenderer.act(async () => {
    await button.props.onPress();
  });
}

async function type(
  renderer: ReactTestRenderer.ReactTestRenderer,
  label: string,
  value: string,
) {
  await ReactTestRenderer.act(async () => {
    input(renderer, label).props.onChangeText(value);
  });
}

async function renderWithCodeSent() {
  jest.mocked(requestPasswordReset).mockResolvedValue(undefined);
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <ForgotPasswordScreen colors={getColors('light')} onBack={jest.fn()} />,
    );
  });
  await type(renderer, 'Email', 'family@rn-local.example.test');
  await press(renderer, 'Gửi mã OTP');
  expect(texts(renderer)).toContain(SENT);
  return renderer;
}

beforeEach(() => jest.clearAllMocks());

it('shows only the server error when the OTP is wrong', async () => {
  jest
    .mocked(resetPassword)
    .mockRejectedValue(
      new ApiError('Mã OTP không chính xác', 400, '/auth/reset-password'),
    );
  const renderer = await renderWithCodeSent();

  await type(renderer, 'Mã OTP', '000000');
  await type(renderer, 'Mật khẩu mới', 'synthetic-1');
  await type(renderer, 'Xác nhận mật khẩu mới', 'synthetic-1');
  await press(renderer, 'Xác nhận đổi mật khẩu');

  expect(texts(renderer)).toContain('Mã OTP không chính xác');
  expect(texts(renderer)).not.toContain(SENT);
});

it('hides the sent note when the form check fails', async () => {
  const renderer = await renderWithCodeSent();

  await type(renderer, 'Mã OTP', '12');
  await press(renderer, 'Xác nhận đổi mật khẩu');

  expect(texts(renderer)).toContain('Kiểm tra mã OTP và mật khẩu xác nhận.');
  expect(texts(renderer)).not.toContain(SENT);
  expect(resetPassword).not.toHaveBeenCalled();
});
