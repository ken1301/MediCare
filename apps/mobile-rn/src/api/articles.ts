import { requestJson } from './http';
import type { PageResponse } from './notifications';

export type Article = {
  id: number;
  title: string;
  content: string;
  tags?: string;
  imageUrl?: string;
  authorName?: string;
  authorRole?: string;
  authorSpecialty?: string;
  createdAt?: string;
  likeCount: number;
  commentCount: number;
  likedByMe: boolean;
};

export type ArticleComment = {
  id: number;
  articleId: number;
  authorName?: string;
  authorRole?: string;
  content: string;
  createdAt?: string;
};

export function getArticles(accessToken: string, page = 0) {
  return requestJson<PageResponse<Article>>(
    `/articles/v2?page=${page}&size=20`,
    { accessToken },
  );
}

export function createArticle(
  accessToken: string,
  body: { title: string; content: string; tags?: string },
) {
  return requestJson<Article>('/articles', {
    method: 'POST',
    accessToken,
    body,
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
) {
  return requestJson<ArticleComment>(`/articles/${articleId}/comments`, {
    method: 'POST',
    accessToken,
    body: { content },
  });
}
