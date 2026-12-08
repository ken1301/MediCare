import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type CommunityGroup = {
  id: number;
  name: string;
  description?: string;
  category?: string;
  tags?: string;
  isPrivate?: boolean;
  leadDoctorId?: number;
  leadDoctorName?: string;
  memberCount: number;
  joined: boolean;
  isFrozen?: boolean;
  latestMessage?: string;
  latestActivityAt?: string;
};

export type CommunityGroupRole = 'HOST' | 'MODERATOR' | 'MEMBER';

export type CommunityGroupPreview = {
  id: number;
  name: string;
  joined: boolean;
  myRole?: CommunityGroupRole;
  isFrozen?: boolean;
};

export type CommunityPost = {
  id: number;
  chatGroupId: number;
  chatGroupName?: string;
  authorId?: number;
  authorName?: string;
  authorAvatarUrl?: string;
  authorRole?: string;
  title?: string;
  content: string;
  tags?: string;
  replyToPostId?: number;
  imageUrl?: string;
  createdAt?: string;
  status?: string;
  rejectionReason?: string;
  likeCount: number;
  commentCount: number;
  likedByMe: boolean;
};

export type CreateCommunityPostRequest = {
  title: string;
  content: string;
  tags?: string;
  imageUrl?: string;
};

export type CommunityComment = {
  id: number;
  groupPostId: number;
  authorId?: number;
  authorName?: string;
  authorAvatarUrl?: string;
  authorRole?: string;
  content: string;
  createdAt?: string;
  editedAt?: string;
  likeCount?: number;
  likedByMe?: boolean;
  /** Server-decided: the author edits; author, post author, HOST/MODERATOR and ADMIN delete. */
  canEdit?: boolean;
  canDelete?: boolean;
  canReport?: boolean;
};

export type CommentLikeState = {
  commentId: number;
  likedByMe: boolean;
  likeCount: number;
};

export type CommunityReportRequest = {
  reason: string;
};

type GroupFlagsWire = {
  isFrozen?: boolean;
  frozen?: boolean;
  isPrivate?: boolean;
  private?: boolean;
};

// The server serialises the Java booleans isFrozen/isPrivate as frozen/private.
export function normalizeGroupFlags<T extends GroupFlagsWire>(
  group: T,
): Omit<T, 'frozen' | 'private'> {
  if (!group) return group;
  const { frozen, private: isPrivateWire, ...rest } = group;
  return {
    ...rest,
    isFrozen: group.isFrozen ?? frozen,
    isPrivate: group.isPrivate ?? isPrivateWire,
  } as Omit<T, 'frozen' | 'private'>;
}

export function normalizeGroupPage(
  page: PageResponse<CommunityGroup>,
): PageResponse<CommunityGroup> {
  return { ...page, content: page.content.map(normalizeGroupFlags) };
}

export function getMyCommunityGroups(accessToken: string, page = 0) {
  return requestJson<PageResponse<CommunityGroup>>(
    `/communities/v2/my?page=${page}&size=30`,
    { accessToken },
  ).then(normalizeGroupPage);
}

export function getCommunityGroupPreview(accessToken: string, groupId: number) {
  return requestJson<CommunityGroupPreview>(`/communities/${groupId}/preview`, {
    accessToken,
  }).then(normalizeGroupFlags);
}

export function getDiscoverCommunityGroups(accessToken: string, page = 0) {
  return requestJson<PageResponse<CommunityGroup>>(
    `/communities/v2/discover?page=${page}&size=30`,
    { accessToken },
  ).then(normalizeGroupPage);
}

export function joinCommunityGroup(accessToken: string, groupId: number) {
  return requestJson<CommunityGroup>(`/communities/${groupId}/join`, {
    method: 'POST',
    accessToken,
  }).then(normalizeGroupFlags);
}

export function getCommunityPosts(
  accessToken: string,
  groupId: number,
  page = 0,
) {
  return requestJson<PageResponse<CommunityPost>>(
    `/communities/${groupId}/posts?page=${page}&size=30`,
    { accessToken },
  );
}

export function getMyCommunityPosts(
  accessToken: string,
  groupId: number,
  page = 0,
) {
  return requestJson<PageResponse<CommunityPost>>(
    `/communities/${groupId}/posts/my?page=${page}&size=30`,
    { accessToken },
  );
}

export function updateCommunityPost(
  accessToken: string,
  postId: number,
  body: CreateCommunityPostRequest,
) {
  return requestJson<CommunityPost>(`/communities/posts/${postId}`, {
    method: 'PATCH',
    accessToken,
    body,
  });
}

export function deleteCommunityPost(accessToken: string, postId: number) {
  return requestJson<void>(`/communities/posts/${postId}`, {
    method: 'DELETE',
    accessToken,
  });
}

export function getPendingCommunityPosts(
  accessToken: string,
  groupId: number,
  page = 0,
) {
  return requestJson<PageResponse<CommunityPost>>(
    `/communities/${groupId}/posts/pending?page=${page}&size=30`,
    { accessToken },
  );
}

export function approveCommunityPost(accessToken: string, postId: number) {
  return requestJson<void>(`/communities/posts/${postId}/approve`, {
    method: 'POST',
    accessToken,
  });
}

export function rejectCommunityPost(
  accessToken: string,
  postId: number,
  reason: string,
) {
  return requestJson<void>(
    `/communities/posts/${postId}/reject?reason=${encodeURIComponent(reason)}`,
    { method: 'POST', accessToken },
  );
}

export function createCommunityPost(
  accessToken: string,
  groupId: number,
  body: CreateCommunityPostRequest,
) {
  return requestJson<CommunityPost>(`/communities/${groupId}/posts`, {
    method: 'POST',
    accessToken,
    body,
  });
}

export function toggleCommunityPostLike(accessToken: string, postId: number) {
  return requestJson<{ postId: number; likedByMe: boolean; likeCount: number }>(
    `/communities/posts/${postId}/like`,
    { method: 'POST', accessToken },
  );
}

export function getCommunityPostComments(
  accessToken: string,
  postId: number,
  page = 0,
) {
  return requestJson<PageResponse<CommunityComment>>(
    `/communities/posts/${postId}/comments?page=${page}&size=30`,
    { accessToken },
  );
}

export function createCommunityPostComment(
  accessToken: string,
  postId: number,
  content: string,
) {
  return requestJson<CommunityComment>(
    `/communities/posts/${postId}/comments`,
    { method: 'POST', accessToken, body: { content } },
  );
}

export function updateCommunityPostComment(
  accessToken: string,
  commentId: number,
  content: string,
) {
  return requestJson<CommunityComment>(`/posts/comments/${commentId}`, {
    method: 'PUT',
    accessToken,
    body: { content },
  });
}

export function deleteCommunityPostComment(
  accessToken: string,
  commentId: number,
) {
  return requestJson<void>(`/posts/comments/${commentId}`, {
    method: 'DELETE',
    accessToken,
  });
}

export function toggleCommunityPostCommentLike(
  accessToken: string,
  commentId: number,
) {
  return requestJson<CommentLikeState>(`/posts/comments/${commentId}/like`, {
    method: 'POST',
    accessToken,
  });
}

export function reportCommunityPost(
  accessToken: string,
  postId: number,
  reason: string,
) {
  return requestJson<void>(`/posts/${postId}/report`, {
    method: 'POST',
    accessToken,
    body: { reason } satisfies CommunityReportRequest,
  });
}

export function reportCommunityComment(
  accessToken: string,
  commentId: number,
  reason: string,
) {
  return requestJson<void>(`/posts/comments/${commentId}/report`, {
    method: 'POST',
    accessToken,
    body: { reason } satisfies CommunityReportRequest,
  });
}
