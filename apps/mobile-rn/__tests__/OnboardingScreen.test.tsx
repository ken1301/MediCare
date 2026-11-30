import React from 'react';
import { BackHandler } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import { markOnboardingCompleted } from '../src/auth/session';
import { OnboardingScreen } from '../src/screens/OnboardingScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/auth/session', () => ({
  markOnboardingCompleted: jest.fn(),
}));

const colors = getColors('light');

describe('OnboardingScreen', () => {
  afterEach(() => jest.clearAllMocks());

  it('completes onboarding through the skip action and persists the marker', async () => {
    const onComplete = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <OnboardingScreen colors={colors} onComplete={onComplete} />,
      );
    });

    const skip = renderer!.root.findByProps({
      accessibilityLabel: 'Bỏ qua hướng dẫn',
    });
    await ReactTestRenderer.act(async () => {
      await skip.props.onPress();
    });

    expect(markOnboardingCompleted).toHaveBeenCalledTimes(1);
    expect(onComplete).toHaveBeenCalledTimes(1);
  });

  it('still leaves onboarding when secure marker persistence fails', async () => {
    (markOnboardingCompleted as jest.Mock).mockRejectedValueOnce(
      new Error('synthetic keystore failure'),
    );
    const onComplete = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <OnboardingScreen colors={colors} onComplete={onComplete} />,
      );
    });

    const skip = renderer!.root.findByProps({
      accessibilityLabel: 'Bỏ qua hướng dẫn',
    });
    await ReactTestRenderer.act(async () => {
      await skip.props.onPress();
    });

    expect(onComplete).toHaveBeenCalledTimes(1);
  });

  it('advances slides and exposes the final start action', async () => {
    const onComplete = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <OnboardingScreen colors={colors} onComplete={onComplete} />,
      );
    });

    for (let index = 0; index < 2; index++) {
      const next = renderer!.root.findByProps({
        accessibilityLabel: 'Tiếp theo',
      });
      await ReactTestRenderer.act(async () => {
        next.props.onPress();
      });
    }

    expect(
      renderer!.root.findByProps({ accessibilityLabel: 'Bắt đầu' }),
    ).toBeDefined();
  });

  it('uses Android Back to return to the preceding slide', async () => {
    const listener = jest.spyOn(BackHandler, 'addEventListener');
    let renderer: ReactTestRenderer.ReactTestRenderer;
    try {
      await ReactTestRenderer.act(async () => {
        renderer = ReactTestRenderer.create(
          <OnboardingScreen colors={colors} onComplete={jest.fn()} />,
        );
      });
      await ReactTestRenderer.act(async () => {
        renderer!.root
          .findByProps({ accessibilityLabel: 'Tiếp theo' })
          .props.onPress();
      });
      const handleBack = listener.mock.calls[0]?.[1];
      expect(handleBack).toBeDefined();
      await ReactTestRenderer.act(async () => {
        expect(handleBack?.({ type: 'hardwareBackPress', timeStamp: 0 })).toBe(
          true,
        );
      });
      expect(
        renderer!.root.findByProps({ accessibilityLabel: 'Trang 1 trên 3' }),
      ).toBeDefined();
    } finally {
      listener.mockRestore();
    }
  });
});
