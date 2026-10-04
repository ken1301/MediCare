import { NativeModules, PermissionsAndroid, Platform } from 'react-native';

type OcrScannerModule = {
  scan: (source: 'camera' | 'gallery') => Promise<string | null>;
};

function getNativeScanner() {
  return NativeModules.MedicareOcrScanner as OcrScannerModule | undefined;
}

export async function scanPrescriptionText(source: 'camera' | 'gallery') {
  if (Platform.OS === 'android' && source === 'camera') {
    const permission = await PermissionsAndroid.request(
      PermissionsAndroid.PERMISSIONS.CAMERA,
      {
        title: 'Cho phép camera',
        message: 'MediCare cần camera để đọc nội dung toa thuốc trên thiết bị.',
        buttonPositive: 'Cho phép',
        buttonNegative: 'Từ chối',
      },
    );
    if (permission !== PermissionsAndroid.RESULTS.GRANTED) {
      throw new Error('Bạn chưa cấp quyền camera để quét toa thuốc.');
    }
  }
  const nativeScanner = getNativeScanner();
  if (!nativeScanner) {
    throw new Error('Tính năng OCR native chưa sẵn sàng trên bản build này.');
  }
  const result = await nativeScanner.scan(source);
  return result === null ? null : result.trim();
}
