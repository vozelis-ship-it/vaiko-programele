# Mokausi ir žaidžiu — vaiko mokymosi programėlė

1 klasės užduotys (matematika, lietuvių, anglų) + „YouTube“ tik tėvų patvirtintiems vaizdo įrašams, kurį laiką vaikas užsidirba išsprendęs užduotis.
Savininkas: Valdas (ne programuotojas). Atsakyk lietuviškai, paprastai, trumpai.

## Struktūra
- `index.html` — visa programa vienu failu (CSS + JS, be bibliotekų ir be build).
- `manifest.json`, `icon*.png/svg` — PWA (įdiegimas planšetėje).
- `firestore.rules` — Firebase saugumo taisyklės (kopija; tikros veikia Firebase konsolėje).
- `netlify.toml` — Netlify publikavimas (tik statiniai failai). Svetainė: https://mokausi-ir-zaidziu.netlify.app/
- `android/` — Android programėlė „Mokausi“ (Kotlin, minSdk 26, targetSdk 35, paketas `lt.mokausi.app`): WebView su svetaine + sargas žaidimams. Versija `android/version.txt`.
- `.github/workflows/android.yml` — pasirašytas APK + GitHub Release. `docs/ANDROID.md` — instrukcija tėvams.
- `tests/` — `test.html` (logika: užduotys, nuorodos, YouTube atlygių riba ir ciklas, seni duomenys), `test2.html` (naudotojo veiksmai: raundai, kortelės, tėvų zona, šuniukas), `test3.html` (Android tiltas su netikru AndroidBridge), `synctest.js` (Node, du įrenginiai + netikras Firestore), `run.sh` (paleidžia viską).

## Svarbiausios taisyklės
- Po kiekvieno pakeitimo padidink `VERSION` (index.html viršuje) — Valdas pagal ją planšetėje mato, ar atsinaujino.
- Neperrašinėk veikiančios logikos be reikalo; keisk minimaliai.
- Būsena: localStorage raktas `vp_v1`; šeimos kodas atskirai `vp_family`.
- Sinchronizacija: Firestore REST (be SDK), dokumentas `families/{kodas}`, laukas `data` (JSON tekstas). Tėvų dalis (`P_F`: videos, settings, bonusTotal, cheer; `pts`) ir vaiko dalis (`C_F`: stars, balance, earned, log, bonusApplied, rounds, levels, streak, badges, rewards; `cts`) sulyginamos atskirai pagal laiko žymą (naujesnis laimi). Naujus laukus dėk į `DEFAULTS` (ir į `P_F`/`C_F`), kad seni duomenys nesulūžtų.
- Tėvų +5/+10 min. keliauja kaip skirtumas `bonusTotal − bonusApplied` (nedingsta sinchronizuojant). Prisijungiant prie kodo (`joining`) laimi įrenginys su tikrais duomenimis.
- Lygiai 1–3 (`levels`): kyla po `PERFECT_TO_LEVEL` (3) raundų be klaidų (10/10) tame lygyje, skaičiuojama sumiškai (`perfects`, vaiko dalis); 0–4 teisingi → žemyn. Pasikeitus lygiui `perfects` nusinulina.
- YouTube atlygių riba: dalykas per ciklą duoda ne daugiau kaip `settings.perSubject` (1–10, numatyta 3) atlygių; skaitliukai `rewards` (vaiko dalis). Atlygis skaičiuojamas tik kai raundas iš tikro davė minučių. Kai visi dalykai pasiekia ribą — `cycleCheck()` nunulina visus (naujas ciklas). Per naktį ciklas nenusinulina, bet `dailyUnlock()` kiekvieną naują dieną (`unlockDay`, vaiko dalis) užrakintiems dalykams grąžina po 1 raundą (N → N−1). Užbaigus ciklą — prizas `settings.cycleBonus` min. (numatyta 10, 0–60, dienos ribos neskaičiuoja) ir ženklelis `cycle`. Pradžios ekrane `goalHtml()` — „Dar X raundai → Nauja licencija“, Bobis ragina, kai liko vienas dalykas. Dienos riba `cap` galioja papildomai.
- Bobis — augintinis: `st.bobis` {bones, food, joy, energy (0–100), xp, t} (vaiko dalis). Juostos mažėja `BOB_DECAY` per valandą, skaičiuojamos `bob()` nuo `t` — piešiant NIEKO neįrašyti (kitaip telefonas perrašytų vaiko duomenis); keisti tik per `bobChange()`. +1 🦴 už teisingą atsakymą (`settle`), maitinimas kainuoja 1 🦴. Augimas `BOB_LEVELS` pagal xp (dydis `--s`, aksesuaras). `bobNeed()` — ko trūksta (Bobis primena). Nemiršta.
- Anglų užduotyse prie tekstinių atsakymų 🔊 (`data-act=sayopt`, `.optwrap`); prie paveikslėlių (listen) — ne.
- Laikas skaičiuojamas tik kai YouTube grotuvo būsena = 1 (groja).
- Firebase projektas: `lukrecijos-programele` (Spark, nemokamas). `apiKey` web programoms yra viešas; apsaugą užtikrina `firestore.rules` ir slaptas šeimos kodas.
- Numatytasis PIN 1234 — keisti tėvų zonoje. PIN tik užraktas nuo vaiko, ne tikra apsauga.

## Testai prieš kiekvieną pakeitimą
- Viskas vienu kartu: `bash tests/run.sh` (reikia Chrome ir Node; turi baigtis „VISI TESTAI PRAĖJO“).
- Arba rankiniu būdu: `python3 -m http.server 8765` → `http://localhost:8765/tests/test.html` ir `tests/test2.html` (#out: „Klaidų: 0“); `node tests/synctest.js`.
- Testai išvalo svetainės localStorage — leisti tik vietiniame serveryje.

## Android dalis
- Failai `android/app/src/main/java/lt/mokausi/app/`: `MainActivity` (WebView, offline ekranas, pilno ekrano video, window.open → išorėje, mikrofonas Bobiui), `AndroidBridge` (JS tiltas), `Store` (SharedPreferences), `GameGuardService` (AccessibilityService), `BlockActivity`, `Updater` (GitHub Releases), `EduWebActivity` (mokymosi puslapiai — EDUKA, Oxford — programėlės viduje, kad Chrome ribojimai negaliotų; pramogų domenai `BLOCKED` neatidaromi). EduWebActivity automatinis prisijungimas (1.0.3): `LOGIN_JS` įterpiamas kiekviename puslapyje — kai žmogus prisijungia, `MokausiLogin.save()` įrašo vardą/slaptažodį į `Store` (raktas = domenas `siteOf()`, pvz. eduka.lt, oup.com); kitą kartą užpildo formą ir paspaudžia „Prisijungti“ (ne dažniau kaip kas 60 s, kad blogas slaptažodis nesuktų rato). Palaiko 2 žingsnių prisijungimą. „Prisijungti su Google“ WebView neveikia (Google draudžia). `MainActivity.openExternal()`: visi http(s) adresai, išskyrus `BLOCKED` (YouTube ir kt.), → `EduWebActivity`; YouTube → išorėje (ten galioja sargas/Family Link).
- `window.AndroidBridge`: `getApps()` [{pkg,name,icon(48px base64),isNew}], `setGames(json)`, `getGames()`, `markSeen(pkg)`, `setBalance(sec)`, `takeUsedSeconds()`, `isGuardOn()`, `openGuardSettings()`, `getAppVersion()`, `loginSites()`, `clearLogins()` (tėvų kortelėje „Pamiršti“), `openLearning(url)` (EDUKA/Oxford → `EduWebActivity`), `speak(text, lang, pitch)` → "ok"/"missing"/"init", `stopSpeak()`, `ttsStatus(lang)`.
- Balsas: Android WebView NETURI `speechSynthesis` — index.html `speak()`/`stopSpeak()`/`hasVoice()` programėlėje naudoja AndroidBridge TextToSpeech (manifeste `<queries>` TTS_SERVICE). `EduWebActivity` prisistato kaip Chrome (be „; wv“), kad svetainės leistų prisijungti.
- Balansas programėlėje = paskutinis `setBalance` − dar nepaimtos žaidimų sekundės (todėl pasenęs setBalance nesugadina). Svetainė: `abPull()` startuojant ir grįžus (visibilitychange + `window.__vpAndroidResume`) atima `takeUsedSeconds()` iš `st.balance`, įrašo `{s:'games', t:'games', sec}` į log; `abPushBalance()` po `save()` ir kas 5 s.
- index.html: VISI Android kvietimai per `abCall()` ir tik jei `AB` (window.AndroidBridge) yra — naršyklėje nieko nekeičia. Žaidimų įrašai log'e neskaičiuojami kaip užduotys.
- Kompiliuoti vietoje: reikia JDK 17 ir Android SDK (35); `cd android && ./gradlew assembleDebug` (sdk.dir į `android/local.properties`, jis .gitignore).
- **Nauja Android versija**: padidink `android/version.txt` (pvz. 1.0.0 → 1.0.1), commit + push → GitHub Actions sukuria Release `v1.0.1` su `app-release.apk` → programėlė pasiūlo atnaujinti.
- Raktas: `~/Documents/Mokausi-raktas/` (NE repo). Secrets: ANDROID_KEYSTORE_BASE64, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, ANDROID_KEY_PASSWORD.
- Repo viešas (nuo 2026-11-15), Secrets įdėti — Releases ir atnaujinimai veikia.

## Užduotys pagal pratybas
- Pratybų nuotraukos: `/Users/v.ozelis/Desktop/Claude darbai/TEMPLLATES/Vaiko programele/<data>/` — NEdėti į šį aplanką (Netlify publikuoja viską, būtų vieša).
- 2026-11-15 pagal pratybas (skaičiai iki 20, tekstiniai uždaviniai, atkarpos cm, „į“, vardai, Ką? nosinė) pridėta: `numname`, `neighbor`, `ruler`, `rulercmp`, `story` su schema (1 lygis), `nosine` (+ `ACC` formos), `caps`, `ijword`. Užduotis kurti savas, ne kopijuoti pratybų.
- 2026-11-16 anglų vadovėlis (Starter: greetings, numbers 1–10, colours; 1 skyrius „What can we see at school?“: classroom objects, stationery, What's this? It's a…, I've got / I haven't got, feelings) — pridėta: `school` (+ `SCHOOL`, `SCHOOL_SVG` piešinėliai), `whatsthis`, `ivegot`, `feelings`, `greet`; `listen` dabar daugiausia su klasės daiktais. Britų anglų (rubber, colour). Kitiems skyriams (2: family, 3: toys, 4: pets…) — pridėti naujus tipus ir perdėlioti `SUBJECTS.en.bags`.
- 2026-12-03 matematika „Sudėtis iki 20“ (be perėjimo ir su perėjimu per dešimtį; vaikui sekasi sunkiai) — pridėta: `bond10`, `teenadd`, `colsum`, `tensones`, `maketen` (ŽINGSNINĖ: `q.steps` + `q.visAt(k)`, variklis `stepAnswer()`/`curQ()`; klaida žingsnyje → parodom teisingą ir tęsiam, žvaigždutė tik be klaidų), `numline` (šuoliukai), `add20x`, `whichsum`, `eurmiss`, `money20` (10 € banknotas), `review` (viena senesnė tema). Pagalbiniai: `tenFrames(a,b)`, `jumpLine(a,b,arcs)`. Matematikos rinkiniai perdėlioti — senos temos tik per `review`.
- 2026-12-03 lietuvių: mėnesiai ir metų laikai (vaikas painioja) — `season`, `monthsof`, `seasonmonths`, `monthorder` (+ `MONTHS`, `MONTHS_GEN`, `MONTHS_ACC`, `SEASONS`). LT 3 lygyje 7 iš 10 — šios temos, 2 lygyje 2.

## Dar neužbaigta
- ✅ 2026-11-21 planšetėje patikrinta: balsas (TTS per Android 1.0.2) veikia.
- Dar tikrinti planšetėje: EDUKA/Oxford programėlės viduje (1.0.2), YouTube įterpimas, sargas su žaidimais.
