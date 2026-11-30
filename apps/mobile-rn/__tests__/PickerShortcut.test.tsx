import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { Dimensions, Platform } from 'react-native';
import { DateTimePickerAndroid } from '@react-native-community/datetimepicker';
import {
  needsCompactDatePicker,
  PickerShortcut,
} from '../src/components/PickerShortcut';
import { getColors } from '../src/theme/tokens';

jest.mock('@react-native-community/datetimepicker', () => ({
  __esModule: true,
  default: 'DateTimePicker',
  DateTimePickerAndroid: { open: jest.fn() },
}));

describe('PickerShortcut', () => {
  const originalPlatform = Platform.OS;
  const originalDimensions = {
    window: Dimensions.get('window'),
    screen: Dimensions.get('screen'),
  };

  beforeEach(() => {
    Object.defineProperty(Platform, 'OS', {
      configurable: true,
      value: 'android',
    });
    Dimensions.set({
      window: { ...originalDimensions.window, width: 393, fontScale: 1 },
    });
  });
  afterEach(() => {
    Object.defineProperty(Platform, 'OS', {
      configurable: true,
      value: originalPlatform,
    });
    ReactTestRenderer.act(() => Dimensions.set(originalDimensions));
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

  it('uses the requested Android display and preserves the displayed date format', async () => {
    const onChange = jest.fn();
    const colors = getColors('light');
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <PickerShortcut
          colors={colors}
          label="Ngày hẹn *"
          mode="date"
          format="display-date"
          value="30/11/2026"
          androidDisplay="spinner"
          onChange={onChange}
        />,
      );
    });

    ReactTestRenderer.act(() => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Ngày hẹn *' })
        .props.onPress();
    });
    const options = (DateTimePickerAndroid.open as jest.Mock).mock.calls[0][0];
    expect(options.display).toBe('spinner');
    expect(options.value).toEqual(new Date(2026, 10, 30));

    ReactTestRenderer.act(() => {
      options.onValueChange({}, new Date(2026, 11, 1));
    });
    expect(onChange).toHaveBeenCalledWith('01/12/2026');
  });

  it.each([
    { width: 393, fontScale: 1, compact: false },
    { width: 0, fontScale: 1, compact: false },
    { width: 350, fontScale: 1, compact: true },
    { width: 393, fontScale: 1.5, compact: true },
  ])(
    'checks available space at $width dp and font scale $fontScale',
    ({ width, fontScale, compact }) => {
      expect(needsCompactDatePicker(width, fontScale)).toBe(compact);
    },
  );

  it('lets users pick a date at large text and applies it only on confirmation', async () => {
    Dimensions.set({
      window: { ...originalDimensions.window, width: 327, fontScale: 2 },
    });
    const onChange = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <PickerShortcut
          colors={getColors('light')}
          label="Ngày hẹn"
          mode="date"
          format="display-date"
          value="01/12/2026"
          onChange={onChange}
        />,
      );
    });
    const press = (accessibilityLabel: string) =>
      ReactTestRenderer.act(() => {
        renderer!.root.findByProps({ accessibilityLabel }).props.onPress();
      });

    press('Ngày hẹn');
    expect(DateTimePickerAndroid.open).not.toHaveBeenCalled();
    press('Ngày 2');
    expect(onChange).not.toHaveBeenCalled();
    press('Hủy chọn');
    expect(onChange).not.toHaveBeenCalled();

    press('Ngày hẹn');
    press('Ngày 2');
    press('Áp dụng lựa chọn');
    expect(onChange).toHaveBeenCalledWith('02/12/2026');
  });
});
