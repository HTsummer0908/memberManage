package com.membermanage.app.domain.update

import com.membermanage.app.data.update.AppUpdateClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

class AppUpdateClientTest {

    @Test
    fun `version comparator handles semver and versionCode fallback`() {
        assertTrue(VersionComparator.isNewerVersion("v1.3.0", 4, "1.2.0", 3))
        assertTrue(VersionComparator.isNewerVersion("1.10.0", 10, "1.2.0", 3))
        assertFalse(VersionComparator.isNewerVersion("v1.3.0", 4, "1.3.0", 4))
        assertFalse(VersionComparator.isNewerVersion("1.2.0", 3, "1.3.0", 4))
        assertTrue(VersionComparator.isNewerVersion("1.3.0", 5, "1.3.0", 4))
    }

    @Test
    fun `mirror url helper normalizes and applies prefix without double prefixing`() {
        assertEquals("https://ghfast.top/", MirrorUrlHelper.normalizePrefix("ghfast.top"))
        assertTrue(MirrorUrlHelper.isValidPrefix("gh-proxy.com"))
        assertFalse(MirrorUrlHelper.isValidPrefix("invalid"))

        val origin = "https://github.com/HTsummer0908/memberManage/releases/download/v1.3.0/app.apk"
        val mirrored = MirrorUrlHelper.applyMirror(origin, useMirror = true, mirrorPrefix = "ghfast.top")
        assertEquals("https://ghfast.top/$origin", mirrored)
        assertEquals(mirrored, MirrorUrlHelper.applyMirror(mirrored, useMirror = true, mirrorPrefix = "https://ghfast.top/"))
        assertEquals(origin, MirrorUrlHelper.applyMirror(origin, useMirror = false, mirrorPrefix = "https://ghfast.top/"))
    }

    @Test
    fun `release notes formatter cleans markdown headings and bullets`() {
        val raw = "### 更新内容\r\n- 新增 `GitHub Release` 自动更新\r\n* 修复问题"
        val formatted = ReleaseNotesFormatter.formatForDisplay(raw)
        assertEquals("更新内容\n• 新增 GitHub Release 自动更新\n• 修复问题", formatted)
    }

    @Test
    fun `api fallback prefers release apk over debug apk`() {
        val apiJson = """
            {
              "tag_name": "v1.4.0",
              "name": "MemberManage v1.4.0",
              "published_at": "2026-12-23T08:00:00Z",
              "body": "- 稳定版本",
              "html_url": "https://github.com/HTsummer0908/memberManage/releases/tag/v1.4.0",
              "assets": [
                {
                  "name": "MemberManage-v1.4.0-debug.apk",
                  "size": 18000000,
                  "browser_download_url": "https://example.com/debug.apk"
                },
                {
                  "name": "MemberManage-v1.4.0-release.apk",
                  "size": 12000000,
                  "browser_download_url": "https://example.com/release.apk"
                }
              ]
            }
        """.trimIndent()

        val info = UpdateJsonParser.parseGitHubReleaseApi(
            rawJson = apiJson,
            localVersionName = "1.3.0",
            localVersionCode = 4,
            fallbackHtmlUrl = "https://github.com/HTsummer0908/memberManage/releases/latest"
        )

        assertTrue(info.hasNewVersion)
        assertEquals("MemberManage-v1.4.0-release.apk", info.apkFileName)
        assertEquals("https://example.com/release.apk", info.downloadUrl)
    }

    @Test
    fun `http client fetches manifest falls back on 404 and verifies sha256 on download`() {
        val apkBytes = ByteArray(64 * 1024) { idx -> (idx % 251).toByte() }
        val sha256 = MessageDigest.getInstance("SHA-256")
            .digest(apkBytes)
            .joinToString("") { b -> "%02x".format(Locale.ROOT, b) }

        val serverSocket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val baseUrl = "http://127.0.0.1:$port"
        val manifestMode = AtomicReference("ok")
        val running = AtomicBoolean(true)

        val serverThread = thread(start = true, isDaemon = true) {
            while (running.get()) {
                val socket = runCatching { serverSocket.accept() }.getOrNull() ?: break
                try {
                    socket.soTimeout = 5000
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    val requestLine = reader.readLine() ?: ""
                    while (true) {
                        val header = reader.readLine() ?: break
                        if (header.isEmpty()) break
                    }
                    val path = requestLine.split(" ").getOrNull(1) ?: "/"
                    val out = socket.getOutputStream()

                    fun sendResponse(status: String, contentType: String, body: ByteArray, extraHeaders: String = "") {
                        val header = buildString {
                            append("HTTP/1.1 $status\r\n")
                            append("Content-Type: $contentType\r\n")
                            append("Content-Length: ${body.size}\r\n")
                            append("Connection: close\r\n")
                            append(extraHeaders)
                            append("\r\n")
                        }
                        out.write(header.toByteArray(Charsets.US_ASCII))
                        if (body.isNotEmpty()) out.write(body)
                        out.flush()
                    }

                    when (path) {
                        "/latest.json" -> {
                            when (manifestMode.get()) {
                                "404" -> sendResponse("404 Not Found", "text/plain", ByteArray(0))
                                "html" -> sendResponse("200 OK", "text/html", "<!DOCTYPE html><html></html>".toByteArray(Charsets.UTF_8))
                                else -> {
                                    val jsonBody = """
                                        {
                                          "tagName": "v1.4.0",
                                          "versionCode": 5,
                                          "versionName": "1.4.0",
                                          "title": "MemberManage v1.4.0",
                                          "publishedAt": "2026-12-23T08:00:00Z",
                                          "releaseNotes": "- 新增功能\n- 性能优化",
                                          "apkFileName": "MemberManage-v1.4.0-release.apk",
                                          "apkSize": ${apkBytes.size},
                                          "apkSha256": "$sha256",
                                          "downloadUrl": "$baseUrl/redirect-apk"
                                        }
                                    """.trimIndent().toByteArray(Charsets.UTF_8)
                                    sendResponse("200 OK", "application/json; charset=utf-8", jsonBody)
                                }
                            }
                        }
                        "/api-latest" -> {
                            val apiBody = """
                                {
                                  "tag_name": "v1.5.0",
                                  "name": "Fallback API Release",
                                  "published_at": "2026-12-24T00:00:00Z",
                                  "body": "- API 兜底命中",
                                  "assets": [
                                    {
                                      "name": "MemberManage-v1.5.0-release.apk",
                                      "size": ${apkBytes.size},
                                      "browser_download_url": "$baseUrl/apk-binary"
                                    }
                                  ]
                                }
                            """.trimIndent().toByteArray(Charsets.UTF_8)
                            sendResponse("200 OK", "application/json; charset=utf-8", apiBody)
                        }
                        "/redirect-apk" -> {
                            sendResponse(
                                status = "302 Found",
                                contentType = "text/plain",
                                body = ByteArray(0),
                                extraHeaders = "Location: $baseUrl/apk-binary\r\n"
                            )
                        }
                        "/apk-binary" -> {
                            sendResponse("200 OK", "application/octet-stream", apkBytes)
                        }
                        else -> {
                            sendResponse("404 Not Found", "text/plain", ByteArray(0))
                        }
                    }
                } finally {
                    runCatching { socket.close() }
                }
            }
        }

        val tempDir = Files.createTempDirectory("update_test_").toFile()
        try {
            val client = AppUpdateClient(
                manifestUrl = "$baseUrl/latest.json",
                apiUrl = "$baseUrl/api-latest",
                releasesPageUrl = "$baseUrl/releases"
            )

            val manifestUpdate = client.fetchLatestUpdate("1.3.0", 4, useMirror = false, mirrorPrefix = "")
            assertTrue(manifestUpdate.hasNewVersion)
            assertEquals("1.4.0", manifestUpdate.versionName)
            assertEquals(sha256, manifestUpdate.apkSha256)

            var lastProgress = 0L
            val downloaded = client.downloadAndVerifyApk(
                update = manifestUpdate,
                updatesDir = tempDir,
                useMirror = false,
                mirrorPrefix = "",
                onProgress = { d, _ -> lastProgress = d }
            )
            assertTrue(downloaded.exists())
            assertEquals(apkBytes.size.toLong(), downloaded.length())
            assertEquals(apkBytes.size.toLong(), lastProgress)

            // Verify SHA-256 tamper rejection cleans temp artifacts
            val tamperedUpdate = manifestUpdate.copy(apkSha256 = "0".repeat(64))
            var threwSecurity = false
            try {
                client.downloadAndVerifyApk(
                    update = tamperedUpdate,
                    updatesDir = tempDir,
                    useMirror = false,
                    mirrorPrefix = "",
                    onProgress = { _, _ -> }
                )
            } catch (_: SecurityException) {
                threwSecurity = true
            }
            assertTrue(threwSecurity)
            assertTrue((tempDir.listFiles() ?: emptyArray<File>()).isEmpty())

            // Verify 404 on manifest falls back cleanly to GitHub API format
            manifestMode.set("404")
            val apiFallbackUpdate = client.fetchLatestUpdate("1.3.0", 4, useMirror = false, mirrorPrefix = "")
            assertTrue(apiFallbackUpdate.hasNewVersion)
            assertEquals("1.5.0", apiFallbackUpdate.versionName)

            // Verify HTML interstitial response produces clear error instead of raw JSON exception
            manifestMode.set("html")
            val badApiClient = AppUpdateClient(
                manifestUrl = "$baseUrl/latest.json",
                apiUrl = "$baseUrl/not-found",
                releasesPageUrl = "$baseUrl/releases"
            )
            var htmlMessage = ""
            try {
                badApiClient.fetchLatestUpdate("1.3.0", 4, useMirror = false, mirrorPrefix = "")
            } catch (e: Exception) {
                htmlMessage = e.message.orEmpty()
            }
            assertTrue(htmlMessage.contains("非 JSON"))
        } finally {
            running.set(false)
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000) }
            tempDir.deleteRecursively()
        }
    }
}
