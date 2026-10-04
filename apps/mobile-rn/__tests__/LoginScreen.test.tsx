import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { LoginScreen } from '../src/screens/LoginScreen';
import { getColors } from '../src/theme/tokens';

describe('LoginScreen session state', () => {
  it('renders an accessible session-expired notice when recovery returns to login', async () => {
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(() => {
      renderer = ReactTestRenderer.create(
        <LoginScreen
          colors={getColors('light')}
          sessionNotice="Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
          onAuthenticated={jest.fn()}
          onOpenForgotPassword={jest.fn()}
          onOpenRegister={jest.fn()}
        />,
      );
    });

    const alerts = renderer!.root.findAll(
      node => node.props.accessibilityRole === 'alert',
    );
    expect(
      renderer!.root.findAllByProps({ children: 'Chào mừng trở lại' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'MediCare' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({
        children: 'Đăng nhập để xem lịch chăm sóc của gia đình.',
      }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'hoặc' }),
    ).not.toHaveLength(0);
    expect(
      alerts.some(node =>
        node.children.join('').includes('Phiên đăng nhập đã hết hạn'),
      ),
    ).toBe(true);
  });
});
