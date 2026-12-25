package app.tobot

/** Подписи на языке телефона. */
interface Words {
    fun part(number: Int, total: Int): String
    fun received(time: Long): String
}

/** Оформление сообщений и мелкие правила разбора текста. Без зависимостей от Android. */
object Text {
    private const val PART = 3500 // у Telegram предел 4096 знаков вместе с заголовком

    fun smsHeader(from: String, sim: Int?) = "📩 SMS · $from" + if (sim != null) " (SIM $sim)" else ""

    fun callHeader(kind: String, who: String, sim: Int?) = "📞 $kind · $who" + if (sim != null) " (SIM $sim)" else ""

    /** «Дача 2» -> «#Дача_2». Метка из одних цифр в Telegram не работает, поэтому дополняем её. */
    fun tag(name: String): String {
        val word = name.map { if (it.isLetterOrDigit()) it else '_' }.joinToString("").replace(Regex("_+"), "_").trim('_')
        return if (word.isEmpty()) "" else if (word.all { it.isDigit() }) "#phone_$word" else "#$word"
    }

    fun phoneHeader(device: String, event: String) = "📱 ${device.replace("·", " ").take(40)} · $event"

    /** Итог виден уже в заголовке: в журнале остаётся только он. */
    fun replyHeader(mark: String, who: String) = "📤 SMS · $mark $who"

    /** Номер в виде, пригодном для отправки SMS, или null для имён вроде «Bank» и скрытых номеров. */
    fun dialable(address: String): String? =
        address.filterNot { it in " -()\u00a0" }.takeIf { Regex("\\+?\\d{2,15}").matches(it) }

    fun appHeader(app: String, chat: String, sender: String, mail: Boolean = false): String {
        val mark = if (mail) "📧" else "💬"
        val who = when {
            chat.isEmpty() || chat == sender -> sender
            sender.isEmpty() -> chat
            else -> "$chat — $sender"
        }
        return if (who.isEmpty() || who == app) "$mark $app" else "$mark $app · $who"
    }

    /** Заголовок для экрана: от кого и через что. «💬 WhatsApp · Анна» -> («Анна», «WhatsApp»). */
    private val kindMark = Regex("^(📩|💬|📧|📞|📱|📤) ")

    fun headerParts(header: String): Pair<String, String> {
        val clean = header.replace(kindMark, "")
        val via = clean.substringBefore(" · ")
        return clean.substringAfter(" · ", via) to via
    }

    /** Части сообщения в разметке HTML для Telegram. */
    fun parts(header: String, body: String, time: Long, now: Long, words: Words, tag: String = ""): List<String> {
        val chunks = split(body.trim(), PART)
        val head = header.take(300).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }
        return chunks.mapIndexed { i, chunk ->
            buildString {
                append("<b>").append(escape(head)).append("</b>")
                if (tag.isNotEmpty()) append(" · ").append(tag)
                if (chunks.size > 1) append(" · ").append(words.part(i + 1, chunks.size))
                // Время пишем, только если сообщение дошло с задержкой
                if (now - time > 120_000) {
                    append("\n<i>").append(escape(words.received(time))).append("</i>")
                }
                if (chunk.isNotEmpty()) append("\n").append(escape(chunk))
            }
        }
    }

    fun split(text: String, size: Int): List<String> {
        if (text.length <= size) return listOf(text)
        val out = mutableListOf<String>()
        var from = 0
        while (from < text.length) {
            var to = minOf(from + size, text.length)
            if (to < text.length) {
                val gap = text.lastIndexOfAny(charArrayOf('\n', ' '), to - 1)
                if (gap > from + size / 2) to = gap + 1
                else if (text[to - 1].isHighSurrogate()) to--
            }
            out += text.substring(from, to)
            from = to
        }
        return out
    }

    fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private val codeWord = Regex(
        // Слова с границами: русский, английский, немецкий, испанский, итальянский, польский
        "(?<!\\p{L})(код(?:а|у|ом|е|ы|ов)?|парол\\p{L}{1,3}|пин|otp|tan|pin|passcode|password|passwort|kennwort|" +
            "(?:bestätigungs|sicherheits|verifizierungs|anmelde|zugangs|einmal)?codes?|c[óo]digos?|clave|contraseña|codic[ei]|kod(?:u|em|y)?|hasł[oae](?:m)?)(?!\\p{L})" +
            // В китайском и корейском слова не отделяются пробелами
            "|验证码|校验码|动态码|动态密码|密码|驗證碼|인증번호|인증 ?코드|비밀번호|확인 ?코드",
        RegexOption.IGNORE_CASE,
    )
    private val codeDigits = Regex("(?<![\\d.,+])(\\d{4,8}|\\d{3}[- ]\\d{3})(?![\\d]|[.,]\\d)")

    // Фразы, которые почти всегда сопровождают код: «никому не сообщайте» и подобные
    private val caution = Regex(
        "никому не (?:сообщ|говор|показ|переда)|не сообщайте|подтвержд|do not share|don['’]t share|never share|verif|" +
            "nicht weiter|niemandem|no (?:lo )?compart|non condivider|nie udost|nikomu|请勿|勿泄露|泄露|알려주지|공유하지",
        RegexOption.IGNORE_CASE,
    )
    // «48 29 13», «AB12-CD34»: цифры парами или вперемешку с заглавными буквами
    private val mixed = Regex("(?<!\\d)\\d{2}[ -]\\d{2}[ -]\\d{2}(?!\\d)|(?<![\\p{L}\\d])(?=[A-Z\\d-]*\\d)(?=[A-Z\\d-]*[A-Z])[A-Z\\d]{3,6}-?[A-Z\\d]{2,6}(?![\\p{L}\\d])")

    /** Лучше лишний раз скрыть обычное сообщение, чем пропустить код. */
    fun looksLikeCode(text: String) =
        (codeWord.containsMatchIn(text) || caution.containsMatchIn(text)) && (codeDigits.containsMatchIn(text) || mixed.containsMatchIn(text))

    private val counter = Regex("\\s*[(（]\\d+(?:\\s+\\p{L}|\\s*[条條則则개건])[^)）]*[)）]\\s*:?\\s*$")

    /** «Семья (3 новых сообщения)» -> «Семья». */
    fun cleanTitle(title: String) = title.replace(counter, "").trim()

    private val onlyCount = Regex(
        "^(?:\\d+\\s+(?:нов\\S+\\s+|new\\s+|neue\\s+|nuov\\S+\\s+|now\\S+\\s+)?" +
            "(?:сообщени\\S+|пис(?:ем|ьма|ьмо)|непрочитанн\\S+(?: пис\\S+| сообщ\\S+)?|unread(?: \\S+)?|messages?|e-?mails?|nachricht(?:en)?|mensajes?|correos?|messaggi\\S*|wiadomo\\S+)(?:\\s+(?:nuevos?|nuov\\S+))?" +
            "(?:\\s+(?:из|в|from|in|aus|de|en|da|z|w)\\s.*)?|\\d+\\s*[条條則则封]\\s*新?(?:消息|訊息|信息|邮件|郵件)|새 ?(?:메시지|메일) ?\\d+개)$",
        RegexOption.IGNORE_CASE,
    )

    fun isOnlyCount(text: String) = onlyCount.matches(text.trim())

    private val ownHeader = Regex("^([^\\n]{0,80}: )?(📩 SMS|📤 SMS|(?:💬|📧|📞|📱) [^\\n·]{1,60}) · ")

    /** Текст, который прислал наш же бот: его пересылать нельзя, иначе получится бесконечный круг. */
    fun isOwnForward(text: String) = ownHeader.containsMatchIn(text)
}
