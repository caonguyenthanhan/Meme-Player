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

    fun invalidate(directory: File) {
        cache.remove(safeNormalized(directory).absolutePath)
    }

    fun scan(root: File, forceRefresh: Boolean = false): DirectoryTreeNode? {
        if (!root.exists() || !root.isDirectory || !root.canRead()) return null
        val normalizedRoot = safeNormalized(root)
        val cacheKey = normalizedRoot.absolutePath
        if (forceRefresh) {
            cache.remove(cacheKey)
        } else {
            cache[cacheKey]?.let { return it }
        }
        return buildNode(
            scanRoot = normalizedRoot,
            currentDirectory = normalizedRoot,
            visitedDirectories = mutableSetOf()
        )?.also { cache[cacheKey] = it }
    }

    private fun buildNode(
        scanRoot: File,
        currentDirectory: File,
        visitedDirectories: MutableSet<String>
    ): DirectoryTreeNode? {
        val normalizedDirectory = safeNormalized(currentDirectory)
        val directoryKey = normalizedDirectory.absolutePath
        if (!visitedDirectories.add(directoryKey)) return null

        val rawChildren = normalizedDirectory.listFiles() ?: emptyArray()
        val childDirFiles = mutableListOf<File>()
        val directVideos = mutableListOf<DirectoryVideoEntry>()
        val relativeDirectoryPath = relativeDirectoryPath(scanRoot, normalizedDirectory)

        for (child in rawChildren) {
            if (child.isDirectory) {
                childDirFiles.add(child)
            } else if (RandomVideoPicker.isVideoFile(child)) {
                val normalizedVideo = safeNormalized(child)
                directVideos.add(
                    DirectoryVideoEntry(
                        uniqueId = normalizedVideo.absolutePath,
                        name = normalizedVideo.name,
                        relativeDirectoryPath = relativeDirectoryPath,
                        file = normalizedVideo,
                        sizeBytes = normalizedVideo.length()
                    )
                )
            }
        }

        // Sort only relevant directories and video files
        childDirFiles.sortBy { it.name.lowercase(Locale.ROOT) }
        directVideos.sortBy { it.name.lowercase(Locale.ROOT) }

        val childDirectories = mutableListOf<DirectoryTreeNode>()
        for (dir in childDirFiles) {
            buildNode(scanRoot, dir, visitedDirectories)?.let(childDirectories::add)
        }

        val aggregatedVideos = LinkedHashMap<String, DirectoryVideoEntry>()
        directVideos.forEach { aggregatedVideos.putIfAbsent(it.uniqueId, it) }
        childDirectories.forEach { child ->
            child.allVideos.forEach { video ->
                aggregatedVideos.putIfAbsent(video.uniqueId, video)
            }
        }

        val relativePath = if (scanRoot.absolutePath == normalizedDirectory.absolutePath) {
            ""
        } else {
            safeRelativePath(scanRoot, normalizedDirectory)
        }

        return DirectoryTreeNode(
            key = directoryKey,
            name = normalizedDirectory.name.ifBlank { normalizedDirectory.absolutePath },
            relativePath = relativePath,
            file = normalizedDirectory,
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

    private fun safeNormalized(file: File): File {
        return file.absoluteFile.normalize()
    }
}
