import { NativeModules, PermissionsAndroid, Platform } from 'react-native';

type OcrScannerModule = {
  scan: (source: 'camera' | 'gallery') => Promise<string | null>;
  scanImage: (source: 'camera' | 'gallery') => Promise<string | null>;
};

function getNativeScanner() {
  return NativeModules.MedicareOcrScanner as OcrScannerModule | undefined;
}

async function checkCameraPermission(source: 'camera' | 'gallery') {
  if (Platform.OS === 'android' && source === 'camera') {
    const permission = await PermissionsAndroid.request(
      PermissionsAndroid.PERMISSIONS.CAMERA,
      {
        title: 'Cho phép camera',
        message: 'MediCare cần camera để chụp toa thuốc.',
        buttonPositive: 'Cho phép',
        buttonNegative: 'Từ chối',
      },
    );
    if (permission !== PermissionsAndroid.RESULTS.GRANTED) {
      throw new Error('Bạn chưa cấp quyền camera để quét toa thuốc.');
    }
  }
}

export async function scanPrescriptionText(source: 'camera' | 'gallery') {
  await checkCameraPermission(source);
  const nativeScanner = getNativeScanner();
  if (!nativeScanner) {
    throw new Error('Tính năng OCR native chưa sẵn sàng trên bản build này.');
  }
  const result = await nativeScanner.scan(source);
  return result === null ? null : result.trim();
}

export async function pickPrescriptionImage(source: 'camera' | 'gallery') {
  await checkCameraPermission(source);
  const scanner = getNativeScanner();
  if (!scanner?.scanImage)
    throw new Error('Bản build này chưa hỗ trợ gửi ảnh VAIPe.');
  return scanner.scanImage(source);
}
