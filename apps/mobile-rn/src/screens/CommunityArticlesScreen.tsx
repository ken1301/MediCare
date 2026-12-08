import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import {
  createArticle,
  createArticleComment,
  getArticleComments,
  getArticles,
  toggleArticleLike,
  type Article,
  type ArticleComment,
} from '../api/articles';
import type { UserRole } from '../api/auth';
import { ApiError } from '../api/http';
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

export function CommunityArticlesScreen({
  accessToken,
  colors,
  role,
  onExploreGroups,
}: {
  accessToken: string;
  colors: MediCareColors;
  role: UserRole;
  onExploreGroups: () => void;
}) {
  const [articles, setArticles] = useState<Article[]>([]);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [selected, setSelected] = useState<Article | null>(null);
  const [comments, setComments] = useState<ArticleComment[]>([]);
  const [commentPage, setCommentPage] = useState(0);
  const [moreComments, setMoreComments] = useState(false);
  const [commentsLoading, setCommentsLoading] = useState(false);
  const [commentDraft, setCommentDraft] = useState('');
  const [compose, setCompose] = useState(false);
  const [draftTitle, setDraftTitle] = useState('');
  const [draftContent, setDraftContent] = useState('');
  const [draftTags, setDraftTags] = useState('');
  const [saving, setSaving] = useState(false);
  const commentInput = useRef<React.ElementRef<typeof TextInput> | null>(null);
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
    if (!selectedId) return;
    let active = true;
    setCommentsLoading(true);
    setComments([]);
    setCommentPage(0);
    getArticleComments(accessToken, selectedId)
      .then(result => {
        if (active) {
          setComments(result.content);
          setMoreComments(!result.last);
        }
      })
      .catch(cause => {
        if (active) setError(messageOf(cause, 'Không thể tải bình luận.'));
      })
      .finally(() => {
        if (active) setCommentsLoading(false);
      });
    return () => {
      active = false;
    };
  }, [accessToken, selectedId]);

  async function like(article: Article) {
    if (busyId !== null) return;
    setBusyId(article.id);
    setError(null);
    try {
      const result = await toggleArticleLike(accessToken, article.id);
      setArticles(current =>
        current.map(item =>
          item.id === article.id
            ? {
                ...item,
                likedByMe: result.likedByMe,
                likeCount: result.likeCount,
              }
            : item,
        ),
      );
      setSelected(current =>
        current?.id === article.id
          ? {
              ...current,
              likedByMe: result.likedByMe,
              likeCount: result.likeCount,
            }
          : current,
      );
    } catch (cause) {
      setError(messageOf(cause, 'Không thể cập nhật lượt thích.'));
    } finally {
      setBusyId(null);
    }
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
      );
      setComments(current => [...current, created]);
      setArticles(current =>
        current.map(item =>
          item.id === selected.id
            ? { ...item, commentCount: item.commentCount + 1 }
            : item,
        ),
      );
      setSelected(current =>
        current?.id === selected.id
          ? { ...current, commentCount: current.commentCount + 1 }
          : current,
      );
      setCommentDraft('');
    } catch (cause) {
      setError(messageOf(cause, 'Không thể gửi bình luận.'));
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

  async function publish() {
    if (!canPublish || saving) return;
    const title = draftTitle.trim();
    const content = draftContent.trim();
    if (!title || !content || title.length > 200 || content.length > 20000) {
      setError('Nhập tiêu đề (tối đa 200 ký tự) và nội dung bài viết.');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await createArticle(accessToken, {
        title,
        content,
        tags: draftTags.trim() || undefined,
      });
      setCompose(false);
      setDraftTitle('');
      setDraftContent('');
      setDraftTags('');
      await load();
    } catch (cause) {
      setError(messageOf(cause, 'Không thể đăng bài viết.'));
    } finally {
      setSaving(false);
    }
  }

  function openArticle(article: Article) {
    setSelected(article);
    setError(null);
  }

  return (
    <ScrollView
      keyboardShouldPersistTaps="handled"
      style={{ backgroundColor: colors.background }}
      contentContainerStyle={styles.content}
    >
      {selected ? (
        <>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Quay lại cẩm nang"
            onPress={() => {
              setSelected(null);
              setError(null);
            }}
            style={({ pressed }) => [styles.backRow, pressed && styles.pressed]}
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
            {comments.map(comment => {
              const name = comment.authorName?.trim() || 'Thành viên';
              return (
                <View key={comment.id} style={styles.commentRow}>
                  <Avatar name={name} colors={colors} size={32} />
                  <View style={styles.commentBody}>
                    <View
                      style={[
                        styles.commentBubble,
                        { backgroundColor: colors.surfaceMuted },
                      ]}
                    >
                      <Text
                        numberOfLines={1}
                        style={[styles.commentAuthor, { color: colors.text }]}
                      >
                        {name}
                      </Text>
                      <Text
                        style={[styles.commentText, { color: colors.text }]}
                      >
                        {comment.content}
                      </Text>
                    </View>
                    <Text
                      style={[styles.commentTime, { color: colors.textMuted }]}
                    >
                      {timeLabel(comment.createdAt)}
                    </Text>
                  </View>
                </View>
              );
            })}
            {moreComments ? (
              <Pressable
                accessibilityRole="button"
                accessibilityLabel="Tải thêm bình luận"
                accessibilityState={{ disabled: commentsLoading }}
                disabled={commentsLoading}
                onPress={loadMoreComments}
                style={[styles.linkButton, commentsLoading && styles.disabled]}
              >
                <Text style={[styles.linkText, { color: colors.primary }]}>
                  Xem thêm bình luận
                </Text>
              </Pressable>
            ) : null}
            <View style={styles.composerRow}>
              <TextInput
                ref={commentInput}
                accessibilityLabel="Nội dung bình luận cẩm nang"
                placeholder="Viết bình luận…"
                placeholderTextColor={colors.textMuted}
                value={commentDraft}
                onChangeText={setCommentDraft}
                multiline
                maxLength={2000}
                style={[
                  styles.commentInput,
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
                  <Glyph name="arrowRight" color={colors.onPrimary} size={20} />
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
                  compose ? 'Đóng form bài viết' : 'Viết bài cẩm nang'
                }
                accessibilityState={{ expanded: compose }}
                onPress={() => setCompose(!compose)}
                style={styles.composeTrigger}
              >
                <View
                  style={[
                    styles.composeIcon,
                    { backgroundColor: colors.primarySoft },
                  ]}
                >
                  <Glyph
                    name={compose ? 'check' : 'plus'}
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
                    {compose
                      ? 'Đóng khung soạn bài'
                      : 'Chia sẻ kiến thức sức khỏe…'}
                  </Text>
                </View>
              </Pressable>
              {compose ? (
                <View style={styles.composeForm}>
                  <TextInput
                    accessibilityLabel="Tiêu đề bài cẩm nang"
                    placeholder="Tiêu đề"
                    placeholderTextColor={colors.textMuted}
                    value={draftTitle}
                    onChangeText={setDraftTitle}
                    maxLength={200}
                    style={[
                      styles.input,
                      {
                        color: colors.text,
                        borderColor: colors.border,
                        backgroundColor: colors.surface,
                      },
                    ]}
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
                      {
                        color: colors.text,
                        borderColor: colors.border,
                        backgroundColor: colors.surface,
                      },
                    ]}
                  />
                  <TextInput
                    accessibilityLabel="Thẻ bài cẩm nang"
                    placeholder="Thẻ, cách nhau bằng dấu phẩy (không bắt buộc)"
                    placeholderTextColor={colors.textMuted}
                    value={draftTags}
                    onChangeText={setDraftTags}
                    maxLength={500}
                    style={[
                      styles.input,
                      {
                        color: colors.text,
                        borderColor: colors.border,
                        backgroundColor: colors.surface,
                      },
                    ]}
                  />
                  <Pressable
                    accessibilityRole="button"
                    accessibilityLabel="Đăng bài cẩm nang"
                    accessibilityState={{
                      disabled:
                        saving || !draftTitle.trim() || !draftContent.trim(),
                    }}
                    disabled={
                      saving || !draftTitle.trim() || !draftContent.trim()
                    }
                    onPress={publish}
                    style={[
                      styles.primaryButton,
                      { backgroundColor: colors.primary },
                      (saving || !draftTitle.trim() || !draftContent.trim()) &&
                        styles.disabled,
                    ]}
                  >
                    <Text
                      style={[
                        styles.primaryButtonText,
                        { color: colors.onPrimary },
                      ]}
                    >
                      {saving ? 'Đang đăng…' : 'Đăng bài'}
                    </Text>
                  </Pressable>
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
  );
}

/**
 * One article laid out like a social feed post: author row, title and text,
 * tags, a counts line, then Thích / Bình luận actions under a divider.
 * In the feed the text is clamped and tapping it opens the full article.
 */
function ArticlePost({
  article,
  colors,
  expanded = false,
  likeBusy,
  onOpen,
  onLike,
  onComment,
}: {
  article: Article;
  colors: MediCareColors;
  expanded?: boolean;
  likeBusy: boolean;
  onOpen?: () => void;
  onLike: () => void;
  onComment: () => void;
}) {
  const author = article.authorName?.trim() || 'MediCare';
  const byline = [roleLabel(article), timeLabel(article.createdAt)]
    .filter(Boolean)
    .join(' · ');
  const tags = tagsOf(article.tags);
  const clamped = !expanded && article.content.length > 180;
  const liked = article.likedByMe;
  const likeTone = liked ? colors.primary : colors.textSecondary;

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
      <View style={styles.postHeader}>
        <Avatar name={author} colors={colors} size={40} />
        <View style={styles.flex}>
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

function Avatar({
  name,
  colors,
  size,
}: {
  name: string;
  colors: MediCareColors;
  size: number;
}) {
  return (
    <View
      style={[
        styles.avatar,
        {
          width: size,
          height: size,
          backgroundColor: colors.primarySoft,
        },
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
}

function Button({
  label,
  colors,
  onPress,
  disabled = false,
  align = 'start',
}: {
  label: string;
  colors: MediCareColors;
  onPress: () => void;
  disabled?: boolean;
  align?: 'start' | 'center';
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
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
  content: {
    flexGrow: 1,
    padding: spacing.md,
    paddingBottom: spacing.xl,
    gap: spacing.md,
  },
  header: { gap: spacing.xxs, paddingHorizontal: spacing.xxs },
  flex: { flex: 1, minWidth: 0 },
  title: typography.title,
  section: typography.section,
  meta: { ...typography.bodySmall, flexShrink: 1 },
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
  post: { overflow: 'hidden' },
  postHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    paddingHorizontal: spacing.md,
    paddingTop: spacing.md,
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
    paddingTop: spacing.sm,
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
  commentBody: { flex: 1, minWidth: 0, gap: 2 },
  commentBubble: {
    alignSelf: 'flex-start',
    maxWidth: '100%',
    borderRadius: radius.lg,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
  },
  commentAuthor: { ...typography.label, fontSize: 13, lineHeight: 18 },
  commentText: { ...typography.bodySmall, fontSize: 15, lineHeight: 21 },
  commentTime: {
    ...typography.bodySmall,
    fontSize: 12,
    lineHeight: 16,
    paddingHorizontal: spacing.sm,
  },
  linkButton: {
    minHeight: 48,
    justifyContent: 'center',
    alignSelf: 'flex-start',
  },
  composerRow: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    gap: spacing.xs,
    paddingTop: spacing.xs,
  },
  commentInput: {
    ...typography.body,
    flex: 1,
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
    alignSelf: 'flex-end',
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
