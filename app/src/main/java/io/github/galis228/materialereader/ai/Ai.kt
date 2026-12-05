package io.github.galis228.materialereader.ai

import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.RepetitionPenaltyConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.nanopero.app.LlamaNative
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class AiException(msg: String) : Exception(msg)

enum class EngineChoice(val label: String) { AUTO("Авто"), NANO("Nano"), FILE("Файл"), API("API") }

/** Shared models folder with НаноПеро and «Персона»: Download/AI-Models. */
object SharedModels {
    const val FOLDER = "AI-Models"
    val dir: File get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER)
    const val path = "Загрузки/AI-Models"

    /** Reading files downloaded by other apps needs "All files access" on Android 11+. */
    fun hasAccess(): Boolean = Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()
    fun readable(): File? = if (hasAccess()) dir.takeIf { it.isDirectory } else null

    fun requestAccess(ctx: Context) {
        val i = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }.onFailure {
            ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun isModel(f: File) = f.isFile && (f.name.endsWith(".litertlm", true) || f.name.endsWith(".gguf", true))
}

class AiSettings(ctx: Context) {
    private val p = ctx.getSharedPreferences("ai", 0)
    var engine: EngineChoice
        get() = runCatching { EngineChoice.valueOf(p.getString("engine", "AUTO")!!) }.getOrDefault(EngineChoice.AUTO)
        set(v) { p.edit().putString("engine", v.name).apply() }
    var model: String
        get() = p.getString("model", "")!!
        set(v) { p.edit().putString("model", v).apply() }
    var ctxTokens: Int
        get() = p.getInt("ctx", 4096)
        set(v) { p.edit().putInt("ctx", v).apply() }
    var useGpu: Boolean
        get() = p.getBoolean("gpu", false)
        set(v) { p.edit().putBoolean("gpu", v).apply() }

    var apiProvider: ApiProvider
        get() = runCatching { ApiProvider.valueOf(p.getString("api_provider", "OPENAI")!!) }.getOrDefault(ApiProvider.OPENAI)
        set(v) { p.edit().putString("api_provider", v.name).apply() }
    var apiUrl: String
        get() = p.getString("api_url", null) ?: apiProvider.defaultUrl
        set(v) { p.edit().putString("api_url", v).apply() }
    var apiModel: String
        get() = p.getString("api_model", "")!!
        set(v) { p.edit().putString("api_model", v).apply() }
    var apiKey: String
        get() = KeyVault.decrypt(p.getString("api_key", "")!!)
        set(v) { p.edit().putString("api_key", KeyVault.encrypt(v)).apply() }

    val api: ApiConfig get() = ApiConfig(apiProvider, apiUrl, apiModel, apiKey)
}

private val stopMarkers = listOf(
    "<|im_end|>", "<|im_start|>", "<|endoftext|>", "<end_of_turn>", "<start_of_turn>", "<eos>", "<|eot_id|>",
    "<|start_header_id|>", "\nuser\n", "\nUser:", "\nПользователь:",
)

private fun stopIndex(sb: CharSequence): Int {
    var best = -1
    for (m in stopMarkers) { val i = sb.indexOf(m); if (i >= 0 && (best < 0 || i < best)) best = i }
    return best
}

private fun looping(sb: CharSequence): Boolean {
    if (sb.length < 360) return false
    val tail = sb.subSequence(sb.length - 60, sb.length).toString()
    return sb.subSequence(0, sb.length - 60).toString().contains(tail)
}

/** Strips a leading <think>…</think> block some models emit. */
fun visibleAnswer(s: String): String {
    val end = s.lastIndexOf("</think>")
    if (end >= 0) return s.substring(end + 8).trimStart()
    return if (s.trimStart().startsWith("<think>")) "" else s
}

/** Gemini Nano via ML Kit GenAI Prompt API (AICore). */
class NanoEngine {
    private var model: GenerativeModel? = null
    private fun client() = model ?: Generation.getClient().also { model = it }
    private var cached: Boolean? = null
    var detail = ""; private set

    suspend fun available(): Boolean {
        cached?.let { if (it) return true }
        val ok = try {
            val st = client().checkStatus()
            detail = "статус AICore: $st"
            st == FeatureStatus.AVAILABLE
        } catch (t: Throwable) {
            runCatching { model?.close() }; model = null
            detail = (t.javaClass.simpleName + ": " + (t.message ?: "")).take(200)
            false
        }
        cached = ok
        return ok
    }

    fun generate(system: String, user: String, temperature: Float): Flow<String> = flow {
        val req = generateContentRequest(TextPart("$system\n\n$user")) {
            this.temperature = temperature
            topK = 16
            maxOutputTokens = 256
        }
        val sb = StringBuilder()
        client().generateContentStream(req).collect { chunk ->
            sb.append(chunk.candidates.firstOrNull()?.text.orEmpty())
            emit(sb.toString())
        }
    }
}

/** Model files: .gguf via llama.cpp (libnanollama), .litertlm via LiteRT-LM. One generation at a time. */
class LocalEngine(private val ctx: Context) {
    @Volatile private var lt: Engine? = null
    @Volatile private var gg = 0L
    @Volatile private var loadedKey: String? = null
    @Volatile private var activeConv: Conversation? = null
    private val loadLock = Mutex()
    private val genLock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var unloadJob: Job? = null

    private val appDir: File get() = File(ctx.filesDir, "models").apply { mkdirs() }
    private fun dirs(): List<File> = listOfNotNull(SharedModels.readable(), appDir, ctx.getExternalFilesDir("models"))

    fun models(): List<File> = dirs().flatMap { it.listFiles()?.toList() ?: emptyList() }
        .filter { SharedModels.isModel(it) }.distinctBy { it.name }.sortedBy { it.name.lowercase() }

    fun find(name: String): File? = dirs().map { File(it, name) }.firstOrNull { it.exists() }

    private fun unloadLocked() {
        runCatching { lt?.close() }; lt = null
        if (gg != 0L) { runCatching { LlamaNative.free(gg) }; gg = 0L }
        loadedKey = null
    }

    fun cancel() {
        if (gg != 0L) runCatching { LlamaNative.stop() }
        activeConv?.let { runCatching { it.cancelProcess() } }
    }

    suspend fun release() { unloadJob?.cancel(); cancel(); genLock.withLock { loadLock.withLock { unloadLocked() } } }

    /** Low memory: drop the model now unless it is answering (the next request loads it again). */
    fun trim() { if (!genLock.isLocked && (gg != 0L || lt != null)) scope.launch { if (!genLock.isLocked) release() } }

    private fun scheduleUnload() {
        unloadJob?.cancel()
        unloadJob = scope.launch { delay(120_000); if (!genLock.isLocked) release() }
    }

    private fun file(s: AiSettings, model: String?): File {
        val name = model ?: s.model
        if (name.isBlank()) throw AiException("Не выбрана модель. Выбери её в «Настройки → ИИ».")
        return find(name) ?: throw AiException("Файл $name не найден. Проверь доступ к папке ${SharedModels.path}.")
    }

    /** Runs [model] (a file name) or, when null, the model chosen in the settings. One model is kept in memory at a time. */
    fun generate(system: String, user: String, temperature: Float, maxOut: Int, s: AiSettings, model: String? = null): Flow<String> {
        val name = model ?: s.model
        return if (name.endsWith(".gguf", true)) genGguf(system, user, temperature, maxOut, s, model) else genLiteRt(system, user, temperature, maxOut, s, model)
    }

    private suspend fun ensureGguf(s: AiSettings, model: String?): Long = loadLock.withLock {
        val f = file(s, model)
        val key = "gg|${f.path}|${s.ctxTokens}"
        if (gg != 0L && loadedKey == key) return gg
        withContext(Dispatchers.IO) {
            unloadLocked()
            if (!LlamaNative.available) throw AiException("Движок GGUF не загрузился на этом телефоне.")
            val h = LlamaNative.load(f.absolutePath, s.ctxTokens, 0)
            if (h == 0L) throw AiException("Не удалось загрузить ${f.name}: файл повреждён или не хватает памяти.")
            gg = h; loadedKey = key; h
        }
    }

    private fun genGguf(system: String, user: String, temperature: Float, maxOut: Int, s: AiSettings, model: String?): Flow<String> = channelFlow {
        unloadJob?.cancel()
        genLock.withLock {
            val h = ensureGguf(s, model)
            val sb = StringBuilder()
            val stopped = AtomicBoolean(false)
            var lastEmit = 0L
            val rc = withContext(Dispatchers.IO) {
                LlamaNative.generate(h, arrayOf("system", "user"), arrayOf(system, user), temperature.coerceIn(0.05f, 1.5f), maxOut, 1.1f, false) { piece ->
                    if (stopped.get()) return@generate false
                    sb.append(piece)
                    val cut = stopIndex(sb)
                    if (cut >= 0 || looping(sb) || sb.length > 6000) {
                        if (cut >= 0) sb.setLength(cut)
                        stopped.set(true); return@generate false
                    }
                    val now = SystemClock.uptimeMillis()
                    if (now - lastEmit > 80) { lastEmit = now; trySend(sb.toString()) }
                    !isClosedForSend
                }
            }
            when (rc) {
                1 -> throw AiException("Модель использует неизвестный формат диалога.")
                2 -> throw AiException("Текст слишком длинный для модели. Увеличь контекст в настройках ИИ.")
                3 -> if (sb.isEmpty()) throw AiException("Модель не смогла ответить — возможно, не хватило памяти.")
            }
            send(sb.toString())
        }
        scheduleUnload()
    }.onCompletion { if (it != null) runCatching { LlamaNative.stop() } }

    private suspend fun ensureLt(s: AiSettings, model: String?): Engine = loadLock.withLock {
        val f = file(s, model)
        val key = "lt|${f.path}|${s.ctxTokens}|${s.useGpu}"
        lt?.takeIf { loadedKey == key }?.let { return it }
        withContext(Dispatchers.IO) {
            unloadLocked()
            val backend: Backend = if (s.useGpu) Backend.GPU() else Backend.CPU()
            val e = Engine(EngineConfig(f.absolutePath, backend, null, null, s.ctxTokens, null, ctx.cacheDir.absolutePath))
            try { e.initialize() } catch (t: Throwable) {
                runCatching { e.close() }
                if (s.useGpu) throw AiException("Модель не запустилась на GPU (${t.message}). Выключи ускорение на GPU.")
                throw AiException("Не удалось загрузить модель: ${t.message}")
            }
            e.also { lt = it; loadedKey = key }
        }
    }

    private fun genLiteRt(system: String, user: String, temperature: Float, maxOut: Int, s: AiSettings, model: String?): Flow<String> = channelFlow {
        unloadJob?.cancel()
        genLock.withLock {
            val engine = ensureLt(s, model)
            val conv = engine.createConversation(
                ConversationConfig(Contents.of(system), emptyList(), emptyList(),
                    SamplerConfig(40, 0.95, temperature.toDouble().coerceIn(0.05, 1.5), 0)),
            )
            activeConv = conv
            val stopped = AtomicBoolean(false)
            val sb = StringBuilder()
            var lastEmit = 0L
            try {
                conv.sendMessageAsync(
                    Contents.of(user), emptyMap(), RepetitionPenaltyConfig(1.12f, null, null, 256), null, null,
                    maxOut, ThinkingConfig(false, 0), null,
                ).collect { m ->
                    if (stopped.get()) return@collect
                    m.contents.contents.forEach { c -> if (c is Content.Text) sb.append(c.text) }
                    val cut = stopIndex(sb)
                    if (cut >= 0 || looping(sb) || sb.length > 6000) {
                        stopped.set(true); if (cut >= 0) sb.setLength(cut)
                        runCatching { conv.cancelProcess() }
                        return@collect
                    }
                    val now = SystemClock.uptimeMillis()
                    if (now - lastEmit > 80) { lastEmit = now; send(sb.toString()) }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (!stopped.get() && sb.isEmpty()) throw AiException(e.message ?: "Ошибка модели")
            } finally {
                activeConv = null
                withContext(NonCancellable) { runCatching { conv.cancelProcess() }; runCatching { conv.close() } }
            }
            send(sb.toString())
        }
        scheduleUnload()
    }
}

/** Picks Gemini Nano or a model file according to settings. */
/** What the AI is asked to do; each task can run on its own model. */
enum class AiTask(val label: String, val hint: String, val heavy: Int) {
    PAGE("Разбор страницы", "объяснить, проще, отсылки", 2), WORDS("Слова", "значения трудных слов", 1),
    RECAP("Пересказы", "главы и куски", 2), REF("Справочник", "места, понятия, предметы", 2),
    MAP("Карта персонажей", "связи и семьи", 4), TIME("Хронология", "события по частям", 4),
    PLACES("Карта мест", "места и пути героев", 3), THEMES("Темы и мотивы", "сквозные образы", 4),
    PLOT("Сюжет одним экраном", "постер книги", 3), ASK("Вопросы о книге", "умное поле", 4),
    SIMILAR("Похожие книги", "подбор", 3);
    companion object {
        /** Share of the cost of reading a whole long novel through the cloud, per task (rough). */
        val share = mapOf(PAGE to .12, WORDS to .02, RECAP to .09, REF to .06, MAP to .22, TIME to .16, PLACES to .07, THEMES to .09, PLOT to .04, ASK to .15, SIMILAR to .02)
    }
}

/**
 * A model to run a task on: "auto" (the general setting), "nano", "file:<name>" (a local model)
 * or "api:<model>" (a cloud model of the configured provider).
 */
@JvmInline value class ModelRef(val id: String) {
    val isAuto get() = id == "auto"
    val isLocal get() = id == "nano" || id.startsWith("file:")
    val name get() = when { id == "nano" -> "Gemini Nano"; id == "auto" -> "Как в общих настройках"; else -> id.substringAfter(':').substringBeforeLast(".gguf").substringBeforeLast(".litertlm") }
}

class Ai private constructor(private val ctx: Context) {
    val settings = AiSettings(ctx)
    val nano = NanoEngine()
    val local = LocalEngine(ctx)

    private enum class Route { NANO, FILE, API }

    /** The model a task runs on. */
    fun modelFor(t: AiTask): ModelRef = ModelRef(prefs.getString("task_" + t.name, "auto")!!)
    fun setModel(t: AiTask, m: ModelRef) { prefs.edit().putString("task_" + t.name, m.id).apply() }
    private val prefs = ctx.getSharedPreferences("ai_tasks", 0)

    /** All models one could pick for a task, local ones first. */
    suspend fun choices(): List<ModelRef> = buildList {
        add(ModelRef("auto"))
        if (nano.available()) add(ModelRef("nano"))
        local.models().forEach { add(ModelRef("file:" + it.name)) }
        val api = settings.api
        if (api.ready) (listOf(api.model) + extraApiModels()).distinct().filter { it.isNotBlank() }.forEach { add(ModelRef("api:$it")) }
    }
    fun extraApiModels(): List<String> = prefs.getString("api_extra", "")!!.split('\n').filter { it.isNotBlank() }
    fun addApiModel(name: String) { prefs.edit().putString("api_extra", (extraApiModels() + name.trim()).distinct().joinToString("\n")).apply() }

    /** Streams an answer for [task] on its model. */
    /** «Всё офлайн»: nothing leaves the phone, cloud picks fall back to a local model. */
    var allOffline: Boolean
        get() = prefs.getBoolean("all_offline", false)
        set(v) { prefs.edit().putBoolean("all_offline", v).apply() }

    /** A model on the phone, if there is one: Gemini Nano first, then a downloaded file. For quick lookups that need no internet. */
    suspend fun onDevice(): ModelRef? = when {
        nano.available() -> ModelRef("nano")
        local.models().isNotEmpty() -> ModelRef("file:" + (settings.model.takeIf { it.isNotBlank() && local.find(it) != null } ?: local.models().first().name))
        else -> null
    }

    /** The model that will really run [task], with «Всё офлайн» applied. */
    suspend fun effectiveModel(task: AiTask): ModelRef = resolve(modelFor(task))

    /** [m] with «Всё офлайн» applied. */
    suspend fun resolve(m: ModelRef): ModelRef {
        if (!allOffline) return m
        val cloud = if (m.isAuto) online() else !m.isLocal
        if (!cloud) return m
        return when {
            nano.available() -> ModelRef("nano")
            local.models().isNotEmpty() -> ModelRef("file:" + (settings.model.takeIf { it.isNotBlank() && local.find(it) != null } ?: local.models().first().name))
            else -> throw AiException("Включено «Всё офлайн», а локальной модели нет. Скачай модель или выключи режим в «Модели ИИ».")
        }
    }

    suspend fun streamFor(task: AiTask, system: String, user: String, temperature: Float = 0.3f, maxOut: Int = 700): Flow<String> =
        streamWith(effectiveModel(task), task, system, user, temperature, maxOut)

    /** Runs on exactly [m] (already resolved), e.g. a model chosen for one book. */
    /** A cloud request within the month's limit; what it costs is counted when it ends. */
    private fun cloud(cfg: ApiConfig, system: String, user: String, temperature: Float, maxOut: Int): Flow<String> {
        Spend.check(ctx)
        var out = 0
        return ApiEngine.stream(cfg, system, user, temperature, maxOf(maxOut, 1000))
            .onEach { out = it.length }
            .onCompletion { Spend.add(ctx, Spend.cost(cfg.model, system.length + user.length, out)) }
    }

    suspend fun streamWith(m: ModelRef, task: AiTask, system: String, user: String, temperature: Float = 0.3f, maxOut: Int = 700): Flow<String> {
        return when {
            m.isAuto -> stream(system, user, temperature, maxOut)
            m.id == "nano" -> { if (!nano.available()) throw AiException("Gemini Nano недоступна. Выбери другую модель для «${task.label}» в «Модели ИИ»."); nano.generate(system, user, temperature).flowOn(Dispatchers.Default) }
            m.id.startsWith("file:") -> local.generate(system, user, temperature, maxOut, settings, m.id.substringAfter(':'))
            else -> {
                val cfg = settings.api.copy(model = m.id.substringAfter(':'))
                if (!cfg.ready) throw AiException("API не настроен: укажи ключ в «Настройки → ИИ».")
                cloud(cfg, system, user, temperature, maxOut)
            }
        }
    }
    suspend fun completeFor(task: AiTask, system: String, user: String, maxOut: Int = 400): String =
        completeWith(effectiveModel(task), task, system, user, maxOut)
    suspend fun completeWith(m: ModelRef, task: AiTask, system: String, user: String, maxOut: Int = 400): String {
        var last = ""
        streamWith(m, task, system, user, 0.2f, maxOut).collect { last = it }
        return visibleAnswer(last).trim()
    }
    /** The name a model goes by in the app: «Gemini Nano», a file name or the cloud model. */
    suspend fun nameOf(m: ModelRef): String = if (m.isAuto) label() else m.name
    /** How much book text fits into one request on [task]'s model. */
    suspend fun budgetFor(task: AiTask): Int = budgetWith(effectiveModel(task))
    suspend fun budgetWith(m: ModelRef): Int { return when {
        m.isAuto -> budgetChars(); m.id == "nano" -> 2800; m.id.startsWith("file:") -> ((settings.ctxTokens - 700) * 1.6).toInt().coerceIn(1200, 12000); else -> 40_000 } }
    suspend fun onlineFor(task: AiTask): Boolean { val m = runCatching { effectiveModel(task) }.getOrDefault(ModelRef("nano")); return if (m.isAuto) online() else !m.isLocal }

    private suspend fun route(): Route = when (settings.engine) {
        EngineChoice.NANO -> if (nano.available()) Route.NANO
            else throw AiException("Gemini Nano недоступна на этом телефоне (${nano.detail}). Выбери другой движок в «Настройки → ИИ».")
        EngineChoice.FILE -> Route.FILE
        EngineChoice.API -> Route.API
        EngineChoice.AUTO -> when {
            settings.model.isNotBlank() -> Route.FILE
            nano.available() -> Route.NANO
            settings.api.ready -> Route.API
            else -> Route.FILE
        }
    }

    /** How much book text fits into one request. */
    suspend fun budgetChars(): Int = when (route()) {
        Route.NANO -> 2800
        Route.API -> 40_000
        Route.FILE -> ((settings.ctxTokens - 700) * 1.6).toInt().coerceIn(1200, 12000)
    }

    suspend fun label(): String = runCatching {
        when (route()) {
            Route.NANO -> "Gemini Nano"
            Route.API -> settings.apiModel.ifBlank { "API не настроен" }
            Route.FILE -> settings.model.substringBeforeLast('.').ifBlank { "модель не выбрана" }
        }
    }.getOrDefault("модель не выбрана")

    /** Whether book text leaves the phone with the current settings. */
    suspend fun online(): Boolean = runCatching { route() == Route.API }.getOrDefault(false)

    suspend fun stream(system: String, user: String, temperature: Float = 0.3f, maxOut: Int = 700): Flow<String> = when (route()) {
        Route.NANO -> nano.generate(system, user, temperature).flowOn(Dispatchers.Default)
        Route.API -> {
            val cfg = settings.api
            if (!cfg.ready) throw AiException("API не настроен: укажи ключ и модель в «Настройки → ИИ».")
            cloud(cfg, system, user, temperature, maxOut)
        }
        Route.FILE -> {
            if (settings.model.isBlank()) throw AiException(
                "ИИ пока не настроен: Gemini Nano недоступна, модель не выбрана и API не подключён. Открой «Настройки → ИИ».")
            local.generate(system, user, temperature, maxOut, settings)
        }
    }

    suspend fun complete(system: String, user: String, maxOut: Int = 400): String {
        var last = ""
        stream(system, user, 0.2f, maxOut).collect { last = it }
        return visibleAnswer(last).trim()
    }

    fun cancel() = local.cancel()

    companion object {
        @Volatile private var instance: Ai? = null
        fun get(ctx: Context): Ai = instance ?: synchronized(this) { instance ?: Ai(ctx.applicationContext).also { instance = it } }
    }
}
