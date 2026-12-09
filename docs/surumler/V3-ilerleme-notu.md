# V3 — İlerleme notu (devir için; her commit'te güncellenir)

**Dal:** v3 (taban `v2`; PR #15 birleşmedi → yığılmış PR, base=v2).
**Durum:** SÜRÜYOR.

## Yapılanlar
- Commit 1 (core/habit): `DailyGoal` (5/10/20 dk|sayfa, varsayılan 10 dk), `GoalWeek`, `FinishEstimate`,
  `WeeklyReport` + `WeeklyTip`, `HabitMoments` (mezuniyet, 7+ gün "tekrar hoş geldin", "yeni hafta"),
  `ReminderPolicy` (medyan−30, sessiz saat 22/21–08, günde ≤1, okunduysa yok, 3 yanıtsız → 7 günde ≤3).
  Testler: `Scenarios60` (4 senaryo, beklenen seri gün gün elle), `HabitScenarioTest` (ölçüt 1),
  `ReminderSimulationTest` (ölçüt 2–3, rapor `aliskanlik-raporu.md`), `DailyGoalTest`. Yerelde 39/39 yeşil.

- Commit 2 (uygulama): Prefs (günlük hedef, gönderim günlüğü, anlar), `domain/HabitLoop` (+ WidgetState),
  `reminder/Reminders` → ReminderPolicy + Clock (`runNow`, `schedule`), `ReminderTexts` (12 kitaplı + 12 genel,
  TR/EN), Glance widget'ları (`widget/ReadingWidgets.kt`, `MidnightWorker`), `AppLinks` ("Oku" → `session/<id>`),
  MainActivity yönlendirme (`AppRoot(pendingRoute)`), Bugün: hedef halkası, haftalık özet + PNG paylaşım
  (`share/SummaryImage`, FileProvider), mezuniyet, tekrar hoş geldin, "yeni hafta"; oturum sonu sayfa tekerleği +
  tahmini bitiş; onboarding/Ayarlar günlük hedef; versionName 0.13.0-v3.
  Testler: `ReminderTextsTest`, `WidgetTest` (8 görüntü + Oku), `HabitLoopScreenshotTest` (32–36), `OfflineV3Test`.

## Son ölçümler
- Yerel (habitlab): 4 senaryo 60/60 gün birebir; bildirim: günde en çok 1, okunmuş günde 0, sessiz saatte 0,
  azaltmada 7 günde en çok 3. CI henüz yok.

## Kalanlar
- Uygulama: Prefs (günlük hedef, bildirim günlüğü, mezuniyet/özet/geri dönüş bayrakları), Reminders.kt'nin
  ReminderPolicy'ye bağlanması (Clock enjeksiyonu), ≥20 TR + ≥20 EN metin + suçlayıcı kelime testi.
- Glance widget (küçük/orta), "Oku" → oturum, 8 önizleme görüntüsü, gece yarısı + oturum sonu güncelleme.
- Bugün: hedef halkası, haftalık özet kartı + PNG paylaşım, mezuniyet, geri dönüş; oturum sonu sayfa tekerleği +
  tahmini bitiş; onboarding/Ayarlar günlük hedef.
- Ağ kapalı testi, ekran görüntüleri 30–33 (+EN/koyu), versionName 0.13.0-v3, belgeler, PR.

## İşe yaramayanlar
- 5b5f666 CI: 96 testten 1'i düştü — widget'tan soğuk açılışta `nav.navigate` NavHost grafiği kurulmadan
  çalışıyordu (gerçek hata). Düzeltme: `currentBackStackEntryFlow.first()` beklenip sonra gidiliyor.
  Aynı turda widget raporu: 8 görüntü ✅ (koyu zemin parlaklığı 0.12, açık 0.97); ağ kapalı: 8 özellik ✅, 0 deneme.

## Sıradaki adım
- Commit 2'nin CI sonucunu oku (derleme hataları, Glance render, testler), düzelt.

## Yorum kararı (KARARLAR'a yazılacak)
- "Okunan günde 0 bildirim" = bildirim anında o gün okuma kaydı varsa gönderilmez (V3.md: "o gün okunduysa
  gönderilmez"). Okumadan önce giden hatırlatma, okumayı tetikleyen olaydır; geleceği bilemez.
