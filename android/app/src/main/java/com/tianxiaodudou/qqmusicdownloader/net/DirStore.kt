package com.tianxiaodudou.qqmusicdownloader.net

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

/** 下载目录：用系统文件选择器（SAF）授权一棵树，权限持久化，重启后仍可写。 */
object DirStore {

    private const val PREFS = "download_dir"
    private const val KEY = "tree_uri"

    fun get(context: Context): Uri? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return null
        return Uri.parse(raw)
    }

    fun save(context: Context, uri: Uri) {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, uri.toString()).apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }

    /** 写入结果：给用户看的路径 + 真实的 document uri（播放本地文件要用它）。 */
    data class Written(val displayPath: String, val uri: Uri)

    /** 把文件写进选定目录，返回展示路径与 document uri。 */
    fun write(context: Context, tree: Uri, name: String, mime: String, from: java.io.File): Written {
        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val doc = DocumentsContract.createDocument(resolver, parent, mime, name)
            ?: throw IllegalStateException("选定的目录不可写，请重新选择")
        resolver.openOutputStream(doc)?.use { out -> from.inputStream().copyTo(out) }
            ?: throw IllegalStateException("写入失败")
        return Written(displayPath(context, tree) + "/" + name, doc)
    }

    private fun displayPath(context: Context, tree: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull().orEmpty()
        val parts = docId.split(":", limit = 2)
        return if (parts.size == 2 && parts[1].isNotEmpty()) parts[1] else "已选目录"
    }

    /** 目录里的一个文件（只列一层，不递归）。 */
    data class Doc(val name: String, val uri: Uri, val size: Long)

    /** 删除目录里的一个文件（SAF）。 */
    fun delete(context: Context, uri: Uri): Boolean = runCatching {
        DocumentsContract.deleteDocument(context.contentResolver, uri)
    }.getOrDefault(false)

    /** 列出下载目录下的文件，用于把旧文件 / 手动放进去的文件补进本地曲库。 */
    fun list(context: Context, tree: Uri): List<Doc> {
        val out = ArrayList<Doc>()
        runCatching {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(
                tree,
                DocumentsContract.getTreeDocumentId(tree),
            )
            val proj = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
            )
            context.contentResolver.query(children, proj, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val size = runCatching { c.getLong(2) }.getOrDefault(0L)
                    out.add(Doc(name, DocumentsContract.buildDocumentUriUsingTree(tree, id), size))
                }
            }
        }
        return out
    }
}
