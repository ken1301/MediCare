import { API_BASE_URL } from '../config/runtime';
import type { PickedDocument } from './doctorVerification';
import { requestJson } from './http';
import type { PageResponse } from './notifications';

export const MAX_ARTICLE_IMAGES = 6;

export type Article = {
  id: number;
  title: string;
  content: string;
  tags?: string;
  imageUrl?: string;
  imageUrls?: string[];
  authorId?: number;
  authorName?: string;
  authorAvatarUrl?: string;
  authorRole?: string;
  authorSpecialty?: string;
  authorHospitalName?: string;
  authorPrivateGroupId?: number;
  authorSpecialtyGroupId?: number;
  createdAt?: string;
  editedAt?: string;
  pinned?: boolean;
  likeCount: number;
  commentCount: number;
  likedByMe: boolean;
  /** Server-computed permissions; the server still checks every action. */
  canEdit?: boolean;
  canDelete?: boolean;
  canPin?: boolean;
  canReport?: boolean;
};

export type ArticleComment = {
  id: number;
  articleId: number;
  parentCommentId?: number | null;
  authorId?: number | null;
  authorName?: string | null;
  authorAvatarUrl?: string | null;
  authorRole?: string | null;
  /** Null when the comment was deleted but still holds replies. */
  content: string | null;
  createdAt?: string;
  editedAt?: string | null;
  deleted?: boolean;
  likeCount?: number;
  likedByMe?: boolean;
  canEdit?: boolean;
  canDelete?: boolean;
  canReport?: boolean;
  replies?: ArticleComment[];
};

export type ArticleDraft = {
  title: string;
  content: string;
  tags?: string;
  imageUrls?: string[];
};

export type AuthorCard = {
  userId: number;
  fullName?: string;
  avatarUrl?: string;
  role?: string;
  specialty?: string;
  hospitalName?: string;
  verifiedDoctor: boolean;
  acceptingBookings: boolean;
  articleCount: number;
  privateGroupId?: number;
  specialtyGroupId?: number;
  canBook: boolean;
};

export type LikeState = { likedByMe: boolean; likeCount: number };

/** Turns the API-relative image path the server returns into a loadable URL. */
export function articleImageSource(url?: string | null) {
  if (!url) return null;
  if (/^https?:\/\//i.test(url)) return url;
  return `${API_BASE_URL}${url.startsWith('/') ? url : `/${url}`}`;
}

/** Image list of an article, falling back to the legacy single cover. */
export function articleImages(article: Pick<Article, 'imageUrls' | 'imageUrl'>) {
  if (article.imageUrls?.length) return article.imageUrls;
  return article.imageUrl ? [article.imageUrl] : [];
}

export function getArticles(accessToken: string, page = 0, authorId?: number) {
  const author = authorId ? `&authorId=${authorId}` : '';
  return requestJson<PageResponse<Article>>(
    `/articles/v2?page=${page}&size=20${author}`,
    { accessToken },
  );
}

export function getArticle(accessToken: string, articleId: number) {
  return requestJson<Article>(`/articles/${articleId}`, { accessToken });
}

export function createArticle(accessToken: string, body: ArticleDraft) {
  return requestJson<Article>('/articles', {
    method: 'POST',
    accessToken,
    body,
  });
}

export function updateArticle(
  accessToken: string,
  articleId: number,
  body: ArticleDraft,
) {
  return requestJson<Article>(`/articles/${articleId}`, {
    method: 'PUT',
    accessToken,
    body,
  });
}

export function deleteArticle(accessToken: string, articleId: number) {
  return requestJson<void>(`/articles/${articleId}`, {
    method: 'DELETE',
    accessToken,
  });
}

export function setArticlePinned(
  accessToken: string,
  articleId: number,
  pinned: boolean,
) {
  return requestJson<Article>(`/articles/${articleId}/pin`, {
    method: pinned ? 'POST' : 'DELETE',
    accessToken,
  });
}

export function reportArticle(
  accessToken: string,
  articleId: number,
  reason: string,
) {
  return requestJson<void>(`/articles/${articleId}/report`, {
    method: 'POST',
    accessToken,
    body: { reason },
  });
}

export function uploadArticleImage(
  accessToken: string,
  image: PickedDocument,
) {
  const form = new FormData();
  form.append('file', {
    uri: image.uri,
    name: image.name,
    type: image.type,
  } as unknown as Blob);
  return requestJson<{ url: string }>('/media/upload?category=articles', {
    method: 'POST',
    accessToken,
    body: form,
  });
}

export function toggleArticleLike(accessToken: string, articleId: number) {
  return requestJson<{
    articleId: number;
    likedByMe: boolean;
    likeCount: number;
  }>(`/articles/${articleId}/like`, { method: 'POST', accessToken });
}

export function getArticleComments(
  accessToken: string,
  articleId: number,
  page = 0,
) {
  return requestJson<PageResponse<ArticleComment>>(
    `/articles/v2/${articleId}/comments?page=${page}&size=20`,
    { accessToken },
  );
}

export function createArticleComment(
  accessToken: string,
  articleId: number,
  content: string,
  parentCommentId?: number,
) {
  return requestJson<ArticleComment>(`/articles/${articleId}/comments`, {
    method: 'POST',
    accessToken,
    body: parentCommentId ? { content, parentCommentId } : { content },
  });
}

export function updateArticleComment(
  accessToken: string,
  commentId: number,
  content: string,
) {
  return requestJson<ArticleComment>(`/articles/comments/${commentId}`, {
    method: 'PUT',
    accessToken,
    body: { content },
  });
}

export function deleteArticleComment(accessToken: string, commentId: number) {
  return requestJson<void>(`/articles/comments/${commentId}`, {
    method: 'DELETE',
    accessToken,
  });
}

export function toggleArticleCommentLike(
  accessToken: string,
  commentId: number,
) {
  return requestJson<LikeState & { commentId: number }>(
    `/articles/comments/${commentId}/like`,
    { method: 'POST', accessToken },
  );
}

export function reportArticleComment(
  accessToken: string,
  commentId: number,
  reason: string,
) {
  return requestJson<void>(`/articles/comments/${commentId}/report`, {
    method: 'POST',
    accessToken,
    body: { reason },
  });
}

export function getAuthorCard(accessToken: string, userId: number) {
  return requestJson<AuthorCard>(`/articles/authors/${userId}`, {
    accessToken,
  });
}
