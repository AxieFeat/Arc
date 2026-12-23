package arc.asset

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal suspend fun checkAssetPath(path: String) {
    currentCoroutineContext().ensureActive()

    require(path.none { it == '\\' || it == ':' || it == '\u0000' }) { "Invalid asset path: $path" }
    require(path.split('/').none { it.isEmpty() || it == "." || it == ".." }) { "Invalid asset path: $path" }
}
