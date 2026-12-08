import React from 'react';
import { Alert, Text } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import {
  createArticleComment,
  deleteArticle,
  getArticle,
  getArticleComments,
  getArticles,
  getAuthorCard,
  toggleArticleLike,
  updateArticle,
  type Article,
  type ArticleComment,
} from '../src/api/articles';
import { CommunityArticlesScreen } from '../src/screens/CommunityArticlesScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/articles', () => ({
  ...jest.requireActual('../src/api/articles'),
  getArticles: jest.fn(),
  getArticle: jest.fn(),
  getArticleComments: jest.fn(),
  toggleArticleLike: jest.fn(),
  createArticle: jest.fn(),
  updateArticle: jest.fn(),
  deleteArticle: jest.fn(),
  setArticlePinned: jest.fn(),
  reportArticle: jest.fn(),
  uploadArticleImage: jest.fn(),
  createArticleComment: jest.fn(),
  updateArticleComment: jest.fn(),
  deleteArticleComment: jest.fn(),
  toggleArticleCommentLike: jest.fn(),
  reportArticleComment: jest.fn(),
  getAuthorCard: jest.fn(),
}));

jest.mock('../src/native/documentPicker', () => ({
  pickImageDocument: jest.fn(),
}));

jest.mock('react-native-safe-area-context', () => ({
  SafeAreaView: ({ children }: { children: React.ReactNode }) => children,
}));

const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: 1,
  last: true,
});
const article: Article = {
  id: 5,
  title: 'Bài cẩm nang test',
  content: 'Nội dung sức khỏe synthetic.',
  authorId: 2,
  authorName: 'Bác sĩ Test',
  likeCount: 2,
  commentCount: 0,
  likedByMe: false,
};

let renderer: ReactTestRenderer.ReactTestRenderer;

async function render(
  props: Partial<React.ComponentProps<typeof CommunityArticlesScreen>> = {},
) {
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <CommunityArticlesScreen
        accessToken="synthetic-token"
        colors={getColors('light')}
        role="USER"
        onExploreGroups={jest.fn()}
        {...props}
      />,
    );
  });
}

async function press(label: string) {
  await ReactTestRenderer.act(async () => {
    await renderer.root.findByProps({ accessibilityLabel: label }).props.onPress();
  });
}

function labels(label: string) {
  return renderer.root.findAllByProps({ accessibilityLabel: label });
}

function texts() {
  return renderer.root
    .findAllByType(Text)
    .map(node => [node.props.children].flat().join(''));
}

beforeEach(() => {
  jest.clearAllMocks();
  jest
    .mocked(getArticleComments)
    .mockResolvedValue(page<ArticleComment>([]));
  jest
    .mocked(toggleArticleLike)
    .mockResolvedValue({ articleId: 5, likedByMe: true, likeCount: 3 });
});

it('shows real article data and opens detail without exposing publishing to USER', async () => {
  jest.mocked(getArticles).mockResolvedValue(page([article]));
  await render();

  expect(labels('Viết bài cẩm nang')).toHaveLength(0);
  await press('Đọc bài Bài cẩm nang test');
  expect(getArticleComments).toHaveBeenCalledWith('synthetic-token', 5);
  await press('Thích bài Bài cẩm nang test');
  expect(toggleArticleLike).toHaveBeenCalledWith('synthetic-token', 5);
});

it('lays articles out as feed posts that can be liked without opening them', async () => {
  jest.mocked(getArticles).mockResolvedValue(
    page([
      {
        ...article,
        authorRole: 'DOCTOR',
        authorSpecialty: 'Nhi khoa',
        tags: 'dinh duong, #dinh duong',
        commentCount: 4,
        pinned: true,
      },
    ]),
  );
  await render({ role: 'ADMIN' });

  expect(texts()).toEqual(
    expect.arrayContaining([
      'Bác sĩ Test',
      expect.stringMatching(/^Nhi khoa/),
      '#dinh duong',
      '2',
      '4 bình luận',
      'Đã ghim',
    ]),
  );
  expect(texts().filter(text => text === '#dinh duong')).toHaveLength(1);
  expect(labels('Viết bài cẩm nang').length).toBeGreaterThan(0);

  await press('Thích bài Bài cẩm nang test');
  expect(getArticleComments).not.toHaveBeenCalled();
  expect(texts()).toContain('3');
  expect(labels('Bỏ thích bài Bài cẩm nang test').length).toBeGreaterThan(0);

  await press('Bình luận bài Bài cẩm nang test');
  expect(getArticleComments).toHaveBeenCalledWith('synthetic-token', 5);
});

it('offers only the actions the server allows', async () => {
  jest.mocked(getArticles).mockResolvedValue(
    page([
      { ...article, id: 5, canReport: true },
      { ...article, id: 6, title: 'Bài không có quyền' },
    ]),
  );
  await render();

  expect(labels('Tùy chọn bài Bài không có quyền')).toHaveLength(0);
  await press('Tùy chọn bài Bài cẩm nang test');
  expect(labels('Báo cáo bài viết').length).toBeGreaterThan(0);
  expect(labels('Sửa bài viết')).toHaveLength(0);
  expect(labels('Xóa bài viết')).toHaveLength(0);
  expect(labels('Ghim lên đầu')).toHaveLength(0);

  await press('Báo cáo bài viết');
  expect(labels('Gửi báo cáo').length).toBeGreaterThan(0);
});

it('lets the author edit an article with its images and saves through the API', async () => {
  const owned: Article = {
    ...article,
    canEdit: true,
    canDelete: true,
    imageUrls: ['/media/files/articles/2026/12/a.jpg'],
  };
  jest.mocked(getArticles).mockResolvedValue(page([owned]));
  jest
    .mocked(updateArticle)
    .mockResolvedValue({ ...owned, title: 'Tiêu đề mới', editedAt: 'now' });
  await render({ role: 'DOCTOR' });

  await press('Tùy chọn bài Bài cẩm nang test');
  await press('Sửa bài viết');
  const title = renderer.root.findByProps({
    accessibilityLabel: 'Tiêu đề bài cẩm nang',
  });
  expect(title.props.value).toBe('Bài cẩm nang test');
  expect(labels('Gỡ ảnh 1').length).toBeGreaterThan(0);
  await ReactTestRenderer.act(async () => {
    title.props.onChangeText('Tiêu đề mới');
  });
  await press('Lưu bài cẩm nang');

  expect(updateArticle).toHaveBeenCalledWith('synthetic-token', 5, {
    title: 'Tiêu đề mới',
    content: 'Nội dung sức khỏe synthetic.',
    tags: undefined,
    imageUrls: ['/media/files/articles/2026/12/a.jpg'],
  });
  expect(texts()).toContain('Tiêu đề mới');
  expect(texts()).toContain('Đã cập nhật bài viết.');
});

it('confirms before deleting and removes the article from the feed', async () => {
  jest
    .mocked(getArticles)
    .mockResolvedValue(page([{ ...article, canDelete: true }]));
  jest.mocked(deleteArticle).mockResolvedValue(undefined);
  const alert = jest.spyOn(Alert, 'alert');
  await render({ role: 'ADMIN' });

  await press('Tùy chọn bài Bài cẩm nang test');
  await press('Xóa bài viết');
  expect(deleteArticle).not.toHaveBeenCalled();
  const buttons = alert.mock.calls[0][2] ?? [];
  await ReactTestRenderer.act(async () => {
    await buttons.find(button => button.text === 'Xóa')?.onPress?.();
  });

  expect(deleteArticle).toHaveBeenCalledWith('synthetic-token', 5);
  expect(labels('Đọc bài Bài cẩm nang test')).toHaveLength(0);
  expect(texts()).toContain('Đã xóa bài viết.');
});

it('threads replies under the root and keeps a deleted comment with replies as a placeholder', async () => {
  const reply: ArticleComment = {
    id: 71,
    articleId: 5,
    parentCommentId: 70,
    authorId: 4,
    authorName: 'Lan',
    content: 'Mình cũng thắc mắc',
    editedAt: '2026-12-08T00:00:00Z',
    likeCount: 1,
    canReport: true,
  };
  jest.mocked(getArticles).mockResolvedValue(page([article]));
  jest.mocked(getArticleComments).mockResolvedValue(
    page<ArticleComment>([
      { id: 70, articleId: 5, deleted: true, content: null, replies: [reply] },
    ]),
  );
  jest.mocked(createArticleComment).mockResolvedValue({
    id: 72,
    articleId: 5,
    parentCommentId: 70,
    authorName: 'Tôi',
    content: '@Lan cảm ơn',
  });
  await render();
  await press('Đọc bài Bài cẩm nang test');

  expect(texts()).toContain('Bình luận đã bị xóa');
  expect(texts().some(text => text.includes('Đã chỉnh sửa'))).toBe(true);
  expect(labels('Trả lời bình luận của Bình luận đã bị xóa')).toHaveLength(0);

  await press('Trả lời bình luận của Lan');
  const input = renderer.root.findByProps({
    accessibilityLabel: 'Nội dung bình luận cẩm nang',
  });
  expect(input.props.value).toBe('@Lan ');
  await ReactTestRenderer.act(async () => {
    input.props.onChangeText('@Lan cảm ơn');
  });
  await press('Gửi bình luận cẩm nang');

  expect(createArticleComment).toHaveBeenCalledWith(
    'synthetic-token',
    5,
    '@Lan cảm ơn',
    71,
  );
  expect(texts()).toContain('@Lan cảm ơn');
});

it('books the article author from the author card with the article as context', async () => {
  jest.mocked(getArticles).mockResolvedValue(page([article]));
  jest.mocked(getAuthorCard).mockResolvedValue({
    userId: 2,
    fullName: 'Bác sĩ Test',
    role: 'DOCTOR',
    specialty: 'Nhi khoa',
    hospitalName: 'BV Synthetic',
    verifiedDoctor: true,
    acceptingBookings: true,
    articleCount: 3,
    canBook: true,
  });
  const onBookDoctor = jest.fn();
  await render({
    booking: { profileName: 'Bé Na', canEdit: true },
    onBookDoctor,
  });

  await press('Xem thông tin Bác sĩ Test');
  expect(getAuthorCard).toHaveBeenCalledWith('synthetic-token', 2);
  expect(texts()).toEqual(
    expect.arrayContaining([
      'Nhi khoa · BV Synthetic',
      '3 bài cẩm nang đã đăng',
      'cho Bé Na',
    ]),
  );
  await press('Đặt khám với Bác sĩ Test');

  expect(onBookDoctor).toHaveBeenCalledWith(
    2,
    'Tôi đọc bài "Bài cẩm nang test" trên MediCare và muốn được bác sĩ tư vấn thêm.',
    5,
  );
});

it('hides booking for a read-only care profile', async () => {
  jest.mocked(getArticles).mockResolvedValue(page([article]));
  jest.mocked(getAuthorCard).mockResolvedValue({
    userId: 2,
    fullName: 'Bác sĩ Test',
    role: 'DOCTOR',
    verifiedDoctor: true,
    acceptingBookings: true,
    articleCount: 1,
    canBook: true,
  });
  await render({
    booking: { profileName: 'Ông Ba', canEdit: false },
    onBookDoctor: jest.fn(),
  });

  await press('Xem thông tin Bác sĩ Test');
  expect(labels('Đặt khám với Bác sĩ Test')).toHaveLength(0);
  expect(texts().some(text => text.includes('chỉ được xem'))).toBe(true);
});

it('opens the article named by a notification', async () => {
  jest.mocked(getArticles).mockResolvedValue(page([]));
  jest.mocked(getArticle).mockResolvedValue({ ...article, id: 9 });
  const handled = jest.fn();
  await render({ initialArticleId: 9, onInitialArticleHandled: handled });

  expect(getArticle).toHaveBeenCalledWith('synthetic-token', 9);
  expect(handled).toHaveBeenCalled();
  expect(labels('Quay lại cẩm nang').length).toBeGreaterThan(0);
  expect(getArticleComments).toHaveBeenCalledWith('synthetic-token', 9);
});
