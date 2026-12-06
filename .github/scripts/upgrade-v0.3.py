from pathlib import Path
root = Path.cwd()
engine = root / 'app/src/main/java/com/motoroy/adres/AddressEngine.kt'
activity = root / 'app/src/main/java/com/motoroy/adres/MainActivity.kt'
gradle = root / 'app/build.gradle.kts'
tests = root / 'app/src/test/java/com/motoroy/adres/AddressEngineUnitTest.kt'
def change(path, original, updated, label):
    s = path.read_text(encoding='utf-8')
    if original not in s:
        if updated in s: print('Already:', label); return
        raise ValueError('Patch mismatch: ' + label)
    if s.count(original) != 1: raise ValueError('Nonunique patch: ' + label)
    path.write_text(s.replace(original, updated), encoding='utf-8')
    print('Patched:',label)
change(engine,
  'fun districtFrom(address: String): String? = districts.firstOrNull { containsFolded(address, it) }',
  '''fun districtFrom(address: String): String? {
        val normalized = fold(address)
        return districts.firstOrNull {
            Regex("(?<![a-z])" + Regex.escape(fold(it)) + "(?![a-z])").containsMatchIn(normalized)
        }
    }
    /** Extract the last neighbourhood word and avoid inventing location from instructions. */
    fun neighborhoodFrom(address: String): String? {
        val normalized = fold(address)
        return Regex("\\\\b([a-z0-9]+)\\\\s+(?:mahallesi|mah|mh)\\\\.?(?![a-z])")
            .find(normalized)?.groupValues?.getOrNull(1)
    }
    /** Textual descriptions are hints, never verified coordinates. */
    fun landmarkHint(instructions: String): String? {
        val short = instructions.replace(phoneLike, " ").trim().take(120)
        val cue = Regex("(?iu)\\\\b(?:karşısı|karsisi|arkası|arkasi|önü|onu|yanı|yani|yakını|yakini|valilik|hastane|okul|cami|market|köprü|kopru|meydan|prefabrik)\\\\b")
        return short.takeIf { cue.containsMatchIn(it) }
    }''', 'district/neighbourhood/landmark')
change(engine,
    '''        val expected = expectedBuildingNumber(input)
        val received = expectedBuildingNumber(returned)''',
    '''        val inputNeighbourhood = neighborhoodFrom(input)
        val foundNeighbourhood = neighborhoodFrom(returned)
        if (inputNeighbourhood != null && foundNeighbourhood != null && inputNeighbourhood != foundNeighbourhood)
            return "Mahalle farklı ($inputNeighbourhood ve $foundNeighbourhood) — reddedildi"
        val expected = expectedBuildingNumber(input)
        val received = expectedBuildingNumber(returned)''', 'neighbourhood rejection')
change(engine,
    '''    fun candidateScore(input: String, returned: String): Int {
        var score = 0
        if (streetNumber(input) != null && streetNumber(input) == streetNumber(returned)) score += 3
        if (streetName(input) != null && streetName(input) == streetName(returned)) score += 3
        if (expectedBuildingNumber(input) != null && expectedBuildingNumber(input) == expectedBuildingNumber(returned)) score += 5
        if (districtFrom(input) != null && districtFrom(input) == districtFrom(returned)) score += 1
        return score
    }''',
    '''    fun candidateScore(input: String, returned: String): Int {
        val expectedStreet = streetNumber(input) ?: streetName(input)
        val receivedStreet = streetNumber(returned) ?: streetName(returned)
        val expectedHouse = expectedBuildingNumber(input)
        val returnedHouse = expectedBuildingNumber(returned)
        var score = 0
        if (expectedStreet != null && expectedStreet == receivedStreet) score += 5
        else if (expectedStreet != null) score -= 5
        if (expectedHouse != null && expectedHouse == returnedHouse) score += 5
        else if (expectedHouse != null) score -= 4
        if (districtFrom(input) != null && districtFrom(input) == districtFrom(returned)) score += 2
        if (neighborhoodFrom(input) != null && neighborhoodFrom(input) == neighborhoodFrom(returned)) score += 3
        if (expectedStreet != null && expectedStreet != receivedStreet) return minOf(score, 2)
        return score
    }''', 'multi-component candidate scoring')
change(activity,
    '''        val queries = AddressEngine.mapQueries(address)
        if (queries.isEmpty())''',
    '''        val baseQueries = AddressEngine.mapQueries(address)
        val hint = AddressEngine.landmarkHint(instructionsInput.text.toString())
        val queries = (baseQueries + listOfNotNull(
            hint?.let { AddressEngine.queryForMap("$address, $it") }
                ?.takeIf { address.length < 75 }
        )).distinct().take(3)
        if (queries.isEmpty())''', 'delivery hint search')
change(activity,
    '''                        if (best != null && best.second >= 3) {''',
    '''                        if (best != null && best.second >= 8) {''', 'autoselect only strong evidence')
change(activity,
    '''            val uri = Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(AddressEngine.queryForMap(address))}")''',
    '''            val hint = AddressEngine.landmarkHint(instructionsInput.text.toString())
            val query = if (hint != null && AddressEngine.mapQueries(address).isEmpty())
                AddressEngine.queryForMap("$address, $hint") else AddressEngine.queryForMap(address)
            val uri = Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(query)}")''', 'direct Google Maps search')
change(activity,
    '''        if (pin == null) {
            AlertDialog.Builder(this).setTitle("Koordinat henüz bulunmadı")
                .setMessage("Bu adresin güvenilir koordinatı seçilmedi. Google Haritalar'da adres metniyle arama açılsın mı? Bu işlem kesin bina noktasına rota başlatmaz.")
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Haritada ara") { _, _ -> openAddressSearchInMaps(askFirst = false) }
                .show()
            return
        }
        if (!pin.verified) {
            AlertDialog.Builder(this).setTitle("Konum henüz doğrulanmadı")
                .setMessage("Harita bir tahmini nokta buldu. Bina girişi farklı olabilir. Adresi ve bina numarasını kontrol ettiniz mi?")
                .setNegativeButton("Geri dön", null)
                .setPositiveButton("Haritada aç") { _, _ -> openMap(pin) }.show()
        } else openMap(pin)''',
    '''        if (pin == null) {
            statusText.text = "Kesin koordinat bulunmadı. Google Haritalar'da adres araması açılıyor; sonucu ve kapı numarasını kontrol edin."
            openAddressSearchInMaps(askFirst = false)
            return
        }
        if (!pin.verified)
            statusText.text = "Tahmini koordinatla Google Haritalar açılıyor. Bina girişini haritada kontrol edin."
        openMap(pin)''', 'one-tap Maps handoff')
change(gradle,
       'versionCode = 3\n        versionName = "0.2.0"',
       'versionCode = 4\n        versionName = "0.3.0"', 'bump version')
change(gradle,
       'applicationIdSuffix = ".beta"',
       'applicationIdSuffix = ".beta3"', 'install separately from previous beta')
s = tests.read_text(encoding='utf-8')
if 'fun wrongNeighbourhoodRejected' not in s:
    at=s.rfind('}')
    assert at >= 0
    s=s[:at]+'''    @Test fun wrongNeighbourhoodRejected() {
        assertTrue(AddressEngine.judgeCandidate("İstiklal Mah. Eskiköy Sokak No:42B, Serdivan",
            "Cumhuriyet Mah. Eskiköy Sokak No:42B, Serdivan", "Sakarya", 40.78, 30.4).contains("reddedildi"))
    }
    @Test fun noFalseConfidenceFromMatchingHouseAlone() {
        assertTrue(AddressEngine.candidateScore("Kemalpaşa 180. Sokak No:12", "182. Sk. No:12") < 8)
        assertTrue(AddressEngine.candidateScore("Kemalpaşa 180. Sokak No:12", "Serdivan No:12") < 8)
    }
    @Test fun streetAndDoorSupportBestCandidate() {
        assertTrue(AddressEngine.candidateScore("Kemalpaşa 180. Sokak No:12, Serdivan",
            "180. Sk. No:12, Serdivan") >= 8)
    }
    @Test fun landmarksAreNotTrustedCoordinates() {
        assertNotNull(AddressEngine.landmarkHint("Valilik binasının arkası, prefabrikler"))
        assertNull(AddressEngine.landmarkHint("D blok daire 14, 2. kat"))
    }
'''+s[at:]
    tests.write_text(s, encoding='utf-8')
print('MotoRoyAdres 0.3.0 enhancement completed')
