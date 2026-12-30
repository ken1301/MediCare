import { requestJson } from './http';

export type DashboardTask = {
  type: string;
  title: string;
  time?: string;
  memberName?: string;
  referenceId?: number;
  profileId?: number;
  /** For MEDICATION: how much to take, such as "1 gói". */
  subtitle?: string;
};

export type DashboardOverview = {
  unreadNotifications: number;
  todayTasks: DashboardTask[];
  tomorrowTasks: DashboardTask[];
};

export function getDashboardOverview(
  accessToken: string,
  profileId?: number | null,
  familyId?: number | null,
) {
  const parameters = [
    familyId ? `familyId=${familyId}` : null,
    profileId ? `profileId=${profileId}` : null,
  ].filter(Boolean);
  const query = parameters.length ? `?${parameters.join('&')}` : '';
  return requestJson<DashboardOverview>(`/dashboard/today${query}`, {
    accessToken,
  });
}
