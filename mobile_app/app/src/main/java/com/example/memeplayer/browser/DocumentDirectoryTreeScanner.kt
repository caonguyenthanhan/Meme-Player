package com.example.memeplayer.browser

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.util.LinkedHashMap
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object DocumentDirectoryTreeScanner {
    private val videoExtensions = setOf("mp4", "avi", "mkv", "mov", "wmv", "flv", "webm", "m4v", "3gp")
    private val cache = ConcurrentHashMap<String, DirectoryTreeNode>()

    fun invalidateAll() {
        cache.clear()
    }

    fun scan(context: Context, rootUri: Uri, forceRefresh: Boolean = false): DirectoryTreeNode? {
        val cacheKey = rootUri.toString()
        if (forceRefresh) {
            cache.remove(cacheKey)
        } else {
            cache[cacheKey]?.let { return it }
        }
        val rootDirectory = DocumentFile.fromTreeUri(context, rootUri) ?: return null
        if (!rootDirectory.isDirectory) return null
        return buildNode(
            currentDirectory = rootDirectory,
            relativePath = "",
            visitedDirectories = mutableSetOf()
        )?.also { cache[cacheKey] = it }
    }

    private fun buildNode(
        currentDirectory: DocumentFile,
        relativePath: String,
        visitedDirectories: MutableSet<String>
    ): DirectoryTreeNode? {
        val directoryKey = currentDirectory.uri.toString()
        if (!visitedDirectories.add(directoryKey)) return null

        val childDirectories = mutableListOf<DirectoryTreeNode>()
        val directVideos = mutableListOf<DirectoryVideoEntry>()
        val children = currentDirectory.listFiles()
            .filter { it.isDirectory || isVideoFile(it) }
            .sortedWith(compareBy<DocumentFile> { !it.isDirectory }.thenBy { (it.name ?: "").lowercase(Locale.ROOT) })

        for (child in children) {
            when {
                child.isDirectory -> {
                    val childName = child.name ?: "Folder"
                    val childRelativePath = if (relativePath.isBlank()) {
                        childName
                    } else {
                        "$relativePath/$childName"
                    }
                    buildNode(child, childRelativePath, visitedDirectories)?.let(childDirectories::add)
                }
                child.isFile && isVideoFile(child) -> {
                    directVideos.add(
                        DirectoryVideoEntry(
                            uniqueId = child.uri.toString(),
                            name = child.name ?: "Video",
                            relativeDirectoryPath = relativePath,
                            uri = child.uri,
                            sizeBytes = child.length()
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

        return DirectoryTreeNode(
            key = directoryKey,
            name = currentDirectory.name ?: "USB",
            relativePath = relativePath,
            uri = currentDirectory.uri,
            childDirectories = childDirectories,
            directVideos = directVideos,
            allVideos = aggregatedVideos.values.toList()
        )
    }

    private fun isVideoFile(file: DocumentFile): Boolean {
        val name = file.name?.lowercase(Locale.ROOT) ?: return false
        val extension = name.substringAfterLast('.', missingDelimiterValue = "")
        return file.isFile && extension in videoExtensions
    }
}
