import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { Alert } from 'react-native';
import {
  approveCommunityPost,
  createCommunityPost,
  getCommunityGroupPreview,
  getCommunityPostComments,
  getCommunityPosts,
  getDiscoverCommunityGroups,
  getMyCommunityGroups,
  getMyCommunityPosts,
  updateCommunityPost,
  deleteCommunityPost,
  getPendingCommunityPosts,
  joinCommunityGroup,
  rejectCommunityPost,
  reportCommunityPost,
  deleteCommunityPostComment,
  toggleCommunityPostCommentLike,
  updateCommunityPostComment,
} from '../src/api/community';
import { CommunityScreen } from '../src/screens/CommunityScreen';
import { getGroupChatMessages } from '../src/api/groupChat';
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
  getMyCommunityPosts: jest.fn(),
  updateCommunityPost: jest.fn(),
  deleteCommunityPost: jest.fn(),
  getPendingCommunityPosts: jest.fn(),
  joinCommunityGroup: jest.fn(),
  rejectCommunityPost: jest.fn(),
  reportCommunityComment: jest.fn(),
  reportCommunityPost: jest.fn(),
  toggleCommunityPostLike: jest.fn(),
  updateCommunityPostComment: jest.fn(),
  deleteCommunityPostComment: jest.fn(),
  toggleCommunityPostCommentLike: jest.fn(),
}));

jest.mock('react-native-safe-area-context', () => ({
  ...jest.requireActual('react-native-safe-area-context'),
  SafeAreaView: ({ children }: { children: React.ReactNode }) => children,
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

jest.mock('../src/api/groupChat', () => ({
  getGroupChatMessages: jest.fn(),
  GroupChatSocket: jest.fn(() => ({
    connect: jest.fn(),
    disconnect: jest.fn(),
  })),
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
        currentUserId={7}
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
  await ReactTestRenderer.act(async () => {
    renderer.root
      .findByProps({ accessibilityLabel: 'Chọn nhóm Sức khỏe gia đình' })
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
    (getCommunityPostComments as jest.Mock).mockResolvedValue(emptyPage);
    (approveCommunityPost as jest.Mock).mockResolvedValue(undefined);
    (rejectCommunityPost as jest.Mock).mockResolvedValue(undefined);
    (getMyCommunityPosts as jest.Mock).mockResolvedValue(emptyPage);
    (getDiscoverCommunityGroups as jest.Mock).mockResolvedValue(emptyPage);
    (joinCommunityGroup as jest.Mock).mockResolvedValue(undefined);
    (updateCommunityPost as jest.Mock).mockResolvedValue(pendingPost);
    (deleteCommunityPost as jest.Mock).mockResolvedValue(undefined);
    jest.mocked(getGroupChatMessages).mockResolvedValue(emptyPage);
  });

  it('opens chat from the joined group and returns to the same community feed', async () => {
    const renderer = await openGroupCommunity();
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Mở trò chuyện nhóm' })
        .props.onPress();
    });
    expect(getGroupChatMessages).toHaveBeenCalledWith(
      'access-token',
      hostGroup.id,
    );
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Quay lại' })
        .props.onPress();
    });
    expect(
      renderer.root.findByProps({ accessibilityLabel: 'Mở trò chuyện nhóm' }),
    ).toBeTruthy();
    await ReactTestRenderer.act(() => renderer.unmount());
  });

  it('keeps group discovery separate from the feed and returns to the list', async () => {
    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <CommunityScreen
          accessToken="access-token"
          colors={colors}
          role="USER"
          currentUserId={7}
        />,
      );
      await Promise.resolve();
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Hội nhóm' })
        .props.onPress();
      await Promise.resolve();
    });
    expect(
      renderer.root.findAllByProps({ accessibilityLabel: 'Bảng tin nhóm' }),
    ).toHaveLength(0);
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Chọn nhóm Sức khỏe gia đình',
      }),
    ).not.toHaveLength(0);

    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Chọn nhóm Sức khỏe gia đình' })
        .props.onPress();
      await Promise.resolve();
    });
    expect(
      renderer.root.findAllByProps({ accessibilityLabel: 'Bảng tin nhóm' }),
    ).not.toHaveLength(0);
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Quay lại danh sách nhóm' })
        .props.onPress();
    });
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Chọn nhóm Sức khỏe gia đình',
      }),
    ).not.toHaveLength(0);
  });

  it('opens the joined group feed after joining from discovery', async () => {
    const discoverGroup = {
      id: 12,
      name: 'Dinh dưỡng gia đình',
      joined: false,
      memberCount: 8,
    };
    (getDiscoverCommunityGroups as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [discoverGroup],
    });
    (joinCommunityGroup as jest.Mock).mockResolvedValue({
      ...discoverGroup,
      joined: true,
      memberCount: 9,
    });

    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <CommunityScreen
          accessToken="access-token"
          colors={colors}
          role="USER"
          currentUserId={7}
        />,
      );
      await Promise.resolve();
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Hội nhóm' })
        .props.onPress();
      await Promise.resolve();
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Khám phá nhóm' })
        .props.onPress();
      await Promise.resolve();
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({
          accessibilityLabel: 'Tham gia nhóm Dinh dưỡng gia đình',
        })
        .props.onPress();
      await Promise.resolve();
    });

    expect(joinCommunityGroup).toHaveBeenCalledWith('access-token', 12);
    expect(
      renderer.root.findAllByProps({ accessibilityLabel: 'Bảng tin nhóm' }),
    ).not.toHaveLength(0);
    expect(getCommunityPosts).toHaveBeenCalledWith('access-token', 12);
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

  it('loads the next moderation page without losing the first page', async () => {
    (getPendingCommunityPosts as jest.Mock)
      .mockResolvedValueOnce({
        ...emptyPage,
        content: [pendingPost],
        last: false,
      })
      .mockResolvedValueOnce({
        ...emptyPage,
        content: [{ ...pendingPost, id: 42, title: 'Bài trang hai' }],
        last: true,
      });
    const renderer = await openGroupCommunity();
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Mở hàng chờ duyệt bài viết' })
        .props.onPress();
      await Promise.resolve();
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Tải thêm bài chờ duyệt' })
        .props.onPress();
      await Promise.resolve();
    });
    expect(getPendingCommunityPosts).toHaveBeenCalledWith('access-token', 9, 1);
    expect(
      renderer.root.findAllByProps({ children: 'Bài cần duyệt' }).length,
    ).toBeGreaterThan(0);
    expect(
      renderer.root.findAllByProps({ children: 'Bài trang hai' }).length,
    ).toBeGreaterThan(0);
  });

  it('loads older comments and preserves existing comments', async () => {
    (getCommunityPosts as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [{ ...pendingPost, status: 'PUBLISHED', commentCount: 2 }],
    });
    (getCommunityPostComments as jest.Mock)
      .mockResolvedValueOnce({
        ...emptyPage,
        content: [{ id: 1, content: 'Bình luận đầu', authorName: 'A' }],
        last: false,
      })
      .mockResolvedValueOnce({
        ...emptyPage,
        content: [{ id: 2, content: 'Bình luận tiếp', authorName: 'B' }],
        last: true,
      });
    const renderer = await openGroupCommunity();
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Mở bình luận cho Bài cần duyệt' })
        .props.onPress();
      await Promise.resolve();
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Tải thêm bình luận' })
        .props.onPress();
      await Promise.resolve();
    });
    expect(getCommunityPostComments).toHaveBeenCalledWith(
      'access-token',
      41,
      1,
    );
    expect(
      renderer.root.findAllByProps({ children: 'Bình luận đầu' }).length,
    ).toBeGreaterThan(0);
    expect(
      renderer.root.findAllByProps({ children: 'Bình luận tiếp' }).length,
    ).toBeGreaterThan(0);
  });

  it('lets the author edit, heart and delete a group comment', async () => {
    (getCommunityPosts as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [{ ...pendingPost, status: 'PUBLISHED', commentCount: 1 }],
    });
    (getCommunityPostComments as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [
        {
          id: 3,
          groupPostId: 41,
          authorId: 7,
          authorName: 'Tôi',
          content: 'Bình luận cũ',
          canEdit: true,
          canDelete: true,
          canReport: false,
        },
      ],
    });
    jest.mocked(updateCommunityPostComment).mockResolvedValue({
      id: 3,
      groupPostId: 41,
      content: 'Bình luận đã sửa',
      editedAt: '2026-12-09T00:00:00Z',
    });
    jest
      .mocked(toggleCommunityPostCommentLike)
      .mockResolvedValue({ commentId: 3, likedByMe: true, likeCount: 1 });
    jest.mocked(deleteCommunityPostComment).mockResolvedValue(undefined);
    const alertSpy = jest
      .spyOn(Alert, 'alert')
      .mockImplementation((_title, _message, buttons) =>
        buttons?.find(button => button.text === 'Xóa')?.onPress?.(),
      );
    const tap = async (renderer: ReactTestRenderer.ReactTestRenderer, label: string) =>
      ReactTestRenderer.act(async () => {
        await renderer.root.findByProps({ accessibilityLabel: label }).props.onPress();
        await Promise.resolve();
      });
    try {
      const renderer = await openGroupCommunity();
      await tap(renderer, 'Mở bình luận cho Bài cần duyệt');

      await tap(renderer, 'Thích bình luận của Tôi');
      expect(toggleCommunityPostCommentLike).toHaveBeenCalledWith('access-token', 3);
      expect(
        renderer.root.findAllByProps({ accessibilityLabel: 'Bỏ thích bình luận của Tôi' })
          .length,
      ).toBeGreaterThan(0);

      await tap(renderer, 'Tùy chọn bình luận của Tôi');
      expect(
        renderer.root.findAllByProps({ accessibilityLabel: 'Báo cáo bình luận' }),
      ).toHaveLength(0);
      await tap(renderer, 'Sửa bình luận');
      await ReactTestRenderer.act(async () => {
        renderer.root
          .findByProps({ accessibilityLabel: 'Sửa nội dung bình luận nhóm' })
          .props.onChangeText('Bình luận đã sửa');
      });
      await tap(renderer, 'Lưu bình luận đã sửa');
      expect(updateCommunityPostComment).toHaveBeenCalledWith(
        'access-token',
        3,
        'Bình luận đã sửa',
      );
      expect(
        renderer.root.findAllByProps({ children: 'Bình luận đã sửa' }).length,
      ).toBeGreaterThan(0);

      await tap(renderer, 'Tùy chọn bình luận của Tôi');
      await tap(renderer, 'Xóa bình luận');
      expect(deleteCommunityPostComment).toHaveBeenCalledWith('access-token', 3);
      expect(
        renderer.root.findAllByProps({ children: 'Bình luận đã sửa' }),
      ).toHaveLength(0);
    } finally {
      alertSpy.mockRestore();
    }
  });

  it('keeps moderation items when loading the next page fails and can retry', async () => {
    (getPendingCommunityPosts as jest.Mock)
      .mockResolvedValueOnce({
        ...emptyPage,
        content: [pendingPost],
        last: false,
      })
      .mockRejectedValueOnce(new Error('network'))
      .mockResolvedValueOnce({
        ...emptyPage,
        content: [{ ...pendingPost, id: 42, title: 'Bài thử lại' }],
        last: true,
      });
    const renderer = await openGroupCommunity();
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Mở hàng chờ duyệt bài viết' })
        .props.onPress();
      await Promise.resolve();
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Tải thêm bài chờ duyệt' })
        .props.onPress();
      await Promise.resolve();
    });
    expect(
      renderer.root.findAllByProps({ children: 'Bài cần duyệt' }).length,
    ).toBeGreaterThan(0);
    expect(
      renderer.root.findAllByProps({
        children: 'Không thể tải thêm bài chờ duyệt.',
      }).length,
    ).toBeGreaterThan(0);
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Tải thêm bài chờ duyệt' })
        .props.onPress();
      await Promise.resolve();
    });
    expect(
      renderer.root.findAllByProps({ children: 'Bài thử lại' }).length,
    ).toBeGreaterThan(0);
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

  it('loads own posts, edits one, and sends it back for moderation', async () => {
    (getMyCommunityPosts as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [
        {
          ...pendingPost,
          id: 52,
          authorId: 7,
          title: 'Bài của tôi',
          status: 'REJECTED',
        },
      ],
    });
    const renderer = await openGroupCommunity();
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Bài của tôi' })
        .props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });
    expect(getMyCommunityPosts).toHaveBeenCalledWith('access-token', 9);
    const editAlert = jest
      .spyOn(Alert, 'alert')
      .mockImplementation((_title, _message, buttons) =>
        buttons?.find(button => button.text === 'Sửa')?.onPress?.(),
      );
    try {
      await ReactTestRenderer.act(() =>
        renderer.root
          .findByProps({ accessibilityLabel: 'Tùy chọn bài Bài của tôi' })
          .props.onPress(),
      );
    } finally {
      editAlert.mockRestore();
    }
    await ReactTestRenderer.act(() =>
      renderer.root
        .findByProps({ accessibilityLabel: 'Nội dung' })
        .props.onChangeText('Đã bổ sung nguồn'),
    );
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Lưu bài viết' })
        .props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });
    expect(updateCommunityPost).toHaveBeenCalledWith(
      'access-token',
      52,
      expect.objectContaining({ content: 'Đã bổ sung nguồn' }),
    );
  });

  it('opens My Posts with a pending confirmation as soon as the post is sent', async () => {
    jest.mocked(createCommunityPost).mockResolvedValue(pendingPost);
    const renderer = await openGroupCommunity();
    const find = (accessibilityLabel: string) =>
      renderer.root.findByProps({ accessibilityLabel });
    await ReactTestRenderer.act(() => find('Tạo bài viết').props.onPress());
    await ReactTestRenderer.act(() => {
      find('Tiêu đề').props.onChangeText(pendingPost.title);
      find('Nội dung').props.onChangeText(pendingPost.content);
    });
    await ReactTestRenderer.act(async () => {
      await find('Gửi bài viết').props.onPress();
    });
    expect(find('Bài của tôi').props.accessibilityState.selected).toBe(true);
    expect(getMyCommunityPosts).toHaveBeenCalledWith('access-token', 9);
    expect(JSON.stringify(renderer.toJSON())).toContain(
      'Bài đã gửi và đang chờ duyệt.',
    );
  });

  it('keeps every report reason available and submits the confirmed choice', async () => {
    const post = { ...pendingPost, authorId: 99, status: 'APPROVED' };
    jest
      .mocked(getCommunityPosts)
      .mockResolvedValue({ ...emptyPage, content: [post] });
    const renderer = await openGroupCommunity();
    const alert = jest
      .spyOn(Alert, 'alert')
      .mockImplementation((_heading, _copy, buttons) => {
        buttons?.find(button => button.text === 'Báo cáo')?.onPress?.();
      });
    try {
      await ReactTestRenderer.act(() =>
        renderer.root
          .findByProps({ accessibilityLabel: `Tùy chọn bài ${post.title}` })
          .props.onPress(),
      );
    } finally {
      alert.mockRestore();
    }
    for (const label of [
      'Spam',
      'Thông tin sai lệch',
      'Nội dung không phù hợp',
    ]) {
      const option = renderer.root.findByProps({ accessibilityLabel: label });
      await ReactTestRenderer.act(() => option.props.onPress());
      expect(option.props.accessibilityState.checked).toBe(true);
    }
    expect(reportCommunityPost).not.toHaveBeenCalled();
    const submit = renderer.root.findByProps({
      accessibilityLabel: 'Gửi báo cáo',
    });
    await ReactTestRenderer.act(async () => {
      await submit.props.onPress();
    });
    expect(reportCommunityPost).toHaveBeenCalledWith(
      'access-token',
      post.id,
      'Nội dung không phù hợp',
    );
    expect(JSON.stringify(renderer.toJSON())).toContain('Đã gửi báo cáo');
  });

  it('confirms before deleting an own post', async () => {
    (getMyCommunityPosts as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [{ ...pendingPost, id: 52, authorId: 7, title: 'Bài của tôi' }],
    });
    const alertSpy = jest
      .spyOn(Alert, 'alert')
      .mockImplementation((_title, _message, buttons) =>
        buttons?.find(button => button.text === 'Xóa')?.onPress?.(),
      );
    try {
      const renderer = await openGroupCommunity();
      await ReactTestRenderer.act(async () => {
        renderer.root
          .findByProps({ accessibilityLabel: 'Bài của tôi' })
          .props.onPress();
        await Promise.resolve();
      });
      await ReactTestRenderer.act(async () => {
        renderer.root
          .findByProps({ accessibilityLabel: 'Tùy chọn bài Bài của tôi' })
          .props.onPress();
        await Promise.resolve();
      });
      expect(deleteCommunityPost).toHaveBeenCalledWith('access-token', 52);
    } finally {
      alertSpy.mockRestore();
    }
  });
});
