package app.tobot

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

const val DEFAULT_API = "https://api.telegram.org"

/** Что делать с кодами подтверждения и паролями. */
enum class Codes { SEND, PIN, SKIP }

enum class ProxyKind { NONE, SOCKS5, HTTP }

data class ProxyConfig(
    val kind: ProxyKind = ProxyKind.NONE,
    val host: String = "",
    val port: Int = 0,
    val user: String = "",
    val password: String = "",
)

data class Config(
    val enabled: Boolean = false,
    /** Когда пересылку включили: более старые сообщения не отправляем. */
    val enabledSince: Long = 0,
    val sms: Boolean = true,
    /** Пакет приложения -> когда его выбрали. */
    val apps: Map<String, Long> = emptyMap(),
    val calls: Boolean = false,
    val callsSince: Long = 0,
    val outgoing: Boolean = false,
    /** Сообщать о батарее, зарядке, перезагрузке и SIM-картах. */
    val phone: Boolean = false,
    val beat: Boolean = false,
    /** Время ежедневного сигнала в минутах от полуночи. */
    val beatAt: Int = 600,
    /** Отправлять SMS в ответ на сообщения владельца боту. */
    val replies: Boolean = false,
    val repliesSince: Long = 0,
    val codes: Codes = Codes.SEND,
    /** Имя этого телефона; пусто, если телефон один и подпись не нужна. */
    val phoneName: String = "",
    /** Отпечаток ПИН-кода, см. [Pin]; пусто, если он не задан. */
    val pin: String = "",
    /** Неверные ПИН-коды подряд. Счётчик переживает перезапуск. */
    val pinFails: Int = 0,
    val token: String = "",
    val botUsername: String = "",
    val botName: String = "",
    val chatId: String = "",
    val chatTitle: String = "",
    val apiBase: String = DEFAULT_API,
    val proxy: ProxyConfig = ProxyConfig(),
    /** Почему сообщения сейчас не уходят; пусто, если всё в порядке. */
    val problem: String = "",
) {
    /** Личный чат: его номер совпадает с номером аккаунта, поэтому владельца легко узнать. */
    val privateChat get() = (chatId.toLongOrNull() ?: 0) > 0
    /** Слушаем ли сообщения и кнопки бота. */
    val listening get() = enabled && botReady && privateChat && (replies || codes == Codes.PIN && pin.isNotEmpty())
    /**
     * Ключ записей об отправленных сообщениях. Номера сообщений у каждого бота свои, а номер личного чата одинаков,
     * поэтому без номера бота запись одного бота можно принять за запись другого.
     */
    val room get() = token.substringBefore(':') + "/" + chatId
    val pinLocked get() = pin.isNotEmpty() && pinFails >= Pin.ATTEMPTS
    /** Метка телефона в сообщениях: по ней Telegram находит все сообщения этого телефона. */
    val tag get() = Text.tag(phoneName)
    /** Нужна ли постоянно работающая служба. */
    val needsService get() = enabled && botReady && (listening || phone)
    val hasSource get() = sms || calls || phone || beat || apps.isNotEmpty()
    val botReady get() = token.isNotEmpty() && chatId.isNotEmpty()
}

class ConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("config", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val flow: StateFlow<Config> = state
    val value get() = state.value

    @Synchronized
    fun update(change: (Config) -> Config) {
        val next = change(state.value)
        if (next != state.value) {
            save(next)
            state.value = next
        }
    }

    private fun load(): Config {
        val d = Config()
        val apps = JSONObject(prefs.getString("apps", null) ?: "{}")
        return Config(
            enabled = prefs.getBoolean("enabled", d.enabled),
            enabledSince = prefs.getLong("enabledSince", 0),
            sms = prefs.getBoolean("sms", d.sms),
            apps = apps.keys().asSequence().associateWith { apps.getLong(it) },
            calls = prefs.getBoolean("calls", false),
            callsSince = prefs.getLong("callsSince", 0),
            outgoing = prefs.getBoolean("outgoing", false),
            phone = prefs.getBoolean("phone", false),
            beat = prefs.getBoolean("beat", false),
            beatAt = prefs.getInt("beatAt", d.beatAt),
            replies = prefs.getBoolean("replies", false),
            repliesSince = prefs.getLong("repliesSince", 0),
            // До версии 3.0 был только переключатель «не пересылать»
            codes = prefs.getString("codes", null)?.let(Codes::valueOf) ?: if (prefs.getBoolean("skipCodes", false)) Codes.SKIP else Codes.SEND,
            phoneName = prefs.getString("phoneName", "")!!,
            pin = Secret.open(prefs.getString("pin", "")!!),
            pinFails = prefs.getInt("pinFails", 0),
            token = Secret.open(prefs.getString("token", "")!!),
            botUsername = prefs.getString("botUsername", "")!!,
            botName = prefs.getString("botName", "")!!,
            chatId = prefs.getString("chatId", "")!!,
            chatTitle = prefs.getString("chatTitle", "")!!,
            apiBase = prefs.getString("apiBase", d.apiBase)!!,
            proxy = ProxyConfig(
                ProxyKind.valueOf(prefs.getString("proxyKind", ProxyKind.NONE.name)!!),
                prefs.getString("proxyHost", "")!!,
                prefs.getInt("proxyPort", 0),
                prefs.getString("proxyUser", "")!!,
                Secret.open(prefs.getString("proxyPassword", "")!!),
            ),
            problem = prefs.getString("problem", "")!!,
        )
    }

    private fun save(c: Config) {
        val old = state.value
        prefs.edit().apply {
            putBoolean("enabled", c.enabled)
            putLong("enabledSince", c.enabledSince)
            putBoolean("sms", c.sms)
            putString("apps", JSONObject(c.apps).toString())
            putBoolean("calls", c.calls)
            putLong("callsSince", c.callsSince)
            putBoolean("outgoing", c.outgoing)
            putBoolean("phone", c.phone)
            putBoolean("beat", c.beat)
            putInt("beatAt", c.beatAt)
            putBoolean("replies", c.replies)
            putLong("repliesSince", c.repliesSince)
            putString("codes", c.codes.name)
            putString("phoneName", c.phoneName)
            if (c.pin != old.pin) putString("pin", Secret.seal(c.pin))
            putInt("pinFails", c.pinFails)
            if (c.token != old.token) putString("token", Secret.seal(c.token))
            putString("botUsername", c.botUsername)
            putString("botName", c.botName)
            putString("chatId", c.chatId)
            putString("chatTitle", c.chatTitle)
            putString("apiBase", c.apiBase)
            putString("proxyKind", c.proxy.kind.name)
            putString("proxyHost", c.proxy.host)
            putInt("proxyPort", c.proxy.port)
            putString("proxyUser", c.proxy.user)
            if (c.proxy.password != old.proxy.password) putString("proxyPassword", Secret.seal(c.proxy.password))
            putString("problem", c.problem)
        }.apply()
    }
}

/** ПИН-код не хранится: только соль и медленный хеш, да и те зашифрованы ключом телефона. */
object Pin {
    const val ATTEMPTS = 5

    fun make(pin: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return listOf(pin.length.toString(), encode(salt), encode(hash(pin, salt))).joinToString(":")
    }

    fun length(record: String) = record.substringBefore(':').toIntOrNull() ?: 0

    fun matches(pin: String, record: String): Boolean {
        val (_, salt, hash) = record.split(':').takeIf { it.size == 3 } ?: return false
        return MessageDigest.isEqual(hash(pin, Base64.decode(salt, Base64.NO_WRAP)), Base64.decode(hash, Base64.NO_WRAP))
    }

    private fun encode(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)

    private fun hash(pin: String, salt: ByteArray) =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)).encoded
}

/** Токен и пароль прокси хранятся зашифрованными, ключ лежит в Android Keystore. */
object Secret {
    private const val ALIAS = "tobot"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
        }.generateKey()
    }

    fun seal(text: String): String {
        if (text.isEmpty()) return ""
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    /** Если ключ утрачен, считаем секрет незаданным: пользователь введёт его заново. */
    fun open(sealed: String): String {
        if (sealed.isEmpty()) return ""
        return runCatching {
            val raw = Base64.decode(sealed, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
            String(c.doFinal(raw, 12, raw.size - 12))
        }.getOrDefault("")
    }
}
