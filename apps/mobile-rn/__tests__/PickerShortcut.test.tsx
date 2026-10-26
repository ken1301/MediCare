import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { Platform } from 'react-native';
import { DateTimePickerAndroid } from '@react-native-community/datetimepicker';
import { PickerShortcut } from '../src/components/PickerShortcut';
import { getColors } from '../src/theme/tokens';

jest.mock('@react-native-community/datetimepicker', () => ({
  __esModule: true,
  default: 'DateTimePicker',
  DateTimePickerAndroid: { open: jest.fn() },
}));

describe('PickerShortcut', () => {
  const originalPlatform = Platform.OS;

  beforeEach(() => {
    Object.defineProperty(Platform, 'OS', {
      configurable: true,
      value: 'android',
    });
  });
  afterEach(() => {
    Object.defineProperty(Platform, 'OS', {
      configurable: true,
      value: originalPlatform,
    });
    jest.clearAllMocks();
  });

  it('opens the native date picker and returns a local calendar date', async () => {
    const onChange = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <PickerShortcut
          colors={getColors('light')}
          label="Chọn ngày sinh"
          mode="date"
          format="iso-date"
          value="2000-01-01"
          onChange={onChange}
        />,
      );
    });

    ReactTestRenderer.act(() => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Chọn ngày sinh' })
        .props.onPress();
    });
    const options = (DateTimePickerAndroid.open as jest.Mock).mock.calls[0][0];
    expect(options.mode).toBe('date');
    expect(options.value.getFullYear()).toBe(2000);
    expect(
      renderer!.root.findByProps({ accessibilityLabel: 'Chọn ngày sinh' }).props
        .accessibilityValue,
    ).toEqual({ text: '2000-01-01' });
    ReactTestRenderer.act(() => {
      options.onValueChange({}, new Date(1999, 11, 31));
    });
    expect(onChange).toHaveBeenCalledWith('1999-12-31');
  });
});
