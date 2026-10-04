import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type ReportStatus = 'PENDING' | 'RESOLVED' | 'DISMISSED';

export type AdminReport = {
  id: number;
  postId?: number;
  messageId?: number;
  commentId?: number;
  contentType: 'POST' | 'COMMENT' | 'MESSAGE' | string;
  reporterId?: number;
  reporterName?: string;
  reporterEmail?: string;
  reason?: string;
  previewText?: string;
  previewImageUrl?: string;
  contentAuthorName?: string;
  status: ReportStatus | string;
  createdAt?: string;
};

export function getAdminReports(
  accessToken: string,
  status: ReportStatus = 'PENDING',
  page = 0,
  size = 30,
) {
  return requestJson<PageResponse<AdminReport>>(
    `/admin/reports/v2?status=${status}&page=${page}&size=${size}`,
    { accessToken },
  );
}

export function dismissAdminReport(accessToken: string, reportId: number) {
  return requestJson<void>(`/admin/reports/${reportId}/dismiss`, {
    method: 'PATCH',
    accessToken,
  });
}

export function deleteReportedContent(
  accessToken: string,
  report: Pick<
    AdminReport,
    'contentType' | 'postId' | 'commentId' | 'messageId'
  >,
) {
  const path =
    report.contentType === 'POST' && report.postId
      ? `/admin/posts/${report.postId}`
      : report.contentType === 'COMMENT' && report.commentId
      ? `/admin/group-post-comments/${report.commentId}`
      : report.contentType === 'MESSAGE' && report.messageId
      ? `/admin/messages/${report.messageId}`
      : null;
  if (!path) {
    throw new Error('Báo cáo không có nội dung đích hợp lệ.');
  }
  return requestJson<void>(path, { method: 'DELETE', accessToken });
}
