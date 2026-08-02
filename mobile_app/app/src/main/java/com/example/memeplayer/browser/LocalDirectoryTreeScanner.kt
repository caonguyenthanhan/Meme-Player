package com.example.memeplayer.browser

import com.example.memeplayer.RandomVideoPicker
import java.io.File
import java.util.LinkedHashMap
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object LocalDirectoryTreeScanner {
    private val cache = ConcurrentHashMap<String, DirectoryTreeNode>()

    fun invalidateAll() {
        cache.clear()
    }

    fun scan(root: File, forceRefresh: Boolean = false): DirectoryTreeNode? {
        if (!root.exists() || !root.isDirectory || !root.canRead()) return null
        val canonicalRoot = safeCanonical(root)
        val cacheKey = canonicalRoot.absolutePath
        if (forceRefresh) {
            cache.remove(cacheKey)
        } else {
            cache[cacheKey]?.let { return it }
        }
        return buildNode(
            scanRoot = canonicalRoot,
            currentDirectory = canonicalRoot,
            visitedDirectories = mutableSetOf()
        )?.also { cache[cacheKey] = it }
    }

    private fun buildNode(
        scanRoot: File,
        currentDirectory: File,
        visitedDirectories: MutableSet<String>
    ): DirectoryTreeNode? {
        val canonicalDirectory = safeCanonical(currentDirectory)
        val directoryKey = canonicalDirectory.absolutePath
        if (!visitedDirectories.add(directoryKey)) return null

        val childDirectories = mutableListOf<DirectoryTreeNode>()
        val directVideos = mutableListOf<DirectoryVideoEntry>()
        val children = canonicalDirectory.listFiles()
            ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
            ?: emptyList()

        for (child in children) {
            when {
                child.isDirectory -> {
                    buildNode(scanRoot, child, visitedDirectories)?.let(childDirectories::add)
                }
                RandomVideoPicker.isVideoFile(child) -> {
                    val canonicalVideo = safeCanonical(child)
                    val relativeDirectoryPath = relativeDirectoryPath(scanRoot, canonicalDirectory)
                    directVideos.add(
                        DirectoryVideoEntry(
                            uniqueId = canonicalVideo.absolutePath,
                            name = canonicalVideo.name,
                            relativeDirectoryPath = relativeDirectoryPath,
                            file = canonicalVideo,
                            sizeBytes = canonicalVideo.length()
                        )
                    )
                }
            }
        }

        val aggregatedVideos = LinkedHashMap<String, DirectoryVideoEntry>()
        directVideos.forEach { aggregatedVideos.putIfAbsent(it.uniqueId, it) }
        childDirectories.forEach { child ->
            child.allVideos.forEach { video ->
                aggregatedVideos.putIfAbsent(video.uniqueId, video)
            }
        }

        val relativePath = if (scanRoot.absolutePath == canonicalDirectory.absolutePath) {
            ""
        } else {
            safeRelativePath(scanRoot, canonicalDirectory)
        }

        return DirectoryTreeNode(
            key = directoryKey,
            name = canonicalDirectory.name.ifBlank { canonicalDirectory.absolutePath },
            relativePath = relativePath,
            file = canonicalDirectory,
            childDirectories = childDirectories,
            directVideos = directVideos,
            allVideos = aggregatedVideos.values.toList()
        )
    }

    private fun relativeDirectoryPath(scanRoot: File, currentDirectory: File): String {
        return if (scanRoot.absolutePath == currentDirectory.absolutePath) {
            ""
        } else {
            safeRelativePath(scanRoot, currentDirectory)
        }
    }

    private fun safeRelativePath(scanRoot: File, target: File): String {
        return try {
            target.relativeTo(scanRoot).invariantSeparatorsPath
        } catch (_: IllegalArgumentException) {
            target.absolutePath
        }
    }

    private fun safeCanonical(file: File): File {
        return try {
            file.canonicalFile
        } catch (_: Exception) {
            file.absoluteFile
        }
    }
}
