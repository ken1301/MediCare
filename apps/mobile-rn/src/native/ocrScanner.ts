import { NativeModules, PermissionsAndroid, Platform } from 'react-native';
import { OCR_GROUP_MODEL_ENABLED } from '../config/runtime';

export type ScanResult = {
  text: string;
  imageUri: string | null;
  lineCount: number;
  meanConfidence: number | null;
  blurScore: number | null;
};

type NativeScanResult = {
  text?: string | null;
  imageUri?: string | null;
  lineCount?: number | null;
  meanConfidence?: number | null;
  blurScore?: number | null;
};

type NativeScan = (
  source: 'camera' | 'gallery',
) => Promise<NativeScanResult | string | null>;

type OcrScannerModule = {
  scan: NativeScan;
  /** Missing on builds made before the group model was added. */
  scanWithGroupModel?: NativeScan;
};

function countLines(text: string) {
  return text.split('\n').filter(line => line.trim().length > 0).length;
}

function numberOrNull(value: unknown) {
  return typeof value === 'number' && Number.isFinite(value) ? value : null;
}

/** Older native builds resolve plain text; newer ones a map with measurements. */
function toScanResult(result: NativeScanResult | string): ScanResult {
  if (typeof result === 'string') {
    const text = result.trim();
    return {
      text,
      imageUri: null,
      lineCount: countLines(text),
      meanConfidence: null,
      blurScore: null,
    };
  }
  const text = (result.text ?? '').trim();
  return {
    text,
    imageUri: result.imageUri ?? null,
    lineCount: numberOrNull(result.lineCount) ?? countLines(text),
    meanConfidence: numberOrNull(result.meanConfidence),
    blurScore: numberOrNull(result.blurScore),
  };
}

function getNativeScanner() {
  return NativeModules.MedicareOcrScanner as OcrScannerModule | undefined;
}

export async function scanPrescriptionText(
  source: 'camera' | 'gallery',
): Promise<ScanResult | null> {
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
  const result =
    OCR_GROUP_MODEL_ENABLED && nativeScanner.scanWithGroupModel
      ? await nativeScanner.scanWithGroupModel(source)
      : await nativeScanner.scan(source);
  return result === null || result === undefined ? null : toScanResult(result);
}
