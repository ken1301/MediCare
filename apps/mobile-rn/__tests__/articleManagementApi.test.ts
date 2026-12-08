import { deleteReportedContent } from '../src/api/adminModeration';
import {
  articleImageSource,
  articleImages,
  createArticleComment,
  setArticlePinned,
  updateArticle,
} from '../src/api/articles';
import {
  deleteCommunityPostComment,
  toggleCommunityPostCommentLike,
  updateCommunityPostComment,
} from '../src/api/community';
import { API_BASE_URL } from '../src/config/runtime';
import { resolveNotificationRouting } from '../src/navigation/notificationRouting';

function mockFetch() {
  return jest.spyOn(globalThis, 'fetch').mockResolvedValue({
    ok: true,
    status: 200,
    text: async () => JSON.stringify({ success: true, data: null }),
  } as Response);
}

function lastCall(spy: ReturnType<typeof mockFetch>) {
  const [url, init] = spy.mock.calls[spy.mock.calls.length - 1];
  return {
    url: String(url),
    method: init?.method,
    body: init?.body ? JSON.parse(String(init.body)) : undefined,
  };
}

afterEach(() => jest.restoreAllMocks());

describe('Cẩm nang management API', () => {
  it('sends edits, pins and replies to the article endpoints', async () => {
    const spy = mockFetch();

    await updateArticle('token', 5, {
      title: 'Tiêu đề',
      content: 'Nội dung',
      imageUrls: ['/media/files/articles/2026/12/a.jpg'],
    });
    expect(lastCall(spy)).toMatchObject({
      method: 'PUT',
      body: { title: 'Tiêu đề', imageUrls: ['/media/files/articles/2026/12/a.jpg'] },
    });
    expect(lastCall(spy).url).toContain('/articles/5');

    await setArticlePinned('token', 5, true);
    expect(lastCall(spy)).toMatchObject({ method: 'POST' });
    expect(lastCall(spy).url).toContain('/articles/5/pin');
    await setArticlePinned('token', 5, false);
    expect(lastCall(spy).method).toBe('DELETE');

    await createArticleComment('token', 5, '@Lan cảm ơn', 70);
    expect(lastCall(spy)).toMatchObject({
      method: 'POST',
      body: { content: '@Lan cảm ơn', parentCommentId: 70 },
    });
  });

  it('removes reported Cẩm nang content through the admin endpoints', async () => {
    const spy = mockFetch();

    await deleteReportedContent('token', {
      contentType: 'ARTICLE',
      articleId: 5,
    });
    expect(lastCall(spy)).toMatchObject({ method: 'DELETE' });
    expect(lastCall(spy).url).toContain('/admin/articles/5');

    await deleteReportedContent('token', {
      contentType: 'ARTICLE_COMMENT',
      articleId: 5,
      articleCommentId: 70,
    });
    expect(lastCall(spy).url).toContain('/admin/comments/70');
  });

  it('edits, deletes and hearts group comments', async () => {
    const spy = mockFetch();

    await updateCommunityPostComment('token', 9, 'Đã sửa');
    expect(lastCall(spy)).toMatchObject({
      method: 'PUT',
      body: { content: 'Đã sửa' },
    });
    expect(lastCall(spy).url).toContain('/posts/comments/9');

    await deleteCommunityPostComment('token', 9);
    expect(lastCall(spy).method).toBe('DELETE');

    await toggleCommunityPostCommentLike('token', 9);
    expect(lastCall(spy)).toMatchObject({ method: 'POST' });
    expect(lastCall(spy).url).toContain('/posts/comments/9/like');
  });

  it('turns server image paths into loadable URLs and keeps the cover first', () => {
    expect(articleImageSource('/media/files/articles/2026/12/a.jpg')).toBe(
      `${API_BASE_URL}/media/files/articles/2026/12/a.jpg`,
    );
    expect(articleImageSource('https://cdn.example.test/a.jpg')).toBe(
      'https://cdn.example.test/a.jpg',
    );
    expect(
      articleImages({
        imageUrl: '/media/files/articles/2026/12/old.jpg',
      }),
    ).toEqual(['/media/files/articles/2026/12/old.jpg']);
  });

  it('opens the article from comment and removal notifications', () => {
    const base = {
      id: 1,
      title: 'Bình luận mới trên bài cẩm nang',
      message: 'Lan đã bình luận',
      type: 'SYSTEM',
      isRead: false,
      createdAt: '2026-12-09T00:00:00Z',
      referenceType: 'ARTICLE',
    };
    expect(
      resolveNotificationRouting({ ...base, referenceId: 5 }, 'DOCTOR'),
    ).toEqual({ destination: 'article', articleId: 5 });
    expect(
      resolveNotificationRouting({ ...base, referenceId: 0 }, 'USER'),
    ).toEqual({ destination: 'consume', refreshUser: false });
    expect(
      resolveNotificationRouting({ ...base, referenceId: 5 }, 'ADMIN'),
    ).toEqual({ destination: 'unhandled' });
  });
});
