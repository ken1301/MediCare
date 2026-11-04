import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type CabinetMedicine = {
  id: number;
  medicineName: string;
  quantity: number;
  unit?: string;
  expiryDate?: string;
  notes?: string;
  isExpired?: boolean;
  isExpiring?: boolean;
  isLowStock?: boolean;
};

export type MedicineCabinet = {
  id: number;
  familyId: number;
  name: string;
};

export type CabinetMedicineInput = {
  medicineName: string;
  quantity: number;
  unit?: string;
  expiryDate?: string;
  notes?: string;
};

export function getFamilyCabinet(accessToken: string, familyId: number) {
  return requestJson<MedicineCabinet>(`/families/${familyId}/cabinets`, {
    accessToken,
  });
}

export function createCabinet(accessToken: string, familyId: number) {
  return requestJson<MedicineCabinet>('/cabinets', {
    method: 'POST',
    accessToken,
    body: { familyId },
  });
}

export function getCabinetMedicines(
  accessToken: string,
  cabinetId: number,
  page = 0,
) {
  return requestJson<PageResponse<CabinetMedicine>>(
    `/cabinets/${cabinetId}/medicines/v2?page=${page}&size=30`,
    { accessToken },
  );
}

export function addCabinetMedicine(
  accessToken: string,
  cabinetId: number,
  body: CabinetMedicineInput,
) {
  return requestJson<CabinetMedicine>(`/cabinets/${cabinetId}/medicines`, {
    method: 'POST',
    accessToken,
    body,
  });
}

export function updateCabinetMedicine(
  accessToken: string,
  cabinetId: number,
  medicineId: number,
  body: Partial<CabinetMedicineInput>,
) {
  return requestJson<CabinetMedicine>(
    `/cabinets/${cabinetId}/medicines/${medicineId}`,
    { method: 'PUT', accessToken, body },
  );
}

export function removeCabinetMedicine(
  accessToken: string,
  cabinetId: number,
  medicineId: number,
) {
  return requestJson<void>(`/cabinets/${cabinetId}/medicines/${medicineId}`, {
    method: 'DELETE',
    accessToken,
  });
}
