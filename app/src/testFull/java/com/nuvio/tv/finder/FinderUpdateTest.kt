package com.nuvio.tv.finder

import com.nuvio.tv.data.remote.api.GitHubReleaseApi
import com.nuvio.tv.data.remote.dto.GitHubAssetDto
import com.nuvio.tv.data.remote.dto.GitHubReleaseDto
import com.nuvio.tv.updater.UpdateChannel
import com.nuvio.tv.updater.UpdateRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Response

class FinderUpdateTest {
    @Test
    fun `stable and beta both fetch the fork's APKs`() = runTest {
        val api = mockk<GitHubReleaseApi>()
        val stable = GitHubReleaseDto(
            tagName = "2.0.0",
            assets = listOf(GitHubAssetDto("app-full-universal-release.apk", "https://example.org/stable.apk"))
        )
        val beta = stable.copy(
            tagName = "2.1.0-beta.1", prerelease = true,
            assets = listOf(GitHubAssetDto("app-full-armeabi-v7a-release.apk", "https://example.org/beta.apk"))
        )
        coEvery { api.getLatestRelease("YgorPerez", "finder-tv") } returns Response.success(stable)
        coEvery { api.getReleases("YgorPerez", "finder-tv") } returns Response.success(listOf(stable, beta))
        val updates = UpdateRepository(api)
        assertEquals("https://example.org/stable.apk", updates.getLatestUpdate(UpdateChannel.STABLE).getOrThrow().assetUrl)
        assertEquals("https://example.org/beta.apk", updates.getLatestUpdate(UpdateChannel.BETA).getOrThrow().assetUrl)
    }
}
