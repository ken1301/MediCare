package com.example.medicare.feature.community.presentation

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Message
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.medicare.MediCareApplication
import com.example.medicare.R
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.core.presentation.theme.PrimaryBlue
import com.example.medicare.feature.community.domain.model.Article
import com.example.medicare.feature.community.domain.model.ArticleComment
import com.example.medicare.feature.chat.domain.model.ChatGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

internal fun isCurrentWikiCommentRequest(
    requestToken: Long,
    currentToken: Long,
    requestedArticleId: Long,
    selectedArticleId: Long?,
): Boolean = requestToken == currentToken && requestedArticleId == selectedArticleId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityWikiScreen(
    canCreateArticle: Boolean = false,
    refreshTrigger: Int = 0,
    onOpenGroup: (ChatGroup) -> Unit = {},
    onOpenGroupPosts: (ChatGroup) -> Unit = {},
    onNavigateToDoctorProfile: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val application = context.applicationContext as MediCareApplication
    val repository = application.communityRepository
    val uploadErrorMessage = stringResource(R.string.community_wiki_upload_error)
    val articleLoadErrorMessage = stringResource(R.string.community_wiki_load_error)
    val likeErrorMessage = stringResource(R.string.community_wiki_like_error)
    val commentsLoadErrorMessage = stringResource(R.string.community_wiki_comments_load_error)
    val commentSendErrorMessage = stringResource(R.string.community_wiki_comment_send_error)
    val scope = rememberCoroutineScope()
    val commentSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val createSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isLoading by remember { mutableStateOf(true) }
    var articles by remember { mutableStateOf<List<Article>>(emptyList()) }
    var articleLoadError by remember { mutableStateOf<String?>(null) }
    var selectedArticle by remember { mutableStateOf<Article?>(null) }
    var comments by remember { mutableStateOf<List<ArticleComment>>(emptyList()) }
    var commentsLoadError by remember { mutableStateOf<String?>(null) }
    var commentsLoading by remember { mutableStateOf(false) }
    var commentDraft by remember { mutableStateOf("") }
    var sendingComment by remember { mutableStateOf(false) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var imageUrl by remember { mutableStateOf("") }
    var uploadingImage by remember { mutableStateOf(false) }
    var savingArticle by remember { mutableStateOf(false) }
    val likingMap = remember { mutableStateMapOf<Long, Boolean>() }
    val articleLoadToken = remember { AtomicLong(0L) }
    val commentLoadToken = remember { AtomicLong(0L) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                uploadingImage = true
                try {
                    imageUrl = withContext(Dispatchers.IO) { repository.uploadArticleImage(context, uri) }
                } catch (e: Exception) {
                    android.widget.Toast.makeText(context, e.userMessage(uploadErrorMessage), android.widget.Toast.LENGTH_SHORT).show()
                } finally {
                    uploadingImage = false
                }
            }
        }
    }

    suspend fun loadArticles() {
        val requestToken = articleLoadToken.incrementAndGet()
        isLoading = true
        articleLoadError = null
        try {
            val loadedArticles = withContext(Dispatchers.IO) { repository.getArticles() }
            if (articleLoadToken.get() == requestToken) {
                articles = loadedArticles
            }
        } catch (e: Exception) {
            if (articleLoadToken.get() == requestToken) {
                articleLoadError = e.userMessage(articleLoadErrorMessage)
            }
        } finally {
            if (articleLoadToken.get() == requestToken) {
                isLoading = false
            }
        }
    }
    suspend fun loadComments(articleId: Long) {
        val requestToken = commentLoadToken.incrementAndGet()
        commentsLoading = true
        commentsLoadError = null
        try {
            val loadedComments = withContext(Dispatchers.IO) { repository.getArticleComments(articleId) }
            if (isCurrentWikiCommentRequest(requestToken, commentLoadToken.get(), articleId, selectedArticle?.id)) {
                comments = loadedComments
            }
        } catch (e: Exception) {
            if (isCurrentWikiCommentRequest(requestToken, commentLoadToken.get(), articleId, selectedArticle?.id)) {
                commentsLoadError = e.userMessage(commentsLoadErrorMessage)
            }
        } finally {
            if (isCurrentWikiCommentRequest(requestToken, commentLoadToken.get(), articleId, selectedArticle?.id)) {
                commentsLoading = false
            }
        }
    }

    fun closeComments() {
        commentLoadToken.incrementAndGet()
        selectedArticle = null
        comments = emptyList()
        commentsLoadError = null
        commentsLoading = false
    }
    fun resetCreateForm() {
        title = ""
        tags = ""
        content = ""
        imageUrl = ""
        uploadingImage = false
        savingArticle = false
    }

    LaunchedEffect(refreshTrigger) {
        loadArticles()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF0F4F8)),
    ) {
        when {
            isLoading && articles.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryBlue)
                }
            }

            articleLoadError != null && articles.isEmpty() -> {
                WikiArticleLoadErrorState(
                    message = articleLoadError.orEmpty(),
                    onRetry = { scope.launch { loadArticles() } },
                )
            }

            articles.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Card(
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(stringResource(R.string.community_wiki_empty_title), fontSize = 16.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.community_wiki_empty_message),
                                fontSize = 14.sp,
                                color = Color(0xFF64748B),
                                lineHeight = 20.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    articleLoadError?.let { message ->
                        item {
                            WikiArticleInlineError(
                                message = message,
                                onRetry = { scope.launch { loadArticles() } },
                            )
                        }
                    }
                    item {
                        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                            Text(stringResource(R.string.community_wiki_title), fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.community_wiki_subtitle),
                                fontSize = 14.sp,
                                color = Color(0xFF64748B),
                                lineHeight = 20.sp,
                            )
                        }
                    }

                    items(articles, key = { it.id }) { article ->
                        val liking = likingMap[article.id] == true
                        ArticleFeedCard(
                            article = article,
                            liking = liking,
                            onLike = {
                                if (!liking) {
                                    likingMap[article.id] = true
                                    scope.launch {
                                        try {
                                            val result = withContext(Dispatchers.IO) { repository.toggleArticleLike(article.id) }
                                            articles = articles.map {
                                                if (it.id == article.id) it.copy(
                                                    likedByMe = result.likedByMe,
                                                    likeCount = result.likeCount,
                                                ) else it
                                            }
                                        } catch (e: Exception) {
                                            android.widget.Toast.makeText(context, e.userMessage(likeErrorMessage), android.widget.Toast.LENGTH_SHORT).show()
                                        } finally {
                                            likingMap.remove(article.id)
                                        }
                                    }
                                }
                            },
                            onOpenComments = {
                                selectedArticle = article
                                commentDraft = ""
                                comments = emptyList()
                                commentsLoadError = null
                                scope.launch {
                                    loadComments(article.id)
                                }
                            },
                            onDoctorClick = { clickedArticle ->
                                if (clickedArticle.authorRole == "DOCTOR" && clickedArticle.authorId != null) {
                                    onNavigateToDoctorProfile(clickedArticle.authorId)
                                }
                            }
                        )
                    }

                    item { Spacer(modifier = Modifier.height(92.dp)) }
                }
            }
        }

        if (canCreateArticle) {
            FloatingActionButton(
                onClick = { showCreateSheet = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 20.dp, bottom = 20.dp),
                containerColor = PrimaryBlue,
                contentColor = Color.White,
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.community_wiki_create_article))
            }
        }
    }

    if (selectedArticle != null) {
        val article = selectedArticle ?: return
        ModalBottomSheet(
            onDismissRequest = ::closeComments,
            containerColor = Color.White,
            sheetState = commentSheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.ime)
                    .navigationBarsPadding()
                    .padding(top = 14.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.community_wiki_comments_title), fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A))
                    IconButton(onClick = ::closeComments) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close), tint = Color(0xFF0F172A))
                    }
                }
                Text(
                    text = article.title,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (commentsLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = PrimaryBlue)
                    }
                } else if (commentsLoadError != null) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(180.dp).padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        WikiArticleInlineError(
                            message = commentsLoadError.orEmpty(),
                            onRetry = { scope.launch { loadComments(article.id) } },
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (comments.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(stringResource(R.string.community_wiki_comments_empty_title), fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A))
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        stringResource(R.string.community_wiki_comments_empty_message),
                                        fontSize = 13.sp,
                                        color = Color(0xFF64748B),
                                        lineHeight = 19.sp,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        } else {
                            items(comments, key = { it.id }) { comment ->
                                CommentRow(comment, onNavigateToDoctorProfile)
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    OutlinedTextField(
                        value = commentDraft,
                        onValueChange = { commentDraft = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.community_wiki_comment_placeholder)) },
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions.Default.copy(imeAction = ImeAction.Send),
                        shape = RoundedCornerShape(16.dp),
                    )
                    Spacer(modifier = Modifier.width(9.dp))
                    Button(
                        onClick = {
                            val commentContent = commentDraft.trim()
                            val requestToken = commentLoadToken.get()
                            if (commentContent.isNotBlank() && !sendingComment) {
                                sendingComment = true
                                scope.launch {
                                    try {
                                        val created = withContext(Dispatchers.IO) {
                                            repository.createArticleComment(article.id, commentContent)
                                        }
                                        if (isCurrentWikiCommentRequest(requestToken, commentLoadToken.get(), article.id, selectedArticle?.id)) {
                                            comments = comments + created
                                            commentDraft = ""
                                        }
                                        articles = articles.map {
                                            if (it.id == article.id) it.copy(commentCount = it.commentCount + 1) else it
                                        }
                                    } catch (e: Exception) {
                                        android.widget.Toast.makeText(context, e.userMessage(commentSendErrorMessage), android.widget.Toast.LENGTH_SHORT).show()
                                    } finally {
                                        sendingComment = false
                                    }
                                }
                            }
                        },
                        enabled = commentDraft.trim().isNotBlank() && !sendingComment,
                        shape = CircleShape,
                        modifier = Modifier.size(42.dp),
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    ) {
                        if (sendingComment) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Message, contentDescription = stringResource(R.string.common_send), tint = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                showCreateSheet = false
                resetCreateForm()
            },
            containerColor = Color.White,
            sheetState = createSheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.ime)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(stringResource(R.string.community_wiki_create_title), fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A))
                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.community_wiki_article_title_label)) },
                    placeholder = { Text(stringResource(R.string.community_wiki_article_title_placeholder)) },
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 2,
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.community_wiki_article_tags_label)) },
                    placeholder = { Text(stringResource(R.string.community_wiki_article_tags_placeholder)) },
                    shape = RoundedCornerShape(16.dp),
                )
                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = { imagePicker.launch("image/*") },
                    enabled = !uploadingImage && !savingArticle,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEFF6FF), contentColor = PrimaryBlue),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (uploadingImage) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = PrimaryBlue, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Image, contentDescription = null)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(if (imageUrl.isBlank()) R.string.community_wiki_choose_image else R.string.community_wiki_change_image))
                }
                if (imageUrl.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = stringResource(R.string.community_wiki_image_description),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    label = { Text(stringResource(R.string.community_wiki_article_content_label)) },
                    placeholder = { Text(stringResource(R.string.community_wiki_article_content_placeholder)) },
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 10,
                )

                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = {
                        val finalTitle = title.trim()
                        val finalContent = content.trim()
                        if (finalTitle.isNotBlank() && finalContent.isNotBlank() && !savingArticle && !uploadingImage) {
                            savingArticle = true
                            scope.launch {
                                try {
                                    val created = withContext(Dispatchers.IO) {
                                        repository.createArticle(
                                            title = finalTitle,
                                            content = finalContent,
                                            tags = tags.trim(),
                                            imageUrl = imageUrl.trim()
                                        )
                                    }
                                    articles = listOf(created) + articles
                                    showCreateSheet = false
                                    resetCreateForm()
                                } finally {
                                    savingArticle = false
                                }
                            }
                        }
                    },
                    enabled = title.trim().isNotBlank() && content.trim().isNotBlank() && !savingArticle && !uploadingImage,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                ) {
                    if (savingArticle) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.community_wiki_publish_article), color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun WikiArticleLoadErrorState(
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Description,
            contentDescription = null,
            tint = Color(0xFFB91C1C),
            modifier = Modifier.size(40.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.community_wiki_load_error_title),
            fontSize = 16.sp,
            fontWeight = FontWeight.Black,
            color = Color(0xFF991B1B),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            fontSize = 14.sp,
            color = Color(0xFF64748B),
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
        ) {
            Text(stringResource(R.string.common_retry))
        }
    }
}

@Composable
private fun WikiArticleInlineError(
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFFFF1F2), RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = message,
            color = Color(0xFF991B1B),
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
        ) {
            Text(stringResource(R.string.common_retry))
        }
    }
}

@Composable
private fun ArticleFeedCard(
    article: Article,
    liking: Boolean,
    onLike: () -> Unit,
    onOpenComments: () -> Unit,
    onDoctorClick: (Article) -> Unit,
) {
    val tags = article.tags?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }?.take(4).orEmpty()
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (article.authorRole == "DOCTOR" && article.authorId != null) {
                            Modifier.clickable(role = Role.Button) { onDoctorClick(article) }
                        } else Modifier
                    )
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDBEAFE)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text((article.authorName ?: "C").take(1), color = PrimaryBlue, fontSize = 16.sp, fontWeight = FontWeight.Black)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(article.authorName ?: stringResource(R.string.community_wiki_default_doctor), fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A))
                        if (article.authorRole == "DOCTOR") {
                            Spacer(modifier = Modifier.width(5.dp))
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF0EA5E9), modifier = Modifier.size(15.dp))
                        }
                    }
                    Text(article.authorSpecialty ?: stringResource(R.string.community_wiki_default_specialty), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF94A3B8))
                }
            }

            Text(
                article.title,
                modifier = Modifier.padding(horizontal = 14.dp),
                fontSize = 19.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFF0F172A),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                article.content,
                modifier = Modifier.padding(horizontal = 14.dp),
                fontSize = 14.sp,
                color = Color(0xFF475569),
                lineHeight = 21.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            if (article.imageUrl?.isNotBlank() == true) {
                Spacer(modifier = Modifier.height(12.dp))
                AsyncImage(
                    model = article.imageUrl,
                    contentDescription = article.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                )
            }

            if (tags.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tags.forEach { tag ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFF1F5F9))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text("#$tag", fontSize = 12.sp, fontWeight = FontWeight.Black, color = PrimaryBlue)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    if (article.likeCount > 0) stringResource(R.string.community_wiki_like_count, article.likeCount) else stringResource(R.string.community_wiki_no_likes),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                )
                Text(
                    if (article.commentCount > 0) stringResource(R.string.community_wiki_comment_count, article.commentCount) else stringResource(R.string.community_wiki_no_comments),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(horizontal = 14.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClick = onLike)
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (article.likedByMe) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = null,
                        tint = if (article.likedByMe) Color(0xFFEF4444) else Color(0xFF64748B),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (liking) stringResource(R.string.community_wiki_liking) else stringResource(R.string.community_wiki_like),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        color = if (article.likedByMe) Color(0xFFEF4444) else Color(0xFF64748B),
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClick = onOpenComments)
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Message,
                        contentDescription = null,
                        tint = Color(0xFF64748B),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.community_wiki_comments_title), fontSize = 14.sp, fontWeight = FontWeight.Black, color = Color(0xFF64748B))
                }
            }
        }
    }
}

@Composable
private fun CommentRow(comment: ArticleComment, onDoctorClick: (Long) -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(0xFFDBEAFE)),
            contentAlignment = Alignment.Center,
        ) {
            Text((comment.authorName ?: stringResource(R.string.community_wiki_default_initial)).take(1), color = PrimaryBlue, fontSize = 13.sp, fontWeight = FontWeight.Black)
        }
        Spacer(modifier = Modifier.width(9.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFFF8FAFC))
                .padding(horizontal = 11.dp, vertical = 9.dp),
        ) {
            Row(
                modifier = Modifier
                    .then(
                        if (comment.authorRole == "DOCTOR" && comment.authorId != null) {
                            Modifier.clickable(role = Role.Button) { onDoctorClick(comment.authorId) }
                        } else Modifier
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(comment.authorName ?: stringResource(R.string.community_wiki_default_user), fontSize = 13.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A))
                if (comment.authorRole == "DOCTOR") {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF0EA5E9), modifier = Modifier.size(13.dp))
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(comment.content, fontSize = 14.sp, color = Color(0xFF334155), lineHeight = 20.sp)
        }
    }
}
