import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  BackHandler,
  Keyboard,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  createCommunityPostComment,
  deleteCommunityPostComment,
  toggleCommunityPostCommentLike,
  updateCommunityPostComment,
  createCommunityPost,
  deleteCommunityPost,
  approveCommunityPost,
  getCommunityGroupPreview,
  getCommunityPostComments,
  getCommunityPosts,
  getDiscoverCommunityGroups,
  getMyCommunityGroups,
  getMyCommunityPosts,
  getPendingCommunityPosts,
  joinCommunityGroup,
  rejectCommunityPost,
  toggleCommunityPostLike,
  updateCommunityPost,
  type CommunityComment,
  type CommunityGroup,
  type CommunityGroupRole,
  type CommunityPost,
  type CreateCommunityPostRequest,
} from '../api/community';
import type { AuthSession } from '../api/auth';
import type { BookingContext } from '../components/articles/AuthorCardSheet';
import { ApiError } from '../api/http';
import {
  cardSurface,
  domainColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { formatRelativeTime } from '../ui/relativeTime';
import { CommunityArticlesScreen } from './CommunityArticlesScreen';
import { GroupRequestScreen } from './GroupRequestScreen';
import { GroupGovernanceScreen } from './GroupGovernanceScreen';
import { GroupChatScreen } from './GroupChatScreen';
import { CommunityReportDialog } from '../components/CommunityReportDialog';
import { ActionSheet, type ActionSheetItem } from '../components/ActionSheet';
import { AVATAR_TEXT_MAX_SCALE } from '../ui/a11y';
import { formatDisplayDate } from './localCalendarDate';

function appendUniqueById<T extends { id: number }>(
  current: T[],
  incoming: T[],
) {
  const ids = new Set(current.map(item => item.id));
  return [...current, ...incoming.filter(item => !ids.has(item.id))];
}

export function CommunityScreen({
  colors,
  accessToken,
  initialGroupId,
  currentUserId,
  role,
  initialArticleId,
  onInitialArticleHandled,
  booking,
  onBookDoctor,
  onOpenDoctorProfile,
}: {
  colors: MediCareColors;
  accessToken: string;
  initialGroupId?: number;
  currentUserId?: number;
  role: AuthSession['user']['role'];
  /** Opens Cẩm nang on this article (from a notification or a return trip). */
  initialArticleId?: number | null;
  onInitialArticleHandled?: () => void;
  booking?: BookingContext;
  onBookDoctor?: (doctorId: number, note: string, articleId?: number) => void;
  onOpenDoctorProfile?: (doctorId: number, articleId?: number) => void;
}) {
  const [section, setSection] = useState<'wiki' | 'groups'>(
    initialArticleId ? 'wiki' : 'groups',
  );
  const [showGroupRequest, setShowGroupRequest] = useState(false);
  const [showGovernance, setShowGovernance] = useState(false);
  const [showGroupChat, setShowGroupChat] = useState(false);
  const [mode, setMode] = useState<'mine' | 'discover'>('mine');
  const [groups, setGroups] = useState<CommunityGroup[]>([]);
  const [groupPage, setGroupPage] = useState(0);
  const [hasMoreGroups, setHasMoreGroups] = useState(false);
  const [loadingMoreGroups, setLoadingMoreGroups] = useState(false);
  const [groupRole, setGroupRole] = useState<CommunityGroupRole | null>(null);
  const [isModerationOpen, setModerationOpen] = useState(false);
  const [pendingPosts, setPendingPosts] = useState<CommunityPost[]>([]);
  const [pendingPage, setPendingPage] = useState(0);
  const [hasMorePendingPosts, setHasMorePendingPosts] = useState(false);
  const [isLoadingMorePendingPosts, setLoadingMorePendingPosts] =
    useState(false);
  const [pendingLoadMoreError, setPendingLoadMoreError] = useState<
    string | null
  >(null);
  const [isPendingLoading, setPendingLoading] = useState(false);
  const [moderationError, setModerationError] = useState<string | null>(null);
  const [moderationActionId, setModerationActionId] = useState<number | null>(
    null,
  );
  const [rejectingPostId, setRejectingPostId] = useState<number | null>(null);
  const [rejectReason, setRejectReason] = useState('');
  const [selectedGroup, setSelectedGroup] = useState<CommunityGroup | null>(
    null,
  );
  const pendingInitialGroupId = useRef(initialGroupId);
  const [posts, setPosts] = useState<CommunityPost[]>([]);
  const [postMode, setPostMode] = useState<'feed' | 'mine'>('feed');
  const [postPage, setPostPage] = useState(0);
  const [hasMorePosts, setHasMorePosts] = useState(false);
  const [loadingMorePosts, setLoadingMorePosts] = useState(false);
  const [editingPostId, setEditingPostId] = useState<number | null>(null);
  const [isLoading, setLoading] = useState(true);
  const [isPostsLoading, setPostsLoading] = useState(false);
  const [isFormOpen, setFormOpen] = useState(false);
  const [isSaving, setSaving] = useState(false);
  const detailScroll = useRef<React.ElementRef<typeof ScrollView>>(null);
  const [publicationNotice, setPublicationNotice] = useState<string | null>(
    null,
  );
  const [reportTarget, setReportTarget] = useState<{
    type: 'post' | 'comment';
    id: number;
  } | null>(null);
  const [actionId, setActionId] = useState<number | null>(null);
  const [selectedPostId, setSelectedPostId] = useState<number | null>(null);
  const [comments, setComments] = useState<CommunityComment[]>([]);
  const [commentsPage, setCommentsPage] = useState(0);
  const [hasMoreComments, setHasMoreComments] = useState(false);
  const [isLoadingMoreComments, setLoadingMoreComments] = useState(false);
  const [commentsLoadMoreError, setCommentsLoadMoreError] = useState<
    string | null
  >(null);
  const [isCommentsLoading, setCommentsLoading] = useState(false);
  const [isCommentSaving, setCommentSaving] = useState(false);
  const [commentError, setCommentError] = useState<string | null>(null);
  const [commentDraft, setCommentDraft] = useState('');
  const commentRequestId = useRef(0);
  const pendingRequestId = useRef(0);
  const groupRequestId = useRef(0);
  const postRequestId = useRef(0);
  const [error, setError] = useState<string | null>(null);
  const [draft, setDraft] = useState<CreateCommunityPostRequest>({
    title: '',
    content: '',
  });

  const loadGroups = useCallback(async () => {
    const requestId = ++groupRequestId.current;
    setLoading(true);
    setLoadingMoreGroups(false);
    setError(null);
    try {
      const page =
        mode === 'mine'
          ? await getMyCommunityGroups(accessToken)
          : await getDiscoverCommunityGroups(accessToken);
      if (requestId !== groupRequestId.current) return;
      setGroups(page.content);
      setGroupPage(0);
      setHasMoreGroups(page.last === false);
      setSelectedGroup(current => {
        if (current) {
          return page.content.find(item => item.id === current.id) || current;
        }
        const initial = page.content.find(
          item => item.id === pendingInitialGroupId.current,
        );
        if (initial) pendingInitialGroupId.current = undefined;
        return initial || null;
      });
    } catch (requestError) {
      if (requestId !== groupRequestId.current) return;
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải cộng đồng.',
      );
    } finally {
      if (requestId === groupRequestId.current) setLoading(false);
    }
  }, [accessToken, mode]);

  async function loadMoreGroups() {
    if (loadingMoreGroups || !hasMoreGroups) return;
    const nextPage = groupPage + 1;
    const requestId = groupRequestId.current;
    setLoadingMoreGroups(true);
    try {
      const page =
        mode === 'mine'
          ? await getMyCommunityGroups(accessToken, nextPage)
          : await getDiscoverCommunityGroups(accessToken, nextPage);
      if (requestId !== groupRequestId.current) return;
      setGroups(current => [
        ...current,
        ...page.content.filter(
          item => !current.some(existing => existing.id === item.id),
        ),
      ]);
      setGroupPage(nextPage);
      setHasMoreGroups(page.last === false);
    } catch (requestError) {
      if (requestId === groupRequestId.current)
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : 'Không thể tải thêm nhóm.',
        );
    } finally {
      if (requestId === groupRequestId.current) setLoadingMoreGroups(false);
    }
  }

  const loadPosts = useCallback(async () => {
    const requestId = ++postRequestId.current;
    setLoadingMorePosts(false);
    if (!selectedGroup || !selectedGroup.joined) {
      setPosts([]);
      setHasMorePosts(false);
      return;
    }
    setPostsLoading(true);
    try {
      const page =
        postMode === 'mine'
          ? await getMyCommunityPosts(accessToken, selectedGroup.id)
          : await getCommunityPosts(accessToken, selectedGroup.id);
      if (requestId !== postRequestId.current) return;
      setPosts(page.content);
      setPostPage(0);
      setHasMorePosts(page.last === false);
    } catch (requestError) {
      if (requestId !== postRequestId.current) return;
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải bài viết.',
      );
    } finally {
      if (requestId === postRequestId.current) setPostsLoading(false);
    }
  }, [accessToken, selectedGroup, postMode]);

  async function loadMorePosts() {
    if (!selectedGroup || loadingMorePosts || !hasMorePosts) return;
    const nextPage = postPage + 1;
    const requestId = postRequestId.current;
    setLoadingMorePosts(true);
    try {
      const page =
        postMode === 'mine'
          ? await getMyCommunityPosts(accessToken, selectedGroup.id, nextPage)
          : await getCommunityPosts(accessToken, selectedGroup.id, nextPage);
      if (requestId !== postRequestId.current) return;
      setPosts(current => [
        ...current,
        ...page.content.filter(
          item => !current.some(existing => existing.id === item.id),
        ),
      ]);
      setPostPage(nextPage);
      setHasMorePosts(page.last === false);
    } catch (requestError) {
      if (requestId === postRequestId.current)
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : 'Không thể tải thêm bài viết.',
        );
    } finally {
      if (requestId === postRequestId.current) setLoadingMorePosts(false);
    }
  }

  const loadPendingPosts = useCallback(async () => {
    if (!selectedGroup) return;
    const requestId = ++pendingRequestId.current;
    setPendingLoading(true);
    setLoadingMorePendingPosts(false);
    setPendingLoadMoreError(null);
    setModerationError(null);
    try {
      const page = await getPendingCommunityPosts(
        accessToken,
        selectedGroup.id,
      );
      if (requestId !== pendingRequestId.current) return;
      setPendingPosts(page.content);
      setPendingPage(0);
      setHasMorePendingPosts(page.last === false);
    } catch (requestError) {
      if (requestId !== pendingRequestId.current) return;
      setModerationError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải bài viết chờ duyệt.',
      );
    } finally {
      if (requestId === pendingRequestId.current) setPendingLoading(false);
    }
  }, [accessToken, selectedGroup]);

  async function loadMorePendingPosts() {
    if (
      !selectedGroup ||
      isPendingLoading ||
      isLoadingMorePendingPosts ||
      !hasMorePendingPosts
    )
      return;
    const requestId = pendingRequestId.current;
    const nextPage = pendingPage + 1;
    setLoadingMorePendingPosts(true);
    setPendingLoadMoreError(null);
    try {
      const page = await getPendingCommunityPosts(
        accessToken,
        selectedGroup.id,
        nextPage,
      );
      if (requestId !== pendingRequestId.current) return;
      setPendingPosts(current => appendUniqueById(current, page.content));
      setPendingPage(nextPage);
      setHasMorePendingPosts(page.last === false);
    } catch (requestError) {
      if (requestId === pendingRequestId.current)
        setPendingLoadMoreError(
          requestError instanceof ApiError
            ? requestError.message
            : 'Không thể tải thêm bài chờ duyệt.',
        );
    } finally {
      if (requestId === pendingRequestId.current)
        setLoadingMorePendingPosts(false);
    }
  }

  useEffect(() => {
    loadGroups();
  }, [loadGroups]);

  useEffect(() => {
    if (initialArticleId) setSection('wiki');
  }, [initialArticleId]);
  useEffect(() => {
    loadPosts();
  }, [loadPosts]);
  useEffect(() => {
    if (
      section !== 'groups' ||
      !selectedGroup ||
      showGovernance ||
      showGroupRequest
    )
      return;
    const subscription = BackHandler.addEventListener(
      'hardwareBackPress',
      () => {
        if (showGroupChat) {
          setShowGroupChat(false);
          return true;
        }
        setSelectedGroup(null);
        return true;
      },
    );
    return () => subscription.remove();
  }, [section, selectedGroup, showGovernance, showGroupRequest, showGroupChat]);
  useEffect(() => {
    commentRequestId.current += 1;
    pendingRequestId.current += 1;
    setSelectedPostId(null);
    setComments([]);
    setCommentsPage(0);
    setHasMoreComments(false);
    setLoadingMoreComments(false);
    setCommentsLoadMoreError(null);
    setCommentError(null);
    setCommentsLoading(false);
    setModerationOpen(false);
    setPendingPosts([]);
    setPendingPage(0);
    setHasMorePendingPosts(false);
    setLoadingMorePendingPosts(false);
    setPendingLoadMoreError(null);
    setModerationError(null);
    setRejectingPostId(null);
    setRejectReason('');
  }, [selectedGroup?.id]);

  useEffect(() => {
    let active = true;
    setGroupRole(null);
    if (role === 'ADMIN' || !selectedGroup?.joined) {
      return () => {
        active = false;
      };
    }
    getCommunityGroupPreview(accessToken, selectedGroup.id)
      .then(preview => {
        if (active) setGroupRole(preview.myRole || null);
      })
      .catch(() => {
        if (active) setGroupRole(null);
      });
    return () => {
      active = false;
    };
  }, [accessToken, role, selectedGroup?.id, selectedGroup?.joined]);

  const canModerate =
    role === 'ADMIN' || groupRole === 'HOST' || groupRole === 'MODERATOR';

  async function approvePost(post: CommunityPost) {
    setModerationActionId(post.id);
    setModerationError(null);
    try {
      await approveCommunityPost(accessToken, post.id);
      await loadPendingPosts();
      await loadPosts();
    } catch (requestError) {
      setModerationError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể duyệt bài viết.',
      );
    } finally {
      setModerationActionId(null);
    }
  }

  async function rejectPost(post: CommunityPost) {
    const reason = rejectReason.trim();
    if (!reason) {
      setModerationError('Nhập lý do trước khi từ chối bài viết.');
      return;
    }
    setModerationActionId(post.id);
    setModerationError(null);
    try {
      await rejectCommunityPost(accessToken, post.id, reason);
      setRejectingPostId(null);
      setRejectReason('');
      await loadPendingPosts();
      await loadPosts();
    } catch (requestError) {
      setModerationError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể từ chối bài viết.',
      );
    } finally {
      setModerationActionId(null);
    }
  }

  async function join(group: CommunityGroup) {
    if (actionId !== null) return;
    setActionId(group.id);
    setError(null);
    try {
      const joined = await joinCommunityGroup(accessToken, group.id);
      setSelectedGroup({ ...group, ...joined, joined: true });
      setMode('mine');
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tham gia nhóm.',
      );
    } finally {
      setActionId(null);
    }
  }

  async function savePost() {
    if (isSaving) return;
    if (!selectedGroup || !draft.title.trim() || !draft.content.trim()) {
      setError('Vui lòng nhập tiêu đề và nội dung bài viết.');
      return;
    }
    setSaving(true);
    setError(null);
    Keyboard.dismiss();
    try {
      const payload = {
        ...draft,
        title: draft.title.trim(),
        content: draft.content.trim(),
        tags: draft.tags?.trim() || undefined,
      };
      const saved =
        editingPostId !== null
          ? await updateCommunityPost(accessToken, editingPostId, payload)
          : await createCommunityPost(accessToken, selectedGroup.id, payload);
      setDraft({ title: '', content: '' });
      setEditingPostId(null);
      setFormOpen(false);
      if (saved.status === 'PENDING_APPROVAL') {
        setPublicationNotice('Bài đã gửi và đang chờ duyệt.');
        detailScroll.current?.scrollTo({ y: 0, animated: false });
        if (postMode !== 'mine') {
          setSelectedPostId(null);
          setPostMode('mine');
          return;
        }
      }
      await loadPosts();
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : editingPostId !== null
          ? 'Không thể sửa bài viết.'
          : 'Không thể tạo bài viết.',
      );
    } finally {
      setSaving(false);
    }
  }

  function editPost(post: CommunityPost) {
    setPublicationNotice(null);
    setEditingPostId(post.id);
    setDraft({
      title: post.title || '',
      content: post.content,
      tags: post.tags || '',
      imageUrl: post.imageUrl,
    });
    setFormOpen(true);
    setError(null);
  }

  function confirmDeletePost(post: CommunityPost) {
    Alert.alert('Xóa bài viết?', `Xóa “${post.title || 'Bài viết'}”?`, [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Xóa', style: 'destructive', onPress: () => removePost(post) },
    ]);
  }

  async function removePost(post: CommunityPost) {
    if (actionId !== null) return;
    setActionId(post.id);
    try {
      await deleteCommunityPost(accessToken, post.id);
      if (selectedPostId === post.id) setSelectedPostId(null);
      await loadPosts();
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể xóa bài viết.',
      );
    } finally {
      setActionId(null);
    }
  }

  async function like(post: CommunityPost) {
    if (actionId !== null) return;
    setActionId(post.id);
    try {
      const result = await toggleCommunityPostLike(accessToken, post.id);
      setPosts(current =>
        current.map(item =>
          item.id === post.id
            ? {
                ...item,
                likedByMe: result.likedByMe,
                likeCount: result.likeCount,
              }
            : item,
        ),
      );
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể cập nhật lượt thích.',
      );
    } finally {
      setActionId(null);
    }
  }

  async function openComments(post: CommunityPost) {
    const requestId = ++commentRequestId.current;
    setCommentsPage(0);
    setHasMoreComments(false);
    setLoadingMoreComments(false);
    setCommentsLoadMoreError(null);
    if (selectedPostId === post.id) {
      setSelectedPostId(null);
      setComments([]);
      return;
    }
    setSelectedPostId(post.id);
    setComments([]);
    setCommentDraft('');
    setCommentError(null);
    setCommentsLoading(true);
    try {
      const page = await getCommunityPostComments(accessToken, post.id);
      if (requestId === commentRequestId.current) {
        setComments(page.content);
        setHasMoreComments(page.last === false);
      }
    } catch (requestError) {
      if (requestId === commentRequestId.current) {
        setCommentError(
          requestError instanceof ApiError
            ? requestError.message
            : 'Không thể tải bình luận.',
        );
      }
    } finally {
      if (requestId === commentRequestId.current) {
        setCommentsLoading(false);
      }
    }
  }

  async function loadMoreComments() {
    if (
      selectedPostId === null ||
      isCommentsLoading ||
      isLoadingMoreComments ||
      !hasMoreComments
    )
      return;
    const requestId = commentRequestId.current;
    const postId = selectedPostId;
    const nextPage = commentsPage + 1;
    setLoadingMoreComments(true);
    setCommentsLoadMoreError(null);
    try {
      const page = await getCommunityPostComments(
        accessToken,
        postId,
        nextPage,
      );
      if (requestId !== commentRequestId.current) return;
      setComments(current => appendUniqueById(current, page.content));
      setCommentsPage(nextPage);
      setHasMoreComments(page.last === false);
    } catch (requestError) {
      if (requestId === commentRequestId.current)
        setCommentsLoadMoreError(
          requestError instanceof ApiError
            ? requestError.message
            : 'Không thể tải thêm bình luận.',
        );
    } finally {
      if (requestId === commentRequestId.current) setLoadingMoreComments(false);
    }
  }

  async function saveComment() {
    if (selectedPostId === null || !commentDraft.trim()) {
      setCommentError('Vui lòng nhập nội dung bình luận.');
      return;
    }
    setCommentSaving(true);
    setCommentError(null);
    try {
      const created = await createCommunityPostComment(
        accessToken,
        selectedPostId,
        commentDraft.trim(),
      );
      setComments(current => [created, ...current]);
      setPosts(current =>
        current.map(post =>
          post.id === selectedPostId
            ? { ...post, commentCount: post.commentCount + 1 }
            : post,
        ),
      );
      setCommentDraft('');
    } catch (requestError) {
      setCommentError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể gửi bình luận.',
      );
    } finally {
      setCommentSaving(false);
    }
  }

  function patchGroupComment(
    commentId: number,
    patch: Partial<CommunityComment>,
  ) {
    setComments(current =>
      current.map(item => (item.id === commentId ? { ...item, ...patch } : item)),
    );
  }

  async function editComment(comment: CommunityComment, content: string) {
    setCommentError(null);
    try {
      const updated = await updateCommunityPostComment(
        accessToken,
        comment.id,
        content,
      );
      patchGroupComment(comment.id, {
        content: updated.content,
        editedAt: updated.editedAt,
      });
      return true;
    } catch (requestError) {
      setCommentError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể sửa bình luận.',
      );
      return false;
    }
  }

  function confirmDeleteComment(comment: CommunityComment) {
    Alert.alert('Xóa bình luận?', 'Bình luận sẽ không còn hiển thị.', [
      { text: 'Hủy', style: 'cancel' },
      {
        text: 'Xóa',
        style: 'destructive',
        onPress: async () => {
          setCommentError(null);
          try {
            await deleteCommunityPostComment(accessToken, comment.id);
            setComments(current =>
              current.filter(item => item.id !== comment.id),
            );
            setPosts(current =>
              current.map(post =>
                post.id === comment.groupPostId
                  ? {
                      ...post,
                      commentCount: Math.max(0, post.commentCount - 1),
                    }
                  : post,
              ),
            );
          } catch (requestError) {
            setCommentError(
              requestError instanceof ApiError
                ? requestError.message
                : 'Không thể xóa bình luận.',
            );
          }
        },
      },
    ]);
  }

  async function likeComment(comment: CommunityComment) {
    try {
      const result = await toggleCommunityPostCommentLike(
        accessToken,
        comment.id,
      );
      patchGroupComment(comment.id, {
        likedByMe: result.likedByMe,
        likeCount: result.likeCount,
      });
    } catch (requestError) {
      setCommentError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể cập nhật lượt thích.',
      );
    }
  }

  if (showGroupRequest && role === 'DOCTOR') {
    return (
      <GroupRequestScreen
        accessToken={accessToken}
        colors={colors}
        onBack={() => {
          setShowGroupRequest(false);
          loadGroups();
        }}
      />
    );
  }

  /** Opens a doctor's group from the author card, joined or not. */
  async function openGroupById(groupId: number) {
    pendingInitialGroupId.current = groupId;
    setSection('groups');
    try {
      const preview = await getCommunityGroupPreview(accessToken, groupId);
      const nextMode = preview.joined ? 'mine' : 'discover';
      if (nextMode === mode) loadGroups();
      else setMode(nextMode);
    } catch {
      setMode('discover');
    }
  }

  if (showGovernance && selectedGroup?.joined) {
    return (
      <GroupGovernanceScreen
        accessToken={accessToken}
        colors={colors}
        groupId={selectedGroup.id}
        groupName={selectedGroup.name}
        currentUserId={currentUserId}
        groupRole={groupRole}
        systemRole={role}
        onBack={() => setShowGovernance(false)}
        onLeft={() => {
          setShowGovernance(false);
          setSelectedGroup(null);
          loadGroups();
        }}
      />
    );
  }

  if (showGroupChat && selectedGroup?.joined) {
    return (
      <GroupChatScreen
        accessToken={accessToken}
        colors={colors}
        currentUserId={currentUserId}
        initialGroupId={selectedGroup.id}
        onBack={() => setShowGroupChat(false)}
      />
    );
  }

  if (section === 'wiki') {
    return (
      <View style={[styles.container, { backgroundColor: colors.background }]}>
        <CommunityTabs
          colors={colors}
          section={section}
          onChange={setSection}
        />
        <CommunityArticlesScreen
          accessToken={accessToken}
          colors={colors}
          role={role}
          onExploreGroups={() => {
            setSection('groups');
            setMode('discover');
          }}
          booking={booking}
          onBookDoctor={onBookDoctor}
          onOpenDoctorProfile={onOpenDoctorProfile}
          onOpenGroup={openGroupById}
          initialArticleId={initialArticleId}
          onInitialArticleHandled={onInitialArticleHandled}
        />
      </View>
    );
  }

  if (!selectedGroup) {
    return (
      <View style={[styles.container, { backgroundColor: colors.background }]}>
        <CommunityTabs
          colors={colors}
          section={section}
          onChange={setSection}
        />
        <GroupLanding
          colors={colors}
          role={role}
          mode={mode}
          onModeChange={setMode}
          groups={groups}
          isLoading={isLoading}
          error={error}
          onRetry={loadGroups}
          onSelect={group => {
            setSelectedGroup(group);
            setPublicationNotice(null);
            setPostMode('feed');
          }}
          onJoin={join}
          actionId={actionId}
          hasMore={hasMoreGroups}
          loadingMore={loadingMoreGroups}
          onLoadMore={loadMoreGroups}
          onRequestGroup={() => setShowGroupRequest(true)}
        />
      </View>
    );
  }

  return (
    <View style={[styles.flex, { backgroundColor: colors.background }]}>
      <ScrollView
        ref={detailScroll}
        style={styles.flex}
        contentContainerStyle={styles.detailContent}
        keyboardShouldPersistTaps="handled"
        showsVerticalScrollIndicator={false}
      >
        <View style={styles.groupHeader}>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Quay lại danh sách nhóm"
            onPress={() => setSelectedGroup(null)}
            style={styles.groupIconButton}
          >
            <Glyph name="arrowLeft" color={colors.text} size={22} />
          </Pressable>
          <View style={styles.groupHeaderBody}>
            <Text
              accessibilityRole="header"
              numberOfLines={1}
              style={[styles.groupHeaderTitle, { color: colors.text }]}
            >
              {selectedGroup.name}
            </Text>
            <Text
              numberOfLines={1}
              style={[styles.groupMeta, { color: colors.textMuted }]}
            >
              {selectedGroup.memberCount} thành viên
              {selectedGroup.category ? ` · ${selectedGroup.category}` : ''}
              {selectedGroup.isPrivate ? ' · Riêng tư' : ''}
            </Text>
          </View>
          {selectedGroup.joined ? (
            <>
              <Pressable
                accessibilityRole="button"
                accessibilityLabel="Mở trò chuyện nhóm"
                onPress={() => setShowGroupChat(true)}
                style={[
                  styles.groupIconButton,
                  {
                    backgroundColor: colors.surface,
                    borderColor: colors.border,
                  },
                  styles.groupIconBordered,
                ]}
              >
                <Glyph name="messages" color={colors.primary} size={20} />
              </Pressable>
              <Pressable
                accessibilityRole="button"
                accessibilityLabel={
                  role === 'ADMIN' || groupRole === 'HOST'
                    ? 'Mở quản trị thành viên nhóm'
                    : 'Xem thành viên nhóm'
                }
                onPress={() => setShowGovernance(true)}
                style={[
                  styles.groupIconButton,
                  {
                    backgroundColor: colors.surface,
                    borderColor: colors.border,
                  },
                  styles.groupIconBordered,
                ]}
              >
                <Glyph name="family" color={colors.primary} size={20} />
              </Pressable>
            </>
          ) : null}
        </View>
        {error ? (
          <Text
            accessibilityRole="alert"
            style={[styles.error, { color: colors.error }]}
          >
            {error}
          </Text>
        ) : null}
        {selectedGroup.description ? (
          <Text
            numberOfLines={selectedGroup.joined ? 2 : undefined}
            style={[styles.sectionMeta, { color: colors.textSecondary }]}
          >
            {selectedGroup.description}
          </Text>
        ) : null}
        {!selectedGroup.joined ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={`Tham gia nhóm ${selectedGroup.name}`}
            disabled={actionId !== null}
            onPress={() => join(selectedGroup)}
            style={[
              styles.detailPrimaryAction,
              { backgroundColor: colors.primary },
            ]}
          >
            <Text style={[styles.joinText, { color: colors.onPrimary }]}>
              Tham gia nhóm
            </Text>
          </Pressable>
        ) : null}
        {selectedGroup.joined ? (
          <View
            accessibilityRole="tablist"
            style={[styles.feedTabs, { backgroundColor: colors.surfaceMuted }]}
          >
            {(['feed', 'mine'] as const).map(item => (
              <Pressable
                key={item}
                accessibilityRole="tab"
                accessibilityLabel={
                  item === 'feed' ? 'Bảng tin nhóm' : 'Bài của tôi'
                }
                accessibilityState={{ selected: postMode === item }}
                onPress={() => {
                  setPublicationNotice(null);
                  setPostMode(item);
                }}
                style={[
                  styles.feedTab,
                  postMode === item && { backgroundColor: colors.surface },
                ]}
              >
                <Text
                  style={[
                    postMode === item
                      ? styles.feedTabTextSelected
                      : styles.feedTabText,
                    {
                      color:
                        postMode === item ? colors.text : colors.textSecondary,
                    },
                  ]}
                >
                  {item === 'feed' ? 'Bảng tin' : 'Bài của tôi'}
                </Text>
              </Pressable>
            ))}
          </View>
        ) : null}
        {canModerate ? (
          <Pressable
            accessibilityLabel={
              isModerationOpen
                ? 'Ẩn hàng chờ duyệt bài viết'
                : 'Mở hàng chờ duyệt bài viết'
            }
            accessibilityRole="button"
            accessibilityState={{ expanded: isModerationOpen }}
            onPress={() => {
              const nextOpen = !isModerationOpen;
              setModerationOpen(nextOpen);
              if (nextOpen) loadPendingPosts();
            }}
            style={({ pressed }) => [
              styles.moderationAccess,
              {
                backgroundColor: colors.surface,
                borderColor: colors.outline,
              },
              pressed && styles.pressed,
            ]}
          >
            <View style={styles.moderationAccessText}>
              <Text style={[styles.moderationTitle, { color: colors.text }]}>
                Bài viết chờ duyệt
              </Text>
              <Text
                style={[styles.moderationHint, { color: colors.textSecondary }]}
              >
                {groupRole === 'HOST'
                  ? 'Quyền trưởng nhóm'
                  : groupRole === 'MODERATOR'
                  ? 'Quyền điều hành'
                  : 'Quản trị viên'}
              </Text>
            </View>
            <Text style={[styles.moderationToggle, { color: colors.primary }]}>
              {isModerationOpen ? 'Ẩn' : 'Mở'}
            </Text>
          </Pressable>
        ) : null}
        {isModerationOpen ? (
          <View style={styles.pendingList}>
            {moderationError ? (
              <Text
                accessibilityRole="alert"
                style={[styles.error, { color: colors.error }]}
              >
                {moderationError}
              </Text>
            ) : null}
            {isPendingLoading ? (
              <ActivityIndicator color={colors.primary} style={styles.loader} />
            ) : pendingPosts.length ? (
              pendingPosts.map(post => (
                <View
                  key={post.id}
                  style={[
                    styles.pendingCard,
                    { backgroundColor: colors.surface },
                  ]}
                >
                  <Text style={[styles.postTitle, { color: colors.text }]}>
                    {post.title || 'Bài viết chưa có tiêu đề'}
                  </Text>
                  <Text
                    style={[
                      styles.moderationHint,
                      { color: colors.textSecondary },
                    ]}
                  >
                    {post.authorName || 'Thành viên'} · Chờ duyệt
                  </Text>
                  <Text style={[styles.postContent, { color: colors.text }]}>
                    {post.content}
                  </Text>
                  {rejectingPostId === post.id ? (
                    <View style={styles.rejectForm}>
                      <TextInput
                        accessibilityLabel="Lý do từ chối bài viết"
                        onChangeText={setRejectReason}
                        placeholder="Nêu ngắn gọn lý do từ chối"
                        placeholderTextColor={colors.textMuted}
                        style={[
                          styles.rejectInput,
                          {
                            backgroundColor: colors.background,
                            borderColor: colors.outline,
                            color: colors.text,
                          },
                        ]}
                        value={rejectReason}
                      />
                      <View style={styles.pendingActions}>
                        <Pressable
                          accessibilityLabel="Hủy từ chối bài viết"
                          accessibilityRole="button"
                          disabled={moderationActionId !== null}
                          onPress={() => {
                            setRejectingPostId(null);
                            setRejectReason('');
                            setModerationError(null);
                          }}
                          style={[
                            styles.pendingAction,
                            { borderColor: colors.outline },
                          ]}
                        >
                          <Text
                            style={[
                              styles.pendingActionText,
                              { color: colors.textSecondary },
                            ]}
                          >
                            Hủy
                          </Text>
                        </Pressable>
                        <Pressable
                          accessibilityLabel="Xác nhận từ chối bài viết"
                          accessibilityRole="button"
                          disabled={
                            !rejectReason.trim() || moderationActionId !== null
                          }
                          onPress={() => rejectPost(post)}
                          style={[
                            styles.pendingAction,
                            { backgroundColor: colors.error },
                            (!rejectReason.trim() ||
                              moderationActionId !== null) &&
                              styles.disabled,
                          ]}
                        >
                          <Text
                            style={[
                              styles.pendingActionText,
                              { color: colors.onPrimary },
                            ]}
                          >
                            Từ chối
                          </Text>
                        </Pressable>
                      </View>
                    </View>
                  ) : (
                    <View style={styles.pendingActions}>
                      <Pressable
                        accessibilityLabel={`Duyệt bài ${
                          post.title || post.id
                        }`}
                        accessibilityRole="button"
                        disabled={moderationActionId !== null}
                        onPress={() => approvePost(post)}
                        style={[
                          styles.pendingAction,
                          { backgroundColor: colors.success },
                          moderationActionId !== null && styles.disabled,
                        ]}
                      >
                        <Text
                          style={[
                            styles.pendingActionText,
                            { color: colors.onPrimary },
                          ]}
                        >
                          {moderationActionId === post.id
                            ? 'Đang xử lý…'
                            : 'Duyệt bài'}
                        </Text>
                      </Pressable>
                      <Pressable
                        accessibilityLabel={`Từ chối bài ${
                          post.title || post.id
                        }`}
                        accessibilityRole="button"
                        disabled={moderationActionId !== null}
                        onPress={() => {
                          setRejectingPostId(post.id);
                          setRejectReason('');
                          setModerationError(null);
                        }}
                        style={[
                          styles.pendingAction,
                          { borderColor: colors.error },
                          moderationActionId !== null && styles.disabled,
                        ]}
                      >
                        <Text
                          style={[
                            styles.pendingActionText,
                            { color: colors.error },
                          ]}
                        >
                          Từ chối
                        </Text>
                      </Pressable>
                    </View>
                  )}
                </View>
              ))
            ) : !moderationError ? (
              <Empty colors={colors} text="Không có bài viết đang chờ duyệt." />
            ) : null}
            {pendingLoadMoreError ? (
              <Text
                accessibilityRole="alert"
                style={[styles.error, { color: colors.error }]}
              >
                {pendingLoadMoreError}
              </Text>
            ) : null}
            {hasMorePendingPosts ? (
              <Pressable
                accessibilityLabel="Tải thêm bài chờ duyệt"
                accessibilityRole="button"
                disabled={isLoadingMorePendingPosts}
                onPress={loadMorePendingPosts}
                style={styles.morePosts}
              >
                <Text style={[styles.joinText, { color: colors.primary }]}>
                  {isLoadingMorePendingPosts
                    ? 'Đang tải…'
                    : 'Tải thêm bài chờ duyệt'}
                </Text>
              </Pressable>
            ) : null}
          </View>
        ) : null}
        {publicationNotice && postMode === 'mine' ? (
          <Text
            accessibilityLiveRegion="polite"
            style={[
              styles.noticeBanner,
              { color: colors.success, backgroundColor: colors.successSoft },
            ]}
          >
            {publicationNotice}
          </Text>
        ) : null}
        {!isModerationOpen && isFormOpen ? (
          <PostForm
            colors={colors}
            draft={draft}
            isSaving={isSaving}
            onCancel={() => {
              setFormOpen(false);
              setEditingPostId(null);
            }}
            isEditing={editingPostId !== null}
            onChange={setDraft}
            onSave={savePost}
          />
        ) : null}
        {!isModerationOpen && isPostsLoading ? (
          <ActivityIndicator color={colors.primary} style={styles.loader} />
        ) : !isModerationOpen && posts.length ? (
          <View style={styles.postList}>
            {posts.map(post => (
              <React.Fragment key={post.id}>
                <PostCard
                  colors={colors}
                  post={post}
                  actionId={actionId}
                  onLike={like}
                  onOpenComments={openComments}
                  onReport={target =>
                    setReportTarget({ type: 'post', id: target.id })
                  }
                  canManage={
                    currentUserId != null && post.authorId === currentUserId
                  }
                  onEdit={editPost}
                  onDelete={confirmDeletePost}
                  showPublished={postMode === 'mine'}
                />
                {selectedPostId === post.id ? (
                  <CommentsPanel
                    colors={colors}
                    comments={comments}
                    draft={commentDraft}
                    error={commentError}
                    isLoading={isCommentsLoading}
                    hasMore={hasMoreComments}
                    isLoadingMore={isLoadingMoreComments}
                    loadMoreError={commentsLoadMoreError}
                    isSaving={isCommentSaving}
                    onChangeDraft={setCommentDraft}
                    onSave={saveComment}
                    onLoadMore={loadMoreComments}
                    onReport={target =>
                      setReportTarget({ type: 'comment', id: target.id })
                    }
                    onEdit={editComment}
                    onDelete={confirmDeleteComment}
                    onLike={likeComment}
                    currentUserId={currentUserId}
                  />
                ) : null}
              </React.Fragment>
            ))}
            {hasMorePosts ? (
              <Pressable
                accessibilityLabel="Tải thêm bài viết"
                accessibilityRole="button"
                disabled={loadingMorePosts}
                onPress={loadMorePosts}
                style={styles.morePosts}
              >
                <Text style={[styles.joinText, { color: colors.primary }]}>
                  {loadingMorePosts ? 'Đang tải…' : 'Tải thêm bài viết'}
                </Text>
              </Pressable>
            ) : null}
          </View>
        ) : !isModerationOpen && !isFormOpen ? (
          <Empty
            colors={colors}
            title={
              selectedGroup.joined
                ? 'Chưa có bài viết'
                : 'Tham gia nhóm để xem bài viết'
            }
            text={
              selectedGroup.joined
                ? 'Bắt đầu chia sẻ kiến thức hoặc câu hỏi với thành viên nhóm.'
                : 'Bài viết sẽ hiển thị sau khi bạn tham gia nhóm.'
            }
          />
        ) : null}
        {reportTarget ? (
          <CommunityReportDialog
            colors={colors}
            target={reportTarget}
            accessToken={accessToken}
            onClose={() => setReportTarget(null)}
          />
        ) : null}
      </ScrollView>
      {/* The review queue has its own buttons near the bottom edge, so the
          floating button stays away while it is open. */}
      {selectedGroup.joined && !isFormOpen && !isModerationOpen ? (
        <Pressable
          accessibilityLabel="Tạo bài viết"
          accessibilityRole="button"
          onPress={() => {
            setPublicationNotice(null);
            setEditingPostId(null);
            setDraft({ title: '', content: '' });
            setFormOpen(true);
            detailScroll.current?.scrollTo({ y: 0, animated: true });
          }}
          style={({ pressed }) => [
            styles.writeFab,
            { backgroundColor: colors.primary },
            pressed && styles.pressed,
          ]}
        >
          <Glyph name="plus" color={colors.onPrimary} size={20} />
          <Text style={[styles.joinText, { color: colors.onPrimary }]}>
            Viết bài
          </Text>
        </Pressable>
      ) : null}
    </View>
  );
}

function GroupLanding({
  colors,
  role,
  mode,
  onModeChange,
  groups,
  isLoading,
  error,
  onRetry,
  onSelect,
  onJoin,
  actionId,
  hasMore,
  loadingMore,
  onLoadMore,
  onRequestGroup,
}: {
  colors: MediCareColors;
  role: AuthSession['user']['role'];
  mode: 'mine' | 'discover';
  onModeChange: (mode: 'mine' | 'discover') => void;
  groups: CommunityGroup[];
  isLoading: boolean;
  error: string | null;
  onRetry: () => void;
  onSelect: (group: CommunityGroup) => void;
  onJoin: (group: CommunityGroup) => void;
  actionId: number | null;
  hasMore: boolean;
  loadingMore: boolean;
  onLoadMore: () => void;
  onRequestGroup: () => void;
}) {
  return (
    <ScrollView
      keyboardShouldPersistTaps="handled"
      style={styles.landingScroll}
      contentContainerStyle={styles.landingContent}
      showsVerticalScrollIndicator={false}
    >
      <View style={styles.landingHeader}>
        <View style={styles.landingHeaderBody}>
          <Text style={[styles.title, { color: colors.text }]}>Hội nhóm</Text>
        </View>
        {role === 'DOCTOR' ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Xin tạo nhóm cộng đồng"
            onPress={onRequestGroup}
            style={styles.requestGroup}
          >
            <Glyph name="plus" color={colors.primary} size={18} />
            <Text style={[styles.joinText, { color: colors.primary }]}>
              Đề xuất
            </Text>
          </Pressable>
        ) : null}
      </View>
      <View style={[styles.groupModeRow, { borderColor: colors.border }]}>
        {(['mine', 'discover'] as const).map(item => (
          <Pressable
            key={item}
            accessibilityRole="tab"
            accessibilityLabel={
              item === 'mine' ? 'Nhóm của tôi' : 'Khám phá nhóm'
            }
            accessibilityState={{ selected: mode === item }}
            onPress={() => onModeChange(item)}
            style={styles.groupModeTab}
          >
            <Text
              style={[
                styles.groupModeText,
                {
                  color: mode === item ? colors.primary : colors.textSecondary,
                },
              ]}
            >
              {item === 'mine' ? 'Nhóm của tôi' : 'Khám phá'}
            </Text>
            <View
              style={[
                styles.groupModeIndicator,
                { backgroundColor: colors.primary },
                mode !== item && styles.transparentIndicator,
              ]}
            />
          </Pressable>
        ))}
      </View>
      <View style={styles.landingSectionHeading}>
        <Text style={[styles.sectionTitle, { color: colors.text }]}>
          {mode === 'mine' ? 'Nhóm đã tham gia' : 'Nhóm để khám phá'}
        </Text>
        {!isLoading && groups.length ? (
          <Text style={[styles.groupMeta, { color: colors.textSecondary }]}>
            {groups.length}
            {hasMore ? '+' : ''} nhóm
          </Text>
        ) : null}
      </View>
      {error ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Tải lại danh sách nhóm"
          onPress={onRetry}
        >
          <Text
            accessibilityRole="alert"
            style={[styles.error, { color: colors.error }]}
          >
            {error} · Thử lại
          </Text>
        </Pressable>
      ) : null}
      {isLoading ? (
        <ActivityIndicator color={colors.primary} style={styles.loader} />
      ) : groups.length ? (
        <View style={[styles.groupList, cardSurface(colors)]}>
          {groups.map((group, index) => (
            <React.Fragment key={group.id}>
              {index > 0 ? (
                <View
                  style={[
                    styles.groupDivider,
                    { backgroundColor: colors.surfaceMuted },
                  ]}
                />
              ) : null}
              <View style={styles.groupListRow}>
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel={`Chọn nhóm ${group.name}`}
                  onPress={() => onSelect(group)}
                  style={styles.groupListMain}
                >
                  <View
                    style={[
                      styles.groupAvatar,
                      { backgroundColor: colors.primarySoft },
                    ]}
                  >
                    <Glyph name="community" color={colors.primary} size={24} />
                  </View>
                  <View style={styles.groupListBody}>
                    <Text
                      style={[styles.groupListName, { color: colors.text }]}
                    >
                      {group.name}
                    </Text>
                    {group.description ? (
                      <Text
                        numberOfLines={2}
                        style={[
                          styles.groupListDescription,
                          { color: colors.textSecondary },
                        ]}
                      >
                        {group.description}
                      </Text>
                    ) : null}
                    <Text
                      style={[styles.groupMeta, { color: colors.textMuted }]}
                    >
                      {group.memberCount} thành viên
                      {group.category ? ` · ${group.category}` : ''}
                      {group.isPrivate ? ' · Riêng tư' : ''}
                    </Text>
                  </View>
                </Pressable>
                {!group.joined && mode === 'discover' ? (
                  <Pressable
                    accessibilityRole="button"
                    accessibilityLabel={`Tham gia nhóm ${group.name}`}
                    disabled={actionId !== null}
                    onPress={() => onJoin(group)}
                    style={[
                      styles.groupJoinButton,
                      { borderColor: colors.primary },
                    ]}
                  >
                    <Text style={[styles.joinText, { color: colors.primary }]}>
                      Tham gia
                    </Text>
                  </Pressable>
                ) : (
                  <Glyph name="arrowRight" color={colors.textMuted} size={20} />
                )}
              </View>
            </React.Fragment>
          ))}
        </View>
      ) : !error ? (
        <Empty
          colors={colors}
          title={
            mode === 'mine'
              ? 'Chưa tham gia nhóm nào'
              : 'Chưa có nhóm để khám phá'
          }
          text={
            mode === 'mine'
              ? 'Khám phá cộng đồng phù hợp rồi tham gia để xem bài viết.'
              : 'Nhóm mới sẽ xuất hiện tại đây khi được mở.'
          }
          actionLabel={mode === 'mine' ? 'Khám phá nhóm' : 'Tải lại danh sách'}
          onAction={mode === 'mine' ? () => onModeChange('discover') : onRetry}
        />
      ) : null}
      {hasMore && !isLoading ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Tải thêm nhóm"
          disabled={loadingMore}
          onPress={onLoadMore}
          style={styles.groupMore}
        >
          <Text style={[styles.joinText, { color: colors.primary }]}>
            {loadingMore ? 'Đang tải…' : 'Xem thêm nhóm'}
          </Text>
        </Pressable>
      ) : null}
    </ScrollView>
  );
}

function CommunityTabs({
  colors,
  section,
  onChange,
}: {
  colors: MediCareColors;
  section: 'wiki' | 'groups';
  onChange: (section: 'wiki' | 'groups') => void;
}) {
  return (
    <View style={[styles.primaryTabs, { backgroundColor: colors.surface }]}>
      {(
        [
          ['wiki', 'Cẩm nang'],
          ['groups', 'Hội nhóm'],
        ] as const
      ).map(([key, label]) => (
        <Pressable
          key={key}
          accessibilityLabel={label}
          accessibilityRole="tab"
          accessibilityState={{ selected: section === key }}
          onPress={() => onChange(key)}
          style={styles.primaryTab}
        >
          <Text
            style={[
              styles.primaryTabText,
              { color: section === key ? colors.primary : colors.textMuted },
            ]}
          >
            {label}
          </Text>
          <View
            style={[
              styles.primaryIndicator,
              { backgroundColor: colors.primary },
              section !== key && styles.transparentIndicator,
            ]}
          />
        </Pressable>
      ))}
    </View>
  );
}

function PostForm({
  colors,
  draft,
  isSaving,
  isEditing,
  onCancel,
  onChange,
  onSave,
}: {
  colors: MediCareColors;
  draft: CreateCommunityPostRequest;
  isSaving: boolean;
  isEditing: boolean;
  onCancel: () => void;
  onChange: React.Dispatch<React.SetStateAction<CreateCommunityPostRequest>>;
  onSave: () => void;
}) {
  return (
    <View style={[styles.form, cardSurface(colors)]}>
      <Text style={[styles.formTitle, { color: colors.text }]}>
        {isEditing ? 'Sửa bài viết' : 'Tạo bài viết'}
      </Text>
      <Field
        colors={colors}
        label="Tiêu đề"
        value={draft.title}
        onChangeText={value =>
          onChange(current => ({ ...current, title: value }))
        }
      />
      <Field
        colors={colors}
        label="Nội dung"
        multiline
        value={draft.content}
        onChangeText={value =>
          onChange(current => ({ ...current, content: value }))
        }
      />
      <Field
        colors={colors}
        label="Tags"
        value={draft.tags || ''}
        onChangeText={value =>
          onChange(current => ({ ...current, tags: value }))
        }
      />
      <View style={styles.formActions}>
        <Pressable
          accessibilityLabel="Hủy soạn bài viết"
          accessibilityRole="button"
          onPress={onCancel}
          style={styles.cancelButton}
        >
          <Text style={[styles.cancelText, { color: colors.textSecondary }]}>
            Hủy
          </Text>
        </Pressable>
        <Pressable
          accessibilityLabel={isEditing ? 'Lưu bài viết' : 'Gửi bài viết'}
          accessibilityRole="button"
          disabled={isSaving}
          onPress={onSave}
          style={[styles.saveButton, { backgroundColor: colors.primary }]}
        >
          <Text style={[styles.saveText, { color: colors.onPrimary }]}>
            {isSaving ? 'Đang gửi...' : isEditing ? 'Lưu sửa đổi' : 'Gửi'}
          </Text>
        </Pressable>
      </View>
    </View>
  );
}
function PostCard({
  colors,
  post,
  actionId,
  onLike,
  onOpenComments,
  onReport,
  canManage,
  onEdit,
  onDelete,
  showPublished = false,
}: {
  colors: MediCareColors;
  post: CommunityPost;
  /** On "my posts", published ones get a chip too. */
  showPublished?: boolean;
  actionId: number | null;
  onLike: (post: CommunityPost) => void;
  onOpenComments: (post: CommunityPost) => void;
  onReport: (post: CommunityPost) => void;
  canManage: boolean;
  onEdit: (post: CommunityPost) => void;
  onDelete: (post: CommunityPost) => void;
}) {
  const [expanded, setExpanded] = useState(false);
  const author = post.authorName?.trim() || 'Thành viên';
  const needsExpand = post.content.length > 220;
  const status = postStatusChip(post.status, showPublished);
  const tags = splitTags(post.tags);

  function openOptions() {
    Alert.alert('Tùy chọn bài viết', post.title || 'Bài viết', [
      ...(canManage
        ? [
            { text: 'Sửa', onPress: () => onEdit(post) },
            {
              text: 'Xóa',
              onPress: () => onDelete(post),
              style: 'destructive' as const,
            },
          ]
        : []),
      { text: 'Báo cáo', onPress: () => onReport(post) },
      { text: 'Hủy', style: 'cancel' as const },
    ]);
  }

  return (
    <View style={[styles.postCard, cardSurface(colors)]}>
      <View style={styles.postAuthorRow}>
        <View
          style={[styles.postAvatar, { backgroundColor: colors.primarySoft }]}
        >
          <Text
            maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
            style={[styles.postAvatarText, { color: colors.primary }]}
          >
            {author.charAt(0).toLocaleUpperCase('vi-VN')}
          </Text>
        </View>
        <View style={styles.postAuthorBody}>
          <Text
            numberOfLines={1}
            style={[styles.postAuthorName, { color: colors.text }]}
          >
            {author}
          </Text>
          <Text style={[styles.postMeta, { color: colors.textMuted }]}>
            {formatRelativeTime(post.createdAt) || formatDate(post.createdAt)}
          </Text>
        </View>
        {status ? (
          <Text
            style={[
              styles.postStatus,
              {
                color: status.tone,
                backgroundColor: status.surface,
              },
            ]}
          >
            {status.label}
          </Text>
        ) : null}
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Tùy chọn bài ${post.title || 'viết'}`}
          onPress={openOptions}
          style={styles.postMenu}
        >
          <Glyph name="more" color={colors.textSecondary} size={24} />
        </Pressable>
      </View>
      {post.status === 'REJECTED' && post.rejectionReason ? (
        <Text style={[styles.postMeta, { color: colors.textSecondary }]}>
          {post.rejectionReason}
        </Text>
      ) : null}
      <Text style={[styles.postTitle, { color: colors.text }]}>
        {post.title || 'Bài viết'}
      </Text>
      <Text
        numberOfLines={expanded ? undefined : 5}
        style={[styles.postContent, { color: colors.textSecondary }]}
      >
        {post.content}
      </Text>
      {needsExpand ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={
            expanded ? 'Thu gọn bài viết' : 'Xem thêm bài viết'
          }
          accessibilityState={{ expanded }}
          onPress={() => setExpanded(value => !value)}
          style={styles.postExpand}
        >
          <Text style={[styles.actionText, { color: colors.primary }]}>
            {expanded ? 'Thu gọn' : 'Xem thêm'}
          </Text>
        </Pressable>
      ) : null}
      {tags.length ? (
        <View style={styles.tagRow}>
          {tags.map(tag => (
            <Text
              key={tag}
              style={[
                styles.tagChip,
                { color: colors.primary, backgroundColor: colors.primarySoft },
              ]}
            >
              #{tag}
            </Text>
          ))}
        </View>
      ) : null}
      <View style={[styles.postFooter, { borderColor: colors.border }]}>
        <Pressable
          accessibilityLabel={
            post.likedByMe ? 'Bỏ thích bài viết' : 'Thích bài viết'
          }
          accessibilityRole="button"
          disabled={actionId !== null}
          onPress={() => onLike(post)}
          style={styles.postFooterAction}
        >
          <Glyph
            name={post.likedByMe ? 'heart' : 'heartOutline'}
            color={post.likedByMe ? colors.primary : colors.textSecondary}
            size={20}
          />
          <Text
            style={[
              styles.actionText,
              { color: post.likedByMe ? colors.primary : colors.textSecondary },
            ]}
          >
            Thích {post.likeCount}
          </Text>
        </Pressable>
        <Pressable
          accessibilityLabel={`Mở bình luận cho ${post.title || 'bài viết'}`}
          accessibilityRole="button"
          onPress={() => onOpenComments(post)}
          style={styles.postFooterAction}
        >
          <Glyph name="messages" color={colors.textSecondary} size={19} />
          <Text style={[styles.actionText, { color: colors.textSecondary }]}>
            Bình luận {post.commentCount}
          </Text>
        </Pressable>
      </View>
    </View>
  );
}

function CommentsPanel({
  colors,
  comments,
  draft,
  error,
  isLoading,
  hasMore,
  isLoadingMore,
  loadMoreError,
  isSaving,
  onChangeDraft,
  onSave,
  onLoadMore,
  onReport,
  onEdit,
  onDelete,
  onLike,
  currentUserId,
}: {
  colors: MediCareColors;
  currentUserId?: number;
  comments: CommunityComment[];
  draft: string;
  error: string | null;
  isLoading: boolean;
  hasMore: boolean;
  isLoadingMore: boolean;
  loadMoreError: string | null;
  isSaving: boolean;
  onChangeDraft: (value: string) => void;
  onSave: () => void;
  onLoadMore: () => void;
  onReport: (comment: CommunityComment) => void;
  onEdit: (comment: CommunityComment, content: string) => Promise<boolean>;
  onDelete: (comment: CommunityComment) => void;
  onLike: (comment: CommunityComment) => void;
}) {
  const [editingId, setEditingId] = useState<number | null>(null);
  const [editDraft, setEditDraft] = useState('');
  const [isEditSaving, setEditSaving] = useState(false);
  const [menu, setMenu] = useState<{
    title: string;
    items: ActionSheetItem[];
  } | null>(null);

  function openMenu(comment: CommunityComment, name: string) {
    // Older servers send no flags: fall back to "report anyone but yourself".
    const canReport =
      comment.canReport ??
      !(currentUserId != null && comment.authorId === currentUserId);
    const items: ActionSheetItem[] = [];
    if (comment.canEdit) {
      items.push({
        label: 'Sửa bình luận',
        onPress: () => {
          setEditingId(comment.id);
          setEditDraft(comment.content);
        },
      });
    }
    if (comment.canDelete) {
      items.push({
        label: 'Xóa bình luận',
        destructive: true,
        onPress: () => onDelete(comment),
      });
    }
    if (canReport) {
      items.push({
        label: 'Báo cáo bình luận',
        onPress: () => onReport(comment),
      });
    }
    setMenu({ title: `Bình luận của ${name}`, items });
  }

  async function saveEdit(comment: CommunityComment) {
    const content = editDraft.trim();
    if (!content || isEditSaving) return;
    setEditSaving(true);
    const saved = await onEdit(comment, content);
    setEditSaving(false);
    if (saved) setEditingId(null);
  }

  return (
    <View
      style={[styles.commentsPanel, { backgroundColor: colors.surfaceLow }]}
    >
      <Text style={[styles.commentsTitle, { color: colors.text }]}>
        Bình luận
      </Text>
      {isLoading ? (
        <ActivityIndicator
          color={colors.primary}
          style={styles.commentsLoader}
        />
      ) : comments.length ? (
        <View style={styles.commentList}>
          {comments.map(comment => {
            const name = comment.authorName || 'Thành viên';
            const liked = Boolean(comment.likedByMe);
            const canReport =
              comment.canReport ??
              !(currentUserId != null && comment.authorId === currentUserId);
            const hasMenu = Boolean(
              comment.canEdit || comment.canDelete || canReport,
            );
            return (
              <View key={comment.id} style={styles.commentItem}>
                <Text
                  style={[styles.commentMeta, { color: colors.textSecondary }]}
                >
                  {name} · {formatDate(comment.createdAt)}
                  {comment.editedAt ? ' · Đã chỉnh sửa' : ''}
                </Text>
                {editingId === comment.id ? (
                  <View style={styles.commentEdit}>
                    <TextInput
                      accessibilityLabel="Sửa nội dung bình luận nhóm"
                      autoFocus
                      multiline
                      maxLength={2000}
                      onChangeText={setEditDraft}
                      style={[
                        styles.commentInput,
                        {
                          backgroundColor: colors.background,
                          borderColor: colors.outline,
                          color: colors.text,
                        },
                      ]}
                      value={editDraft}
                    />
                    <View style={styles.commentActions}>
                      <Pressable
                        accessibilityLabel="Hủy sửa bình luận"
                        accessibilityRole="button"
                        onPress={() => setEditingId(null)}
                        style={styles.commentReportButton}
                      >
                        <Text
                          style={[
                            styles.commentReportText,
                            { color: colors.textSecondary },
                          ]}
                        >
                          Hủy
                        </Text>
                      </Pressable>
                      <Pressable
                        accessibilityLabel="Lưu bình luận đã sửa"
                        accessibilityRole="button"
                        accessibilityState={{
                          disabled: isEditSaving || !editDraft.trim(),
                        }}
                        disabled={isEditSaving || !editDraft.trim()}
                        onPress={() => saveEdit(comment)}
                        style={styles.commentReportButton}
                      >
                        <Text
                          style={[
                            styles.commentReportText,
                            { color: colors.primary },
                          ]}
                        >
                          {isEditSaving ? 'Đang lưu…' : 'Lưu'}
                        </Text>
                      </Pressable>
                    </View>
                  </View>
                ) : (
                  <Text style={[styles.commentText, { color: colors.text }]}>
                    {comment.content}
                  </Text>
                )}
                {editingId !== comment.id ? (
                  <View style={styles.commentActions}>
                    <Pressable
                      accessibilityLabel={`${
                        liked ? 'Bỏ thích' : 'Thích'
                      } bình luận của ${name}`}
                      accessibilityRole="button"
                      accessibilityState={{ selected: liked }}
                      onPress={() => onLike(comment)}
                      style={styles.commentLikeButton}
                    >
                      <Glyph
                        name={liked ? 'heart' : 'heartOutline'}
                        color={liked ? colors.primary : colors.textSecondary}
                        size={16}
                      />
                      {comment.likeCount ? (
                        <Text
                          style={[
                            styles.commentReportText,
                            {
                              color: liked
                                ? colors.primary
                                : colors.textSecondary,
                            },
                          ]}
                        >
                          {comment.likeCount}
                        </Text>
                      ) : null}
                    </Pressable>
                    {hasMenu ? (
                      <Pressable
                        accessibilityLabel={`Tùy chọn bình luận của ${name}`}
                        accessibilityRole="button"
                        disabled={isSaving}
                        onPress={() => openMenu(comment, name)}
                        style={styles.commentLikeButton}
                      >
                        <Glyph
                          name="more"
                          color={colors.textSecondary}
                          size={18}
                        />
                      </Pressable>
                    ) : null}
                  </View>
                ) : null}
              </View>
            );
          })}
        </View>
      ) : !error ? (
        <Text
          style={[styles.emptyCommentText, { color: colors.textSecondary }]}
        >
          Chưa có bình luận. Hãy là người đầu tiên chia sẻ.
        </Text>
      ) : null}
      {loadMoreError ? (
        <Text
          accessibilityRole="alert"
          style={[styles.error, { color: colors.error }]}
        >
          {loadMoreError}
        </Text>
      ) : null}
      {hasMore ? (
        <Pressable
          accessibilityLabel="Tải thêm bình luận"
          accessibilityRole="button"
          disabled={isLoadingMore}
          onPress={onLoadMore}
          style={styles.morePosts}
        >
          <Text style={[styles.joinText, { color: colors.primary }]}>
            {isLoadingMore ? 'Đang tải…' : 'Tải thêm bình luận'}
          </Text>
        </Pressable>
      ) : null}
      {error ? (
        <Text style={[styles.error, { color: colors.error }]}>{error}</Text>
      ) : null}
      <TextInput
        accessibilityLabel="Nội dung bình luận"
        multiline
        onChangeText={onChangeDraft}
        placeholder="Viết bình luận..."
        placeholderTextColor={colors.textMuted}
        style={[
          styles.commentInput,
          {
            backgroundColor: colors.background,
            borderColor: colors.outline,
            color: colors.text,
          },
        ]}
        value={draft}
      />
      <Pressable
        accessibilityLabel="Gửi bình luận"
        accessibilityRole="button"
        disabled={isSaving}
        onPress={onSave}
        style={[styles.commentSaveButton, { backgroundColor: colors.primary }]}
      >
        <Text style={[styles.saveText, { color: colors.onPrimary }]}>
          {isSaving ? 'Đang gửi...' : 'Gửi bình luận'}
        </Text>
      </Pressable>
      {menu ? (
        <ActionSheet
          colors={colors}
          title={menu.title}
          items={menu.items}
          onClose={() => setMenu(null)}
        />
      ) : null}
    </View>
  );
}
function Field({
  colors,
  label,
  value,
  onChangeText,
  multiline,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
  onChangeText: (value: string) => void;
  multiline?: boolean;
}) {
  return (
    <View style={styles.field}>
      <Text style={[styles.fieldLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
      <TextInput
        accessibilityLabel={label}
        multiline={multiline}
        onChangeText={onChangeText}
        placeholderTextColor={colors.textMuted}
        style={[
          styles.input,
          {
            backgroundColor: colors.background,
            borderColor: colors.outline,
            color: colors.text,
          },
          multiline && styles.multiline,
        ]}
        value={value}
      />
    </View>
  );
}
function Empty({
  colors,
  text,
  title = 'Chưa có dữ liệu',
  actionLabel,
  onAction,
}: {
  colors: MediCareColors;
  text: string;
  title?: string;
  actionLabel?: string;
  onAction?: () => void;
}) {
  return (
    <View style={[styles.empty, cardSurface(colors)]}>
      <View style={[styles.emptyIcon, { backgroundColor: colors.primarySoft }]}>
        <Glyph name="community" color={colors.primary} size={24} />
      </View>
      <Text style={[styles.emptyTitle, { color: colors.text }]}>{title}</Text>
      <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
        {text}
      </Text>
      {actionLabel && onAction ? (
        <Pressable
          accessibilityLabel={actionLabel}
          accessibilityRole="button"
          onPress={onAction}
          style={({ pressed }) => [
            styles.emptyAction,
            { backgroundColor: colors.primary },
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.emptyActionText, { color: colors.onPrimary }]}>
            {actionLabel}
          </Text>
        </Pressable>
      ) : null}
    </View>
  );
}
export function splitTags(value?: string | null) {
  return [
    ...new Set(
      (value || '')
        .split(/[,#\n]/)
        .map(tag => tag.trim())
        .filter(Boolean),
    ),
  ].slice(0, 6);
}

function postStatusChip(status: string | undefined, showPublished: boolean) {
  if (status === 'PENDING_APPROVAL') {
    return {
      label: 'Chờ duyệt',
      tone: domainColors.warning.primary,
      surface: domainColors.warning.surface,
    };
  }
  if (status === 'REJECTED') {
    return {
      label: 'Đã từ chối',
      tone: domainColors.danger.primary,
      surface: domainColors.danger.surface,
    };
  }
  if (showPublished) {
    return {
      label: 'Đã đăng',
      tone: domainColors.growth.primary,
      surface: domainColors.growth.surface,
    };
  }
  return null;
}

function formatDate(value?: string) {
  if (!value) return 'vừa xong';
  const parsed = Date.parse(value);
  return Number.isFinite(parsed) ? formatDisplayDate(new Date(parsed)) : value;
}

const styles = StyleSheet.create({
  noticeBanner: {
    ...typography.label,
    borderRadius: radius.md,
    overflow: 'hidden',
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
  },
  container: { flex: 1, padding: spacing.lg },
  landingScroll: { flex: 1 },
  landingContent: { gap: spacing.sm, paddingBottom: spacing.xxl },
  landingHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  landingHeaderBody: { flex: 1, minWidth: 0 },
  requestGroup: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xxs,
  },
  groupModeRow: {
    flexDirection: 'row',
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  groupModeTab: {
    flex: 1,
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'flex-end',
  },
  groupModeText: { ...typography.label, paddingBottom: spacing.sm },
  groupModeIndicator: { height: 3, alignSelf: 'stretch' },
  landingSectionHeading: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'baseline',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
  groupList: { overflow: 'hidden' },
  groupDivider: { height: StyleSheet.hairlineWidth, marginLeft: 72 },
  groupListRow: {
    minHeight: 88,
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: spacing.xs,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.md,
  },
  groupListMain: {
    flex: 1,
    minWidth: 0,
    minHeight: 60,
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: spacing.sm,
  },
  groupAvatar: {
    width: 44,
    height: 44,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  groupListBody: { flex: 1, minWidth: 0, gap: spacing.xxs },
  groupListName: { ...typography.section, flexShrink: 1 },
  groupListDescription: { ...typography.bodySmall, flexShrink: 1 },
  groupJoinButton: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  detailContent: {
    flexGrow: 1,
    padding: spacing.lg,
    // Room for the floating "Viết bài" button.
    paddingBottom: 96,
    gap: spacing.sm,
  },
  detailPrimaryAction: {
    minHeight: 48,
    flexGrow: 1,
    borderRadius: radius.md,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
    paddingHorizontal: spacing.md,
  },
  feedTabs: {
    flexDirection: 'row',
    gap: spacing.xxs,
    padding: spacing.xxs,
    borderRadius: radius.md,
  },
  feedTab: {
    flex: 1,
    minHeight: 44,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  feedTabText: { ...typography.bodySmall, fontSize: 15 },
  feedTabTextSelected: { ...typography.label, fontSize: 15 },
  primaryTabs: {
    height: 50,
    flexDirection: 'row',
    marginHorizontal: -spacing.lg,
    marginTop: -spacing.lg,
    marginBottom: spacing.md,
  },
  primaryTab: { flex: 1, alignItems: 'center', justifyContent: 'flex-end' },
  primaryTabText: { ...typography.label, paddingBottom: 10 },
  primaryIndicator: { height: 3, alignSelf: 'stretch' },
  transparentIndicator: { backgroundColor: 'transparent' },
  header: {
    minHeight: 58,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  title: typography.title,
  modeRow: {
    flexDirection: 'row',
    gap: spacing.sm,
    marginVertical: spacing.md,
  },
  modeButton: {
    flex: 1,
    minHeight: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  modeText: typography.label,
  error: typography.bodySmall,
  loader: { marginVertical: spacing.xl },
  groupScroller: { flexGrow: 0, flexShrink: 0 },
  groupRow: {
    gap: spacing.sm,
    alignItems: 'flex-start',
    paddingBottom: spacing.md,
  },
  groupChip: {
    width: 190,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.xs,
  },
  groupSelection: { gap: spacing.xxs },
  groupName: typography.label,
  groupMeta: typography.bodySmall,
  joinText: typography.label,
  sectionHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    marginBottom: spacing.md,
  },
  sectionTitle: { ...typography.title, flexShrink: 1 },
  sectionMeta: typography.bodySmall,
  addButton: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  addText: { fontSize: 28, lineHeight: 30 },
  moderationAccess: {
    minHeight: 64,
    borderWidth: StyleSheet.hairlineWidth,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.sm,
    marginBottom: spacing.md,
  },
  moderationAccessText: { flex: 1, gap: spacing.xxs },
  moderationTitle: typography.label,
  moderationHint: typography.bodySmall,
  moderationToggle: typography.label,
  pendingList: { gap: spacing.md, paddingBottom: spacing.xxl },
  pendingCard: {
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.sm,
  },
  pendingActions: {
    flexDirection: 'row',
    gap: spacing.sm,
    marginTop: spacing.xs,
  },
  pendingAction: {
    minHeight: 48,
    flex: 1,
    borderWidth: 1,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  pendingActionText: typography.label,
  rejectForm: { gap: spacing.sm, marginTop: spacing.xs },
  rejectInput: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.sm,
    fontSize: 16,
  },
  pressed: { opacity: 0.78 },
  disabled: { opacity: 0.5 },
  form: {
    borderRadius: radius.lg,
    padding: spacing.md,
    gap: spacing.sm,
    marginBottom: spacing.md,
  },
  formTitle: typography.title,
  field: { gap: spacing.xs },
  fieldLabel: typography.label,
  input: {
    minHeight: 48,
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: spacing.sm,
    fontSize: 15,
  },
  multiline: {
    minHeight: 90,
    textAlignVertical: 'top',
    paddingTop: spacing.sm,
  },
  formActions: {
    flexDirection: 'row',
    justifyContent: 'flex-end',
    alignItems: 'center',
    gap: spacing.lg,
    marginTop: spacing.sm,
  },
  cancelText: typography.label,
  cancelButton: {
    minHeight: 48,
    minWidth: 48,
    paddingHorizontal: spacing.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  saveButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  saveText: typography.label,
  postList: { gap: spacing.md, paddingBottom: spacing.xxl },
  postCard: { padding: spacing.md, gap: spacing.sm },
  postAuthorRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  postAvatar: {
    width: 36,
    height: 36,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  postAvatarText: typography.label,
  postAuthorBody: { flex: 1, minWidth: 0 },
  postAuthorName: typography.label,
  postMenu: {
    width: 44,
    height: 44,
    alignItems: 'center',
    justifyContent: 'center',
  },
  postStatus: {
    ...typography.label,
    fontSize: 12,
    lineHeight: 16,
    borderRadius: radius.pill,
    overflow: 'hidden',
    paddingHorizontal: spacing.sm,
    paddingVertical: 3,
  },
  tagRow: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  tagChip: {
    ...typography.bodySmall,
    fontSize: 12,
    lineHeight: 16,
    borderRadius: radius.pill,
    overflow: 'hidden',
    paddingHorizontal: spacing.sm,
    paddingVertical: 4,
  },
  flex: { flex: 1 },
  groupHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
  },
  groupHeaderBody: { flex: 1, minWidth: 0 },
  groupHeaderTitle: typography.title,
  groupIconButton: {
    width: 44,
    height: 44,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  groupIconBordered: { borderWidth: 1 },
  writeFab: {
    position: 'absolute',
    right: spacing.lg,
    bottom: spacing.lg,
    minHeight: 52,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
    paddingHorizontal: spacing.lg,
    borderRadius: radius.pill,
    shadowColor: '#000',
    shadowOpacity: 0.18,
    shadowRadius: 8,
    shadowOffset: { width: 0, height: 3 },
    elevation: 4,
  },
  postTitle: typography.title,
  postMeta: typography.bodySmall,
  postContent: typography.body,
  postExpand: {
    minHeight: 44,
    alignSelf: 'flex-start',
    justifyContent: 'center',
  },
  postFooter: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    borderTopWidth: StyleSheet.hairlineWidth,
    paddingTop: spacing.xs,
    gap: spacing.md,
  },
  postFooterAction: {
    minHeight: 48,
    flex: 1,
    minWidth: 0,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
  },
  groupMore: {
    minHeight: 48,
    minWidth: 130,
    justifyContent: 'center',
    alignItems: 'center',
  },
  morePosts: { minHeight: 48, justifyContent: 'center', alignItems: 'center' },
  actionText: { ...typography.label, flexShrink: 1 },
  commentsPanel: {
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.sm,
  },
  commentsTitle: typography.title,
  commentsLoader: { marginVertical: spacing.sm },
  commentList: { gap: spacing.sm },
  commentItem: { gap: spacing.xs },
  commentMeta: typography.bodySmall,
  commentText: typography.body,
  emptyCommentText: typography.bodySmall,
  commentInput: {
    minHeight: 72,
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: spacing.sm,
    paddingTop: spacing.sm,
    textAlignVertical: 'top',
    fontSize: 15,
  },
  commentReportButton: {
    minHeight: 48,
    justifyContent: 'center',
    alignSelf: 'flex-start',
  },
  commentReportText: typography.bodySmall,
  commentActions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: spacing.sm,
  },
  commentLikeButton: {
    minWidth: 48,
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xxs,
  },
  commentEdit: { gap: spacing.xs },
  commentSaveButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
  },
  empty: {
    borderRadius: radius.md,
    padding: spacing.md,
    marginTop: spacing.sm,
    gap: spacing.xs,
  },
  emptyIcon: {
    width: 44,
    height: 44,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  emptyTitle: typography.title,
  emptyText: typography.bodySmall,
  emptyAction: {
    minHeight: 48,
    alignSelf: 'flex-start',
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.md,
    marginTop: spacing.xs,
  },
  emptyActionText: typography.label,
});
