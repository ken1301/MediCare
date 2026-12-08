import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import type { AuthSession } from '../src/api/auth';
import {
  createMyHealthProfile,
  updateHealthProfile,
} from '../src/api/healthProfile';
import { ProfileSetupScreen } from '../src/screens/ProfileSetupScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/healthProfile', () => ({
  createMyHealthProfile: jest.fn(),
  updateHealthProfile: jest.fn(),
}));

const session: AuthSession = {
  accessToken: 'access-token',
  refreshToken: 'refresh-token',
  profileId: 7,
  isProfileComplete: false,
  user: {
    id: 2,
    email: 'google@example.test',
    fullName: 'Google User',
    role: 'USER',
  },
};

describe('ProfileSetupScreen', () => {
  afterEach(() => jest.clearAllMocks());

  it('completes the personal stub returned by authentication', async () => {
    (updateHealthProfile as jest.Mock).mockResolvedValue({ id: 7 });
    const onCompleted = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <ProfileSetupScreen
          colors={getColors('light')}
          session={session}
          onCompleted={onCompleted}
        />,
      );
    });

    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Ngày sinh' })
        .props.onChangeText('02/01/2000');
      renderer!.root.findByProps({ accessibilityLabel: 'Nam' }).props.onPress();
    });
    await ReactTestRenderer.act(async () => {
      await renderer!.root
        .findByProps({ accessibilityLabel: 'Tiếp tục' })
        .props.onPress();
    });

    expect(updateHealthProfile).toHaveBeenCalledWith('access-token', 7, {
      fullName: 'Google User',
      dateOfBirth: '2000-01-02',
      gender: 'MALE',
    });
    expect(createMyHealthProfile).not.toHaveBeenCalled();
    expect(onCompleted).toHaveBeenCalledWith(7, {
      fullName: 'Google User',
      dateOfBirth: '2000-01-02',
      gender: 'MALE',
    });
  });

  it('rejects an impossible or future manually entered birthday before API mutation', async () => {
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <ProfileSetupScreen
          colors={getColors('light')}
          session={session}
          onCompleted={jest.fn()}
        />,
      );
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Ngày sinh' })
        .props.onChangeText('31/02/2020');
      renderer!.root.findByProps({ accessibilityLabel: 'Nam' }).props.onPress();
      renderer!.root
        .findByProps({ accessibilityLabel: 'Tiếp tục' })
        .props.onPress();
    });
    expect(updateHealthProfile).not.toHaveBeenCalled();
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Ngày sinh' })
        .props.onChangeText('31/12/2099');
      renderer!.root
        .findByProps({ accessibilityLabel: 'Tiếp tục' })
        .props.onPress();
    });
    expect(updateHealthProfile).not.toHaveBeenCalled();
  });
});
