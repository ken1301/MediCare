import React, { useCallback, useEffect, useState } from 'react';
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
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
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

  return (
    <ScrollView
      keyboardShouldPersistTaps="handled"
      style={{ backgroundColor: colors.background }}
      contentContainerStyle={styles.content}
    >
      {selected ? (
        <>
          <Button
            label="Quay lại cẩm nang"
            colors={colors}
            onPress={() => {
              setSelected(null);
              setError(null);
            }}
          />
          <View
            style={[
              styles.articleDetail,
              {
                backgroundColor: colors.surface,
                borderColor: colors.border,
              },
            ]}
          >
            <Text style={[styles.detailTitle, { color: colors.text }]}>
              {selected.title}
            </Text>
            <View style={styles.detailByline}>
              <Text style={[styles.detailAuthor, { color: colors.text }]}>
                {selected.authorName || 'MediCare'}
              </Text>
              <Text style={[styles.meta, { color: colors.textSecondary }]}>
                {dateLabel(selected.createdAt)}
              </Text>
              {selected.authorSpecialty ? (
                <Text style={[styles.meta, { color: colors.textSecondary }]}>
                  {selected.authorSpecialty}
                </Text>
              ) : null}
            </View>
            {tagsOf(selected.tags).length ? (
              <View style={styles.tagList}>
                {tagsOf(selected.tags).map(tag => (
                  <Text
                    key={tag}
                    numberOfLines={1}
                    style={[
                      styles.tag,
                      {
                        backgroundColor: colors.primarySoft,
                        color: colors.primary,
                      },
                    ]}
                  >
                    #{tag}
                  </Text>
                ))}
              </View>
            ) : null}
            <Text style={[styles.detailBody, { color: colors.text }]}>
              {selected.content}
            </Text>
          </View>
          <Button
            label={`${selected.likedByMe ? 'Bỏ thích' : 'Thích'} · ${
              selected.likeCount
            }`}
            colors={colors}
            disabled={busyId === selected.id}
            onPress={() => like(selected)}
          />
          <View style={styles.commentsHeading}>
            <Text style={[styles.section, { color: colors.text }]}>
              Bình luận
            </Text>
            <Text style={[styles.meta, { color: colors.textSecondary }]}>
              {selected.commentCount}
            </Text>
          </View>
          {commentsLoading && !comments.length ? (
            <ActivityIndicator color={colors.primary} />
          ) : null}
          {!commentsLoading && !comments.length && !error ? (
            <View
              style={[
                styles.emptyComments,
                {
                  backgroundColor: colors.surface,
                  borderColor: colors.border,
                },
              ]}
            >
              <Text style={[styles.commentAuthor, { color: colors.text }]}>
                Chưa có bình luận
              </Text>
              <Text style={[styles.meta, { color: colors.textSecondary }]}>
                Hãy là người đầu tiên chia sẻ thêm.
              </Text>
            </View>
          ) : null}
          {comments.map(comment => (
            <View
              key={comment.id}
              style={[
                styles.comment,
                {
                  backgroundColor: colors.surface,
                  borderColor: colors.border,
                },
              ]}
            >
              <Text style={[styles.commentAuthor, { color: colors.text }]}>
                {comment.authorName || 'Thành viên'}
              </Text>
              <Text style={[styles.body, { color: colors.text }]}>
                {comment.content}
              </Text>
              <Text style={[styles.meta, { color: colors.textMuted }]}>
                {dateLabel(comment.createdAt)}
              </Text>
            </View>
          ))}
          {moreComments ? (
            <Button
              label="Tải thêm bình luận"
              colors={colors}
              disabled={commentsLoading}
              onPress={loadMoreComments}
            />
          ) : null}
          <TextInput
            accessibilityLabel="Nội dung bình luận cẩm nang"
            placeholder="Viết bình luận"
            placeholderTextColor={colors.textMuted}
            value={commentDraft}
            onChangeText={setCommentDraft}
            multiline
            maxLength={2000}
            style={[
              styles.input,
              styles.commentInput,
              {
                color: colors.text,
                borderColor: colors.border,
                backgroundColor: colors.surface,
              },
            ]}
          />
          <Button
            label="Gửi bình luận cẩm nang"
            colors={colors}
            disabled={saving || !commentDraft.trim()}
            onPress={sendComment}
          />
        </>
      ) : (
        <>
          <View style={styles.header}>
            <View style={styles.flex}>
              <Text style={[styles.title, { color: colors.text }]}>
                Cẩm nang sức khỏe
              </Text>
              <Text style={[styles.meta, { color: colors.textSecondary }]}>
                Bài viết từ cộng đồng MediCare
              </Text>
            </View>
            <Glyph name="community" color={colors.primary} size={28} />
          </View>
          {canPublish ? (
            <Button
              label={compose ? 'Đóng form bài viết' : 'Viết bài cẩm nang'}
              colors={colors}
              onPress={() => setCompose(!compose)}
            />
          ) : null}
          {compose && canPublish ? (
            <View
              style={[
                styles.compose,
                {
                  backgroundColor: colors.surface,
                  borderColor: colors.border,
                },
              ]}
            >
              <TextInput
                accessibilityLabel="Tiêu đề bài cẩm nang"
                placeholder="Tiêu đề"
                placeholderTextColor={colors.textMuted}
                value={draftTitle}
                onChangeText={setDraftTitle}
                maxLength={200}
                style={[
                  styles.input,
                  { color: colors.text, borderColor: colors.border },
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
                  { color: colors.text, borderColor: colors.border },
                ]}
              />
              <TextInput
                accessibilityLabel="Thẻ bài cẩm nang"
                placeholder="Thẻ (không bắt buộc)"
                placeholderTextColor={colors.textMuted}
                value={draftTags}
                onChangeText={setDraftTags}
                maxLength={500}
                style={[
                  styles.input,
                  { color: colors.text, borderColor: colors.border },
                ]}
              />
              <Button
                label="Đăng bài cẩm nang"
                colors={colors}
                disabled={saving || !draftTitle.trim() || !draftContent.trim()}
                onPress={publish}
              />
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
            <View
              style={[
                styles.empty,
                {
                  backgroundColor: colors.surface,
                  borderColor: colors.border,
                },
              ]}
            >
              <View
                style={[
                  styles.emptyIcon,
                  { backgroundColor: colors.primarySoft },
                ]}
              >
                <Glyph name="community" color={colors.primary} size={26} />
              </View>
              <Text style={[styles.emptyTitle, { color: colors.text }]}>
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
            <Pressable
              key={article.id}
              accessibilityRole="button"
              accessibilityLabel={`Đọc bài ${article.title}`}
              accessibilityHint="Mở nội dung đầy đủ và phần bình luận."
              onPress={() => {
                setSelected(article);
                setError(null);
              }}
              style={[
                styles.card,
                {
                  backgroundColor: colors.surface,
                  borderColor: colors.border,
                },
              ]}
            >
              <Text
                numberOfLines={2}
                style={[styles.cardTitle, { color: colors.text }]}
              >
                {article.title}
              </Text>
              <Text
                numberOfLines={2}
                style={[styles.meta, { color: colors.textSecondary }]}
              >
                {article.authorName || 'MediCare'} ·{' '}
                {dateLabel(article.createdAt)}
              </Text>
              <Text
                numberOfLines={3}
                style={[styles.preview, { color: colors.textSecondary }]}
              >
                {article.content}
              </Text>
              {tagsOf(article.tags).length ? (
                <View style={styles.tagList}>
                  {tagsOf(article.tags).map(tag => (
                    <Text
                      key={tag}
                      numberOfLines={1}
                      style={[
                        styles.tag,
                        {
                          backgroundColor: colors.primarySoft,
                          color: colors.primary,
                        },
                      ]}
                    >
                      #{tag}
                    </Text>
                  ))}
                </View>
              ) : null}
              <View style={styles.articleStats}>
                <Text style={[styles.meta, { color: colors.textSecondary }]}>
                  {article.likeCount} lượt thích
                </Text>
                <Text style={[styles.meta, { color: colors.textSecondary }]}>
                  {article.commentCount} bình luận
                </Text>
              </View>
            </Pressable>
          ))}
          {hasMore ? (
            <Button
              label="Tải thêm bài viết"
              colors={colors}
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
function tagsOf(value?: string) {
  const tags = (value || '')
    .split(',')
    .map(tag => tag.trim().replace(/^#+/, ''))
    .filter(Boolean);
  return [...new Set(tags)].slice(0, 4);
}
function dateLabel(value?: string) {
  if (!value) return 'Không rõ ngày';
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? 'Không rõ ngày'
    : formatDisplayDate(date);
}
function messageOf(cause: unknown, fallback: string) {
  return cause instanceof ApiError ? cause.message : fallback;
}

const styles = StyleSheet.create({
  content: {
    flexGrow: 1,
    padding: spacing.lg,
    paddingBottom: spacing.xl,
    gap: spacing.sm,
  },
  header: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  flex: { flex: 1, minWidth: 0 },
  title: typography.title,
  section: typography.section,
  cardTitle: { ...typography.section, flexShrink: 1 },
  meta: { ...typography.bodySmall, flexShrink: 1 },
  body: { ...typography.body, lineHeight: 24 },
  preview: { ...typography.bodySmall, lineHeight: 21 },
  detailTitle: { ...typography.headline, flexShrink: 1 },
  detailByline: { gap: spacing.xxs },
  detailAuthor: { ...typography.label, flexShrink: 1 },
  detailBody: { ...typography.body, lineHeight: 25, flexShrink: 1 },
  articleDetail: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.sm,
  },
  tagList: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  tag: {
    ...typography.overline,
    borderRadius: radius.sm,
    overflow: 'hidden',
    paddingHorizontal: spacing.xs,
    paddingVertical: spacing.xxs,
    flexShrink: 1,
    maxWidth: '100%',
  },
  articleStats: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
  commentsHeading: {
    flexDirection: 'row',
    alignItems: 'baseline',
    gap: spacing.xs,
  },
  emptyComments: {
    borderWidth: 1,
    borderRadius: radius.sm,
    padding: spacing.sm,
    gap: spacing.xxs,
  },
  card: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.xs,
  },
  comment: {
    borderWidth: 1,
    borderRadius: radius.sm,
    padding: spacing.sm,
    gap: spacing.xs,
  },
  commentAuthor: typography.label,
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
  disabled: { opacity: 0.5 },
  input: {
    ...typography.body,
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    textAlignVertical: 'top',
  },
  commentInput: { minHeight: 80 },
  articleInput: { minHeight: 160 },
  compose: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.sm,
  },
  loadingState: {
    alignItems: 'center',
    gap: spacing.xs,
    paddingVertical: spacing.md,
  },
  empty: {
    alignItems: 'center',
    borderWidth: 1,
    borderRadius: radius.md,
    gap: spacing.sm,
    marginTop: spacing.xs,
    padding: spacing.md,
  },
  emptyIcon: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  emptyTitle: typography.section,
  emptyDescription: {
    ...typography.bodySmall,
    maxWidth: 280,
    textAlign: 'center',
  },
  errorState: { gap: spacing.xs },
});
