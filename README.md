# EWIDENCJA CZASU PRACY

Aplikacja internetowa (PWA) do prowadzenia wieloletniej ewidencji czasu pracy, nadgodzin, pracy po godzinach oraz bilansu urlopów na podstawie plików **Excel (`.xlsx` / `.xls`)** — zaprojektowana z myślą o wygodnej obsłudze zarówno na smartfonie (np. w Chrome na Androidzie), jak i na komputerze.

> **Wersja aplikacji:** `1.2.6`  
> **Hostowanie (PWA / GitHub Pages):** `https://robertskot.github.io/EwidencjaCzasuPracy/`

---

## Najważniejsze funkcje

* **Wieloletnia struktura arkusza:** zakładka **Podsumowanie Roczne** oraz 12 arkuszy miesięcznych (**Styczeń – Grudzień**) z automatycznym rozpoznawaniem weekendów i polskich świąt (w tym ruchomych).
* **Trzy widoki każdego miesiąca:**
  * **📱 Dni (Karty)** — wygodne karty dzienne na telefon z szybkimi przyciskami **Teraz** i **✕**, wyborem statusu dnia, przełącznikiem wcześniejszego startu oraz podglądem przeliczonych wartości na żywo
  * Podsum. i Wykaz** — pełne podsumowanie miesięczne (nominał, przepracowany czas, czas do odrobienia, bilans, nieobecności) oraz automatyczny **Wykaz dni z pracą po godz. 16:00 oraz zgłoszonym wcześniejszym startem**.
  * **📋 Tabela** — pełny widok tabelaryczny z zamrożonymi pierwszymi kolumnami i wierszem sum[span_6](start_span)[span_6](end_span).
* **Elastyczne zaokrąglanie minut:** możliwość włączenia/wyłączenia zaokrąglania, wyboru kroku (np. `1`, `5`, `10`, `15`, `30` min lub własna wartość `1–60` min) oraz sposobu zaokrąglania (*na niekorzyść: Wej. ↑ / Wyj. ↓*, *do najbliższej*, *na korzyść: Wej. ↓ / Wyj. ↑*) — z synchronizacją formuł przy eksporcie do `.xlsx`[span_7](start_span)[span_7](end_span).
* **Bezpośrednie nadpisywanie pliku `.xlsx`:** obsługa `File System Access API` (`showOpenFilePicker` / `createWritable`) w obsługiwanych przeglądarkach pozwala nadpisywać otwarty plik bez tworzenia duplikatów typu `(1)`, `(2)`, z automatycznym zapisem kopii zapasowej w `localStorage`[span_8](start_span)[span_8](end_span).
* **Eksport wykazu po 16:00 / wcześniejszego startu:** osobny eksport miesięcznego wykazu do formatów **Excel (`.xlsx`)** oraz **PDF (`.pdf`)**[span_9](start_span)[span_9](end_span).
* **Motyw jasny i ciemny (🌙 / ☀️)** oraz wbudowane sprawdzanie aktualizacji względem zdalnego `index.html`[span_10](start_span)[span_10](end_span).

---

## Instalacja jako PWA (Android / Chrome)

1. Otwórz aplikację w przeglądarce **Google Chrome** na urządzeniu z systemem Android (np. pod adresem na GitHub Pages)[span_11](start_span)[span_11](end_span).
2. Dotknij przycisku **📲 Zainstaluj** na górnym pasku **lub** otwórz menu przeglądarki (**⋮**) i wybierz **„Zainstaluj aplikację”** / **„Dodaj do ekranu głównego”**[span_12](start_span)[span_12](end_span).
3. Po zainstalowaniu aplikacja uruchamia się w osobnym oknie (`display: standalone`) i korzysta z `manifest.json` oraz `sw.js` (`ewidencja-czasu-pracy-v1-2-6`)[span_13](start_span)[span_13](end_span)[span_14](start_span)[span_14](end_span)[span_15](start_span)[span_15](end_span).

---

## Instrukcja obsługi krok po kroku

### 1. Otwieranie pliku Excel lub generowanie nowego roku
* Kliknij **📂 Otwórz plik** na dolnym pasku, aby wczytać istniejący skoroszyt `.xlsx` / `.xls`[span_16](start_span)[span_16](end_span).
* Jeśli przeglądarka wspiera bezpośredni dostęp do plików, aplikacja zapamięta uchwyt pliku (w `IndexedDB`) i przy kolejnym uruchomieniu wyświetli baner połączenia lub ponownego połączenia jednym dotknięciem[span_17](start_span)[span_17](end_span).
* Aby utworzyć nowy, pusty szablon na wybrany rok, otwórz **⋮ Więcej → Generuj nowy rok**, podaj rok (np. `2026`) i zatwierdź[span_18](start_span)[span_18](end_span).

### 2. Uzupełnianie czasu pracy i statusów dnia
* W widoku **📱 Dni (Karty)** (lub **📋 Tabela**) wybierz właściwy **Status dnia** (np. *Praca*, *Czas wolny od pracy*, *Urlop wypoczynkowy*, *Urlop na żądanie*, *Opieka nad dzieckiem*, *Konieczność wyższa*, *Urlop bezpłatny*, *Zwolnienie lekarskie (L4)*, *Święto / Wolne*)[span_19](start_span)[span_19](end_span).
* Wpisz godzinę **Wejścia** i **Wyjścia** (wspierany jest również szybki wpis 4 cyfr, np. `0800` → `08:00`, lub przycisk **Teraz** / **✕**)[span_20](start_span)[span_20](end_span).
* **Wcześniejszy start (08:00):** domyślnie przyjście przed `08:00` liczone jest od `08:00` (`Nie`). Włączenie opcji **Tak** sprawia, że czas przed `08:00` jest uwzględniany zgodnie z regułami dnia[span_21](start_span)[span_21](end_span).
* Kliknij **📅 Dziś** na dolnym pasku, aby błyskawicznie przejść do bieżącego miesiąca i przewinąć widok do dzisiejszej karty dnia[span_22](start_span)[span_22](end_span).

### 3. Konfiguracja zaokrąglania minut
1. Wejdź w **⋮ Więcej** na dolnym pasku[span_23](start_span)[span_23](end_span).
2. W sekcji **⏱️ Zaokrąglanie minut** możesz:
   * wyłączyć lub włączyć zaokrąglanie,
   * wybrać **Sposób zaokrąglania** (*Na niekorzyść*, *Do najbliższej*, *Na korzyść*),
   * wybrać **krok w minutach** (`1`, `5`, `10`, `15`, `30` lub własną wartość `1–60`)[span_24](start_span)[span_24](end_span).
3. Zmiana od razu przelicza widoki w aplikacji oraz aktualizuje formuły i nagłówki kolumn przy eksporcie do Excela[span_25](start_span)[span_25](end_span).

### 4. Zapisywanie i eksportowanie danych
* **💾 Nadpisz plik / Zapisz .xlsx:** zapisuje zmiany bezpośrednio w otwartym pliku (jeśli przeglądarka na to pozwala) lub pobiera plik `.xlsx`[span_26](start_span)[span_26](end_span). W menu **⋮ Więcej** można też włączyć **Auto-nadpisywanie pliku** albo zapisać kopię przez **📥 Zapisz kopię jako nowy plik (`.xlsx`)**[span_27](start_span)[span_27](end_span).
* **Eksport wykazu po 16:00 / wcześniejszym starcie:** w zakładce **📊 Podsum. i Wykaz** (lub w menu **⋮ Więcej**) użyj przycisków **📊 Excel (`.xlsx`)** albo **📄 PDF (`.pdf`)**, aby pobrać zestawienie dla aktywnego miesiąca[span_28](start_span)[span_28](end_span).

---

## Zasady naliczania czasu i urlopów

* **Norma dzienna:** `8:00` (`480` minut) dla dni roboczych ze statusem *Praca*[span_29](start_span)[span_29](end_span).
* **Czas do odrobienia i bilans miesięczny:** nominał dni roboczych pomniejszony o dni usprawiedliwionych nieobecności zestawionych w podsumowaniu miesiąca, w zestawieniu z łącznym przepracowanym czasem (w tym pracą weekendową)[span_30](start_span)[span_30](end_span).
* **Zestawienie roczne:** agreguje wszystkie 12 miesięcy oraz prezentuje roczny bilans urlopów i nieobecności (m.in. `26` dni urlopu wypoczynkowego łącznie z limitem `4` dni na żądanie, `2` dni opieki nad dzieckiem z art. 188 KP, `2` dni z tytułu konieczności/siły wyższej z art. 148¹ KP, urlop bezpłatny oraz L4)[span_31](start_span)[span_31](end_span).

---

## Struktura plików w repozytorium

* `index.html` — kompletna aplikacja (interfejs, logika obliczeń, obsługa `.xlsx` i `.pdf`, motywy, sprawdzanie aktualizacji)[span_32](start_span)[span_32](end_span).
* `manifest.json` — konfiguracja Progressive Web App (nazwa, ikony `192x192` i `512x512`, tryb `standalone`, kolorystyka)[span_33](start_span)[span_33](end_span).
* `sw.js` — Service Worker obsługujący pamięć podręczną i tryb offline[span_34](start_span)[span_34](end_span).

---

## Zależności zewnętrzne (CDN)

Aplikacja ładuje biblioteki z zewnętrznych CDN (w wersji 1.2.6):
* **Tailwind CSS** (`cdn.tailwindcss.com`)[span_35](start_span)[span_35](end_span)
* **SheetJS (`xlsx`)** (`0.18.5`) — odczyt i zapis arkuszy Excel[span_36](start_span)[span_36](end_span)
* **html2pdf.js** (`0.10.1`) — generowanie eksportu PDF[span_37](start_span)[span_37](end_span)
