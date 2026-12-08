import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  BackHandler,
  Image,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  MAX_ARTICLE_IMAGES,
  articleImageSource,
  articleImages,
  createArticle,
  createArticleComment,
  deleteArticle,
  deleteArticleComment,
  getArticle,
  getArticleComments,
  getArticles,
  setArticlePinned,
  toggleArticleCommentLike,
  toggleArticleLike,
  updateArticle,
  updateArticleComment,
  uploadArticleImage,
  type Article,
  type ArticleComment,
  type AuthorCard,
} from '../api/articles';
import type { UserRole } from '../api/auth';
import { ApiError } from '../api/http';
import { ActionSheet, type ActionSheetItem } from '../components/ActionSheet';
import { ArticleImageGrid } from '../components/articles/ArticleImageGrid';
import {
  AuthorCardSheet,
  type BookingContext,
} from '../components/articles/AuthorCardSheet';
import { ImageViewerModal } from '../components/articles/ImageViewerModal';
import {
  CommunityReportDialog,
  type ReportTarget,
} from '../components/CommunityReportDialog';
import { pickImageDocument } from '../native/documentPicker';
import {
  cardSurface,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { AVATAR_TEXT_MAX_SCALE } from '../ui/a11y';
import { Glyph } from '../ui/Glyph';
import { formatRelativeTime } from '../ui/relativeTime';
import { formatDisplayDate } from './localCalendarDate';

const ARTICLE_GONE = 'Bài viết đã bị xóa';

type Compose = { mode: 'create' } | { mode: 'edit'; article: Article };
type AuthorTarget = { userId: number; name?: string; article?: Article };
type ReplyTarget = { parentId: number; name: string };

export function CommunityArticlesScreen({
  accessToken,
  colors,
  role,
  onExploreGroups,
  booking,
  onBookDoctor,
  onOpenDoctorProfile,
  onOpenGroup,
  initialArticleId,
  onInitialArticleHandled,
}: {
  accessToken: string;
  colors: MediCareColors;
  role: UserRole;
  onExploreGroups: () => void;
  /** Active care profile, so the author card can say who a booking is for. */
  booking?: BookingContext;
  /** articleId lets the caller come back to the article afterwards. */
  onBookDoctor?: (doctorId: number, note: string, articleId?: number) => void;
  onOpenDoctorProfile?: (doctorId: number, articleId?: number) => void;
  onOpenGroup?: (groupId: number) => void;
  /** Opened from a notification: show this article straight away. */
  initialArticleId?: number | null;
  onInitialArticleHandled?: () => void;
}) {
  const [articles, setArticles] = useState<Article[]>([]);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [selected, setSelected] = useState<Article | null>(null);
  const [comments, setComments] = useState<ArticleComment[]>([]);
  const [commentPage, setCommentPage] = useState(0);
  const [moreComments, setMoreComments] = useState(false);
  const [commentsLoading, setCommentsLoading] = useState(false);
  const [commentDraft, setCommentDraft] = useState('');
  const [replyTo, setReplyTo] = useState<ReplyTarget | null>(null);
  const [editingCommentId, setEditingCommentId] = useState<number | null>(
    null,
  );
  const [editDraft, setEditDraft] = useState('');
  const [compose, setCompose] = useState<Compose | null>(null);
  const [draftTitle, setDraftTitle] = useState('');
  const [draftContent, setDraftContent] = useState('');
  const [draftTags, setDraftTags] = useState('');
  const [draftImages, setDraftImages] = useState<string[]>([]);
  const [uploading, setUploading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [menu, setMenu] = useState<{
    title: string;
    items: ActionSheetItem[];
  } | null>(null);
  const [reportTarget, setReportTarget] = useState<ReportTarget | null>(null);
  const [viewer, setViewer] = useState<{
    images: string[];
    index: number;
  } | null>(null);
  const [author, setAuthor] = useState<AuthorTarget | null>(null);
  const commentInput = useRef<React.ElementRef<typeof TextInput> | null>(null);
  const scroller = useRef<React.ElementRef<typeof ScrollView> | null>(null);
  const canPublish = role === 'DOCTOR' || role === 'ADMIN';
  const selectedId = selected?.id;

  const load = useCallback(
    async (nextPage = 0) => {
      setLoading(true);
      setError(null);
      setLoadError(null);
      try {
        const result = await getArticles(accessToken, nextPage);
        setArticles(current =>
          nextPage ? [...current, ...result.content] : result.content,
        );
        setPage(nextPage);
        setHasMore(!result.last);
      } catch (cause) {
        const message = messageOf(cause, 'Không thể tải cẩm nang.');
        setError(message);
        setLoadError(message);
      } finally {
        setLoading(false);
      }
    },
    [accessToken],
  );
  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    if (!initialArticleId) return;
    let active = true;
    getArticle(accessToken, initialArticleId)
      .then(article => {
        if (active) setSelected(article);
      })
      .catch(cause => {
        if (active) setNotice(messageOf(cause, 'Không thể mở bài viết.'));
      })
      .finally(() => onInitialArticleHandled?.());
    return () => {
      active = false;
    };
  }, [accessToken, initialArticleId, onInitialArticleHandled]);

  const loadComments = useCallback(
    async (articleId: number) => {
      setCommentsLoading(true);
      try {
        const result = await getArticleComments(accessToken, articleId);
        setComments(result.content);
        setCommentPage(0);
        setMoreComments(!result.last);
      } catch (cause) {
        setError(messageOf(cause, 'Không thể tải bình luận.'));
      } finally {
        setCommentsLoading(false);
      }
    },
    [accessToken],
  );

  useEffect(() => {
    if (!selectedId) return;
    setComments([]);
    setReplyTo(null);
    setEditingCommentId(null);
    loadComments(selectedId);
  }, [loadComments, selectedId]);

  // Android Back closes the open article before it leaves the tab.
  useEffect(() => {
    if (!selectedId) return;
    const subscription = BackHandler.addEventListener(
      'hardwareBackPress',
      () => {
        setSelected(null);
        setError(null);
        return true;
      },
    );
    return () => subscription.remove();
  }, [selectedId]);

  function patchArticle(articleId: number, patch: Partial<Article>) {
    setArticles(current =>
      current.map(item => (item.id === articleId ? { ...item, ...patch } : item)),
    );
    setSelected(current =>
      current?.id === articleId ? { ...current, ...patch } : current,
    );
  }

  function replaceArticle(updated: Article) {
    setArticles(current =>
      current.map(item => (item.id === updated.id ? updated : item)),
    );
    setSelected(current => (current?.id === updated.id ? updated : current));
  }

  /** Another user (or an admin) removed the article while it was open. */
  function handleGone(cause: unknown, articleId: number) {
    if (cause instanceof ApiError && cause.message === ARTICLE_GONE) {
      setArticles(current => current.filter(item => item.id !== articleId));
      setSelected(null);
      setNotice('Bài viết này đã bị xóa.');
      return true;
    }
    return false;
  }

  function openArticle(article: Article) {
    setSelected(article);
    setError(null);
    setNotice(null);
  }

  async function like(article: Article) {
    if (busyId !== null) return;
    setBusyId(article.id);
    setError(null);
    try {
      const result = await toggleArticleLike(accessToken, article.id);
      patchArticle(article.id, {
        likedByMe: result.likedByMe,
        likeCount: result.likeCount,
      });
    } catch (cause) {
      if (!handleGone(cause, article.id)) {
        setError(messageOf(cause, 'Không thể cập nhật lượt thích.'));
      }
    } finally {
      setBusyId(null);
    }
  }

  // ------------------------------------------------------------ article menu

  function openArticleMenu(article: Article) {
    const items: ActionSheetItem[] = [];
    if (article.canEdit) {
      items.push({ label: 'Sửa bài viết', onPress: () => startEdit(article) });
    }
    if (article.canPin) {
      items.push({
        label: article.pinned ? 'Bỏ ghim' : 'Ghim lên đầu',
        onPress: () => togglePin(article),
      });
    }
    if (article.canDelete) {
      items.push({
        label: 'Xóa bài viết',
        destructive: true,
        onPress: () => confirmDeleteArticle(article),
      });
    }
    if (article.canReport) {
      items.push({
        label: 'Báo cáo bài viết',
        onPress: () => setReportTarget({ type: 'article', id: article.id }),
      });
    }
    setMenu({ title: article.title, items });
  }

  function startCreate() {
    setCompose({ mode: 'create' });
    setDraftTitle('');
    setDraftContent('');
    setDraftTags('');
    setDraftImages([]);
    setError(null);
  }

  function startEdit(article: Article) {
    setSelected(null);
    setCompose({ mode: 'edit', article });
    setDraftTitle(article.title);
    setDraftContent(article.content);
    setDraftTags(article.tags ?? '');
    setDraftImages(articleImages(article));
    setError(null);
    scroller.current?.scrollTo({ y: 0, animated: true });
  }

  function closeCompose() {
    setCompose(null);
    setError(null);
  }

  async function togglePin(article: Article) {
    setBusyId(article.id);
    setError(null);
    try {
      await setArticlePinned(accessToken, article.id, !article.pinned);
      setNotice(article.pinned ? 'Đã bỏ ghim bài viết.' : 'Đã ghim bài viết.');
      await load();
      setSelected(current =>
        current?.id === article.id
          ? { ...current, pinned: !article.pinned }
          : current,
      );
    } catch (cause) {
      if (!handleGone(cause, article.id)) {
        setError(messageOf(cause, 'Không thể cập nhật ghim.'));
      }
    } finally {
      setBusyId(null);
    }
  }

  function confirmDeleteArticle(article: Article) {
    Alert.alert(
      'Xóa bài viết?',
      `Bài "${article.title}" và các bình luận sẽ không còn hiển thị.`,
      [
        { text: 'Hủy', style: 'cancel' },
        {
          text: 'Xóa',
          style: 'destructive',
          onPress: () => removeArticle(article),
        },
      ],
    );
  }

  async function removeArticle(article: Article) {
    setBusyId(article.id);
    setError(null);
    try {
      await deleteArticle(accessToken, article.id);
      setArticles(current => current.filter(item => item.id !== article.id));
      setSelected(current => (current?.id === article.id ? null : current));
      setNotice('Đã xóa bài viết.');
    } catch (cause) {
      setError(messageOf(cause, 'Không thể xóa bài viết.'));
    } finally {
      setBusyId(null);
    }
  }

  async function addImage() {
    if (uploading || draftImages.length >= MAX_ARTICLE_IMAGES) return;
    setError(null);
    try {
      const picked = await pickImageDocument();
      if (!picked) return;
      setUploading(true);
      const uploaded = await uploadArticleImage(accessToken, picked);
      setDraftImages(current =>
        current.length >= MAX_ARTICLE_IMAGES
          ? current
          : [...current, uploaded.url],
      );
    } catch (cause) {
      setError(
        cause instanceof ApiError || cause instanceof Error
          ? cause.message
          : 'Không thể tải ảnh lên.',
      );
    } finally {
      setUploading(false);
    }
  }

  function moveImageEarlier(index: number) {
    if (index <= 0) return;
    setDraftImages(current => {
      const next = [...current];
      [next[index - 1], next[index]] = [next[index], next[index - 1]];
      return next;
    });
  }

  async function publish() {
    if (!canPublish || saving || !compose) return;
    const title = draftTitle.trim();
    const content = draftContent.trim();
    if (!title || !content || title.length > 200 || content.length > 20000) {
      setError('Nhập tiêu đề (tối đa 200 ký tự) và nội dung bài viết.');
      return;
    }
    setSaving(true);
    setError(null);
    const body = {
      title,
      content,
      tags: draftTags.trim() || undefined,
      imageUrls: draftImages,
    };
    try {
      if (compose.mode === 'edit') {
        const updated = await updateArticle(
          accessToken,
          compose.article.id,
          body,
        );
        replaceArticle(updated);
        setNotice('Đã cập nhật bài viết.');
      } else {
        await createArticle(accessToken, body);
        setNotice('Đã đăng bài viết.');
        await load();
      }
      setCompose(null);
    } catch (cause) {
      if (compose.mode === 'edit' && handleGone(cause, compose.article.id)) {
        setCompose(null);
      } else {
        setError(messageOf(cause, 'Không thể lưu bài viết.'));
      }
    } finally {
      setSaving(false);
    }
  }

  // ------------------------------------------------------------ comments

  function startReply(comment: ArticleComment) {
    const name = comment.authorName?.trim() || 'Thành viên';
    setReplyTo({ parentId: comment.id, name });
    setCommentDraft(current =>
      current.startsWith(`@${name}`) ? current : `@${name} ${current}`,
    );
    commentInput.current?.focus();
  }

  async function sendComment() {
    const content = commentDraft.trim();
    if (!selected || !content || content.length > 2000 || saving) return;
    setSaving(true);
    setError(null);
    try {
      const created = await createArticleComment(
        accessToken,
        selected.id,
        content,
        replyTo?.parentId,
      );
      if (created.parentCommentId) {
        const rootId = created.parentCommentId;
        setComments(current =>
          patchComment(current, rootId, root => ({
            ...root,
            replies: [...(root.replies ?? []), created],
          })),
        );
      } else {
        setComments(current => [...current, { ...created, replies: [] }]);
      }
      patchArticle(selected.id, { commentCount: selected.commentCount + 1 });
      setCommentDraft('');
      setReplyTo(null);
    } catch (cause) {
      if (!handleGone(cause, selected.id)) {
        setError(messageOf(cause, 'Không thể gửi bình luận.'));
      }
    } finally {
      setSaving(false);
    }
  }

  async function loadMoreComments() {
    if (!selected || !moreComments || commentsLoading) return;
    setCommentsLoading(true);
    try {
      const nextPage = commentPage + 1;
      const result = await getArticleComments(
        accessToken,
        selected.id,
        nextPage,
      );
      setComments(current => [...current, ...result.content]);
      setCommentPage(nextPage);
      setMoreComments(!result.last);
    } catch (cause) {
      setError(messageOf(cause, 'Không thể tải thêm bình luận.'));
    } finally {
      setCommentsLoading(false);
    }
  }

  async function likeComment(comment: ArticleComment) {
    if (busyId !== null || comment.deleted) return;
    setBusyId(-comment.id);
    try {
      const result = await toggleArticleCommentLike(accessToken, comment.id);
      setComments(current =>
        patchComment(current, comment.id, item => ({
          ...item,
          likedByMe: result.likedByMe,
          likeCount: result.likeCount,
        })),
      );
    } catch (cause) {
      setError(messageOf(cause, 'Không thể cập nhật lượt thích.'));
    } finally {
      setBusyId(null);
    }
  }

  function openCommentMenu(comment: ArticleComment) {
    const items: ActionSheetItem[] = [];
    if (comment.canEdit) {
      items.push({
        label: 'Sửa bình luận',
        onPress: () => {
          setEditingCommentId(comment.id);
          setEditDraft(comment.content ?? '');
        },
      });
    }
    if (comment.canDelete) {
      items.push({
        label: 'Xóa bình luận',
        destructive: true,
        onPress: () => confirmDeleteComment(comment),
      });
    }
    if (comment.canReport) {
      items.push({
        label: 'Báo cáo bình luận',
        onPress: () =>
          setReportTarget({ type: 'articleComment', id: comment.id }),
      });
    }
    setMenu({
      title: `Bình luận của ${comment.authorName || 'thành viên'}`,
      items,
    });
  }

  async function saveCommentEdit(comment: ArticleComment) {
    const content = editDraft.trim();
    if (!content || content.length > 2000 || saving) return;
    setSaving(true);
    setError(null);
    try {
      const updated = await updateArticleComment(
        accessToken,
        comment.id,
        content,
      );
      setComments(current =>
        patchComment(current, comment.id, item => ({
          ...item,
          content: updated.content,
          editedAt: updated.editedAt,
        })),
      );
      setEditingCommentId(null);
    } catch (cause) {
      setError(messageOf(cause, 'Không thể sửa bình luận.'));
    } finally {
      setSaving(false);
    }
  }

  function confirmDeleteComment(comment: ArticleComment) {
    Alert.alert('Xóa bình luận?', 'Bình luận sẽ không còn hiển thị.', [
      { text: 'Hủy', style: 'cancel' },
      {
        text: 'Xóa',
        style: 'destructive',
        onPress: () => removeComment(comment),
      },
    ]);
  }

  async function removeComment(comment: ArticleComment) {
    if (!selected) return;
    setError(null);
    try {
      await deleteArticleComment(accessToken, comment.id);
      // Reload so a top-level comment with replies turns into a placeholder.
      await loadComments(selected.id);
      patchArticle(selected.id, {
        commentCount: Math.max(0, selected.commentCount - 1),
      });
    } catch (cause) {
      setError(messageOf(cause, 'Không thể xóa bình luận.'));
    }
  }

  // ------------------------------------------------------------ author card

  function bookFromCard(card: AuthorCard) {
    const article = author?.article ?? selected;
    setAuthor(null);
    const note = article
      ? `Tôi đọc bài "${article.title}" trên MediCare và muốn được bác sĩ tư vấn thêm.`
      : 'Tôi muốn được bác sĩ tư vấn.';
    onBookDoctor?.(card.userId, note, article?.id);
  }

  // ------------------------------------------------------------ render

  function renderComment(comment: ArticleComment, isReply = false) {
    const name = comment.deleted
      ? 'Bình luận đã bị xóa'
      : comment.authorName?.trim() || 'Thành viên';
    const editing = editingCommentId === comment.id;
    const liked = Boolean(comment.likedByMe);
    const authorId = comment.authorId;
    return (
      <View key={comment.id} style={isReply ? styles.reply : undefined}>
        <View style={styles.commentRow}>
          <AuthorAvatar
            name={comment.deleted ? '?' : name}
            colors={colors}
            size={isReply ? 28 : 32}
            onPress={
              !comment.deleted && authorId
                ? () =>
                    setAuthor({
                      userId: authorId,
                      name,
                      article: selected ?? undefined,
                    })
                : undefined
            }
          />
          <View style={styles.commentBody}>
            {editing ? (
              <View style={styles.editBox}>
                <TextInput
                  accessibilityLabel="Sửa nội dung bình luận"
                  value={editDraft}
                  onChangeText={setEditDraft}
                  multiline
                  maxLength={2000}
                  autoFocus
                  style={[
                    styles.commentInput,
                    {
                      color: colors.text,
                      backgroundColor: colors.surfaceMuted,
                    },
                  ]}
                />
                <View style={styles.inlineActions}>
                  <TextButton
                    label="Hủy"
                    a11y="Hủy sửa bình luận"
                    color={colors.textSecondary}
                    onPress={() => setEditingCommentId(null)}
                  />
                  <TextButton
                    label={saving ? 'Đang lưu…' : 'Lưu'}
                    a11y="Lưu bình luận đã sửa"
                    color={colors.primary}
                    disabled={saving || !editDraft.trim()}
                    onPress={() => saveCommentEdit(comment)}
                  />
                </View>
              </View>
            ) : (
              <View
                style={[
                  styles.commentBubble,
                  { backgroundColor: colors.surfaceMuted },
                ]}
              >
                <Text
                  numberOfLines={1}
                  style={[
                    styles.commentAuthor,
                    {
                      color: comment.deleted ? colors.textMuted : colors.text,
                    },
                  ]}
                >
                  {name}
                </Text>
                {!comment.deleted ? (
                  <Text style={[styles.commentText, { color: colors.text }]}>
                    {comment.content}
                  </Text>
                ) : null}
              </View>
            )}
            {!comment.deleted && !editing ? (
              <View style={styles.commentMeta}>
                <Text style={[styles.commentTime, { color: colors.textMuted }]}>
                  {timeLabel(comment.createdAt)}
                  {comment.editedAt ? ' · Đã chỉnh sửa' : ''}
                </Text>
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel={`${
                    liked ? 'Bỏ thích' : 'Thích'
                  } bình luận của ${name}`}
                  accessibilityState={{ selected: liked }}
                  onPress={() => likeComment(comment)}
                  style={styles.metaAction}
                >
                  <Glyph
                    name={liked ? 'heart' : 'heartOutline'}
                    color={liked ? colors.primary : colors.textSecondary}
                    size={16}
                  />
                  {comment.likeCount ? (
                    <Text
                      style={[
                        styles.metaText,
                        {
                          color: liked ? colors.primary : colors.textSecondary,
                        },
                      ]}
                    >
                      {comment.likeCount}
                    </Text>
                  ) : null}
                </Pressable>
                <TextButton
                  label="Trả lời"
                  a11y={`Trả lời bình luận của ${name}`}
                  color={colors.textSecondary}
                  onPress={() => startReply(comment)}
                />
                {comment.canEdit || comment.canDelete || comment.canReport ? (
                  <Pressable
                    accessibilityRole="button"
                    accessibilityLabel={`Tùy chọn bình luận của ${name}`}
                    onPress={() => openCommentMenu(comment)}
                    style={styles.metaAction}
                  >
                    <Glyph name="more" color={colors.textSecondary} size={18} />
                  </Pressable>
                ) : null}
              </View>
            ) : null}
          </View>
        </View>
        {comment.replies?.map(child => renderComment(child, true))}
      </View>
    );
  }

  const composeOpen = compose !== null && canPublish;
  const publishDisabled =
    saving || uploading || !draftTitle.trim() || !draftContent.trim();

  return (
    <View style={styles.flex}>
      <ScrollView
        ref={scroller}
        keyboardShouldPersistTaps="handled"
        style={{ backgroundColor: colors.background }}
        contentContainerStyle={styles.content}
      >
        {notice ? (
          <Text
            accessibilityLiveRegion="polite"
            style={[styles.notice, { color: colors.success }]}
          >
            {notice}
          </Text>
        ) : null}
        {selected ? (
          <>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Quay lại cẩm nang"
              onPress={() => {
                setSelected(null);
                setError(null);
              }}
              style={({ pressed }) => [
                styles.backRow,
                pressed && styles.pressed,
              ]}
            >
              <Glyph name="arrowLeft" color={colors.primary} size={20} />
              <Text style={[styles.backText, { color: colors.primary }]}>
                Cẩm nang
              </Text>
            </Pressable>
            <ArticlePost
              article={selected}
              colors={colors}
              expanded
              likeBusy={busyId === selected.id}
              onLike={() => like(selected)}
              onComment={() => commentInput.current?.focus()}
              onMenu={() => openArticleMenu(selected)}
              onAuthor={() => {
                if (selected.authorId) {
                  setAuthor({
                    userId: selected.authorId,
                    name: selected.authorName,
                    article: selected,
                  });
                }
              }}
              onOpenImage={index =>
                setViewer({ images: articleImages(selected), index })
              }
            />
            <View style={[styles.commentsPanel, cardSurface(colors)]}>
              <Text
                accessibilityRole="header"
                style={[styles.section, { color: colors.text }]}
              >
                Bình luận
                {selected.commentCount ? ` (${selected.commentCount})` : ''}
              </Text>
              {commentsLoading && !comments.length ? (
                <ActivityIndicator color={colors.primary} />
              ) : null}
              {!commentsLoading && !comments.length && !error ? (
                <Text style={[styles.meta, { color: colors.textSecondary }]}>
                  Chưa có bình luận. Hãy là người đầu tiên chia sẻ thêm.
                </Text>
              ) : null}
              {comments.map(comment => renderComment(comment))}
              {moreComments ? (
                <TextButton
                  label="Xem thêm bình luận"
                  a11y="Tải thêm bình luận"
                  color={colors.primary}
                  disabled={commentsLoading}
                  onPress={loadMoreComments}
                />
              ) : null}
              {replyTo ? (
                <View
                  style={[
                    styles.replyBanner,
                    { backgroundColor: colors.primarySoft },
                  ]}
                >
                  <Text
                    numberOfLines={1}
                    style={[
                      styles.meta,
                      styles.flexShrink,
                      { color: colors.primary },
                    ]}
                  >
                    Đang trả lời {replyTo.name}
                  </Text>
                  <TextButton
                    label="Hủy"
                    a11y="Hủy trả lời"
                    color={colors.primary}
                    onPress={() => {
                      setReplyTo(null);
                      setCommentDraft('');
                    }}
                  />
                </View>
              ) : null}
              <View style={styles.composerRow}>
                <TextInput
                  ref={commentInput}
                  accessibilityLabel="Nội dung bình luận cẩm nang"
                  placeholder={
                    replyTo ? 'Viết câu trả lời…' : 'Viết bình luận…'
                  }
                  placeholderTextColor={colors.textMuted}
                  value={commentDraft}
                  onChangeText={setCommentDraft}
                  multiline
                  maxLength={2000}
                  style={[
                    styles.commentInput,
                    styles.flex,
                    {
                      color: colors.text,
                      backgroundColor: colors.surfaceMuted,
                    },
                  ]}
                />
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel="Gửi bình luận cẩm nang"
                  accessibilityState={{
                    disabled: saving || !commentDraft.trim(),
                  }}
                  disabled={saving || !commentDraft.trim()}
                  onPress={sendComment}
                  style={[
                    styles.sendButton,
                    { backgroundColor: colors.primary },
                    (saving || !commentDraft.trim()) && styles.disabled,
                  ]}
                >
                  {saving ? (
                    <ActivityIndicator color={colors.onPrimary} size="small" />
                  ) : (
                    <Glyph
                      name="arrowRight"
                      color={colors.onPrimary}
                      size={20}
                    />
                  )}
                </Pressable>
              </View>
            </View>
          </>
        ) : (
          <>
            <View style={styles.header}>
              <Text
                accessibilityRole="header"
                style={[styles.title, { color: colors.text }]}
              >
                Cẩm nang sức khỏe
              </Text>
              <Text style={[styles.meta, { color: colors.textSecondary }]}>
                Bài viết từ bác sĩ và đội ngũ MediCare
              </Text>
            </View>
            {canPublish ? (
              <View style={[styles.composeCard, cardSurface(colors)]}>
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel={
                    composeOpen ? 'Đóng form bài viết' : 'Viết bài cẩm nang'
                  }
                  accessibilityState={{ expanded: composeOpen }}
                  onPress={() => (composeOpen ? closeCompose() : startCreate())}
                  style={styles.composeTrigger}
                >
                  <View
                    style={[
                      styles.composeIcon,
                      { backgroundColor: colors.primarySoft },
                    ]}
                  >
                    <Glyph
                      name={composeOpen ? 'check' : 'plus'}
                      color={colors.primary}
                      size={20}
                    />
                  </View>
                  <View
                    style={[
                      styles.composePrompt,
                      { backgroundColor: colors.surfaceMuted },
                    ]}
                  >
                    <Text
                      numberOfLines={2}
                      style={[styles.meta, { color: colors.textSecondary }]}
                    >
                      {compose?.mode === 'edit'
                        ? 'Đang sửa bài viết · bấm để đóng'
                        : composeOpen
                        ? 'Đóng khung soạn bài'
                        : 'Chia sẻ kiến thức sức khỏe…'}
                    </Text>
                  </View>
                </Pressable>
                {composeOpen ? (
                  <View style={styles.composeForm}>
                    <TextInput
                      accessibilityLabel="Tiêu đề bài cẩm nang"
                      placeholder="Tiêu đề"
                      placeholderTextColor={colors.textMuted}
                      value={draftTitle}
                      onChangeText={setDraftTitle}
                      maxLength={200}
                      style={[styles.input, inputColors(colors)]}
                    />
                    <TextInput
                      accessibilityLabel="Nội dung bài cẩm nang"
                      placeholder="Nội dung"
                      placeholderTextColor={colors.textMuted}
                      value={draftContent}
                      onChangeText={setDraftContent}
                      multiline
                      maxLength={20000}
                      style={[
                        styles.input,
                        styles.articleInput,
                        inputColors(colors),
                      ]}
                    />
                    <TextInput
                      accessibilityLabel="Thẻ bài cẩm nang"
                      placeholder="Thẻ, cách nhau bằng dấu phẩy (không bắt buộc)"
                      placeholderTextColor={colors.textMuted}
                      value={draftTags}
                      onChangeText={setDraftTags}
                      maxLength={500}
                      style={[styles.input, inputColors(colors)]}
                    />
                    <Text style={[styles.meta, { color: colors.textSecondary }]}>
                      Ảnh ({draftImages.length}/{MAX_ARTICLE_IMAGES}) · ảnh đầu
                      tiên là ảnh bìa
                    </Text>
                    {draftImages.length ? (
                      <ScrollView
                        horizontal
                        showsHorizontalScrollIndicator={false}
                        contentContainerStyle={styles.thumbRow}
                      >
                        {draftImages.map((url, index) => (
                          <DraftImage
                            key={`${url}-${index}`}
                            url={url}
                            index={index}
                            colors={colors}
                            onMoveEarlier={() => moveImageEarlier(index)}
                            onRemove={() =>
                              setDraftImages(current =>
                                current.filter((_, i) => i !== index),
                              )
                            }
                          />
                        ))}
                      </ScrollView>
                    ) : null}
                    <View style={styles.formActions}>
                      <Button
                        label={uploading ? 'Đang tải ảnh…' : 'Thêm ảnh'}
                        a11y="Thêm ảnh cho bài cẩm nang"
                        colors={colors}
                        disabled={
                          uploading || draftImages.length >= MAX_ARTICLE_IMAGES
                        }
                        onPress={addImage}
                      />
                      <Pressable
                        accessibilityRole="button"
                        accessibilityLabel={
                          compose?.mode === 'edit'
                            ? 'Lưu bài cẩm nang'
                            : 'Đăng bài cẩm nang'
                        }
                        accessibilityState={{ disabled: publishDisabled }}
                        disabled={publishDisabled}
                        onPress={publish}
                        style={[
                          styles.primaryButton,
                          { backgroundColor: colors.primary },
                          publishDisabled && styles.disabled,
                        ]}
                      >
                        <Text
                          style={[
                            styles.primaryButtonText,
                            { color: colors.onPrimary },
                          ]}
                        >
                          {saving
                            ? 'Đang lưu…'
                            : compose?.mode === 'edit'
                            ? 'Lưu thay đổi'
                            : 'Đăng bài'}
                        </Text>
                      </Pressable>
                    </View>
                  </View>
                ) : null}
              </View>
            ) : null}
            {loading && !articles.length ? (
              <View style={styles.loadingState}>
                <ActivityIndicator color={colors.primary} />
                <Text style={[styles.meta, { color: colors.textSecondary }]}>
                  Đang tải bài viết…
                </Text>
              </View>
            ) : null}
            {!loading && !error && !articles.length ? (
              <View style={[styles.empty, cardSurface(colors)]}>
                <View
                  style={[
                    styles.emptyIcon,
                    { backgroundColor: colors.primarySoft },
                  ]}
                >
                  <Glyph name="book" color={colors.primary} size={26} />
                </View>
                <Text style={[styles.section, { color: colors.text }]}>
                  Chưa có bài viết
                </Text>
                <Text
                  style={[
                    styles.emptyDescription,
                    { color: colors.textSecondary },
                  ]}
                >
                  Khi có bài mới, nội dung sẽ xuất hiện ở đây.
                </Text>
                <Button
                  label="Khám phá hội nhóm"
                  colors={colors}
                  align="center"
                  onPress={onExploreGroups}
                />
              </View>
            ) : null}
            {articles.map(article => (
              <ArticlePost
                key={article.id}
                article={article}
                colors={colors}
                likeBusy={busyId === article.id}
                onOpen={() => openArticle(article)}
                onLike={() => like(article)}
                onComment={() => openArticle(article)}
                onMenu={() => openArticleMenu(article)}
                onAuthor={() => {
                  if (article.authorId) {
                    setAuthor({
                      userId: article.authorId,
                      name: article.authorName,
                      article,
                    });
                  }
                }}
                onOpenImage={index =>
                  setViewer({ images: articleImages(article), index })
                }
              />
            ))}
            {hasMore ? (
              <Button
                label="Tải thêm bài viết"
                colors={colors}
                align="center"
                disabled={loading}
                onPress={() => load(page + 1)}
              />
            ) : null}
          </>
        )}
        {error ? (
          <View style={styles.errorState}>
            <Text
              accessibilityRole="alert"
              style={[styles.meta, { color: colors.error }]}
            >
              {error}
            </Text>
            {!selected && loadError ? (
              <Button
                label="Thử tải lại cẩm nang"
                colors={colors}
                disabled={loading}
                onPress={() => load()}
              />
            ) : null}
          </View>
        ) : null}
      </ScrollView>
      {menu ? (
        <ActionSheet
          colors={colors}
          title={menu.title}
          items={menu.items}
          onClose={() => setMenu(null)}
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
      {viewer ? (
        <ImageViewerModal
          images={viewer.images}
          startIndex={viewer.index}
          onClose={() => setViewer(null)}
        />
      ) : null}
      {author ? (
        <AuthorCardSheet
          accessToken={accessToken}
          colors={colors}
          userId={author.userId}
          fallbackName={author.name}
          booking={booking}
          onClose={() => setAuthor(null)}
          onBook={onBookDoctor ? bookFromCard : undefined}
          onOpenProfile={
            onOpenDoctorProfile
              ? card => {
                  const articleId = author.article?.id ?? selected?.id;
                  setAuthor(null);
                  onOpenDoctorProfile(card.userId, articleId);
                }
              : undefined
          }
          onOpenGroup={
            onOpenGroup
              ? groupId => {
                  setAuthor(null);
                  onOpenGroup(groupId);
                }
              : undefined
          }
        />
      ) : null}
    </View>
  );
}

/** Replaces (or removes, when patch returns null) one comment anywhere in the thread tree. */
export function patchComment(
  list: ArticleComment[],
  commentId: number,
  patch: (comment: ArticleComment) => ArticleComment | null,
): ArticleComment[] {
  return list.flatMap(comment => {
    if (comment.id === commentId) {
      const next = patch(comment);
      return next ? [next] : [];
    }
    if (comment.replies?.length) {
      return [
        { ...comment, replies: patchComment(comment.replies, commentId, patch) },
      ];
    }
    return [comment];
  });
}

function DraftImage({
  url,
  index,
  colors,
  onMoveEarlier,
  onRemove,
}: {
  url: string;
  index: number;
  colors: MediCareColors;
  onMoveEarlier: () => void;
  onRemove: () => void;
}) {
  const uri = articleImageSource(url);
  return (
    <View style={styles.thumbCell}>
      <View style={[styles.thumb, { backgroundColor: colors.surfaceMuted }]}>
        {uri ? (
          <Image
            source={{ uri }}
            resizeMode="cover"
            style={StyleSheet.absoluteFill}
            accessibilityLabel={`Ảnh ${index + 1}`}
            accessibilityIgnoresInvertColors
          />
        ) : null}
      </View>
      <View style={styles.thumbActions}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Đưa ảnh ${index + 1} lên trước`}
          accessibilityState={{ disabled: index === 0 }}
          disabled={index === 0}
          onPress={onMoveEarlier}
          style={[styles.thumbButton, index === 0 && styles.disabled]}
        >
          <Glyph name="arrowLeft" color={colors.textSecondary} size={18} />
        </Pressable>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Gỡ ảnh ${index + 1}`}
          onPress={onRemove}
          style={styles.thumbButton}
        >
          <Text style={[styles.removeText, { color: colors.error }]}>✕</Text>
        </Pressable>
      </View>
    </View>
  );
}

/**
 * One article laid out like a social feed post: author row with a menu,
 * title and text, image grid, tags, a counts line, then Thích / Bình luận.
 */
function ArticlePost({
  article,
  colors,
  expanded = false,
  likeBusy,
  onOpen,
  onLike,
  onComment,
  onMenu,
  onAuthor,
  onOpenImage,
}: {
  article: Article;
  colors: MediCareColors;
  expanded?: boolean;
  likeBusy: boolean;
  onOpen?: () => void;
  onLike: () => void;
  onComment: () => void;
  onMenu: () => void;
  onAuthor: () => void;
  onOpenImage: (index: number) => void;
}) {
  const author = article.authorName?.trim() || 'MediCare';
  const byline = [
    roleLabel(article),
    timeLabel(article.createdAt),
    article.editedAt ? 'Đã chỉnh sửa' : '',
  ]
    .filter(Boolean)
    .join(' · ');
  const tags = tagsOf(article.tags);
  const clamped = !expanded && article.content.length > 180;
  const liked = article.likedByMe;
  const likeTone = liked ? colors.primary : colors.textSecondary;
  const hasMenu = Boolean(
    article.canEdit || article.canDelete || article.canPin || article.canReport,
  );
  const images = articleImages(article);

  const text = (
    <>
      <Text
        style={[
          expanded ? styles.detailTitle : styles.postTitle,
          { color: colors.text },
        ]}
      >
        {article.title}
      </Text>
      <Text
        numberOfLines={expanded ? undefined : 4}
        style={[styles.postText, { color: colors.text }]}
      >
        {article.content}
      </Text>
      {clamped ? (
        <Text style={[styles.linkText, { color: colors.textSecondary }]}>
          Xem thêm
        </Text>
      ) : null}
    </>
  );

  return (
    <View style={[styles.post, cardSurface(colors)]}>
      {article.pinned ? (
        <View style={[styles.pinBar, { backgroundColor: colors.primarySoft }]}>
          <Glyph name="flag" color={colors.primary} size={14} />
          <Text style={[styles.pinText, { color: colors.primary }]}>
            Đã ghim
          </Text>
        </View>
      ) : null}
      <View style={styles.postHeader}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Xem thông tin ${author}`}
          disabled={!article.authorId}
          onPress={onAuthor}
          style={styles.authorPress}
        >
          <AuthorAvatar name={author} colors={colors} size={40} />
          <View style={styles.flexShrink}>
            <View style={styles.authorLine}>
              <Text
                numberOfLines={1}
                style={[styles.authorName, { color: colors.text }]}
              >
                {author}
              </Text>
              {article.authorRole === 'DOCTOR' ? (
                <Glyph name="shield" color={colors.primary} size={16} />
              ) : null}
            </View>
            <Text
              numberOfLines={2}
              style={[styles.byline, { color: colors.textMuted }]}
            >
              {byline}
            </Text>
          </View>
        </Pressable>
        {hasMenu ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={`Tùy chọn bài ${article.title}`}
            onPress={onMenu}
            style={styles.menuButton}
          >
            <Glyph name="more" color={colors.textSecondary} size={22} />
          </Pressable>
        ) : null}
      </View>
      {onOpen ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Đọc bài ${article.title}`}
          accessibilityHint="Mở nội dung đầy đủ và phần bình luận."
          onPress={onOpen}
          style={({ pressed }) => [styles.postBody, pressed && styles.pressed]}
        >
          {text}
        </Pressable>
      ) : (
        <View style={styles.postBody}>{text}</View>
      )}
      <ArticleImageGrid
        images={images}
        colors={colors}
        title={article.title}
        onOpen={onOpenImage}
      />
      {tags.length ? (
        <View style={styles.tagList}>
          {tags.map(tag => (
            <Text
              key={tag}
              numberOfLines={1}
              style={[
                styles.tag,
                { backgroundColor: colors.primarySoft, color: colors.primary },
              ]}
            >
              #{tag}
            </Text>
          ))}
        </View>
      ) : null}
      {article.likeCount || article.commentCount ? (
        <View style={styles.statsRow}>
          {article.likeCount ? (
            <View style={styles.likeStat}>
              <View
                style={[styles.likeBadge, { backgroundColor: colors.primary }]}
              >
                <Glyph name="heart" color={colors.onPrimary} size={11} />
              </View>
              <Text style={[styles.byline, { color: colors.textSecondary }]}>
                {article.likeCount}
              </Text>
            </View>
          ) : (
            <View />
          )}
          {article.commentCount ? (
            <Text style={[styles.byline, { color: colors.textSecondary }]}>
              {article.commentCount} bình luận
            </Text>
          ) : null}
        </View>
      ) : null}
      <View style={[styles.actionRow, { borderTopColor: colors.border }]}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`${liked ? 'Bỏ thích' : 'Thích'} bài ${
            article.title
          }`}
          accessibilityState={{ selected: liked, disabled: likeBusy }}
          disabled={likeBusy}
          onPress={onLike}
          style={({ pressed }) => [
            styles.action,
            (pressed || likeBusy) && styles.pressed,
          ]}
        >
          <Glyph
            name={liked ? 'heart' : 'heartOutline'}
            color={likeTone}
            size={20}
          />
          <Text style={[styles.actionText, { color: likeTone }]}>Thích</Text>
        </Pressable>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Bình luận bài ${article.title}`}
          onPress={onComment}
          style={({ pressed }) => [styles.action, pressed && styles.pressed]}
        >
          <Glyph name="messages" color={colors.textSecondary} size={19} />
          <Text style={[styles.actionText, { color: colors.textSecondary }]}>
            Bình luận
          </Text>
        </Pressable>
      </View>
    </View>
  );
}

function AuthorAvatar({
  name,
  colors,
  size,
  onPress,
}: {
  name: string;
  colors: MediCareColors;
  size: number;
  onPress?: () => void;
}) {
  const avatar = (
    <View
      style={[
        styles.avatar,
        { width: size, height: size, backgroundColor: colors.primarySoft },
      ]}
    >
      <Text
        maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
        style={[styles.avatarText, { color: colors.primary }]}
      >
        {name.charAt(0).toLocaleUpperCase('vi-VN')}
      </Text>
    </View>
  );
  if (!onPress) return avatar;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`Xem thông tin ${name}`}
      onPress={onPress}
      hitSlop={10}
    >
      {avatar}
    </Pressable>
  );
}

function TextButton({
  label,
  a11y,
  color,
  onPress,
  disabled = false,
}: {
  label: string;
  a11y: string;
  color: string;
  onPress: () => void;
  disabled?: boolean;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={a11y}
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      style={[styles.textButton, disabled && styles.disabled]}
    >
      <Text style={[styles.textButtonText, { color }]}>{label}</Text>
    </Pressable>
  );
}

function Button({
  label,
  a11y,
  colors,
  onPress,
  disabled = false,
  align = 'start',
}: {
  label: string;
  a11y?: string;
  colors: MediCareColors;
  onPress: () => void;
  disabled?: boolean;
  align?: 'start' | 'center';
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={a11y ?? label}
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      style={[
        styles.button,
        align === 'center' && styles.buttonCentered,
        { borderColor: colors.primary },
        disabled && styles.disabled,
      ]}
    >
      <Text style={[styles.buttonText, { color: colors.primary }]}>
        {label}
      </Text>
    </Pressable>
  );
}

function inputColors(colors: MediCareColors) {
  return {
    color: colors.text,
    borderColor: colors.border,
    backgroundColor: colors.surface,
  };
}
function roleLabel(article: Article) {
  if (article.authorRole === 'ADMIN') return 'Quản trị viên';
  if (article.authorRole === 'DOCTOR') {
    return article.authorSpecialty?.trim() || 'Bác sĩ';
  }
  return article.authorSpecialty?.trim() || '';
}
function tagsOf(value?: string) {
  const tags = (value || '')
    .split(',')
    .map(tag => tag.trim().replace(/^#+/, ''))
    .filter(Boolean);
  return [...new Set(tags)].slice(0, 4);
}
function timeLabel(value?: string) {
  const relative = formatRelativeTime(value);
  if (relative) return relative;
  if (!value) return '';
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? '' : formatDisplayDate(date);
}
function messageOf(cause: unknown, fallback: string) {
  return cause instanceof ApiError ? cause.message : fallback;
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  flexShrink: { flexShrink: 1, minWidth: 0 },
  content: {
    flexGrow: 1,
    padding: spacing.md,
    paddingBottom: spacing.xl,
    gap: spacing.md,
  },
  header: { gap: spacing.xxs, paddingHorizontal: spacing.xxs },
  title: typography.title,
  section: typography.section,
  meta: { ...typography.bodySmall, flexShrink: 1 },
  notice: typography.label,
  pressed: { opacity: 0.7 },
  disabled: { opacity: 0.5 },
  backRow: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
    alignSelf: 'flex-start',
    paddingRight: spacing.sm,
  },
  backText: typography.label,
  composeCard: { padding: spacing.sm, gap: spacing.sm },
  composeTrigger: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  composeIcon: {
    width: 40,
    height: 40,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  composePrompt: {
    flex: 1,
    minHeight: 44,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
    justifyContent: 'center',
  },
  composeForm: { gap: spacing.sm },
  formActions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
  thumbRow: { gap: spacing.sm },
  thumbCell: { width: 96, gap: spacing.xxs },
  thumb: {
    width: 96,
    height: 96,
    borderRadius: radius.sm,
    overflow: 'hidden',
  },
  thumbActions: { flexDirection: 'row' },
  thumbButton: {
    width: 48,
    height: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  removeText: typography.title,
  post: { overflow: 'hidden' },
  pinBar: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xxs,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xxs,
  },
  pinText: { ...typography.label, fontSize: 12, lineHeight: 16 },
  postHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
    paddingLeft: spacing.md,
    paddingRight: spacing.xxs,
    paddingTop: spacing.sm,
  },
  authorPress: {
    flex: 1,
    minWidth: 0,
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  menuButton: {
    width: 48,
    height: 48,
    alignItems: 'center',
    justifyContent: 'center',
  },
  authorLine: { flexDirection: 'row', alignItems: 'center', gap: spacing.xxs },
  authorName: { ...typography.label, fontSize: 15, flexShrink: 1 },
  byline: { ...typography.bodySmall, fontSize: 13, lineHeight: 18 },
  avatar: {
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  avatarText: typography.label,
  postBody: {
    gap: spacing.xxs,
    paddingHorizontal: spacing.md,
    paddingTop: spacing.xs,
  },
  postTitle: { ...typography.section, flexShrink: 1 },
  detailTitle: { ...typography.headline, flexShrink: 1 },
  postText: { ...typography.body, flexShrink: 1 },
  linkText: typography.label,
  tagList: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.xs,
    paddingHorizontal: spacing.md,
    paddingTop: spacing.sm,
  },
  tag: {
    ...typography.bodySmall,
    fontSize: 12,
    lineHeight: 16,
    borderRadius: radius.pill,
    overflow: 'hidden',
    paddingHorizontal: spacing.sm,
    paddingVertical: 4,
    flexShrink: 1,
    maxWidth: '100%',
  },
  statsRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    gap: spacing.sm,
    paddingHorizontal: spacing.md,
    paddingTop: spacing.sm,
  },
  likeStat: { flexDirection: 'row', alignItems: 'center', gap: spacing.xxs },
  likeBadge: {
    width: 18,
    height: 18,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  actionRow: {
    flexDirection: 'row',
    borderTopWidth: 1,
    marginTop: spacing.sm,
    marginHorizontal: spacing.md,
  },
  action: {
    flex: 1,
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
  },
  actionText: typography.label,
  commentsPanel: { padding: spacing.md, gap: spacing.sm },
  commentRow: { flexDirection: 'row', gap: spacing.xs },
  reply: { marginLeft: 40, marginTop: spacing.xs },
  commentBody: { flex: 1, minWidth: 0 },
  commentBubble: {
    alignSelf: 'flex-start',
    maxWidth: '100%',
    borderRadius: radius.lg,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
  },
  commentAuthor: { ...typography.label, fontSize: 13, lineHeight: 18 },
  commentText: { ...typography.bodySmall, fontSize: 15, lineHeight: 21 },
  commentMeta: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    columnGap: spacing.xxs,
  },
  commentTime: {
    ...typography.bodySmall,
    fontSize: 12,
    lineHeight: 16,
    paddingHorizontal: spacing.sm,
  },
  metaAction: {
    minWidth: 48,
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 4,
  },
  metaText: { ...typography.label, fontSize: 12, lineHeight: 16 },
  editBox: { gap: spacing.xxs },
  inlineActions: { flexDirection: 'row', justifyContent: 'flex-end' },
  textButton: {
    minHeight: 48,
    minWidth: 48,
    paddingHorizontal: spacing.xs,
    alignItems: 'center',
    justifyContent: 'center',
  },
  textButtonText: { ...typography.label, fontSize: 13, lineHeight: 18 },
  replyBanner: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.xs,
    borderRadius: radius.md,
    paddingLeft: spacing.sm,
  },
  composerRow: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    gap: spacing.xs,
    paddingTop: spacing.xs,
  },
  commentInput: {
    ...typography.body,
    minHeight: 48,
    maxHeight: 140,
    borderRadius: radius.lg,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
    textAlignVertical: 'center',
  },
  sendButton: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  button: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.md,
    justifyContent: 'center',
    alignSelf: 'flex-start',
  },
  buttonCentered: { alignSelf: 'center' },
  buttonText: typography.label,
  primaryButton: {
    minHeight: 48,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.lg,
    alignItems: 'center',
    justifyContent: 'center',
  },
  primaryButtonText: typography.label,
  input: {
    ...typography.body,
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    textAlignVertical: 'top',
  },
  articleInput: { minHeight: 160 },
  loadingState: {
    alignItems: 'center',
    gap: spacing.xs,
    paddingVertical: spacing.md,
  },
  empty: {
    alignItems: 'center',
    gap: spacing.sm,
    padding: spacing.md,
  },
  emptyIcon: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  emptyDescription: {
    ...typography.bodySmall,
    maxWidth: 280,
    textAlign: 'center',
  },
  errorState: { gap: spacing.xs },
});
