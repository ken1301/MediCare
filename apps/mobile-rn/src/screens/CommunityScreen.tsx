import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  createCommunityPostComment,
  createCommunityPost,
  approveCommunityPost,
  getCommunityGroupPreview,
  getCommunityPostComments,
  getCommunityPosts,
  getDiscoverCommunityGroups,
  getMyCommunityGroups,
  getPendingCommunityPosts,
  joinCommunityGroup,
  rejectCommunityPost,
  reportCommunityComment,
  reportCommunityPost,
  toggleCommunityPostLike,
  type CommunityComment,
  type CommunityGroup,
  type CommunityGroupRole,
  type CommunityPost,
  type CreateCommunityPostRequest,
} from '../api/community';
import type { AuthSession } from '../api/auth';
import { ApiError } from '../api/http';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';

export function CommunityScreen({
  colors,
  accessToken,
  initialGroupId,
  role,
}: {
  colors: MediCareColors;
  accessToken: string;
  initialGroupId?: number;
  role: AuthSession['user']['role'];
}) {
  const [section, setSection] = useState<'wiki' | 'groups'>('wiki');
  const [mode, setMode] = useState<'mine' | 'discover'>('mine');
  const [groups, setGroups] = useState<CommunityGroup[]>([]);
  const [groupRole, setGroupRole] = useState<CommunityGroupRole | null>(null);
  const [isModerationOpen, setModerationOpen] = useState(false);
  const [pendingPosts, setPendingPosts] = useState<CommunityPost[]>([]);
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
  const [posts, setPosts] = useState<CommunityPost[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [isPostsLoading, setPostsLoading] = useState(false);
  const [isFormOpen, setFormOpen] = useState(false);
  const [isSaving, setSaving] = useState(false);
  const [actionId, setActionId] = useState<number | null>(null);
  const [selectedPostId, setSelectedPostId] = useState<number | null>(null);
  const [comments, setComments] = useState<CommunityComment[]>([]);
  const [isCommentsLoading, setCommentsLoading] = useState(false);
  const [isCommentSaving, setCommentSaving] = useState(false);
  const [commentError, setCommentError] = useState<string | null>(null);
  const [commentDraft, setCommentDraft] = useState('');
  const commentRequestId = useRef(0);
  const [error, setError] = useState<string | null>(null);
  const [draft, setDraft] = useState<CreateCommunityPostRequest>({
    title: '',
    content: '',
  });

  const loadGroups = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const page =
        mode === 'mine'
          ? await getMyCommunityGroups(accessToken)
          : await getDiscoverCommunityGroups(accessToken);
      setGroups(page.content);
      setSelectedGroup(current =>
        initialGroupId && page.content.some(item => item.id === initialGroupId)
          ? page.content.find(item => item.id === initialGroupId) || null
          : current && page.content.some(item => item.id === current.id)
          ? current
          : page.content[0] || null,
      );
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải cộng đồng.',
      );
    } finally {
      setLoading(false);
    }
  }, [accessToken, initialGroupId, mode]);

  const loadPosts = useCallback(async () => {
    if (!selectedGroup || !selectedGroup.joined) {
      setPosts([]);
      return;
    }
    setPostsLoading(true);
    try {
      setPosts(
        (await getCommunityPosts(accessToken, selectedGroup.id)).content,
      );
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải bài viết.',
      );
    } finally {
      setPostsLoading(false);
    }
  }, [accessToken, selectedGroup]);

  const loadPendingPosts = useCallback(async () => {
    if (!selectedGroup) return;
    setPendingLoading(true);
    setModerationError(null);
    try {
      const page = await getPendingCommunityPosts(
        accessToken,
        selectedGroup.id,
      );
      setPendingPosts(page.content);
    } catch (requestError) {
      setModerationError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải bài viết chờ duyệt.',
      );
    } finally {
      setPendingLoading(false);
    }
  }, [accessToken, selectedGroup]);

  useEffect(() => {
    loadGroups();
  }, [loadGroups]);
  useEffect(() => {
    loadPosts();
  }, [loadPosts]);
  useEffect(() => {
    commentRequestId.current += 1;
    setSelectedPostId(null);
    setComments([]);
    setCommentError(null);
    setCommentsLoading(false);
    setModerationOpen(false);
    setPendingPosts([]);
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
      await loadGroups();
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
    if (!selectedGroup || !draft.title.trim() || !draft.content.trim()) {
      setError('Vui lòng nhập tiêu đề và nội dung bài viết.');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await createCommunityPost(accessToken, selectedGroup.id, {
        ...draft,
        title: draft.title.trim(),
        content: draft.content.trim(),
        tags: draft.tags?.trim() || undefined,
      });
      setDraft({ title: '', content: '' });
      setFormOpen(false);
      await loadPosts();
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tạo bài viết.',
      );
    } finally {
      setSaving(false);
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

  function chooseReport(title: string, submit: (reason: string) => void) {
    Alert.alert(title, 'Chọn lý do báo cáo', [
      { text: 'Hủy', style: 'cancel' },
      { text: 'Spam', onPress: () => submit('Spam hoặc quảng cáo') },
      {
        text: 'Thông tin sai lệch',
        onPress: () => submit('Thông tin sức khỏe sai lệch'),
      },
      {
        text: 'Nội dung không phù hợp',
        onPress: () => submit('Nội dung không phù hợp'),
      },
    ]);
  }

  function reportPost(post: CommunityPost) {
    chooseReport('Báo cáo bài viết', reason => {
      submitPostReport(post.id, reason);
    });
  }

  async function submitPostReport(postId: number, reason: string) {
    setActionId(postId);
    setError(null);
    try {
      await reportCommunityPost(accessToken, postId, reason);
      setError('Đã gửi báo cáo bài viết.');
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể gửi báo cáo bài viết.',
      );
    } finally {
      setActionId(null);
    }
  }

  function reportComment(comment: CommunityComment) {
    chooseReport('Báo cáo bình luận', reason => {
      submitCommentReport(comment.id, reason);
    });
  }

  async function submitCommentReport(commentId: number, reason: string) {
    setCommentSaving(true);
    setCommentError(null);
    try {
      await reportCommunityComment(accessToken, commentId, reason);
      setCommentError('Đã gửi báo cáo bình luận.');
    } catch (requestError) {
      setCommentError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể gửi báo cáo bình luận.',
      );
    } finally {
      setCommentSaving(false);
    }
  }

  if (section === 'wiki') {
    return (
      <View style={[styles.container, { backgroundColor: colors.background }]}>
        <CommunityTabs
          colors={colors}
          section={section}
          onChange={setSection}
        />
        <View style={styles.wikiBody}>
          <Empty
            colors={colors}
            title="Chưa có bài viết"
            text="Nội dung cẩm nang sẽ xuất hiện khi có bài viết mới."
            actionLabel="Khám phá hội nhóm"
            onAction={() => {
              setSection('groups');
              setMode('discover');
            }}
          />
        </View>
      </View>
    );
  }

  return (
    <View style={[styles.container, { backgroundColor: colors.background }]}>
      <CommunityTabs colors={colors} section={section} onChange={setSection} />
      <View style={styles.header}>
        <View style={styles.headerBody}>
          <Text style={[styles.title, { color: colors.text }]}>Cộng đồng</Text>
          <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
            Chia sẻ kiến thức sức khỏe
          </Text>
        </View>
        <Glyph name="community" color={colors.primary} size={30} />
      </View>
      <View style={styles.modeRow}>
        {(['mine', 'discover'] as const).map(item => (
          <Pressable
            key={item}
            accessibilityLabel={
              item === 'mine' ? 'Nhóm của tôi' : 'Khám phá nhóm'
            }
            accessibilityRole="tab"
            accessibilityState={{ selected: mode === item }}
            onPress={() => setMode(item)}
            style={[
              styles.modeButton,
              {
                backgroundColor:
                  mode === item ? colors.primary : colors.surfaceLow,
              },
            ]}
          >
            <Text
              style={[
                styles.modeText,
                {
                  color:
                    mode === item ? colors.onPrimary : colors.textSecondary,
                },
              ]}
            >
              {item === 'mine' ? 'Nhóm của tôi' : 'Khám phá'}
            </Text>
          </Pressable>
        ))}
      </View>
      {error ? (
        <Text style={[styles.error, { color: colors.error }]}>{error}</Text>
      ) : null}
      {isLoading ? (
        <ActivityIndicator color={colors.primary} style={styles.loader} />
      ) : (
        <>
          <ScrollView
            horizontal
            showsHorizontalScrollIndicator={false}
            contentContainerStyle={styles.groupRow}
          >
            {groups.map(group => (
              <View
                key={group.id}
                style={[
                  styles.groupChip,
                  {
                    backgroundColor:
                      selectedGroup?.id === group.id
                        ? colors.primarySoft
                        : colors.surface,
                  },
                ]}
              >
                <Pressable
                  accessibilityLabel={`Chọn nhóm ${group.name}`}
                  accessibilityRole="button"
                  onPress={() => setSelectedGroup(group)}
                >
                  <Text style={[styles.groupName, { color: colors.text }]}>
                    {group.name}
                  </Text>
                  <Text
                    style={[styles.groupMeta, { color: colors.textSecondary }]}
                  >
                    {group.memberCount} thành viên
                  </Text>
                </Pressable>
                {!group.joined && mode === 'discover' ? (
                  <Pressable
                    accessibilityLabel={`Tham gia nhóm ${group.name}`}
                    accessibilityRole="button"
                    disabled={actionId !== null}
                    onPress={() => join(group)}
                  >
                    <Text style={[styles.joinText, { color: colors.primary }]}>
                      Tham gia
                    </Text>
                  </Pressable>
                ) : null}
              </View>
            ))}
          </ScrollView>
          {!selectedGroup ? (
            <Empty
              colors={colors}
              title={groups.length ? 'Chọn một nhóm' : 'Chưa có nhóm nào'}
              text={
                groups.length
                  ? 'Chọn nhóm phía trên để xem bảng tin.'
                  : mode === 'mine'
                  ? 'Bạn chưa tham gia nhóm nào. Hãy khám phá nhóm để bắt đầu.'
                  : 'Chưa tìm thấy nhóm phù hợp lúc này.'
              }
              actionLabel={
                groups.length
                  ? undefined
                  : mode === 'mine'
                  ? 'Khám phá nhóm'
                  : 'Tải lại danh sách'
              }
              onAction={
                groups.length
                  ? undefined
                  : mode === 'mine'
                  ? () => setMode('discover')
                  : loadGroups
              }
            />
          ) : (
            <>
              <View style={styles.sectionHeader}>
                <View style={styles.headerBody}>
                  <Text style={[styles.sectionTitle, { color: colors.text }]}>
                    {selectedGroup.name}
                  </Text>
                  <Text
                    style={[
                      styles.sectionMeta,
                      { color: colors.textSecondary },
                    ]}
                  >
                    {selectedGroup.description || 'Bảng tin cộng đồng'}
                  </Text>
                </View>
                {selectedGroup.joined ? (
                  <Pressable
                    accessibilityLabel="Tạo bài viết"
                    accessibilityRole="button"
                    onPress={() => setFormOpen(true)}
                    style={[
                      styles.addButton,
                      { backgroundColor: colors.primary },
                    ]}
                  >
                    <Text style={[styles.addText, { color: colors.onPrimary }]}>
                      +
                    </Text>
                  </Pressable>
                ) : null}
              </View>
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
                    <Text
                      style={[styles.moderationTitle, { color: colors.text }]}
                    >
                      Bài viết chờ duyệt
                    </Text>
                    <Text
                      style={[
                        styles.moderationHint,
                        { color: colors.textSecondary },
                      ]}
                    >
                      {groupRole === 'HOST'
                        ? 'Quyền Host'
                        : groupRole === 'MODERATOR'
                        ? 'Quyền Moderator'
                        : 'Quản trị viên'}
                    </Text>
                  </View>
                  <Text
                    style={[styles.moderationToggle, { color: colors.primary }]}
                  >
                    {isModerationOpen ? 'Ẩn' : 'Mở'}
                  </Text>
                </Pressable>
              ) : null}
              {isModerationOpen ? (
                <ScrollView contentContainerStyle={styles.pendingList}>
                  {moderationError ? (
                    <Text
                      accessibilityRole="alert"
                      style={[styles.error, { color: colors.error }]}
                    >
                      {moderationError}
                    </Text>
                  ) : null}
                  {isPendingLoading ? (
                    <ActivityIndicator
                      color={colors.primary}
                      style={styles.loader}
                    />
                  ) : pendingPosts.length ? (
                    pendingPosts.map(post => (
                      <View
                        key={post.id}
                        style={[
                          styles.pendingCard,
                          { backgroundColor: colors.surface },
                        ]}
                      >
                        <Text
                          style={[styles.postTitle, { color: colors.text }]}
                        >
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
                        <Text
                          style={[styles.postContent, { color: colors.text }]}
                        >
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
                                  !rejectReason.trim() ||
                                  moderationActionId !== null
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
                  ) : (
                    <Empty
                      colors={colors}
                      text="Không có bài viết đang chờ duyệt."
                    />
                  )}
                </ScrollView>
              ) : null}
              {!isModerationOpen && isFormOpen ? (
                <PostForm
                  colors={colors}
                  draft={draft}
                  isSaving={isSaving}
                  onCancel={() => setFormOpen(false)}
                  onChange={setDraft}
                  onSave={savePost}
                />
              ) : null}
              {!isModerationOpen && isPostsLoading ? (
                <ActivityIndicator
                  color={colors.primary}
                  style={styles.loader}
                />
              ) : !isModerationOpen && posts.length ? (
                <ScrollView contentContainerStyle={styles.postList}>
                  {posts.map(post => (
                    <React.Fragment key={post.id}>
                      <PostCard
                        colors={colors}
                        post={post}
                        actionId={actionId}
                        onLike={like}
                        onOpenComments={openComments}
                        onReport={reportPost}
                      />
                      {selectedPostId === post.id ? (
                        <CommentsPanel
                          colors={colors}
                          comments={comments}
                          draft={commentDraft}
                          error={commentError}
                          isLoading={isCommentsLoading}
                          isSaving={isCommentSaving}
                          onChangeDraft={setCommentDraft}
                          onSave={saveComment}
                          onReport={reportComment}
                        />
                      ) : null}
                    </React.Fragment>
                  ))}
                </ScrollView>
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
                  actionLabel={
                    selectedGroup.joined ? 'Tạo bài viết' : 'Tham gia nhóm'
                  }
                  onAction={() =>
                    selectedGroup.joined
                      ? setFormOpen(true)
                      : join(selectedGroup)
                  }
                />
              ) : null}
            </>
          )}
        </>
      )}
    </View>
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
  onCancel,
  onChange,
  onSave,
}: {
  colors: MediCareColors;
  draft: CreateCommunityPostRequest;
  isSaving: boolean;
  onCancel: () => void;
  onChange: React.Dispatch<React.SetStateAction<CreateCommunityPostRequest>>;
  onSave: () => void;
}) {
  return (
    <View style={[styles.form, { backgroundColor: colors.surface }]}>
      <Text style={[styles.formTitle, { color: colors.text }]}>
        Tạo bài viết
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
          accessibilityLabel="Hủy tạo bài viết"
          accessibilityRole="button"
          onPress={onCancel}
        >
          <Text style={[styles.cancelText, { color: colors.textSecondary }]}>
            Hủy
          </Text>
        </Pressable>
        <Pressable
          accessibilityLabel="Gửi bài viết"
          accessibilityRole="button"
          disabled={isSaving}
          onPress={onSave}
          style={[styles.saveButton, { backgroundColor: colors.primary }]}
        >
          <Text style={[styles.saveText, { color: colors.onPrimary }]}>
            {isSaving ? 'Đang gửi...' : 'Gửi'}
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
}: {
  colors: MediCareColors;
  post: CommunityPost;
  actionId: number | null;
  onLike: (post: CommunityPost) => void;
  onOpenComments: (post: CommunityPost) => void;
  onReport: (post: CommunityPost) => void;
}) {
  return (
    <View style={[styles.postCard, { backgroundColor: colors.surface }]}>
      <Text style={[styles.postTitle, { color: colors.text }]}>
        {post.title || 'Bài viết'}
      </Text>
      <Text style={[styles.postMeta, { color: colors.textSecondary }]}>
        {post.authorName || 'Thành viên'} · {formatDate(post.createdAt)}
      </Text>
      <Text style={[styles.postContent, { color: colors.text }]}>
        {post.content}
      </Text>
      <View style={styles.postActions}>
        <Pressable
          accessibilityLabel={
            post.likedByMe ? 'Bỏ thích bài viết' : 'Thích bài viết'
          }
          accessibilityRole="button"
          disabled={actionId !== null}
          onPress={() => onLike(post)}
          style={styles.actionButton}
        >
          <View style={styles.actionContent}>
            <Glyph
              name={post.likedByMe ? 'heart' : 'heartOutline'}
              color={post.likedByMe ? colors.primary : colors.textSecondary}
              size={18}
            />
            <Text
              style={[
                styles.actionText,
                {
                  color: post.likedByMe ? colors.primary : colors.textSecondary,
                },
              ]}
            >
              {post.likeCount}
            </Text>
          </View>
        </Pressable>
        <Pressable
          accessibilityLabel={`Mở bình luận cho ${post.title || 'bài viết'}`}
          accessibilityRole="button"
          onPress={() => onOpenComments(post)}
          style={styles.actionButton}
        >
          <Text style={[styles.actionText, { color: colors.textSecondary }]}>
            Bình luận {post.commentCount}
          </Text>
        </Pressable>
        <Pressable
          accessibilityLabel={`Báo cáo ${post.title || 'bài viết'}`}
          accessibilityRole="button"
          onPress={() => onReport(post)}
          style={styles.actionButton}
        >
          <Text style={[styles.actionText, { color: colors.textSecondary }]}>
            Báo cáo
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
  isSaving,
  onChangeDraft,
  onSave,
  onReport,
}: {
  colors: MediCareColors;
  comments: CommunityComment[];
  draft: string;
  error: string | null;
  isLoading: boolean;
  isSaving: boolean;
  onChangeDraft: (value: string) => void;
  onSave: () => void;
  onReport: (comment: CommunityComment) => void;
}) {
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
          {comments.map(comment => (
            <View key={comment.id} style={styles.commentItem}>
              <Text
                style={[styles.commentMeta, { color: colors.textSecondary }]}
              >
                {comment.authorName || 'Thành viên'} ·{' '}
                {formatDate(comment.createdAt)}
              </Text>
              <Text style={[styles.commentText, { color: colors.text }]}>
                {comment.content}
              </Text>
              <Pressable
                accessibilityLabel={`Báo cáo bình luận của ${
                  comment.authorName || 'thành viên'
                }`}
                accessibilityRole="button"
                disabled={isSaving}
                onPress={() => onReport(comment)}
                style={styles.commentReportButton}
              >
                <Text
                  style={[
                    styles.commentReportText,
                    { color: colors.textSecondary },
                  ]}
                >
                  Báo cáo
                </Text>
              </Pressable>
            </View>
          ))}
        </View>
      ) : (
        <Text
          style={[styles.emptyCommentText, { color: colors.textSecondary }]}
        >
          Chưa có bình luận. Hãy là người đầu tiên chia sẻ.
        </Text>
      )}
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
    <View style={[styles.empty, { backgroundColor: colors.surface }]}>
      <Text style={[styles.emptyTitle, { color: colors.text }]}>{title}</Text>
      <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
        {text}
      </Text>
      {actionLabel && onAction ? (
        <Pressable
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
function formatDate(value?: string) {
  if (!value) return 'vừa xong';
  const parsed = Date.parse(value);
  return Number.isFinite(parsed)
    ? new Date(parsed).toLocaleDateString('vi-VN')
    : value;
}

const styles = StyleSheet.create({
  container: { flex: 1, padding: spacing.lg },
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
  wikiBody: { flex: 1 },
  header: {
    minHeight: 58,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  headerBody: { flex: 1 },
  title: typography.headline,
  subtitle: typography.bodySmall,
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
  groupRow: { gap: spacing.sm, paddingBottom: spacing.md },
  groupChip: {
    width: 190,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.xs,
  },
  groupName: typography.label,
  groupMeta: typography.bodySmall,
  joinText: typography.label,
  sectionHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    marginBottom: spacing.md,
  },
  sectionTitle: typography.title,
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
  saveButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
  },
  saveText: typography.label,
  postList: { gap: spacing.md, paddingBottom: spacing.xxl },
  postCard: { borderRadius: radius.md, padding: spacing.md, gap: spacing.xs },
  postTitle: typography.title,
  postMeta: typography.bodySmall,
  postContent: { ...typography.body, marginTop: spacing.xs },
  postActions: { flexDirection: 'row', gap: spacing.lg, marginTop: spacing.sm },
  actionButton: { minHeight: 48, justifyContent: 'center' },
  actionContent: { alignItems: 'center', flexDirection: 'row', gap: 4 },
  actionText: typography.label,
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
