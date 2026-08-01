package com.example.memeplayer

import android.net.Uri
import java.io.File

data class FileItem(
    val file: File? = null,
    val uri: Uri? = null,
    val displayName: String,
    val isDirectory: Boolean,
    val isParentDirectory: Boolean = false,
    val kind: FileItemKind = if (isDirectory) FileItemKind.Directory else FileItemKind.VideoFile,
    val secondaryText: String = "",
    val metaText: String = "",
    val treeNodeKey: String? = null
)

enum class FileItemKind {
    BrowseFolders,
    UsbStorages,
    ChooseUsbFolder,
    BackToMediaFiles,
    ParentDirectory,
    Directory,
    DocumentParentDirectory,
    DocumentDirectory,
    TreeParentDirectory,
    TreeDirectory,
    VideoFile
}
