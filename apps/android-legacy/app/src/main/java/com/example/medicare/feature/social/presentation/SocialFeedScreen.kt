package com.example.medicare.feature.social.presentation

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.medicare.core.presentation.theme.Error
import com.example.medicare.core.presentation.theme.PageBackground
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.core.presentation.theme.TextPrimary
import com.example.medicare.core.presentation.theme.TextSecondary
import com.example.medicare.feature.social.domain.model.Post
import com.example.medicare.feature.social.presentation.components.PostCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialFeedScreen(
    viewModel: SocialFeedViewModel,
    onBack: () -> Unit,
    onCommentClick: (Post) -> Unit,
    modifier: Modifier = Modifier
) {
    val posts = viewModel.postsFlow.collectAsLazyPagingItems()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val likeErrorMessage = stringResource(R.string.social_feed_like_error)

    val postOverrides = remember { mutableStateMapOf<Long, Pair<Boolean, Long>>() }
    val pendingReactions = remember { mutableStateSetOf<Long>() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.social_feed_title),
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
        containerColor = PageBackground
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            val refreshState = posts.loadState.refresh

            when {
                refreshState is LoadState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(PageBackground),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = PrimaryBlue, strokeWidth = 3.dp)
                    }
                }

                refreshState is LoadState.Error -> {
                    val errorMessage = refreshState.error.userMessage(stringResource(R.string.social_feed_load_error))
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(PageBackground)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = stringResource(R.string.social_feed_error_content_description),
                            tint = Error,
                            modifier = Modifier.size(48.dp)
                        )
                        androidx.compose.foundation.layout.Spacer(modifier = Modifier.size(16.dp))
                        Text(
                            text = errorMessage,
                            style = MediCareTextStyles.bodyLg,
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        androidx.compose.foundation.layout.Spacer(modifier = Modifier.size(24.dp))
                        Button(
                            onClick = { posts.retry() },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                        ) {
                            Text(
                                text = stringResource(R.string.common_retry),
                                style = MediCareTextStyles.labelMd,
                                color = Color.White
                            )
                        }
                    }
                }

                else -> {
                    if (posts.itemCount == 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(PageBackground)
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.social_feed_empty),
                                style = MediCareTextStyles.bodyLg,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            items(count = posts.itemCount) { index ->
                                val post = posts[index]
                                if (post != null) {
                                    val override = postOverrides[post.id]
                                    val currentIsLiked = override?.first ?: post.likedByMe
                                    val currentLikeCount = override?.second ?: post.likeCount

                                    PostCard(
                                        post = post.copy(likeCount = currentLikeCount),
                                        isLiked = currentIsLiked,
                                        onLikeClick = { clickedPost ->
                                            val postId = clickedPost.id
                                            if (pendingReactions.contains(postId)) {
                                                return@PostCard
                                            }
                                            pendingReactions.add(postId)

                                            val wasLiked = currentIsLiked
                                            val originalLikeCount = currentLikeCount

                                            val optimisticIsLiked = !wasLiked
                                            val optimisticLikeCount = if (wasLiked) {
                                                (originalLikeCount - 1).coerceAtLeast(0)
                                            } else {
                                                originalLikeCount + 1
                                            }

                                            postOverrides[postId] = Pair(optimisticIsLiked, optimisticLikeCount)

                                            scope.launch {
                                                val result = viewModel.reactToPost(postId)
                                                pendingReactions.remove(postId)
                                                if (result.isSuccess) {
                                                    val reaction = result.getOrNull()
                                                    if (reaction != null) {
                                                        postOverrides[postId] = Pair(reaction.likedByMe, reaction.likeCount)
                                                    }
                                                } else {
                                                    postOverrides[postId] = Pair(wasLiked, originalLikeCount)
                                                    Toast.makeText(
                                                        context,
                                                        likeErrorMessage,
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        },
                                        onCommentClick = onCommentClick
                                    )
                                }
                            }

                            when (val appendState = posts.loadState.append) {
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
                                                text = stringResource(R.string.social_feed_load_more_error),
                                                style = MediCareTextStyles.bodySm,
                                                color = Error,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(onClick = { posts.retry() }) {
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
}
