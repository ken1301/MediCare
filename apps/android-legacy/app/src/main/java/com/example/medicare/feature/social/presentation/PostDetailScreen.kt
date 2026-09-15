package com.example.medicare.feature.social.presentation

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.example.medicare.R
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.core.presentation.theme.MediCareTextStyles
import com.example.medicare.core.presentation.theme.Error as ThemeError
import com.example.medicare.core.presentation.theme.PageBackground
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.core.presentation.theme.TextPrimary
import com.example.medicare.core.presentation.theme.TextSecondary
import com.example.medicare.feature.social.domain.model.Comment
import com.example.medicare.feature.social.domain.model.Post
import com.example.medicare.feature.social.presentation.components.CommentInputBar
import com.example.medicare.feature.social.presentation.components.CommentItem
import com.example.medicare.feature.social.presentation.components.PostCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostDetailScreen(
    post: Post,
    viewModel: PostDetailViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val comments = viewModel.commentsFlow.collectAsLazyPagingItems()
    val context = LocalContext.current
    val commentSuccessMessage = stringResource(R.string.social_post_detail_success)
    val likeErrorMessage = stringResource(R.string.social_post_detail_like_error)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var replyingToComment by remember { mutableStateOf<Comment?>(null) }
    var localLikeCount by remember(post.id) { mutableLongStateOf(post.likeCount) }
    var localIsLiked by remember(post.id) { mutableStateOf(post.likedByMe) }
    var localCommentCount by remember(post.id) { mutableLongStateOf(post.commentCount) }
    var isReacting by remember(post.id) { mutableStateOf(false) }

    val mutationState by viewModel.mutationState.collectAsState()

    LaunchedEffect(mutationState) {
        when (mutationState) {
            is CommentMutationState.Success -> {
                Toast.makeText(context, commentSuccessMessage, Toast.LENGTH_SHORT).show()
                inputText = ""
                replyingToComment = null
                localCommentCount += 1
                comments.refresh()
                viewModel.clearMutationState()
            }

            is CommentMutationState.Error -> {
                val errMsg = (mutationState as CommentMutationState.Error).message
                Toast.makeText(context, errMsg, Toast.LENGTH_LONG).show()
                viewModel.clearMutationState()
            }

            else -> Unit
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.social_post_detail_title),
                        style = MediCareTextStyles.titleLg,
                        color = PrimaryBlue
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            tint = PrimaryBlue
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
            )
        },
        bottomBar = {
            CommentInputBar(
                value = inputText,
                onValueChange = { inputText = it },
                replyingToName = replyingToComment?.authorName,
                onDismissReply = { replyingToComment = null },
                onSendClick = {
                    if (inputText.isNotBlank()) {
                        val parent = replyingToComment
                        if (parent != null) {
                            viewModel.createReply(parentCommentId = parent.id, content = inputText)
                        } else {
                            viewModel.createComment(content = inputText)
                        }
                    }
                }
            )
        },
        containerColor = PageBackground
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            val refreshState = comments.loadState.refresh

            LazyColumn(state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                item {
                    PostCard(
                        post = post.copy(likeCount = localLikeCount, commentCount = localCommentCount),
                        isLiked = localIsLiked,
                        onLikeClick = {
                            if (isReacting) return@PostCard
                            isReacting = true
                            scope.launch {
                                val wasLiked = localIsLiked
                                val originalLikeCount = localLikeCount

                                if (localIsLiked) {
                                    localLikeCount = (localLikeCount - 1).coerceAtLeast(0)
                                    localIsLiked = false
                                } else {
                                    localLikeCount += 1
                                    localIsLiked = true
                                }

                                val result = viewModel.reactToPost()
                                isReacting = false
                                if (result.isSuccess) {
                                    val reaction = result.getOrNull()
                                    if (reaction != null) {
                                        localIsLiked = reaction.likedByMe
                                        localLikeCount = reaction.likeCount
                                    }
                                } else {
                                    localIsLiked = wasLiked
                                    localLikeCount = originalLikeCount
                                    Toast.makeText(
                                        context,
                                        likeErrorMessage,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        onCommentClick = {
                            scope.launch { listState.animateScrollToItem(index = 2) }
                        },
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                item {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }

                item {
                    Text(
                        text = stringResource(R.string.social_post_detail_comments_count, localCommentCount),
                        style = MediCareTextStyles.labelMd,
                        color = TextSecondary,
                        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
                    )
                }

                when {
                    refreshState is LoadState.Loading -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = PrimaryBlue,
                                    modifier = Modifier.size(36.dp),
                                    strokeWidth = 3.dp
                                )
                            }
                        }
                    }

                    refreshState is LoadState.Error -> {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = stringResource(R.string.social_post_detail_error_content_description),
                                    tint = ThemeError,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = refreshState.error.userMessage(stringResource(R.string.social_post_detail_comments_load_error)),
                                    style = MediCareTextStyles.bodyMd,
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                TextButton(onClick = { comments.retry() }) {
                                    Text(
                                        text = stringResource(R.string.common_retry),
                                        style = MediCareTextStyles.labelMd,
                                        color = PrimaryBlue
                                    )
                                }
                            }
                        }
                    }

                    comments.itemCount == 0 -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.social_post_detail_empty_comments),
                                    style = MediCareTextStyles.bodyMd,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    else -> {
                        items(count = comments.itemCount) { index ->
                            val comment = comments[index]
                            if (comment != null) {
                                CommentItem(
                                    comment = comment,
                                    onReplyClick = { clickedComment ->
                                        replyingToComment = clickedComment
                                    }
                                )
                            }
                        }

                        when (val appendState = comments.loadState.append) {
                            is LoadState.Loading -> {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = PrimaryBlue,
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.dp
                                        )
                                    }
                                }
                            }

                            is LoadState.Error -> {
                                item {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp, horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = stringResource(R.string.social_post_detail_load_more_error),
                                            style = MediCareTextStyles.bodySm,
                                            color = ThemeError,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = { comments.retry() }) {
                                            Text(
                                                text = stringResource(R.string.common_retry),
                                                style = MediCareTextStyles.labelSm,
                                                color = PrimaryBlue
                                            )
                                        }
                                    }
                                }
                            }

                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}
