package com.example.memeplayer.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import kotlin.io.path.writeText

class LocalDirectoryTreeScannerTest {
    @Test
    fun scan_includes_videos_from_nested_subdirectories() {
        val root = Files.createTempDirectory("deep-scan-root")
        try {
            root.resolve("root-video.mp4").writeText("video")
            val child = Files.createDirectories(root.resolve("FolderB"))
            child.resolve("child-video.mkv").writeText("video")
            val grandChild = Files.createDirectories(child.resolve("FolderC"))
            grandChild.resolve("grand-video.avi").writeText("video")

            val tree = LocalDirectoryTreeScanner.scan(root.toFile())

            assertNotNull(tree)
            assertEquals(3, tree!!.allVideos.size)
            assertEquals(setOf("root-video.mp4", "child-video.mkv", "grand-video.avi"), tree.allVideos.map { it.name }.toSet())
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun scan_builds_folder_tree_with_correct_counts() {
        val root = Files.createTempDirectory("deep-scan-counts")
        try {
            val child = Files.createDirectories(root.resolve("FolderB"))
            child.resolve("child-video.mp4").writeText("video")
            val grandChild = Files.createDirectories(child.resolve("FolderC"))
            grandChild.resolve("grand-video.mp4").writeText("video")

            val tree = LocalDirectoryTreeScanner.scan(root.toFile())
            val folderB = tree!!.childDirectories.single { it.name == "FolderB" }

            assertEquals(1, tree.childDirectories.size)
            assertEquals(2, folderB.totalVideoCount)
            assertEquals(1, folderB.totalFolderCount)
            assertEquals(setOf("FolderB", "FolderB/FolderC"), setOf(folderB.relativePath, folderB.childDirectories.first().relativePath))
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun scan_keeps_aggregated_video_entries_unique() {
        val root = Files.createTempDirectory("deep-scan-unique")
        try {
            root.resolve("root-video.mp4").writeText("video")
            val child = Files.createDirectories(root.resolve("FolderB"))
            child.resolve("child-video.mp4").writeText("video")
            val nested = Files.createDirectories(child.resolve("FolderC"))
            nested.resolve("nested-video.mp4").writeText("video")

            val tree = LocalDirectoryTreeScanner.scan(root.toFile())
            val uniqueIds = tree!!.allVideos.map { it.uniqueId }

            assertEquals(uniqueIds.toSet().size, uniqueIds.size)
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun scan_ignores_non_video_files() {
        val root = Files.createTempDirectory("deep-scan-ignore")
        try {
            root.resolve("readme.txt").writeText("text")
            root.resolve("movie.mp4").writeText("video")
            Files.createDirectories(root.resolve("assets")).resolve("poster.jpg").writeText("image")

            val tree = LocalDirectoryTreeScanner.scan(root.toFile())

            assertNotNull(tree)
            assertEquals(1, tree!!.allVideos.size)
            assertTrue(tree.allVideos.all { it.name.endsWith(".mp4") })
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun invalidateAll_clears_cache_and_picks_up_new_files() {
        val root = Files.createTempDirectory("deep-scan-invalidate")
        try {
            root.resolve("video1.mp4").writeText("video")
            val tree1 = LocalDirectoryTreeScanner.scan(root.toFile())
            assertEquals(1, tree1!!.allVideos.size)

            // Add new video without forceRefresh -> cache returns old tree
            root.resolve("video2.mp4").writeText("video")
            val cachedTree = LocalDirectoryTreeScanner.scan(root.toFile())
            assertEquals(1, cachedTree!!.allVideos.size)

            // Invalidate all -> rescans and sees new video
            LocalDirectoryTreeScanner.invalidateAll()
            val freshTree = LocalDirectoryTreeScanner.scan(root.toFile())
            assertEquals(2, freshTree!!.allVideos.size)
        } finally {
            root.toFile().deleteRecursively()
        }
    }
}
