import React from 'react';
import { Text } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import {
  getArticles,
  getArticleComments,
  toggleArticleLike,
} from '../src/api/articles';
import { CommunityArticlesScreen } from '../src/screens/CommunityArticlesScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/articles', () => ({
  getArticles: jest.fn(),
  getArticleComments: jest.fn(),
  toggleArticleLike: jest.fn(),
  createArticle: jest.fn(),
  createArticleComment: jest.fn(),
}));

const page = (content: unknown[]) => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages: 1,
  last: true,
});
const article = {
  id: 5,
  title: 'Bài cẩm nang test',
  content: 'Nội dung sức khỏe synthetic.',
  authorName: 'Bác sĩ Test',
  likeCount: 2,
  commentCount: 0,
  likedByMe: false,
};

it('shows real article data and opens detail without exposing publishing to USER', async () => {
  jest
    .mocked(getArticles)
    .mockResolvedValue(
      page([article]) as Awaited<ReturnType<typeof getArticles>>,
    );
  jest
    .mocked(getArticleComments)
    .mockResolvedValue(
      page([]) as Awaited<ReturnType<typeof getArticleComments>>,
    );
  jest
    .mocked(toggleArticleLike)
    .mockResolvedValue({ articleId: 5, likedByMe: true, likeCount: 3 });
  let renderer: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <CommunityArticlesScreen
        accessToken="synthetic-token"
        colors={getColors('light')}
        role="USER"
        onExploreGroups={jest.fn()}
      />,
    );
  });
  expect(
    renderer!.root.findAllByProps({ accessibilityLabel: 'Viết bài cẩm nang' }),
  ).toHaveLength(0);
  await ReactTestRenderer.act(async () => {
    renderer!.root
      .findByProps({ accessibilityLabel: 'Đọc bài Bài cẩm nang test' })
      .props.onPress();
  });
  expect(getArticleComments).toHaveBeenCalledWith('synthetic-token', 5);
  await ReactTestRenderer.act(async () => {
    await renderer!.root
      .findByProps({ accessibilityLabel: 'Thích bài Bài cẩm nang test' })
      .props.onPress();
  });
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
      },
    ]) as Awaited<ReturnType<typeof getArticles>>,
  );
  jest.mocked(getArticleComments).mockClear();
  jest
    .mocked(toggleArticleLike)
    .mockResolvedValue({ articleId: 5, likedByMe: true, likeCount: 3 });
  let renderer: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <CommunityArticlesScreen
        accessToken="synthetic-token"
        colors={getColors('light')}
        role="ADMIN"
        onExploreGroups={jest.fn()}
      />,
    );
  });
  const texts = () =>
    renderer!.root
      .findAllByType(Text)
      .map(node => [node.props.children].flat().join(''));
  expect(texts()).toEqual(
    expect.arrayContaining([
      'Bác sĩ Test',
      expect.stringMatching(/^Nhi khoa/),
      '#dinh duong',
      '2',
      '4 bình luận',
    ]),
  );
  expect(texts().filter(text => text === '#dinh duong')).toHaveLength(1);
  expect(
    renderer!.root.findAllByProps({ accessibilityLabel: 'Viết bài cẩm nang' })
      .length,
  ).toBeGreaterThan(0);

  await ReactTestRenderer.act(async () => {
    await renderer!.root
      .findByProps({ accessibilityLabel: 'Thích bài Bài cẩm nang test' })
      .props.onPress();
  });
  expect(toggleArticleLike).toHaveBeenCalledWith('synthetic-token', 5);
  expect(getArticleComments).not.toHaveBeenCalled();
  expect(texts()).toContain('3');
  expect(
    renderer!.root.findAllByProps({
      accessibilityLabel: 'Bỏ thích bài Bài cẩm nang test',
    }).length,
  ).toBeGreaterThan(0);

  await ReactTestRenderer.act(async () => {
    renderer!.root
      .findByProps({ accessibilityLabel: 'Bình luận bài Bài cẩm nang test' })
      .props.onPress();
  });
  expect(getArticleComments).toHaveBeenCalledWith('synthetic-token', 5);
});
