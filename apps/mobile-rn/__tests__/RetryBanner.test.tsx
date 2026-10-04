import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { RetryBanner } from '../src/components/RetryBanner';
import { getColors } from '../src/theme/tokens';

describe('RetryBanner', () => {
  it('exposes an actionable retry after a recoverable feature error', async () => {
    const onRetry = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <RetryBanner
          colors={getColors('light')}
          message="Không thể tải dữ liệu."
          onRetry={onRetry}
        />,
      );
    });

    expect(
      renderer!.root.findByProps({ accessibilityRole: 'alert' }),
    ).toBeTruthy();
    ReactTestRenderer.act(() => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Thử tải lại' })
        .props.onPress();
    });
    expect(onRetry).toHaveBeenCalledTimes(1);
  });
});
