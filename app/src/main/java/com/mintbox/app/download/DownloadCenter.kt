package com.mintbox.app.download

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.mintbox.app.App
import com.mintbox.app.core.Dates
import com.mintbox.app.core.safeName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

enum class TaskState { QUEUED, RUNNING, PAUSED, DONE, ERROR }

class DTask(
    val id: Long,
    val title: String,
    val kind: String,
    val fileName: String
) {
    var state by mutableStateOf(TaskState.QUEUED)
    var progress by mutableFloatStateOf(0f)
    var detail by mutableStateOf("排队中")
    var savedTo by mutableStateOf("")
}

data class DownReq(
    val url: String,
    val headers: Map<String, String>,
    val isHls: Boolean,
    val ext: String,
    val mime: String,
    val kind: String
)

object DownloadCenter {

    val tasks = mutableStateListOf<DTask>()
    data class DoneInfo(val name: String, val path: String)
    val doneNotices = mutableStateListOf<DoneInfo>()

    fun clearDoneNotices() {
        doneNotices.clear()
    }

    private fun markDone(task: DTask) {
        task.progress = 1f
        task.state = TaskState.DONE
        if (doneNotices.size >= 50) doneNotices.removeAt(0)
        doneNotices.add(DoneInfo(task.fileName, task.savedTo))
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var seq = 0L
    private val jobs = HashMap<Long, Job>()

    fun submit(title: String, baseName: String, req: DownReq): DTask {
        seq += 1
        val name = safeName(Dates.stamp() + "-" + baseName)
        val file = if (name.endsWith(".${req.ext}")) name else "$name.${req.ext}"
        val task = DTask(seq, title, req.kind, file)
        tasks.add(0, task)
        jobs[task.id] = scope.launch { run(task, req) }
        return task
    }

    private val pauseDetails = java.util.concurrent.ConcurrentHashMap<Long, String>()

    fun togglePause(id: Long) {
        val t = tasks.firstOrNull { it.id == id } ?: return
        when (t.state) {
            TaskState.RUNNING, TaskState.QUEUED -> {
                pauseDetails[id] = t.detail
                t.state = TaskState.PAUSED
                t.detail = "已暂停"
            }
            TaskState.PAUSED -> {
                t.state = TaskState.RUNNING
                t.detail = pauseDetails.remove(id) ?: "继续下载…"
            }
            else -> Unit
        }
    }

    private fun checkpoint(task: DTask) {
        if (jobs[task.id]?.isActive == false) throw kotlinx.coroutines.CancellationException("已取消")
        while (task.state == TaskState.PAUSED) {
            java.util.concurrent.locks.LockSupport.parkNanos(100_000_000L)
            if (jobs[task.id]?.isActive == false) throw kotlinx.coroutines.CancellationException("已取消")
        }
    }

    fun cancel(id: Long) {
        val t = tasks.firstOrNull { it.id == id } ?: return
        if (t.state != TaskState.RUNNING && t.state != TaskState.QUEUED && t.state != TaskState.PAUSED) return
        pauseDetails.remove(id)
        t.state = TaskState.ERROR
        t.detail = "已取消"
        jobs[id]?.cancel()
    }

    fun clearFinished() {
        tasks.removeAll { it.state == TaskState.DONE || it.state == TaskState.ERROR }
    }

    private suspend fun run(task: DTask, req: DownReq) {
        val tmp = File(App.ctx.cacheDir, "mb_${task.id}.${req.ext}")
        try {
            task.state = TaskState.RUNNING
            task.detail = "连接中…"
            if (req.isHls) {
                Hls.download(req.url, req.headers, tmp) { p ->
                    checkpoint(task)
                    task.progress = p
                    task.detail = "下载中 ${(p * 100).toInt()}%"
                }
            } else {
                Net.downloadToFile(req.url, req.headers, tmp) { p, msg ->
                    checkpoint(task)
                    task.progress = p
                    task.detail = if (p > 0f) "下载中 ${(p * 100).toInt()}%  $msg" else "下载中 $msg"
                }
            }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            task.detail = "写入相册…"
            task.savedTo = Saver.save(task.fileName, req.mime, req.kind, tmp)
            tmp.delete()
            markDone(task)
            task.detail = "已完成"
        } catch (ce: kotlinx.coroutines.CancellationException) {
            tmp.delete()
            task.state = TaskState.ERROR
            task.detail = "已取消"
        } catch (e: Exception) {
            tmp.delete()
            task.state = TaskState.ERROR
            task.detail = if (jobs[task.id]?.isActive == false) "已取消" else (e.message?.take(80) ?: "下载失败")
        } finally {
            pauseDetails.remove(task.id)
            jobs.remove(task.id)
        }
    }

    /** 视频轨 + 音频轨：下载完自动无损合并成一个 mp4 */
    fun submitMerged(
        title: String,
        baseName: String,
        video: Track,
        audio: Track,
        headers: Map<String, String>
    ): DTask {
        seq += 1
        val task = DTask(seq, title, "video", safeName(Dates.stamp() + "-" + baseName) + ".mp4")
        tasks.add(0, task)
        jobs[task.id] = scope.launch { runMerged(task, video, audio, headers) }
        return task
    }

    private suspend fun runMerged(task: DTask, v: Track, a: Track, headers: Map<String, String>) {
        val vTmp = File(App.ctx.cacheDir, "mb_${task.id}_v.${v.ext}")
        val aTmp = File(App.ctx.cacheDir, "mb_${task.id}_a.${a.ext}")
        val outTmp = File(App.ctx.cacheDir, "mb_${task.id}_out.mp4")
        try {
            task.state = TaskState.RUNNING
            task.detail = "视频轨连接中…"
            Net.downloadToFile(v.url, v.headers.ifEmpty { headers }, vTmp) { p, msg ->
                checkpoint(task)
                task.progress = p * 0.45f
                task.detail = "视频轨 ${(p * 100).toInt()}%  $msg"
            }
            task.detail = "音频轨连接中…"
            Net.downloadToFile(a.url, a.headers.ifEmpty { headers }, aTmp) { p, msg ->
                checkpoint(task)
                task.progress = 0.45f + p * 0.45f
                task.detail = "音频轨 ${(p * 100).toInt()}%  $msg"
            }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            task.detail = "合并中（无损封装）…"
            task.progress = 0.92f

            val base = task.fileName.removeSuffix(".mp4")
            val ok = Merger.merge(vTmp, aTmp, outTmp)
            if (ok) {
                task.savedTo = Saver.save("$base.mp4", "video/mp4", "video", outTmp)
                task.detail = "已合并成一个文件"
            } else {
                val vPath = Saver.save("${base}_视频轨.mp4", "video/mp4", "video", vTmp)
                val aPath = Saver.save("${base}_音频轨.m4a", "audio/mp4", "audio", aTmp)
                task.savedTo = "$vPath\n$aPath"
                task.detail = "合并失败，已分别保存两条"
            }
            markDone(task)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            task.state = TaskState.ERROR
            task.detail = "已取消"
        } catch (e: Exception) {
            task.state = TaskState.ERROR
            task.detail = if (jobs[task.id]?.isActive == false) "已取消" else (e.message?.take(80) ?: "下载失败")
        } finally {
            vTmp.delete()
            aTmp.delete()
            outTmp.delete()
            pauseDetails.remove(task.id)
            jobs.remove(task.id)
        }
    }

    /**
     * 文档类任务（PDF / EPUB 等电子书）：先执行下载与内容校验得到临时文件，
     * 再写入系统 Download/万象盒 目录，全程 MediaStore 无需存储权限。
     */
    fun submitDoc(
        title: String,
        baseName: String,
        ext: String,
        work: suspend (onProgress: (Float, String) -> Unit) -> File
    ): DTask {
        seq += 1
        val clean = safeName(baseName).take(80).ifBlank { "电子书" }
        val fileName = if (clean.lowercase().endsWith(".$ext")) clean else "$clean.$ext"
        val name = safeName(Dates.stamp() + "-" + fileName)
        val task = DTask(seq, title, "file", name)
        tasks.add(0, task)
        jobs[task.id] = scope.launch { runDoc(task, ext, work) }
        return task
    }

    private suspend fun runDoc(
        task: DTask,
        ext: String,
        work: suspend (onProgress: (Float, String) -> Unit) -> File
    ) {
        var produced: File? = null
        try {
            task.state = TaskState.RUNNING
            task.detail = "准备下载…"
            val file = work { p, msg ->
                checkpoint(task)
                task.progress = p
                task.detail = msg
            }
            produced = file
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            task.detail = "写入 Download/万象盒…"
            val mime = when (ext.lowercase()) {
                "pdf" -> "application/pdf"
                "epub" -> "application/epub+zip"
                "mobi" -> "application/x-mobipocket-ebook"
                "azw3" -> "application/vnd.amazon.ebook"
                "txt" -> "text/plain"
                else -> "application/octet-stream"
            }
            task.savedTo = Saver.saveDoc(task.fileName, mime, file)
            markDone(task)
            task.detail = "已完成"
        } catch (ce: kotlinx.coroutines.CancellationException) {
            task.state = TaskState.ERROR
            task.detail = "已取消"
        } catch (e: Exception) {
            task.state = TaskState.ERROR
            task.detail = if (jobs[task.id]?.isActive == false) "已取消" else (e.message?.take(90) ?: "下载失败")
        } finally {
            runCatching { produced?.delete() }
            pauseDetails.remove(task.id)
            jobs.remove(task.id)
        }
    }
}
