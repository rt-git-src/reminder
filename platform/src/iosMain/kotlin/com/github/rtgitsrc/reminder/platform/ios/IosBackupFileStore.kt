@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.rtgitsrc.reminder.platform.ios

import com.github.rtgitsrc.reminder.domain.backup.BackupFileStore
import com.github.rtgitsrc.reminder.domain.backup.BackupLimits
import kotlinx.cinterop.BetaInteropApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSDate
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.fileHandleForReadingAtPath
import platform.Foundation.timeIntervalSinceNow
import platform.Foundation.writeToFile
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

class IosBackupFileStore : BackupFileStore {
    // UIKit holds delegates weakly. Accessed only on Main.
    private val exportDelegates = mutableSetOf<UIDocumentPickerDelegateProtocol>()

    suspend fun cleanupStaleFiles() = withContext(Dispatchers.IO) { cleanupStaleExports("") }

    override suspend fun write(handle: String, text: String) {
        require(handle.startsWith("export:"))
        val path = handle.removePrefix("export:")
        try {
            withContext(Dispatchers.IO) {
                cleanupStaleExports(path)
                BackupLimits.checkBytes(text.encodeToByteArray().size)
                check(
                    @OptIn(BetaInteropApi::class)
                    NSString.create(string = text).writeToFile(
                        path = path,
                        atomically = true,
                        encoding = NSUTF8StringEncoding,
                        error = null,
                    )
                ) { "Could not write backup file" }
            }
            withContext(Dispatchers.Main) { export(NSURL.fileURLWithPath(path)) }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                NSFileManager.defaultManager.removeItemAtPath(path, error = null)
            }
        }
    }

    override suspend fun read(handle: String): String = withContext(Dispatchers.IO) {
        // The picker uses asCopy=true: provider coordination/download occurs before
        // returning an app-owned file. Never reconstruct a security-scoped URL.
        require(handle.startsWith("import:"))
        val path = handle.removePrefix("import:")
        try {
            val file = NSFileHandle.fileHandleForReadingAtPath(path) ?: error("Could not open backup")
            try {
                val data = file.readDataUpToLength((BackupLimits.MAX_BYTES + 1).toULong(), error = null)
                    ?: error("Could not read backup")
                BackupLimits.checkBytes(data.length.toInt())
                @Suppress("CAST_NEVER_SUCCEEDS")
                @OptIn(BetaInteropApi::class)
                NSString.create(data = data, encoding = NSUTF8StringEncoding) as? String ?: error("Backup is not UTF-8")
            } finally {
                file.closeAndReturnError(null)
            }
        } finally {
            NSFileManager.defaultManager.removeItemAtPath(path, error = null)
        }
    }

    private fun cleanupStaleExports(current: String) {
        val manager = NSFileManager.defaultManager
        val directory = NSTemporaryDirectory()
        manager.contentsOfDirectoryAtPath(directory, error = null).orEmpty()
            .filterIsInstance<String>().filter { it.startsWith("reminder-backup-") && it.endsWith(".yaml") }
            .sorted().take(100)
            .forEach { name ->
                val path = directory + name
                val modified = manager.attributesOfItemAtPath(path, error = null)
                    ?.get(NSFileModificationDate) as? NSDate
                if (path != current && modified != null && modified.timeIntervalSinceNow < -86_400) {
                    manager.removeItemAtPath(path, error = null)
                }
            }
    }

    private suspend fun export(url: NSURL) = suspendCancellableCoroutine<Unit> { continuation ->
        var presenter = UIApplication.sharedApplication.keyWindow?.rootViewController
        while (presenter?.presentedViewController != null) presenter = presenter.presentedViewController
        val host = checkNotNull(presenter) { "No document picker presenter" }
        val controller = UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
        val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                exportDelegates.remove(this)
                if (continuation.isActive) continuation.resume(Unit)
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                exportDelegates.remove(this)
                if (continuation.isActive) continuation.resume(Unit)
            }
        }
        controller.delegate = delegate
        exportDelegates.add(delegate)
        continuation.invokeOnCancellation {
            dispatch_async(dispatch_get_main_queue()) {
                controller.delegate = null
                controller.dismissViewControllerAnimated(false, completion = null)
                exportDelegates.remove(delegate)
            }
        }
        host.presentViewController(controller, animated = true, completion = null)
    }
}
