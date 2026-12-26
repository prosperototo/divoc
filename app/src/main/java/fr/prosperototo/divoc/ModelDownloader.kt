package fr.prosperototo.divoc

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object ModelDownloader {

    const val MODEL_NAME = "ggml-large-v3-turbo-q5_0.bin"
    private const val MODEL_URL =
        "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/$MODEL_NAME"

    fun ensureModel(context: Context, onProgress: (Long, Long) -> Unit): File {
        val dir = File(context.filesDir, "models")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        deleteObsoleteModels(dir)

        val modelFile = File(dir, MODEL_NAME)
        if (modelFile.exists() && modelFile.length() > 0) {
            return modelFile
        }

        val tmpFile = File(dir, "$MODEL_NAME.tmp")
        if (tmpFile.exists()) {
            tmpFile.delete()
        }

        val connection = URL(MODEL_URL).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = true
        connection.connectTimeout = 30_000
        connection.readTimeout = 30_000
        connection.connect()

        val totalBytes = connection.contentLengthLong
        var lastReportedMb = -1L
        connection.inputStream.use { input ->
            FileOutputStream(tmpFile).use { output ->
                val buffer = ByteArray(256 * 1024)
                var downloaded = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    val downloadedMb = downloaded / (1024 * 1024)
                    if (downloadedMb != lastReportedMb) {
                        lastReportedMb = downloadedMb
                        onProgress(downloadedMb, totalBytes / (1024 * 1024))
                    }
                }
            }
        }
        connection.disconnect()

        if (totalBytes > 0 && tmpFile.length() != totalBytes) {
            tmpFile.delete()
            throw IOException("Téléchargement incomplet")
        }
        if (!tmpFile.renameTo(modelFile)) {
            throw IOException("Impossible de finaliser le fichier du modèle")
        }
        return modelFile
    }

    private fun deleteObsoleteModels(dir: File) {
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name != MODEL_NAME &&
                (file.name.endsWith(".bin") || file.name.endsWith(".tmp"))
            ) {
                file.delete()
            }
        }
    }
}
