package uz.darkmora.app.data

import android.content.Context
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Temporary files only: downloaded episodes live elsewhere and are never touched here. */
object AppStorage {
    suspend fun cacheSize(context: Context): Long = withContext(Dispatchers.IO) {
        context.cacheDir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
    }

    @OptIn(ExperimentalCoilApi::class)
    suspend fun clearCache(context: Context) = withContext(Dispatchers.IO) {
        val loader = context.imageLoader
        loader.memoryCache?.clear()
        // Coil keeps a journal in its folder, so it has to empty that folder itself.
        val imageDir = loader.diskCache?.directory?.toFile()
        loader.diskCache?.clear()
        context.cacheDir.listFiles()?.forEach { file ->
            if (file != imageDir) file.deleteRecursively()
        }
    }
}
