package com.mintbox.app.download

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

enum class TaskState { QUEUED, RUNNING, DONE, ERROR }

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

    fun cancel(id: Long) {
        val t = tasks.firstOrNull { it.id == id } ?: return
        if (t.state != TaskState.RUNNING && t.state != TaskState.QUEUED) return
        jobs[id]?.cancel()
        t.state = TaskState.ERROR
        t.detail = "已取消"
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
                    if (jobs[task.id]?.isActive == false) throw kotlinx.coroutines.CancellationException("已取消")
                    task.progress = p
                    task.detail = "下载中 ${(p * 100).toInt()}%"
                }
            } else {
                Net.downloadToFile(req.url, req.headers, tmp) { p, msg ->
                    task.progress = p
                    task.detail = if (p > 0f) "下载中 ${(p * 100).toInt()}%  $msg" else "下载中 $msg"
                }
            }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            task.detail = "写入相册…"
            task.savedTo = Saver.save(task.fileName, req.mime, req.kind, tmp)
            tmp.delete()
            task.progress = 1f
            task.state = TaskState.DONE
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
            Net.downloadToFile(v.url, headers, vTmp) { p, msg ->
                task.progress = p * 0.45f
                task.detail = "视频轨 ${(p * 100).toInt()}%  $msg"
            }
            task.detail = "音频轨连接中…"
            Net.downloadToFile(a.url, headers, aTmp) { p, msg ->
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
            task.progress = 1f
            task.state = TaskState.DONE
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
            jobs.remove(task.id)
        }
    }
}
