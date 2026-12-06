package com.motoroy.adres

/** Conservative receipt parser: delivery notes cannot become address or map coordinates. */
object ReceiptPrecision {
    private val addressHeading = Regex("(?iu)^\\s*(?:teslimat\\s+)?adres(?:i)?\\s*(?:[:：-]\\s*|$)(.*)")
    private val notesHeading = Regex("(?iu)^\\s*(?:adres\\s+tarifi|tarif(?:i)?|teslimat\\s+notu|sipariş\\s+notu|siparis\\s+notu|müşteri\\s+notu|not(?:lar)?|açıklama|aciklama|kurye\\s+notu|özel\\s+talimat)\\s*(?:[:：-]\\s*|$)(.*)")
    private val otherHeading = Regex("(?iu)^\\s*(?:sipariş\\s*(?:no|numarası)|siparis\\s*(?:no|numarasi)|ödeme(?:\\s+tipi)?|odeme(?:\\s+tipi)?|toplam|tutar|kdv|ara\\s+toplam|ürün|urun|adet|müşteri|musteri|telefon|tel|gsm|restoran|şube|paketçi|paketci|sipariş\\s+tarihi|tarih|kod)\\s*[:：-]?\\s*(?:.*)$")
    private val embeddedNote = Regex("(?iu)(?:^|[;,|]\\s*|\\s+)(?:adres\\s+tarifi|tarif(?:i)?|teslimat\\s+notu|sipariş\\s+notu|siparis\\s+notu|müşteri\\s+notu|not(?:lar)?|açıklama|aciklama|kurye\\s+notu|özel\\s+talimat)\\s*[:：-]")
    private val instructionStart = Regex("(?iu)(?:[,;]\\s*|\\s+)(?:lütfen|lutfen|beni\\s+ara|bizi\\s+ara|aradığında|aradiğinda|telefon\\s+et|zil(?:i)?\\s+çal|zili\\s+cal|kapıya\\s+bırak|kapiya\\s+birak|kapıyı\\s+çal|kapiyi\\s+cal|çatal|catal|sos\\s+|sipariş\\s+|siparis\\s+)\\b")
    private val phone = Regex("(?<![0-9A-Za-z])(?:\\+90[\\s()-]*|0090[\\s()-]*|0[\\s()-]*)?5\\d{2}(?:[\\s()-]*\\d){7}(?!\\d)")
    private val customerPrefix = Regex("^\\s*\\+?\\d[\\d\\s()-]{8,16}\\s*[:：]\\s*[^,;]+")
    private val floorUnit = Regex("(?iu)(?:[,;]\\s*|\\s+)\\b(?:iç\\s*kapı|ic\\s*kapi|daire|d\\.?|kat|blok|giriş|giris|apartman|apt|site(?:si)?)\\s*[:：#-]?\\s*[\\p{L}0-9._-]*(?:\\s*/\\s*[\\p{L}0-9_-]+)?")
    private val number = Regex("(?iu)\\b(?:bina\\s*)?(?:no|numara)(?:su)?\\s*[:：.#-]?\\s*\\d+[a-zA-Z]?(?:[/\\-]\\d+[a-zA-Z]?)?")
    private val area = Regex("(?iu)\\b(?:mahallesi|mahalle|mah|mh|sokak|sokağı|sokagi|sok|sk|cadde|caddesi|cad|cd|bulvar|bulvarı|bulvari|blv)\\b")
    private val directions = Regex("(?iu)^(?:lütfen|lutfen|beni\\s+ara|aradığında|telefon\\s+et|çatal|catal|sipariş\\s+|siparis\\s+|kodu|kapıda\\s+bekle|kapi\\s+çal|zile\\s+bas)")
    private val addressExtra = Regex("(?iu)\\b(?:no|bina\\s+no|daire|kat|blok|apt|apartman|site(?:si)?|giriş|giris)\\b")
    private val separators = Regex("^[=\\-_*\\s]{4,}$")

    fun parse(raw: String): AddressEngine.Extraction {
        val baseline = AddressEngine.extractReceipt(raw)
        var section = 0
        var hadAddressHeading = false
        val explicitAddress = mutableListOf<String>()
        val noteLines = mutableListOf<String>()
        val unlabelled = mutableListOf<String>()
        for (original in raw.lines()) {
            val line = original.replace(Regex("[\\t ]+"), " ").trim()
            if (line.isBlank() || separators.matches(line)) continue
            val noteHeader = notesHeading.matchEntire(line)
            if (noteHeader != null) {
                section = 2
                noteHeader.groupValues.getOrNull(1)?.takeIf(String::isNotBlank)?.let(noteLines::add)
                continue
            }
            val addressHeader = addressHeading.matchEntire(line)
            if (addressHeader != null) {
                section = 1
                hadAddressHeading = true
                addressHeader.groupValues.getOrNull(1)?.takeIf(String::isNotBlank)?.let { appendAddressOrNote(it, explicitAddress, noteLines) }
                continue
            }
            if (otherHeading.matches(line)) { section = 3; continue }
            when (section) {
                1 -> appendAddressOrNote(line, explicitAddress, noteLines)
                2 -> noteLines += line
                0 -> unlabelled += line
            }
        }
        val selected = if (hadAddressHeading) explicitAddress else unlabeledAddress(unlabelled)
        val address = clean(selected.joinToString(" ")).take(300)
        val plausible = streetPresent(address)
        val instructions = (baseline.deliveryInstructions + " " + noteLines.joinToString(" "))
            .replace(Regex("\\s+"), " ").trim().take(350)
        return baseline.copy(address = address, plausible = plausible,
            note = if (plausible) "Adres ve teslimat notu ayrıldı. Sokak/bina numarasını kontrol edin."
              else "Güvenilir sokak okunamadı; adresi elle kontrol edin.",
            deliveryInstructions = instructions)
    }

    private fun appendAddressOrNote(line: String, address: MutableList<String>, notes: MutableList<String>) {
        val embedded = embeddedNote.find(line)
        val start = embedded?.range?.first ?: -1
        val before = (if (start >= 0) line.substring(0, start) else line).trim()
        if (before.isNotBlank()) {
            val directive = instructionStart.find(before)
            if (directive != null) {
                val addressPart = before.substring(0, directive.range.first).trim(' ', ',', ';')
                if (addressPart.isNotBlank() && isAddressLine(addressPart)) address += addressPart
                notes += before.substring(directive.range.first).trim(' ', ',', ';')
            } else if (directions.containsMatchIn(before)) notes += before
            else if (isAddressLine(before) || address.isNotEmpty() && !before.contains(Regex("(?iu)\\b(?:sipariş|siparis|ödeme|odeme|toplam|fiş|fis)\\b"))) {
                if (isAddressLine(before) || looksLikeDistrict(before)) address += before
            }
        }
        if (start >= 0) {
            val rest = line.substring(embedded!!.range.last + 1).trim(' ', ':', '：', '-', ';', ',')
            if (rest.isNotBlank()) notes += rest
        }
    }

    private fun unlabeledAddress(lines: List<String>): List<String> {
        val ix = lines.indexOfFirst { streetPresent(it) && !directions.containsMatchIn(it) }
        if (ix < 0) return emptyList()
        val result = mutableListOf<String>()
        if (ix > 0 && looksLikeDistrict(lines[ix - 1])) result += lines[ix - 1]
        result += lines[ix]
        for (line in lines.drop(ix + 1).take(3)) {
            if (looksLikeDistrict(line) || number.containsMatchIn(line) || area.containsMatchIn(line)) result += line
            else break
        }
        return result
    }

    private fun looksLikeDistrict(line: String): Boolean =
        AddressEngine.districtFrom(line) != null || line.contains(Regex("(?iu)\\b(?:sakarya|mahallesi|mahalle|mah|mh)\\b"))

    private fun isAddressLine(line: String): Boolean =
        streetPresent(line) || area.containsMatchIn(line) || addressExtra.containsMatchIn(line) || looksLikeDistrict(line)

    fun streetPresent(address: String): Boolean = AddressEngine.streetNumber(address) != null ||
        AddressEngine.streetName(address) != null ||
        address.contains(Regex("(?iu)\\b(?:sokağı|sokagi|caddesi|cadde|bulvarı|bulvari|bulvar|blv)\\b"))

    fun clean(text: String): String {
        val cut = embeddedNote.find(text)?.range?.first
        val first = if (cut != null) text.substring(0, cut) else text
        val dir = instructionStart.find(first)
        val second = if (dir != null) first.substring(0, dir.range.first) else first
        return second.replace(customerPrefix, " ").replace(phone, " ")
            .replace(Regex("(?iu)^(?:teslimat\\s+)?adres(?:i)?\\s*[:：-]?\\s*"), "")
            .replace(Regex("\\s+"), " ").trim(' ', ',', ';', ':')
    }

    fun streetOnlyQuery(address: String): String {
        val sanitized = clean(address).replace(number, " ")
            .replace(floorUnit, " ")
            .replace(Regex("(?iu)\\b(?:kapı|kapi)\\s*[:：-]?\\s*\\w+"), " ")
            .replace(Regex("\\s+"), " ").trim(' ', ',', ';')
        return AddressEngine.queryForMap(sanitized)
    }

    fun corroboratedDoor(input: String, result: String): Boolean {
        val number = AddressEngine.expectedBuildingNumber(input) ?: return false
        if (number != AddressEngine.expectedBuildingNumber(result)) return false
        val inputStreet = AddressEngine.streetNumber(input) ?: AddressEngine.streetName(input) ?: return false
        val resultStreet = AddressEngine.streetNumber(result) ?: AddressEngine.streetName(result) ?: return false
        if (inputStreet != resultStreet) return false
        val district = AddressEngine.districtFrom(input)
        val neighbourhood = AddressEngine.neighborhoodFrom(input)
        if (district == null && neighbourhood == null) return false
        if (district != null && district != AddressEngine.districtFrom(result)) return false
        if (neighbourhood != null && neighbourhood != AddressEngine.neighborhoodFrom(result)) return false
        return true
    }
}
