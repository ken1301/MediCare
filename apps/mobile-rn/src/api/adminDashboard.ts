import { requestJson } from './http';

export type AdminDashboardStats = {
  totalUsers: number;
  totalDoctors: number;
  pendingEkycCount: number;
  moderationQueueCount: number;
  trend: number[];
};

export function getAdminDashboardStats(accessToken: string) {
  return requestJson<AdminDashboardStats>('/admin/dashboard-stats', {
    accessToken,
  });
}
