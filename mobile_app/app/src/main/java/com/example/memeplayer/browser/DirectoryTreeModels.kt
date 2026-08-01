package com.example.memeplayer.browser

import android.net.Uri
import java.io.File

data class DirectoryVideoEntry(
    val uniqueId: String,
    val name: String,
    val relativeDirectoryPath: String,
    val file: File? = null,
    val uri: Uri? = null,
    val sizeBytes: Long = 0L
)

data class DirectoryTreeNode(
    val key: String,
    val name: String,
    val relativePath: String,
    val file: File? = null,
    val uri: Uri? = null,
    val childDirectories: List<DirectoryTreeNode>,
    val directVideos: List<DirectoryVideoEntry>,
    val allVideos: List<DirectoryVideoEntry>
) {
    val totalVideoCount: Int
        get() = allVideos.size

    val totalFolderCount: Int
        get() = childDirectories.sumOf { 1 + it.totalFolderCount }
}

fun indexDirectoryTree(root: DirectoryTreeNode): Map<String, DirectoryTreeNode> {
    val index = linkedMapOf<String, DirectoryTreeNode>()
    val stack = ArrayDeque<DirectoryTreeNode>()
    stack.add(root)
    while (stack.isNotEmpty()) {
        val node = stack.removeLast()
        index[node.key] = node
        node.childDirectories.forEach { stack.add(it) }
    }
    return index
}
