import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { getColors } from '../src/theme/tokens';
import { SplashScreen } from '../src/screens/SplashScreen';

test('renders the accessible MediCare loading state', () => {
  let renderer: ReactTestRenderer.ReactTestRenderer;

  ReactTestRenderer.act(() => {
    renderer = ReactTestRenderer.create(
      <SplashScreen colors={getColors('light')} />,
    );
  });

  expect(
    renderer!.root.findByProps({ accessibilityLabel: 'MediCare' }),
  ).toBeTruthy();
  expect(
    renderer!.root.findAllByProps({ children: 'MediCare' }),
  ).not.toHaveLength(0);
  expect(
    renderer!.root.findByProps({ accessibilityLabel: 'Đang tải MediCare' }),
  ).toBeTruthy();
});
