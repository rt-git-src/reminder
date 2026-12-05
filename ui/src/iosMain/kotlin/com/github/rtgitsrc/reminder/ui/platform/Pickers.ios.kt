@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.rtgitsrc.reminder.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTType
import platform.darwin.NSObject

private fun currentController(): UIViewController? {
    var controller = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (controller?.presentedViewController != null) {
        controller = controller.presentedViewController
    }
    return controller
}

private class DocumentPickerDelegate(
    private val onResult: (String?) -> Unit,
) : NSObject(), UIDocumentPickerDelegateProtocol {

    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
        // asCopy=true gives us an app-owned copy, not a security-scoped provider URL.
        onResult(url?.path?.let { "import:$it" })
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        onResult(null)
    }
}

private fun yamlTypes(): List<UTType> = listOfNotNull(
    UTType.typeWithFilenameExtension("yaml"),
    UTType.typeWithFilenameExtension("yml"),
    UTType.typeWithIdentifier("public.text"),
)

@Composable
actual fun rememberCreateYamlLauncher(onResult: (String?) -> Unit): (String) -> Unit {
    return remember(onResult) {
        { suggestedName: String ->
            val path = NSTemporaryDirectory() + suggestedName
            // The file store presents the export picker only after writing has
            // completed, so export never races the asynchronous Room read.
            onResult("export:$path")
        }
    }
}

@Composable
actual fun rememberOpenYamlLauncher(onResult: (String?) -> Unit): () -> Unit {
    val delegate = remember { DocumentPickerDelegate(onResult) }
    return remember(delegate) {
        {
            val controller = UIDocumentPickerViewController(
                forOpeningContentTypes = yamlTypes(),
                asCopy = true,
            )
            controller.delegate = delegate
            currentController()?.presentViewController(controller, animated = true, completion = null)
        }
    }
}
