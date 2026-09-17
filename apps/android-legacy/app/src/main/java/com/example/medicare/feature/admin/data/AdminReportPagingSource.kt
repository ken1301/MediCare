package com.example.medicare.feature.admin.data

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.example.medicare.feature.admin.data.repository.AdminRepository

class AdminReportPagingSource(
    private val repository: AdminRepository,
) : PagingSource<Int, AdminReportSummaryResponse>() {

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, AdminReportSummaryResponse> {
        val page = params.key ?: 0
        val pageSize = params.loadSize.coerceAtLeast(20)
        return runCatching {
            val response = repository.getPendingReportsPage(page = page, size = pageSize)
            LoadResult.Page(
                data = response.content,
                prevKey = if (page == 0) null else page - 1,
                nextKey = if (response.last) null else page + 1,
            )
        }.getOrElse { error ->
            LoadResult.Error(error)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, AdminReportSummaryResponse>): Int? {
        return state.anchorPosition?.let { anchorPosition ->
            state.closestPageToPosition(anchorPosition)?.prevKey?.plus(1)
                ?: state.closestPageToPosition(anchorPosition)?.nextKey?.minus(1)
        }
    }
}
