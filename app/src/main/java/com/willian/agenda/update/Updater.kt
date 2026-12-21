package com.willian.agenda.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import kotlin.concurrent.thread

/**
 * Busca versões novas nas Releases do GitHub e instala por cima do app.
 * Tag esperada: v<versionName>-<versionCode> (o número depois do último hífen é o versionCode).
 */
object Updater {
    /** Repositório das Releases (precisa ser público para a consulta funcionar sem login). */
    const val REPO = "willianwrr1-oss/agenda-willian"
    private const val APK_NAME = "AgendaDeAtividades.apk"

    const val AUTO_MANUAL = 0
    const val AUTO_OPEN = 1
    const val AUTO_DAILY = 2
    const val AUTO_WEEKLY = 3

    data class Info(
        val name: String,
        val code: Long,
        val date: String,
        val body: String,
        val url: String,
        val size: Long
    )

    sealed class Check {
        data class Done(val info: Info?) : Check()
        data class Error(val msg: String) : Check()
    }

    sealed class Install {
        object NeedPermission : Install()
        object Started : Install()
        data class Error(val msg: String) : Install()
    }

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var downloading = false
    private var cleaned = false

    private fun prefs(c: Context) = c.getSharedPreferences("update_prefs", Context.MODE_PRIVATE)

    fun installedCode(c: Context): Long =
        c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode

    // ---- estado guardado ----
    fun lastCheck(c: Context) = prefs(c).getLong("last_check", 0L)
    fun autoMode(c: Context) = prefs(c).getInt("auto_mode", AUTO_MANUAL)
    fun autoHour(c: Context) = prefs(c).getInt("auto_hour", 9)
    fun autoMinute(c: Context) = prefs(c).getInt("auto_min", 0)
    fun setAuto(c: Context, mode: Int, hour: Int, minute: Int) {
        prefs(c).edit().putInt("auto_mode", mode).putInt("auto_hour", hour).putInt("auto_min", minute).apply()
    }

    /** Versão encontrada na última consulta (ou null). */
    fun found(c: Context): Info? {
        val p = prefs(c)
        val code = p.getLong("f_code", 0L)
        if (code <= 0L) return null
        return Info(
            p.getString("f_name", "") ?: "", code, p.getString("f_date", "") ?: "",
            p.getString("f_body", "") ?: "", p.getString("f_url", "") ?: "", p.getLong("f_size", 0L)
        )
    }

    fun ignoredCode(c: Context) = prefs(c).getLong("ignored", 0L)
    fun setIgnored(c: Context, code: Long) = prefs(c).edit().putLong("ignored", code).apply()

    /** Há versão nova que ainda não foi ignorada? Usada para mostrar o selo. */
    fun hasNew(c: Context): Boolean {
        val f = found(c) ?: return false
        return f.code > installedCode(c) && f.code != ignoredCode(c)
    }

    /** Há versão nova (mesmo que ignorada)? */
    fun hasNewAny(c: Context): Boolean {
        val f = found(c) ?: return false
        return f.code > installedCode(c)
    }

    // ---- consulta ----
    fun check(c: Context, cb: (Check) -> Unit) {
        val app = c.applicationContext
        thread {
            val result = try {
                val conn = URL("https://api.github.com/repos/$REPO/releases/latest")
                    .openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 15000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "AgendaApp")
                val http = conn.responseCode
                if (http != 200) {
                    conn.disconnect()
                    Check.Error(
                        when (http) {
                            404 -> "HTTP 404 (nenhuma Release publicada, ou o repositório não é público)"
                            403, 429 -> "HTTP $http (limite de consultas do GitHub; tente mais tarde)"
                            else -> "HTTP $http"
                        }
                    )
                } else {
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()
                    val j = JSONObject(text)
                    val tag = j.optString("tag_name")
                    val code = tag.substringAfterLast('-', "").toLongOrNull()
                    var apkUrl = ""
                    var size = 0L
                    val assets = j.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val a = assets.getJSONObject(i)
                            if (a.optString("name").endsWith(".apk", true)) {
                                apkUrl = a.optString("browser_download_url")
                                size = a.optLong("size")
                                break
                            }
                        }
                    }
                    if (code == null || apkUrl.isEmpty()) {
                        Check.Error("Release sem tag no formato vX.Y-N ou sem arquivo .apk")
                    } else {
                        val name = tag.removePrefix("v").substringBeforeLast('-')
                        val info = Info(
                            name, code, j.optString("published_at").take(10),
                            j.optString("body"), apkUrl, size
                        )
                        val e = prefs(app).edit()
                            .putLong("last_check", System.currentTimeMillis())
                            .putLong("f_code", info.code).putString("f_name", info.name)
                            .putString("f_date", info.date).putString("f_body", info.body)
                            .putString("f_url", info.url).putLong("f_size", info.size)
                        e.apply()
                        Check.Done(if (info.code > installedCode(app)) info else null)
                    }
                }
            } catch (e: Exception) {
                Check.Error(e.message ?: e.javaClass.simpleName)
            }
            main.post { cb(result) }
        }
    }

    // ---- verificação automática ----
    /** Chamada ao abrir o app: limpa o APK antigo (uma vez por processo) e busca se estiver na hora. */
    fun onAppOpen(c: Context, done: () -> Unit) {
        if (!cleaned) { cleaned = true; cleanup(c) }
        if (!dueNow(c)) return
        check(c) { done() }
    }

    private fun dueNow(c: Context): Boolean {
        val mode = autoMode(c)
        if (mode == AUTO_MANUAL) return false
        if (mode == AUTO_OPEN) return true
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, autoHour(c)); cal.set(Calendar.MINUTE, autoMinute(c))
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis > now) cal.add(Calendar.DAY_OF_YEAR, -1)
        val scheduled = cal.timeInMillis
        val last = lastCheck(c)
        if (last >= scheduled) return false
        return if (mode == AUTO_DAILY) true else now - last >= 6L * 24 * 3600 * 1000
    }

    // ---- download e instalação ----
    private fun dir(c: Context) = File(c.cacheDir, "update")

    fun cleanup(c: Context) {
        if (downloading) return
        dir(c).listFiles()?.forEach { it.delete() }
    }

    fun install(c: Context, info: Info, onProgress: (Long, Long) -> Unit, cb: (Install) -> Unit) {
        val app = c.applicationContext
        if (!app.packageManager.canRequestPackageInstalls()) {
            c.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            cb(Install.NeedPermission)
            return
        }
        if (downloading) return
        downloading = true
        thread {
            val result: Install = try {
                val d = dir(app)
                d.mkdirs()
                d.listFiles()?.forEach { it.delete() }
                val out = File(d, APK_NAME)
                var url = info.url
                var conn: HttpURLConnection? = null
                for (i in 0..5) {
                    if (!url.startsWith("https://")) throw IllegalStateException("endereço não seguro")
                    conn = URL(url).openConnection() as HttpURLConnection
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = 20000
                    conn.readTimeout = 30000
                    conn.setRequestProperty("User-Agent", "AgendaApp")
                    val code = conn.responseCode
                    if (code in 300..399) {
                        url = conn.getHeaderField("Location") ?: throw IllegalStateException("redirecionamento sem destino")
                        conn.disconnect()
                        conn = null
                        continue
                    }
                    if (code != 200) throw IllegalStateException("HTTP $code ao baixar")
                    break
                }
                val cn = conn ?: throw IllegalStateException("muitos redirecionamentos")
                val total = cn.contentLengthLong.takeIf { it > 0 } ?: info.size
                var done = 0L
                cn.inputStream.use { ins ->
                    out.outputStream().use { os ->
                        val buf = ByteArray(64 * 1024)
                        var last = 0L
                        while (true) {
                            val n = ins.read(buf)
                            if (n < 0) break
                            os.write(buf, 0, n)
                            done += n
                            val t = System.currentTimeMillis()
                            if (t - last > 150) { last = t; val dn = done; main.post { onProgress(dn, total) } }
                        }
                    }
                }
                cn.disconnect()
                if (out.length() < 1_000_000L) throw IllegalStateException("arquivo baixado incompleto")
                val pkg = app.packageManager.getPackageArchiveInfo(out.absolutePath, 0)
                if (pkg == null || pkg.packageName != app.packageName) {
                    throw IllegalStateException("o arquivo baixado não é deste aplicativo")
                }
                val uri = FileProvider.getUriForFile(app, "${app.packageName}.updates", out)
                val intent = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                main.post { onProgress(total, total) }
                app.startActivity(intent)
                Install.Started
            } catch (e: Exception) {
                Install.Error(e.message ?: e.javaClass.simpleName)
            } finally {
                downloading = false
            }
            main.post { cb(result) }
        }
    }

    /** Endereço para baixar pelo navegador (plano B quando o download interno falha). */
    fun browserUrl(info: Info) = info.url
}
