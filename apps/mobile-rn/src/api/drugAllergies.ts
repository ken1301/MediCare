import type { DrugAllergyOption } from '../screens/medicineCatalog';
import { requestJson } from './http';

export type DrugAllergyStatus = 'NOT_DECLARED' | 'NONE' | 'DECLARED';

export type DrugAllergies = {
  status: DrugAllergyStatus;
  items: DrugAllergyOption[];
};

export type UpdateDrugAllergiesRequest = {
  status: DrugAllergyStatus;
  items: Pick<DrugAllergyOption, 'kind' | 'key'>[];
};

export function getDrugAllergies(
  accessToken: string,
  profileId: number,
  familyId?: number | null,
) {
  return requestJson<DrugAllergies>(
    `/health-profiles/${profileId}/drug-allergies`,
    { accessToken, familyId },
  );
}

export function updateDrugAllergies(
  accessToken: string,
  profileId: number,
  body: UpdateDrugAllergiesRequest,
  familyId?: number | null,
) {
  return requestJson<DrugAllergies>(
    `/health-profiles/${profileId}/drug-allergies`,
    { method: 'PUT', accessToken, familyId, body },
  );
}
