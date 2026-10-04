import { NativeModules, Platform } from 'react-native';
import type { PickedDocument } from '../api/doctorVerification';

type DocumentPickerModule = {
  pickDocument: () => Promise<PickedDocument | null>;
};

export async function pickDoctorVerificationDocument() {
  if (Platform.OS !== 'android') {
    throw new Error('Chọn chứng chỉ bác sĩ hiện chỉ hỗ trợ Android.');
  }
  const picker = NativeModules.MedicareOcrScanner as
    | DocumentPickerModule
    | undefined;
  if (!picker) {
    throw new Error('Trình chọn chứng chỉ chưa sẵn sàng trên bản build này.');
  }
  return picker.pickDocument();
}
