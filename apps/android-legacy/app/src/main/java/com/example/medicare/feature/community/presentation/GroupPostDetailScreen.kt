package com.example.medicare.feature.community.presentation

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.medicare.MediCareApplication
import com.example.medicare.R
import com.example.medicare.core.presentation.theme.CardBackground
import com.example.medicare.core.presentation.theme.MediCareTextStyles
import com.example.medicare.core.presentation.theme.Outline
import com.example.medicare.core.presentation.theme.PageBackground
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.feature.community.domain.model.GroupPost
import com.example.medicare.feature.community.domain.model.GroupPostComment

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupPostDetailScreen(
    groupId: Long,
    groupName: String,
    onBack: () -> Unit = {},
    onNavigateToCreatePost: (Long) -> Unit = {},
    onNavigateToManageGroup: (Long, String) -> Unit = { _, _ -> },
    onNavigateToDoctorProfile: (Long) -> Unit = {},
) {
    val context = LocalContext.current
    val application = context.applicationContext as MediCareApplication
    val viewModel: GroupPostDetailViewModel = viewModel(
        key = "group-post-$groupId",
        factory = GroupPostDetailViewModel.provideFactory(
            groupId = groupId,
            communityRepository = application.communityRepository,
            secureSessionManager = application.secureSessionManager,
        ),
    )
    val state by viewModel.uiState.collectAsState()
    val activeTab = state.activeTab

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var commentText by remember { mutableStateOf("") }
    var reportTarget by remember { mutableStateOf<GroupPost?>(null) }
    var reportReason by remember { mutableStateOf("") }
    var editTarget by remember { mutableStateOf<GroupPost?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editContent by remember { mutableStateOf("") }
    var editTags by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<GroupPost?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadPosts()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.isCommentSheetVisible) {
        if (!state.isCommentSheetVisible) {
            commentText = ""
        }
    }

    LaunchedEffect(state.error, state.message) {
        state.error?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.clearTransientMessage()
        }
        state.message?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.clearTransientMessage()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PageBackground)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardBackground)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.community_back_content_description))
            }
            Text(
                text = groupName,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .weight(1f),
            )
            if (state.canManageMembers || state.isModerator) {
                IconButton(onClick = { onNavigateToManageGroup(groupId, groupName) }) {
                    Icon(imageVector = Icons.Default.Groups, contentDescription = stringResource(R.string.community_manage_group_content_description))
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth().background(CardBackground)) {
            val tabs = if (state.isModerator) {
                GroupPostTab.entries
            } else {
                listOf(GroupPostTab.APPROVED, GroupPostTab.MY_POSTS)
            }

            tabs.forEach { tab ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { viewModel.setTab(tab) }
                        .semantics {
                            role = Role.Tab
                            selected = activeTab == tab
                        }
                        .padding(top = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = tab.label,
                        style = MediCareTextStyles.labelMd,
                        color = if (activeTab == tab) PrimaryBlue else Outline,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(if (activeTab == tab) PrimaryBlue else Color.Transparent),
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when (activeTab) {
                GroupPostTab.APPROVED -> ApprovedPostsPane(
                    posts = state.approvedPosts,
                    isLoading = state.isLoading,
                    error = state.postLoadError,
                    canModerate = state.isModerator,
                    onNavigateToCreatePost = { onNavigateToCreatePost(groupId) },
                    onLikeClick = { viewModel.toggleLike(it) },
                    onCommentClick = { viewModel.openCommentSheet(it) },
                    onDoctorClick = onNavigateToDoctorProfile,
                    onReportClick = { post ->
                        reportTarget = post
                        reportReason = ""
                    },
                    onDeleteClick = { post -> deleteTarget = post },
                    onRetry = viewModel::loadPosts,
                )

                GroupPostTab.MY_POSTS -> MyGroupPostsPane(
                    posts = state.myPosts,
                    isLoading = state.isLoading,
                    error = state.postLoadError,
                    onNavigateToCreatePost = { onNavigateToCreatePost(groupId) },
                    onLikeClick = { viewModel.toggleLike(it) },
                    onCommentClick = { viewModel.openCommentSheet(it) },
                    onDoctorClick = onNavigateToDoctorProfile,
                    onEditClick = { post ->
                        editTarget = post
                        editTitle = post.title ?: post.content.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
                        editContent = post.content
                        editTags = post.tags.orEmpty()
                    },
                    onDeleteClick = { post -> deleteTarget = post },
                    onRetry = viewModel::loadPosts,
                )

                GroupPostTab.PENDING -> ModerationQueuePane(
                    posts = state.pendingPosts,
                    isLoading = state.isLoading,
                    error = state.postLoadError,
                    inFlightModerationPostIds = state.inFlightModerationPostIds,
                    onApprove = { viewModel.approvePost(it) },
                    onReject = { id, reason -> viewModel.rejectPost(id, reason) },
                    onRetry = viewModel::loadPosts,
                )
            }
        }
    }

    if (state.isCommentSheetVisible) {
        ModalBottomSheet(
            onDismissRequest = { if (!state.isSubmittingComment) viewModel.closeCommentSheet() },
            sheetState = sheetState,
            containerColor = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.social_post_detail_comments_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    modifier = Modifier.padding(bottom = 12.dp),
                )

                if (state.isCommentsLoading) {
                    Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = PrimaryBlue)
                    }
                } else if (!state.commentError.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = state.commentError.orEmpty(),
                            color = Color(0xFFDC2626),
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                state.selectedPostIdForComments?.let(viewModel::openCommentSheet)
                            },
                        ) {
                            Text(stringResource(R.string.social_post_detail_comments_retry), color = PrimaryBlue)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false).height(300.dp),
                    ) {
                        items(state.commentsList, key = { it.id }) { comment ->
                            GroupPostCommentItem(
                                comment = comment,
                                onDoctorClick = onNavigateToDoctorProfile,
                            )
                        }
                        if (state.commentsList.isEmpty()) {
                            item {
                                Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.social_post_detail_empty_comments), color = Color(0xFF64748B))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = commentText,
                        onValueChange = { if (it.length <= 2000) commentText = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.social_comment_placeholder)) },
                        maxLines = 3,
                        enabled = !state.isSubmittingComment,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (commentText.isNotBlank()) {
                                viewModel.submitComment(commentText) {
                                    commentText = ""
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        enabled = commentText.isNotBlank() && !state.isSubmittingComment,
                    ) {
                        if (state.isSubmittingComment) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(stringResource(R.string.common_send))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    reportTarget?.let { post ->
        AlertDialog(
            onDismissRequest = { reportTarget = null },
            title = { Text(stringResource(R.string.community_report_post_title), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.community_report_post_description),
                        color = Color(0xFF64748B),
                        fontSize = 13.sp,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { if (it.length <= 500) reportReason = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.community_report_reason_label)) },
                        maxLines = 4,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.reportPost(post.id, reportReason)
                        reportTarget = null
                        reportReason = ""
                    },
                    enabled = reportReason.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                ) {
                    Text(stringResource(R.string.community_report_submit))
                }
            },
            dismissButton = {
                TextButton(onClick = { reportTarget = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    editTarget?.let { post ->
        val isEditing = state.inFlightEditPostIds.contains(post.id)
        AlertDialog(
            onDismissRequest = { if (!isEditing) editTarget = null },
            title = { Text(stringResource(R.string.community_edit_post_title), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { if (it.length <= 500) editTitle = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.community_post_title_label)) },
                        singleLine = true,
                        enabled = !isEditing,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = editContent,
                        onValueChange = { if (it.length <= 4000) editContent = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.community_post_content_label)) },
                        minLines = 4,
                        maxLines = 8,
                        enabled = !isEditing,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = editTags,
                        onValueChange = { if (it.length <= 500) editTags = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.community_post_tags_label)) },
                        singleLine = true,
                        enabled = !isEditing,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updatePost(post.id, editTitle, editContent, editTags) {
                            editTarget = null
                        }
                    },
                    enabled = editTitle.isNotBlank() && editContent.isNotBlank() && !isEditing,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                ) {
                    if (isEditing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(stringResource(R.string.community_edit_post_resubmit))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { editTarget = null },
                    enabled = !isEditing
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    deleteTarget?.let { post ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.community_delete_post_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.community_delete_post_description)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePost(post.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
fun GroupPostCommentItem(
    comment: GroupPostComment,
    onDoctorClick: ((Long) -> Unit)? = null,
) {
    val initials = (comment.authorName ?: "?").take(1).uppercase()
    val isDoctor = comment.authorRole == "DOCTOR"
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Color(0xFFDBEAFE)),
            contentAlignment = Alignment.Center,
        ) {
            Text(initials, color = PrimaryBlue, fontSize = 14.sp, fontWeight = FontWeight.Black)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.then(
                    if (isDoctor && comment.authorId != null && onDoctorClick != null) {
                        Modifier.clickable(role = Role.Button) { onDoctorClick(comment.authorId) }
                    } else {
                        Modifier
                    },
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = comment.authorName ?: stringResource(R.string.community_member_fallback),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color(0xFF0F172A),
                )
                if (isDoctor) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Color(0xFF0EA5E9),
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .background(Color(0xFFF1F5F9))
                    .padding(10.dp),
            ) {
                Text(
                    text = comment.content,
                    fontSize = 14.sp,
                    color = Color(0xFF334155),
                )
            }
        }
    }
}
