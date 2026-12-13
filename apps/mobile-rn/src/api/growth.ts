import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type GrowthRecord = {
  id: number;
  recordDate: string;
  weightKg: number;
  heightCm: number;
  headCircumferenceCm?: number;
  bmi?: number;
  weightPercentile?: number;
  heightPercentile?: number;
  bmiPercentile?: number;
  isAnomalous?: boolean;
  notes?: string;
  createdAt?: string;
};

export type GrowthChartPoint = {
  recordDate: string;
  weightKg: number;
  heightCm: number;
  bmi?: number;
  weightPercentile?: number;
  heightPercentile?: number;
  bmiPercentile?: number;
};

export type GrowthRecordCreateRequest = {
  recordDate: string;
  weightKg: number;
  heightCm: number;
  headCircumferenceCm?: number;
  notes?: string;
};

export function getGrowthRecords(
  accessToken: string,
  profileId: number,
  familyId?: number | null,
  page = 0,
  size = 50,
) {
  return requestJson<PageResponse<GrowthRecord>>(
    `/health-profiles/${profileId}/growth-records?page=${page}&size=${size}`,
    { accessToken, familyId },
  );
}

export function getGrowthChart(
  accessToken: string,
  profileId: number,
  familyId?: number | null,
) {
  return requestJson<PageResponse<GrowthChartPoint>>(
    `/health-profiles/${profileId}/growth-chart/v2?page=0&size=100`,
    { accessToken, familyId },
  );
}

export function addGrowthRecord(
  accessToken: string,
  profileId: number,
  body: GrowthRecordCreateRequest,
  familyId?: number | null,
) {
  return requestJson<GrowthRecord>(
    `/health-profiles/${profileId}/growth-records`,
    { method: 'POST', accessToken, body, familyId },
  );
}
