import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  approveCommunityPost,
  getCommunityGroupPreview,
  getCommunityPosts,
  getMyCommunityGroups,
  getPendingCommunityPosts,
  rejectCommunityPost,
} from '../src/api/community';
import { CommunityScreen } from '../src/screens/CommunityScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/community', () => ({
  approveCommunityPost: jest.fn(),
  createCommunityPost: jest.fn(),
  createCommunityPostComment: jest.fn(),
  getCommunityGroupPreview: jest.fn(),
  getCommunityPostComments: jest.fn(),
  getCommunityPosts: jest.fn(),
  getDiscoverCommunityGroups: jest.fn(),
  getMyCommunityGroups: jest.fn(),
  getPendingCommunityPosts: jest.fn(),
  joinCommunityGroup: jest.fn(),
  rejectCommunityPost: jest.fn(),
  reportCommunityComment: jest.fn(),
  reportCommunityPost: jest.fn(),
  toggleCommunityPostLike: jest.fn(),
}));

jest.mock('../src/api/articles', () => ({
  getArticles: jest.fn().mockResolvedValue({
    content: [],
    page: 0,
    size: 20,
    totalElements: 0,
    totalPages: 0,
    last: true,
  }),
}));

const colors = getColors('light');
const emptyPage = {
  content: [],
  page: 0,
  size: 30,
  totalElements: 0,
  totalPages: 0,
  last: true,
};
const hostGroup = {
  id: 9,
  name: 'Sức khỏe gia đình',
  joined: true,
  memberCount: 4,
};
const pendingPost = {
  id: 41,
  chatGroupId: 9,
  title: 'Bài cần duyệt',
  content: 'Nội dung kiểm duyệt synthetic.',
  authorName: 'Thành viên thử',
  status: 'PENDING_APPROVAL',
  likeCount: 0,
  commentCount: 0,
  likedByMe: false,
};

async function openGroupCommunity() {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <CommunityScreen
        accessToken="access-token"
        colors={colors}
        role="USER"
      />,
    );
    await Promise.resolve();
    await Promise.resolve();
  });
  await ReactTestRenderer.act(async () => {
    renderer.root
      .findByProps({ accessibilityLabel: 'Hội nhóm' })
      .props.onPress();
    await Promise.resolve();
    await Promise.resolve();
  });
  return renderer;
}

describe('community host moderation', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (getMyCommunityGroups as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [hostGroup],
    });
    (getCommunityPosts as jest.Mock).mockResolvedValue(emptyPage);
    (getCommunityGroupPreview as jest.Mock).mockResolvedValue({
      id: hostGroup.id,
      name: hostGroup.name,
      joined: true,
      myRole: 'HOST',
    });
    (getPendingCommunityPosts as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [pendingPost],
      totalElements: 1,
    });
    (approveCommunityPost as jest.Mock).mockResolvedValue(undefined);
    (rejectCommunityPost as jest.Mock).mockResolvedValue(undefined);
  });

  it('lets a group host review and approve a pending post', async () => {
    const renderer = await openGroupCommunity();
    const openQueue = renderer.root.findByProps({
      accessibilityLabel: 'Mở hàng chờ duyệt bài viết',
    });
    await ReactTestRenderer.act(async () => {
      openQueue.props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });

    expect(getPendingCommunityPosts).toHaveBeenCalledWith(
      'access-token',
      hostGroup.id,
    );
    expect(
      renderer.root.findAllByProps({ children: 'Bài cần duyệt' }),
    ).not.toHaveLength(0);
    const approveButton = renderer.root.findByProps({
      accessibilityLabel: 'Duyệt bài Bài cần duyệt',
    });
    await ReactTestRenderer.act(async () => {
      approveButton.props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });

    expect(approveCommunityPost).toHaveBeenCalledWith('access-token', 41);
    expect(getPendingCommunityPosts).toHaveBeenCalledTimes(2);
  });

  it('requires a reason before a host rejects a pending post', async () => {
    const renderer = await openGroupCommunity();
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Mở hàng chờ duyệt bài viết' })
        .props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Từ chối bài Bài cần duyệt' })
        .props.onPress();
    });
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Lý do từ chối bài viết' })
        .props.onChangeText('Thiếu nguồn tham khảo');
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Xác nhận từ chối bài viết' })
        .props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });

    expect(rejectCommunityPost).toHaveBeenCalledWith(
      'access-token',
      41,
      'Thiếu nguồn tham khảo',
    );
  });
});
