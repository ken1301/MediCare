import { NativeModules, PermissionsAndroid, Platform } from 'react-native';
import { scanPrescriptionText } from '../src/native/ocrScanner';

describe('native OCR scanner boundary', () => {
  const nativeScanner = { scan: jest.fn() };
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
    nativeScanner.scan.mockResolvedValue({
      text: '  Paracetamol 500mg\nNgày uống 2 lần  ',
      imageUri: 'file:///cache/ocr/prescription_1.jpg',
      lineCount: 2,
      meanConfidence: 0.82,
      blurScore: 143.5,
    });

    await expect(scanPrescriptionText('camera')).resolves.toEqual({
      text: 'Paracetamol 500mg\nNgày uống 2 lần',
      imageUri: 'file:///cache/ocr/prescription_1.jpg',
      lineCount: 2,
      meanConfidence: 0.82,
      blurScore: 143.5,
    });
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
    nativeScanner.scan.mockResolvedValue({
      text: 'Vitamin D',
      imageUri: 'content://media/1',
      lineCount: 1,
      meanConfidence: null,
      blurScore: null,
    });
    const permissionSpy = jest.spyOn(PermissionsAndroid, 'request');

    await expect(scanPrescriptionText('gallery')).resolves.toMatchObject({
      text: 'Vitamin D',
      imageUri: 'content://media/1',
      meanConfidence: null,
    });
    expect(permissionSpy).not.toHaveBeenCalled();
    expect(nativeScanner.scan).toHaveBeenCalledWith('gallery');
  });

  it('passes on the message when the photo cannot be read', async () => {
    nativeScanner.scan.mockRejectedValue(
      new Error('Không thể nhận dạng chữ trong ảnh.'),
    );

    await expect(scanPrescriptionText('gallery')).rejects.toThrow(
      'Không thể nhận dạng chữ trong ảnh.',
    );
  });

  it('wraps the plain text an older native build returns', async () => {
    nativeScanner.scan.mockResolvedValue(
      '  Amoxicillin 500mg\n\n Ngày 2 lần \n',
    );

    await expect(scanPrescriptionText('gallery')).resolves.toEqual({
      text: 'Amoxicillin 500mg\n\n Ngày 2 lần',
      imageUri: null,
      lineCount: 2,
      meanConfidence: null,
      blurScore: null,
    });
  });
});
