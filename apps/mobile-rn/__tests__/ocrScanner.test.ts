import { NativeModules, PermissionsAndroid, Platform } from 'react-native';
import {
  scanPrescriptionText,
  pickPrescriptionImage,
} from '../src/native/ocrScanner';

describe('native OCR scanner boundary', () => {
  const nativeScanner = { scan: jest.fn(), scanImage: jest.fn() };
  const originalPlatform = Platform.OS;

  beforeEach(() => {
    jest.restoreAllMocks();
    Object.defineProperty(NativeModules, 'MedicareOcrScanner', {
      configurable: true,
      value: nativeScanner,
    });
    Object.defineProperty(Platform, 'OS', {
      configurable: true,
      value: 'android',
    });
    nativeScanner.scan.mockReset();
    nativeScanner.scanImage.mockReset();
  });

  afterEach(() => {
    Object.defineProperty(Platform, 'OS', {
      configurable: true,
      value: originalPlatform,
    });
  });

  it('rejects camera capture when the user denies permission', async () => {
    jest
      .spyOn(PermissionsAndroid, 'request')
      .mockResolvedValue(PermissionsAndroid.RESULTS.DENIED);

    await expect(scanPrescriptionText('camera')).rejects.toThrow(
      'Bạn chưa cấp quyền camera',
    );
    expect(nativeScanner.scan).not.toHaveBeenCalled();
  });

  it('requests camera permission before invoking the native scanner', async () => {
    jest
      .spyOn(PermissionsAndroid, 'request')
      .mockResolvedValue(PermissionsAndroid.RESULTS.GRANTED);
    nativeScanner.scan.mockResolvedValue('  Paracetamol 500mg  ');

    await expect(scanPrescriptionText('camera')).resolves.toBe(
      'Paracetamol 500mg',
    );
    expect(nativeScanner.scan).toHaveBeenCalledWith('camera');
  });

  it('preserves camera cancellation as a non-error result', async () => {
    jest
      .spyOn(PermissionsAndroid, 'request')
      .mockResolvedValue(PermissionsAndroid.RESULTS.GRANTED);
    nativeScanner.scan.mockResolvedValue(null);

    await expect(scanPrescriptionText('camera')).resolves.toBeNull();
  });

  it('opens the gallery without requesting camera permission', async () => {
    nativeScanner.scan.mockResolvedValue('Vitamin D');
    const permissionSpy = jest.spyOn(PermissionsAndroid, 'request');

    await expect(scanPrescriptionText('gallery')).resolves.toBe('Vitamin D');
    expect(permissionSpy).not.toHaveBeenCalled();
    expect(nativeScanner.scan).toHaveBeenCalledWith('gallery');
  });

  it('prepares an image for the server without invoking local recognition', async () => {
    nativeScanner.scanImage.mockResolvedValue('jpeg-base64');
    await expect(pickPrescriptionImage('gallery')).resolves.toBe('jpeg-base64');
    expect(nativeScanner.scan).not.toHaveBeenCalled();
  });

  it('preserves cancellation when preparing a server image', async () => {
    nativeScanner.scanImage.mockResolvedValue(null);
    await expect(pickPrescriptionImage('gallery')).resolves.toBeNull();
  });

  it('does not prepare a camera image when permission is denied', async () => {
    jest
      .spyOn(PermissionsAndroid, 'request')
      .mockResolvedValue(PermissionsAndroid.RESULTS.DENIED);
    await expect(pickPrescriptionImage('camera')).rejects.toThrow();
    expect(nativeScanner.scanImage).not.toHaveBeenCalled();
  });
});
