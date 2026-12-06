package com.vibe.photomemo.data

import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class MemoStore(private val file: File) {

    /**
     * ok는 "기존 기록을 정상적으로 읽었다"는 뜻이다.
     * false일 때 사진 정리를 하면 안 된다(기록이 비어 보여 사진을 전부 지울 수 있음).
     */
    data class Loaded(val data: MemoData, val ok: Boolean)

    fun load(): Loaded {
        read(file)?.let { return Loaded(it, true) }
        val backup = read(backupFile())
        if (backup != null) {
            // 백업으로 복구했으면 다음 저장이 손상본을 덮지 않도록 원본도 되돌린다.
            runCatching { backupFile().copyTo(file, overwrite = true) }
            return Loaded(backup, true)
        }
        return Loaded(MemoData(), ok = false)
    }

    fun save(data: MemoData) {
        val dir = file.parentFile ?: return
        dir.mkdirs()
        val tmp = File(dir, "${file.name}.tmp")
        tmp.outputStream().use { out ->
            out.write(json.encodeToString(MemoData.serializer(), data).toByteArray())
            out.flush()
            out.fd.sync()
        }
        if (file.exists()) runCatching { file.copyTo(backupFile(), overwrite = true) }
        runCatching {
            Files.move(
                tmp.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        }.getOrElse {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun read(source: File): MemoData? =
        if (!source.exists()) null else decode(source.readText())

    private fun backupFile(): File = File(file.parentFile, "${file.name}.bak")

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
        }

        fun encode(data: MemoData): String = json.encodeToString(MemoData.serializer(), data)

        fun decode(text: String): MemoData? =
            runCatching { json.decodeFromString(MemoData.serializer(), text) }.getOrNull()
    }
}
