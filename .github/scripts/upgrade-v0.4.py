from pathlib import Path
p=Path('app/src/main/java/com/motoroy/adres/MainActivity.kt')
s=p.read_text()
def change(old,new,label):
 global s
 assert old in s and s.count(old)==1, f'could not patch {label} count={s.count(old)}'
 s=s.replace(old,new)
change('AddressEngine.extractReceipt(text.text)', 'ReceiptPrecision.parse(text.text)', 'parse receipt sections conservatively')
change('''        val baseQueries = AddressEngine.mapQueries(address)
        val hint = AddressEngine.landmarkHint(instructionsInput.text.toString())
        val queries = (baseQueries + listOfNotNull(
            hint?.let { AddressEngine.queryForMap("$address, $it") }
                ?.takeIf { address.length < 75 }
        )).distinct().take(3)''', '''        // Only street, neighbourhood, district and literal door number: no delivery notes.
        val queries = AddressEngine.mapQueries(ReceiptPrecision.clean(address)).distinct().take(2)''', 'never pass notes to geo')
change('''                        val rejected = judgement.contains("reddedildi")
                        if (rejected) rejectedCount++
                        val pin = ResultPin(line, result.latitude, result.longitude, judgement, false)
                        if (!rejected) good += pin to AddressEngine.candidateScore(address, line)
                        addCandidate("${index + 1}. $line\\n$judgement\\n${if (rejected) "⛔ Yanlış eşleşme, seçilemez" else "↗ Bu koordinatı seç"}", !rejected) {''','''                        val rejected = judgement.contains("reddedildi")
                        if (rejected) rejectedCount++
                        val literalDoorMatched = !rejected && ReceiptPrecision.corroboratedDoor(address, line)
                        val pin = ResultPin(line, result.latitude, result.longitude, judgement, false)
                        if (literalDoorMatched) good += pin to AddressEngine.candidateScore(address, line)
                        addCandidate("${index + 1}. $line\\n$judgement\\n${if (literalDoorMatched) "↗ Tahmini bina koordinatını kontrol et" else "⛔ Numara/sokak doğrulanmadı — yalnız sokak aranacak"}", literalDoorMatched) {''', 'reject doorless map candidates')
change('''                    if (good.isEmpty()) {
                        statusText.text = "${valid.size} sonuç bulundu ama sokak veya bina bilgisi farklı. Yanlış koordinatla rota açılmayacak. Haritalar'da adresi kontrol edin."
                        selectedText.text = "Uygun koordinat yok. Haritalar'da metin araması açabilirsiniz."
                    } else {
                        // Only auto-select with some corroborating street/building evidence.
                        val best = good.maxByOrNull { it.second }
                        if (best != null && best.second >= 8) {
                            choose(best.first)
                            statusText.text = "${good.size} uygun harita adayı var. En iyi aday seçildi; kesin bina girişi sayılmaz."
                        } else {
                            statusText.text = "${good.size} harita önerisi var ancak sokak/bina henüz eşleşmedi. Karttan kontrol ederek seçin."
                            selectedText.text = "Kesin koordinat seçilmedi. Öneriyi inceleyin veya Haritalar'da arayın."
                        }
                    }''','''                    if (good.isEmpty()) {
                        statusText.text = "Numara ve sokak birlikte doğrulanamadı. Yanlış kapıya yönlendirmemek için Google Haritalar'da yalnız sokak açılacak."
                        selectedText.text = "Kesin bina pini yok; 'Navigasyonu aç' yalnız sokağı arar."
                    } else {
                        // Geocoder positions are estimates even when textual components match.
                        statusText.text = "${good.size} kapı/sokak eşleşmesi var. Konumu karttan inceleyip seçin; otomatik kesin pin atanmaz."
                        selectedText.text = "Bir eşleşmeye dokunup haritada kontrol edin veya sadece sokağı açın."
                    }''', 'no automatic approximate coordinate')
change('''            val hint = AddressEngine.landmarkHint(instructionsInput.text.toString())
            val query = if (hint != null && AddressEngine.mapQueries(address).isEmpty())
                AddressEngine.queryForMap("$address, $hint") else AddressEngine.queryForMap(address)''','''            // When the house number is not confirmed, never send it or a delivery note to Maps.
            val query = ReceiptPrecision.streetOnlyQuery(address)''','street-only Google Maps')
change('''            statusText.text = "Kesin koordinat bulunmadı. Google Haritalar'da adres araması açılıyor; sonucu ve kapı numarasını kontrol edin."''', '''            statusText.text = "Kapı numarası doğrulanmadı. Google Haritalar'da yalnız sokak aranıyor; binayı kendiniz kontrol edin."''','honest navigation message')
change('''            AlertDialog.Builder(this).setTitle("Haritada adresi kontrol edin")
                .setMessage("Metin araması açılacak. Bulunan pin doğrulanmış bina girişi değildir.")''','''            AlertDialog.Builder(this).setTitle("Haritada sokağı kontrol edin")
                .setMessage("Adresin yalnız sokak/mahalle/ilçe bölümü aranacak. Fiş notları veya doğrulanmamış kapı numarası haritaya aktarılmayacak.")''','map warning')
p.write_text(s)

g=Path('app/build.gradle.kts');s=g.read_text();assert 'versionCode = 4' in s;s=s.replace('versionCode = 4','versionCode = 5').replace('versionName = "0.3.0"','versionName = "0.4.0"').replace('applicationIdSuffix = ".beta3"','applicationIdSuffix = ".beta4"');g.write_text(s)
