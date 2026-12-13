import { requestJson } from './http';

export type PageResponse<T> = {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
};

export type NotificationItem = {
  id: number;
  title: string;
  message: string;
  type: string;
  referenceType?: string;
  referenceId?: number;
  isRead: boolean;
  createdAt: string;
};

export type UnreadCount = { unreadCount: number };

export function getNotifications(accessToken: string, page = 0, size = 20) {
  return requestJson<PageResponse<NotificationItem>>(
    `/notifications?page=${page}&size=${size}`,
    { accessToken },
  );
}

export function markNotificationRead(accessToken: string, id: number) {
  return requestJson<NotificationItem>(`/notifications/${id}/read`, {
    method: 'PATCH',
    accessToken,
  });
}

export function markAllNotificationsRead(accessToken: string) {
  return requestJson<UnreadCount>('/notifications/read-all', {
    method: 'PATCH',
    accessToken,
  });
}

export function getUnreadNotificationCount(accessToken: string) {
  return requestJson<UnreadCount>('/notifications/unread-count', {
    accessToken,
  });
}

export function getNotificationCareTarget(accessToken: string, id: number) {
  return requestJson<{
    referenceType: string;
    referenceId: number;
    profileId: number;
    familyId: number | null;
  }>(`/notifications/${id}/care-target`, { accessToken });
}
