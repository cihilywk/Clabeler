package com.utau.otomobile.core

enum class TemplateLanguage(val id: String, val label: String) {
    ZH("zh", "中文"),
    JA("jp", "日本語"),
    OTHER("other", "其他"),
}

enum class TemplateStyle(val id: String, val label: String) {
    CV("cv", "CV"),
    CVV("cvv", "CVV"),
    CVVC("cvvc", "CVVC"),
    VCV("vcv", "VCV"),
}

/** One selectable annotation template shown after picking a voicebank. */
data class OtoTemplate(
    val id: String,
    val language: TemplateLanguage,
    val style: TemplateStyle,
    val displayName: String,
    val description: String,
)

/**
 * Template-driven default oto entries.
 *
 * Recording filenames are turned into tokens (kana / romaji -> kana for Japanese, pinyin or
 * hanzi for Chinese). Multi-syllable files such as `_あ_い_う_え_お.wav` are split evenly
 * between their tokens so each alias starts with an editable region near its syllable.
 */
object OtoTemplates {
    val all: List<OtoTemplate> = listOf(
        OtoTemplate(
            id = "zh_cv",
            language = TemplateLanguage.ZH,
            style = TemplateStyle.CV,
            displayName = "中文 CV",
            description = "每个拼音/汉字生成基础条目，并补全「- 字」「* 字」首尾别名。",
        ),
        OtoTemplate(
            id = "zh_cvv",
            language = TemplateLanguage.ZH,
            style = TemplateStyle.CVV,
            displayName = "中文 CVV",
            description = "CV 基础条目之外补充韵母尾音别名（如「ai R」），便于拆分 CV-VV 韵尾。",
        ),
        OtoTemplate(
            id = "zh_cvvc",
            language = TemplateLanguage.ZH,
            style = TemplateStyle.CVVC,
            displayName = "中文 CVVC",
            description = "CV + VC：保留基础音节别名，并生成韵母接下一音节的过渡别名。",
        ),
        OtoTemplate(
            id = "zh_vcv",
            language = TemplateLanguage.ZH,
            style = TemplateStyle.VCV,
            displayName = "中文 VCV",
            description = "连续音：按文件内音节顺序生成「前韵母 当前字」过渡别名，并补尾音。",
        ),
        OtoTemplate(
            id = "jp_cv",
            language = TemplateLanguage.JA,
            style = TemplateStyle.CV,
            displayName = "日本語 CV",
            description = "每个假名生成基础条目，并补全「- あ」「* あ」首尾别名；罗马音文件名自动转假名。",
        ),
        OtoTemplate(
            id = "jp_cvv",
            language = TemplateLanguage.JA,
            style = TemplateStyle.CVV,
            displayName = "日本語 CVV",
            description = "CV 基础条目之外补充元音收尾别名（如「a R」），适合长音/尾音素材。",
        ),
        OtoTemplate(
            id = "jp_cvvc",
            language = TemplateLanguage.JA,
            style = TemplateStyle.CVVC,
            displayName = "日本語 CVVC",
            description = "CV + VC：基础假名别名加上前一元音到下一假名的过渡别名。",
        ),
        OtoTemplate(
            id = "jp_vcv",
            language = TemplateLanguage.JA,
            style = TemplateStyle.VCV,
            displayName = "日本語 VCV",
            description = "连续音：多音节文件名按「- あ」「a い」「i あ」「a R」规则生成过渡别名。",
        ),
        OtoTemplate(
            id = "other_cv",
            language = TemplateLanguage.OTHER,
            style = TemplateStyle.CV,
            displayName = "其他 CV",
            description = "按“_”、空格或连字符拆分（如 a_ka、a ka → a、ka），每个音节生成基础别名。",
        ),
        OtoTemplate(
            id = "other_cvv",
            language = TemplateLanguage.OTHER,
            style = TemplateStyle.CVV,
            displayName = "其他 CVV",
            description = "按“_”与空格拆分音节，并在 CV 基础上补韵尾别名（如 a R）。",
        ),
        OtoTemplate(
            id = "other_cvvc",
            language = TemplateLanguage.OTHER,
            style = TemplateStyle.CVVC,
            displayName = "其他 CVVC",
            description = "按“_”与空格拆分音节，补「前韵尾 + 后声母」过渡（如 a_ka → a、ka、a k、a R）。",
        ),
        OtoTemplate(
            id = "other_vcv",
            language = TemplateLanguage.OTHER,
            style = TemplateStyle.VCV,
            displayName = "其他 VCV",
            description = "按“_”与空格拆分音节，补「前韵尾 + 当前音节」连续音别名（如 a_ka → a ka、a R）。",
        ),
    )

    private val byId: Map<String, OtoTemplate> = all.associateBy { it.id }

    fun get(id: String): OtoTemplate = byId[id] ?: byId.getValue("jp_cv")

    fun idFor(language: TemplateLanguage, style: TemplateStyle): String =
        "${language.id}_${style.id}"

    /**
     * Picks a starting language tab. Kana or hanzi are unambiguous; ASCII filenames are
     * guessed from pinyin finals/initials and otherwise fall back to Japanese (UTAU default).
     */
    fun detectLanguage(sampleNames: List<String>): TemplateLanguage {
        val stems = sampleNames.map { cleanStem(it).lowercase() }
        if (stems.any { stem -> stem.any { isKana(it) } }) return TemplateLanguage.JA
        if (stems.any { stem -> stem.any { isHanzi(it) } }) return TemplateLanguage.ZH
        val tokens = stems.flatMap { it.split(Regex("[_\\-\\s]+")).filter(String::isNotBlank) }
        if (tokens.isEmpty()) return TemplateLanguage.JA
        val pinyinish = tokens.count { t ->
            t.startsWith("zh") || t.startsWith("ch") || t.startsWith("sh") ||
                t.endsWith("ang") || t.endsWith("eng") || t.endsWith("ing") ||
                t.endsWith("ong") || t.endsWith("iao") || t.endsWith("ian") ||
                t.endsWith("uang") || t.endsWith("ao") || t.endsWith("ou") ||
                t.endsWith("ui") || t.endsWith("iu") || t.endsWith("ie") ||
                t.endsWith("ü") || t.contains('v')
        }
        return if (pinyinish * 3 >= tokens.size) TemplateLanguage.ZH else TemplateLanguage.JA
    }

    /** Generates one or more well-formed oto entries per sample according to [templateId]. */
    fun generateEntries(
        samples: List<SampleMeta>,
        templateId: String,
        allowNegativeOverlap: Boolean,
    ): List<OtoEntry> {
        val template = get(templateId)
        val out = mutableListOf<OtoEntry>()
        samples.forEach { meta ->
            val tokens = tokenize(meta.name, template.language).ifEmpty { listOf(cleanStem(meta.name)) }
            val aliases = aliasesFor(tokens, template)
            aliases.forEach { (alias, tokenIndex) ->
                out += buildEntry(meta, alias, tokenIndex, tokens.size, allowNegativeOverlap)
            }
        }
        return out
    }

    private fun buildEntry(
        meta: SampleMeta,
        alias: String,
        tokenIndex: Int,
        tokenCount: Int,
        allowNegativeOverlap: Boolean,
    ): OtoEntry {
        if (tokenCount <= 1) {
            val base = DemoOtoFactory.defaultEntry(meta.name, meta.durationMs)
            return OtoGeometry.normalize(base.copy(name = alias, rightRelative = false), meta.durationMs, allowNegativeOverlap)
        }
        val dur = maxOf(50f, meta.durationMs)
        val index = tokenIndex.coerceIn(0, tokenCount - 1)
        val segStart = dur * index / tokenCount
        val segEnd = dur * (index + 1) / tokenCount
        val segDur = maxOf(30f, segEnd - segStart)
        val left = (segStart + minOf(60f, segDur * 0.08f)).coerceAtMost(segStart + segDur * 0.25f)
        val fixedPos = (left + minOf(260f, segDur * 0.45f)).coerceAtMost(segEnd - 10f).coerceAtLeast(left + 10f)
        val cutoff = (fixedPos + maxOf(70f, segDur * 0.35f)).coerceAtMost(segEnd).coerceAtLeast(fixedPos + 5f)
        val preuPos = (left + minOf(170f, segDur * 0.3f)).coerceAtMost(fixedPos)
        val ovlPos = (left + minOf(55f, segDur * 0.15f)).coerceAtMost(fixedPos)
        val raw = OtoEntry(
            sample = meta.name,
            name = alias,
            left = left.coerceIn(0f, dur - 20f),
            fixed = (fixedPos - left).coerceAtLeast(0f),
            preu = (preuPos - left).coerceAtLeast(0f),
            overlap = (ovlPos - left),
            cutoff = cutoff.coerceIn(0f, dur),
            rightRelative = false,
            done = false,
        )
        return OtoGeometry.normalize(raw, dur, allowNegativeOverlap)
    }

    // ---------------------------------------------------------------- tokenization

    private fun cleanStem(fileName: String): String {
        val noPath = fileName.replace('\\', '/').substringAfterLast('/')
        val noExt = if (noPath.contains('.')) noPath.substringBeforeLast('.') else noPath
        return noExt.trim().trimStart('_', '-', '#', ' ').trimEnd('_', '-', ' ')
    }

    private fun tokenize(fileName: String, language: TemplateLanguage): List<String> =
        when (language) {
            TemplateLanguage.JA -> tokenizeJapanese(fileName)
            TemplateLanguage.ZH -> tokenizeChinese(fileName)
            TemplateLanguage.OTHER -> tokenizeOther(fileName)
        }

    /** Custom language: split on underscores, whitespace and hyphens, keeping aliases literal. */
    private fun tokenizeOther(fileName: String): List<String> {
        val stem = cleanStem(fileName)
        val parts = stem.split(Regex("[_\\-\\s]+")).map { it.trim() }.filter { it.isNotBlank() }
        return parts.ifEmpty { listOf(stem) }
    }

    private fun tokenizeChinese(fileName: String): List<String> {
        val stem = cleanStem(fileName)
        val parts = stem.split(Regex("[_\\-\\s]+")).filter { it.isNotBlank() }
        if (parts.isEmpty()) return listOf(stem)
        return parts.map { it.lowercase() }
    }

    private fun tokenizeJapanese(fileName: String): List<String> {
        val stem = cleanStem(fileName)
        val kana = stem.filter { isKana(it) }
        if (kana.isNotBlank()) return splitKana(kana)
        val parts = stem.split(Regex("[_\\-\\s]+")).filter { it.isNotBlank() }
        if (parts.size > 1) {
            return parts.map { raw ->
                val parsed = parseRomajiSequence(raw.lowercase())
                parsed?.let { splitKana(it) } ?: listOf(raw.lowercase())
            }.flatten().ifEmpty { listOf(stem) }
        }
        val single = parts.firstOrNull()?.lowercase() ?: stem.lowercase()
        val parsed = parseRomajiSequence(single)
        if (parsed != null) return splitKana(parsed).ifEmpty { listOf(single) }
        return listOf(single.ifBlank { stem })
    }

    private fun splitKana(text: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == 'ー' || c == '・' || c == '　' || c.isWhitespace()) {
                i++
                continue
            }
            if (c in SMALL_KANA && out.isNotEmpty()) {
                out[out.size - 1] = out[out.size - 1] + c
                i++
                continue
            }
            var token = c.toString()
            if (i + 1 < text.length && text[i + 1] in SMALL_KANA) {
                token += text[i + 1]
                i += 2
            } else {
                i++
            }
            out += token
        }
        return out
    }

    private fun parseRomajiSequence(raw: String): String? {
        if (raw.isBlank()) return null
        var i = 0
        val sb = StringBuilder()
        while (i < raw.length) {
            val match = ROMAJI_KEYS.firstOrNull { raw.startsWith(it, i) } ?: return null
            sb.append(ROMAJI_TO_KANA.getValue(match))
            i += match.length
        }
        return sb.toString().ifBlank { null }
    }

    // ---------------------------------------------------------------- phonetic helpers

    private fun finalOf(token: String, language: TemplateLanguage): String =
        when (language) {
            TemplateLanguage.JA -> japaneseFinal(token)
            TemplateLanguage.ZH -> chineseFinal(token)
            TemplateLanguage.OTHER -> otherFinal(token)
        }

    private fun onsetOf(token: String, language: TemplateLanguage): String =
        when (language) {
            TemplateLanguage.JA -> japaneseOnset(token)
            TemplateLanguage.ZH -> chineseOnset(token)
            TemplateLanguage.OTHER -> otherOnset(token)
        }

    /** Generic romanisation heuristic: trailing vowel group is the final, leading consonants the onset. */
    private fun otherFinal(token: String): String {
        val letters = token.lowercase().filter { it in 'a'..'z' }
        if (letters.isEmpty()) return token.takeLast(1)
        val trailing = letters.takeLastWhile { it in "aeiouy" }
        return if (trailing.isNotEmpty()) trailing else letters.takeLast(1)
    }

    private fun otherOnset(token: String): String {
        val letters = token.lowercase().filter { it in 'a'..'z' }
        if (letters.isEmpty()) {
            // Non-Latin scripts have no universal onset/vowel split; use the leading symbol as a
            // predictable transition marker so CVVC/VCV aliases stay distinct and editable.
            return if (token.length > 1) token.take(1) else ""
        }
        return letters.takeWhile { it in 'a'..'z' && it !in "aeiouy" }
    }

    private fun japaneseFinal(token: String): String {
        val kana = token.map { toHiragana(it) }.joinToString("")
        if (kana.endsWith("ん")) return "N"
        val last = kana.lastOrNull() ?: return "a"
        for ((chars, vowel) in JA_VOWEL_ROWS) {
            if (last in chars) return vowel
        }
        val romaji = token.lowercase().filter { it in "aeiou" }
        return romaji.lastOrNull()?.toString() ?: "a"
    }

    private fun japaneseOnset(token: String): String {
        val first = token.firstOrNull() ?: return ""
        if (isKana(first)) {
            val hira = toHiragana(first)
            for ((chars, onset) in JA_ONSET_ROWS) {
                if (hira in chars) return onset
            }
            return ""
        }
        val lower = token.lowercase()
        return when {
            lower.startsWith("sh") || lower.startsWith("ch") -> lower.take(2)
            lower.firstOrNull()?.let { it in "bcdfghjklmnpqrstvwxyz" } == true -> lower.take(1)
            else -> ""
        }
    }

    private fun chineseFinal(token: String): String {
        val s = normalizePinyin(token)
        val onset = chineseOnset(token)
        val rest = chineseFinalAfterOnset(onset, s.removePrefix(onset))
        if (rest.isNotBlank()) return rest
        val fallback = s.ifBlank { token.lowercase().filter { it.isLetter() } }
        for (f in PINYIN_FINALS) {
            if (fallback.endsWith(f)) return normalizePinyinFinal(f)
        }
        val vowels = fallback.filter { it in "aeiouv" }
        return vowels.lastOrNull()?.toString() ?: ""
    }

    private fun chineseOnset(token: String): String {
        val s = normalizePinyin(token)
        if (s.isEmpty()) return ""
        return ZH_INITIALS.firstOrNull { s.startsWith(it) } ?: ""
    }

    /** Lowercase ASCII pinyin; "ü" is represented as "v" so aliases stay encodable in GBK/Shift_JIS. */
    private fun normalizePinyin(token: String): String =
        token.lowercase()
            .replace("ü", "v")
            .filter { it in 'a'..'z' }

    private fun normalizePinyinFinal(raw: String): String = when (raw) {
        "ü" -> "v"
        "üe" -> "ve"
        "üan" -> "van"
        "ün" -> "vn"
        else -> raw.replace("ü", "v")
    }

    /**
     * Final after the initial. Handles y/w spelling and j/q/x + ü spelling so VC aliases use
     * the actual pinyin final (yuan -> van, yao -> iao, ju -> v, yue -> ve).
     */
    private fun chineseFinalAfterOnset(onset: String, rawRest: String): String {
        if (rawRest.isEmpty()) return ""
        if (onset == "y") {
            val mapped = when (rawRest) {
                "i" -> "i"
                "in" -> "in"
                "ing" -> "ing"
                "a" -> "ia"
                "ao" -> "iao"
                "e" -> "ie"
                "ou" -> "iu"
                "an" -> "ian"
                "ang" -> "iang"
                "ong" -> "iong"
                "o" -> "o"
                "u" -> "v"
                "ue" -> "ve"
                "uan" -> "van"
                "un" -> "vn"
                else -> rawRest
            }
            return mapped.takeIf { it in ZH_FINALS } ?: rawRest
        }
        if (onset == "w") {
            val mapped = when (rawRest) {
                "u" -> "u"
                "a" -> "ua"
                "o" -> "uo"
                "ai" -> "uai"
                "ei" -> "ui"
                "an" -> "uan"
                "en" -> "un"
                "ang" -> "uang"
                "eng" -> "ueng"
                else -> rawRest
            }
            return mapped.takeIf { it in ZH_FINALS } ?: rawRest
        }
        if (onset in setOf("j", "q", "x")) {
            val mapped = when (rawRest) {
                "u" -> "v"
                "ue" -> "ve"
                "uan" -> "van"
                "un" -> "vn"
                else -> rawRest
            }
            if (mapped != rawRest) return mapped
        }
        return normalizePinyinFinal(rawRest)
    }

    // ---------------------------------------------------------------- aliases

    private fun aliasesFor(tokens: List<String>, template: OtoTemplate): List<Pair<String, Int>> {
        val out = LinkedHashMap<String, Int>()
        fun add(alias: String, tokenIndex: Int) {
            val a = alias.trim()
            if (a.isNotEmpty() && a !in out) out[a] = tokenIndex
        }
        val language = template.language
        if (tokens.size == 1) {
            val t = tokens[0]
            val tail = finalOf(t, language)
            val baseCvAliases = listOf(t, "- $t", "* $t")
            when (template.style) {
                TemplateStyle.CV -> baseCvAliases.forEach { add(it, 0) }
                TemplateStyle.CVV -> {
                    baseCvAliases.forEach { add(it, 0) }
                    if (tail.isNotBlank()) add("$tail R", 0)
                }
                TemplateStyle.CVVC -> {
                    // A single-syllable recording is a CV part; a VC transition needs another syllable.
                    baseCvAliases.forEach { add(it, 0) }
                    if (tail.isNotBlank()) add("$tail R", 0)
                }
                TemplateStyle.VCV -> {
                    add("- $t", 0)
                    add(t, 0)
                    add("* $t", 0)
                    add("$tail R", 0)
                }
            }
            return out.toList()
        }
        when (template.style) {
            TemplateStyle.CV -> tokens.forEachIndexed { i, t -> add(t, i) }
            TemplateStyle.CVV -> {
                tokens.forEachIndexed { i, t -> add(t, i) }
                add("- ${tokens.first()}", 0)
                tokens.forEachIndexed { i, t ->
                    finalOf(t, language).takeIf { it.isNotBlank() }?.let { add("$it R", i) }
                }
            }
            TemplateStyle.CVVC -> {
                // Real CVVC: CV aliases for every syllable plus VC = previous final + next initial.
                // e.g. ni_hao -> ni, hao, "- ni", "i h", "ao R"
                tokens.forEachIndexed { i, t -> add(t, i) }
                add("- ${tokens.first()}", 0)
                for (i in 1 until tokens.size) {
                    val prevFinal = finalOf(tokens[i - 1], language)
                    val nextOnset = onsetOf(tokens[i], language)
                    if (prevFinal.isNotBlank() && nextOnset.isNotBlank()) add("$prevFinal $nextOnset", i)
                }
                finalOf(tokens.last(), language).takeIf { it.isNotBlank() }?.let { add("$it R", tokens.lastIndex) }
            }
            TemplateStyle.VCV -> {
                add("- ${tokens.first()}", 0)
                for (i in 1 until tokens.size) {
                    val prevFinal = finalOf(tokens[i - 1], language)
                    if (prevFinal.isNotBlank()) add("$prevFinal ${tokens[i]}", i)
                }
                finalOf(tokens.last(), language).takeIf { it.isNotBlank() }?.let { add("$it R", tokens.lastIndex) }
            }
        }
        return out.toList()
    }

    // ---------------------------------------------------------------- kana / romaji tables

    private fun isKana(c: Char): Boolean =
        c in '\u3041'..'\u3096' || c in '\u30A1'..'\u30FA' || c == 'ー' || c == '\u30FC'

    private fun isHanzi(c: Char): Boolean = c in '\u4e00'..'\u9fff'

    private fun toHiragana(c: Char): Char =
        if (c in '\u30A1'..'\u30F6') (c.code - 0x60).toChar() else c

    private val SMALL_KANA = setOf(
        'ぁ', 'ぃ', 'ぅ', 'ぇ', 'ぉ', 'ゃ', 'ゅ', 'ょ', 'ゎ',
        'ァ', 'ィ', 'ゥ', 'ェ', 'ォ', 'ャ', 'ュ', 'ョ', 'ヮ',
    )

    private val JA_VOWEL_ROWS = listOf(
        "あかがさざただなはばぱまやらわぁゃゕ" to "a",
        "いきぎしじちぢにひびぴみりゐぃ" to "i",
        "うくぐすずつづぬふぶぷむゆるゔぅゅゖ" to "u",
        "えけげせぜてでねへべぺめれゑぇ" to "e",
        "おこごそぞとどのほぼぽもよろをぉょ" to "o",
    )

    private val JA_ONSET_ROWS = listOf(
        "かがきぎくぐけげこご" to "k",
        "さざしじすずせぜそぞ" to "s",
        "たちつてとだぢづでどっ" to "t",
        "なにぬねの" to "n",
        "はひふへほばびぶべぼぱぴぷぺぽ" to "h",
        "まみむめも" to "m",
        "やゆよゃゅょ" to "y",
        "らりるれろ" to "r",
        "わゐゑをうぃうぇうぉ" to "w",
    )

    private val ZH_INITIALS = listOf(
        "zh", "ch", "sh", "b", "p", "m", "f", "d", "t", "n", "l", "g", "k", "h", "j", "q", "x", "r", "z", "c", "s", "y", "w",
    )

    private val ZH_FINALS = setOf(
        "a", "o", "e", "i", "u", "v", "er",
        "ai", "ei", "ao", "ou", "an", "en", "ang", "eng", "ong",
        "ia", "ie", "iao", "iu", "ian", "in", "iang", "ing", "iong",
        "ua", "uo", "uai", "ui", "uan", "un", "uang", "ueng",
        "ve", "van", "vn",
    )

    private val PINYIN_FINALS = listOf(
        "iang", "iong", "uang", "ueng", "van", "üang",
        "ang", "eng", "ing", "ong",
        "ian", "iao", "uai", "uan", "üan",
        "ai", "ei", "ao", "ou",
        "ia", "ie", "iu", "in", "ua", "uo", "ui", "un", "ue", "üe",
        "ve", "an", "en", "er",
        "ü", "v", "a", "o", "e", "i", "u",
    )

    private val ROMAJI_TO_KANA: Map<String, String> = buildMap {
        val lines = listOf(
            "a:あ i:い u:う e:え o:お",
            "ka:か ki:き ku:く ke:け ko:こ",
            "ga:が gi:ぎ gu:ぐ ge:げ go:ご",
            "sa:さ si:し su:す se:せ so:そ sha:しゃ shu:しゅ sho:しょ she:しぇ",
            "za:ざ zi:じ zu:ず ze:ぜ zo:ぞ ja:じゃ ju:じゅ jo:じょ je:じぇ",
            "ta:た ti:ち tu:つ te:て to:と cha:ちゃ chu:ちゅ cho:ちょ che:ちぇ tsa:つぁ tsi:つぃ tse:つぇ tso:つぉ",
            "da:だ di:ぢ du:づ de:で do:ど",
            "na:な ni:に nu:ぬ ne:ね no:の nya:にゃ nyu:にゅ nyo:にょ",
            "ha:は hi:ひ hu:ふ he:へ ho:ほ hya:ひゃ hyu:ひゅ hyo:ひょ fa:ふぁ fi:ふぃ fe:ふぇ fo:ふぉ",
            "ba:ば bi:び bu:ぶ be:べ bo:ぼ bya:びゃ byu:びゅ byo:びょ",
            "pa:ぱ pi:ぴ pu:ぷ pe:ぺ po:ぽ pya:ぴゃ pyu:ぴゅ pyo:ぴょ",
            "ma:ま mi:み mu:む me:め mo:も mya:みゃ myu:みゅ myo:みょ",
            "ya:や yi:い yu:ゆ ye:いぇ yo:よ",
            "ra:ら ri:り ru:る re:れ ro:ろ rya:りゃ ryu:りゅ ryo:りょ",
            "wa:わ wi:うぃ we:うぇ wo:を wai:わい",
            "ka:か kya:きゃ kyu:きゅ kyo:きょ",
            "gya:ぎゃ gyu:ぎゅ gyo:ぎょ",
            "v:ヴ va:ヴぁ vi:ヴぃ vu:ヴ ve:ヴぇ vo:ヴぉ",
            "n:ん nn:ん",
        )
        lines.forEach { line ->
            line.split(' ').filter { it.contains(':') }.forEach { pair ->
                val key = pair.substringBefore(':')
                val value = pair.substringAfter(':')
                if (key.isNotEmpty() && value.isNotEmpty()) put(key, value)
            }
        }
        // A few extra yoon spellings used by common reclists.
        put("sya", "しゃ"); put("syu", "しゅ"); put("syo", "しょ")
        put("tya", "ちゃ"); put("tyu", "ちゅ"); put("tyo", "ちょ")
        put("jya", "じゃ"); put("jyu", "じゅ"); put("jyo", "じょ")
        put("dya", "でゃ"); put("dyu", "でゅ"); put("dyo", "でょ")
    }

    private val ROMAJI_KEYS: List<String> = ROMAJI_TO_KANA.keys.sortedByDescending { it.length }
}