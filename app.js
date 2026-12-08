// Konfiguracja i stan aplikacji EWIDENCJA CZASU PRACY
const POLISH_MONTHS = [
  'Styczeń', 'Luty', 'Marzec', 'Kwiecień', 'Maj', 'Czerwiec',
  'Lipiec', 'Sierpień', 'Wrzesień', 'Październik', 'Listopad', 'Grudzień'
];

let appEdition = localStorage.getItem('ecp_app_edition') || 'basic';
let loadedWorkbook = null;

// Domyślne przykładowe dane (używane, gdy nie wczytano jeszcze pliku .xlsx)
function getDefaultSampleData(year, month) {
  const monthName = POLISH_MONTHS[month - 1];
  const summaryHeaders = ['Parametr / Wskaźnik', 'Wartość', 'Jednostka', 'Uwagi'];
  const summaryBody = [
    ['Okres rozliczeniowy', `${monthName} ${year}`, '-', 'Standard 08:00 - 16:00'],
    ['Wymiar czasu pracy', '160:00', 'godz.', '20 dni roboczych'],
    ['Czas przepracowany (zaokrąglony)', '162:30', 'godz.', 'Zaokrąglanie co 5 min'],
    ['Nadgodziny po 16:00', '01:45', 'godz.', 'Zatwierdzone'],
    ['Wcześniejsze przyjścia przed 08:00', '00:45', 'godz.', 'Zatwierdzone'],
    ['Bilans miesięczny (+/-)', '+02:30', 'godz.', 'Nadwyżka'],
    ['Urlop wypoczynkowy wykorzystany', '0', 'dni', 'Pozostało: 26 dni']
  ];

  const tableHeaders = [
    'Data', 'Dzień tyg.', 'Wejście (rzecz.)', 'Wyjście (rzecz.)',
    'Wejście (zaokr.)', 'Wyjście (zaokr.)', 'Czas pracy', 'Status / Uwagi'
  ];
  const tableBody = [
    [`02.${String(month).padStart(2, '0')}.${year}`, 'Poniedziałek', '07:52', '16:18', '07:55', '16:15', '08:20', 'Praca'],
    [`03.${String(month).padStart(2, '0')}.${year}`, 'Wtorek', '07:58', '16:03', '08:00', '16:00', '08:00', 'Praca'],
    [`04.${String(month).padStart(2, '0')}.${year}`, 'Środa', '07:45', '16:32', '07:45', '16:30', '08:45', 'Wcześniejsze przyjście + po 16:00'],
    [`05.${String(month).padStart(2, '0')}.${year}`, 'Czwartek', '08:00', '16:00', '08:00', '16:00', '08:00', 'Praca'],
    [`06.${String(month).padStart(2, '0')}.${year}`, 'Piątek', '07:59', '16:04', '08:00', '16:00', '08:00', 'Praca']
  ];

  return {
    summary: { headers: summaryHeaders, bodyRows: summaryBody },
    table: { headers: tableHeaders, bodyRows: tableBody }
  };
}

// Pobranie danych z zakładki "Podsum. i Wykaz" dla danego miesiąca
function getMonthlySummaryData(year, month) {
  if (loadedWorkbook && loadedWorkbook.SheetNames.includes('Podsum. i Wykaz')) {
    const ws = loadedWorkbook.Sheets['Podsum. i Wykaz'];
    const rawRows = XLSX.utils.sheet_to_json(ws, { header: 1, defval: '' });
    const filtered = filterRowsByMonthIfApplicable(rawRows, year, month);
    if (filtered.length > 1) {
      return {
        headers: filtered[0],
        bodyRows: filtered.slice(1)
      };
    }
  }
  return getDefaultSampleData(year, month).summary;
}

// Pobranie danych z zakładki "Tabela" dla danego miesiąca
function getMonthlyTableData(year, month) {
  if (loadedWorkbook && loadedWorkbook.SheetNames.includes('Tabela')) {
    const ws = loadedWorkbook.Sheets['Tabela'];
    const rawRows = XLSX.utils.sheet_to_json(ws, { header: 1, defval: '' });
    const filtered = filterRowsByMonthIfApplicable(rawRows, year, month);
    if (filtered.length > 1) {
      return {
        headers: filtered[0],
        bodyRows: filtered.slice(1)
      };
    }
  }
  return getDefaultSampleData(year, month).table;
}

// Pomocnicze filtrowanie wierszy po miesiącu/roku (jeśli arkusz zawiera wiele miesięcy)
function filterRowsByMonthIfApplicable(rows, year, month) {
  if (!rows || rows.length === 0) return [];
  const header = rows[0];
  const monthName = POLISH_MONTHS[month - 1].toLowerCase();
  const monthPad = `.${String(month).padStart(2, '0')}.${year}`;
  const isoPrefix = `${year}-${String(month).padStart(2, '0')}`;

  const matched = rows.slice(1).filter(row => {
    const joined = row.map(c => String(c).toLowerCase()).join(' ');
    return joined.includes(monthName) || joined.includes(monthPad) || joined.includes(isoPrefix);
  });

  // Jeśli dopasowano konkretne wiersze dla miesiąca, zwróć je z nagłówkiem; w przeciwnym razie cały arkusz
  return matched.length > 0 ? [header, ...matched] : rows;
}

// Zmiana wersji aplikacji ('basic' | 'extended')
function changeAppEdition(edition) {
  appEdition = edition === 'extended' ? 'extended' : 'basic';
  localStorage.setItem('ecp_app_edition', appEdition);
  renderExportControls();
}

// Renderowanie kontrolek eksportu zależnie od wybranej edycji
function renderExportControls() {
  const container = document.getElementById('exportControlsContainer');
  const selectEl = document.getElementById('appEditionSelect');
  const badgeEl = document.getElementById('editionHeaderTag');

  if (selectEl) selectEl.value = appEdition;

  if (appEdition === 'basic') {
    if (badgeEl) badgeEl.textContent = 'Wersja podstawowa';
    container.innerHTML = `
      <div class="edition-badge">
        <strong>Wersja podstawowa:</strong> eksport obejmuje wyłącznie dane z zakładki <strong>„Podsum. i Wykaz”</strong> dla wybranego miesiąca.
      </div>
      <div class="export-variant">
        <span><strong>Podsumowanie miesiąca</strong> („Podsum. i Wykaz”)</span>
        <div class="btn-group">
          <button type="button" onclick="handleExport('xlsx', 'summary_only')" class="btn btn-excel">
            Eksportuj Excel (.xlsx)
          </button>
          <button type="button" onclick="handleExport('pdf', 'summary_only')" class="btn btn-pdf">
            Eksportuj PDF (.pdf)
          </button>
        </div>
      </div>
    `;
  } else {
    if (badgeEl) badgeEl.textContent = 'Wersja rozszerzona';
    container.innerHTML = `
      <div class="edition-badge">
        <strong>Wersja rozszerzona:</strong> możliwość eksportu obu wariantów podsumowania miesiąca (tylko „Podsum. i Wykaz” lub komplet „Podsum. i Wykaz” + „Tabela”).
      </div>

      <div class="export-variant">
        <span><strong>Wariant 1:</strong> Tylko zakładka „Podsum. i Wykaz”</span>
        <div class="btn-group">
          <button type="button" onclick="handleExport('xlsx', 'summary_only')" class="btn btn-excel">
            Excel (.xlsx)
          </button>
          <button type="button" onclick="handleExport('pdf', 'summary_only')" class="btn btn-pdf">
            PDF (.pdf)
          </button>
        </div>
      </div>

      <div class="export-variant">
        <span><strong>Wariant 2:</strong> Pełny raport („Podsum. i Wykaz” + „Tabela”)</span>
        <div class="btn-group">
          <button type="button" onclick="handleExport('xlsx', 'full')" class="btn btn-excel">
            Excel (.xlsx)
          </button>
          <button type="button" onclick="handleExport('pdf', 'full')" class="btn btn-pdf">
            PDF (.pdf)
          </button>
        </div>
      </div>
    `;
  }
}

// Główny handler eksportu
function handleExport(format, requestedScope) {
  // Wersja podstawowa wymusza wyłącznie 'summary_only'
  const effectiveScope = (appEdition === 'basic') ? 'summary_only' : requestedScope;

  const year = parseInt(document.getElementById('yearSelect').value, 10);
  const month = parseInt(document.getElementById('monthSelect').value, 10);
  const monthName = POLISH_MONTHS[month - 1];

  const summaryData = getMonthlySummaryData(year, month);
  const tableData = (effectiveScope === 'full') ? getMonthlyTableData(year, month) : null;

  if (format === 'xlsx') {
    exportToExcel(year, monthName, effectiveScope, summaryData, tableData);
  } else if (format === 'pdf') {
    exportToPDF(year, monthName, effectiveScope, summaryData, tableData);
  }
}

// Eksport do pliku Excel (.xlsx)
function exportToExcel(year, monthName, scope, summaryData, tableData) {
  const wb = XLSX.utils.book_new();

  // Zakładka 1: "Podsum. i Wykaz" (zawsze obecna)
  const summaryAoa = [summaryData.headers, ...summaryData.bodyRows];
  const wsSummary = XLSX.utils.aoa_to_sheet(summaryAoa);
  wsSummary['!cols'] = summaryData.headers.map(() => ({ wch: 24 }));
  XLSX.utils.book_append_sheet(wb, wsSummary, 'Podsum. i Wykaz');

  // Zakładka 2: "Tabela" (tylko w wersji rozszerzonej dla wariantu 'full')
  if (scope === 'full' && tableData) {
    const tableAoa = [tableData.headers, ...tableData.bodyRows];
    const wsTable = XLSX.utils.aoa_to_sheet(tableAoa);
    wsTable['!cols'] = tableData.headers.map(() => ({ wch: 18 }));
    XLSX.utils.book_append_sheet(wb, wsTable, 'Tabela');
  }

  const suffix = (scope === 'full') ? 'Podsum_i_Tabela' : 'Podsum_i_Wykaz';
  const fileName = `Ewidencja_${monthName}_${year}_${suffix}.xlsx`;
  XLSX.writeFile(wb, fileName);
}

// Zamiana polskich znaków diakrytycznych na ASCII (fallback, jeśli w jsPDF nie załadowano fontu TTF)
function normalizePolishToAscii(text) {
  const map = {
    'ą': 'a', 'ć': 'c', 'ę': 'e', 'ł': 'l', 'ń': 'n', 'ó': 'o', 'ś': 's', 'ź': 'z', 'ż': 'z',
    'Ą': 'A', 'Ć': 'C', 'Ę': 'E', 'Ł': 'L', 'Ń': 'N', 'Ó': 'O', 'Ś': 'S', 'Ź': 'Z', 'Ż': 'Z'
  };
  return String(text).replace(/[ąćęłńóśźżĄĆĘŁŃÓŚŹŻ]/g, ch => map[ch] || ch);
}

// Eksport do pliku PDF (.pdf)
function exportToPDF(year, monthName, scope, summaryData, tableData) {
  const { jsPDF } = window.jspdf;
  const doc = new jsPDF({ orientation: 'portrait', unit: 'mm', format: 'a4' });

  const safeTitle = normalizePolishToAscii(`Ewidencja Czasu Pracy - ${monthName} ${year}`);
  doc.setFontSize(14);
  doc.text(safeTitle, 14, 16);

  doc.setFontSize(11);
  doc.text(normalizePolishToAscii('Zakladka: Podsum. i Wykaz'), 14, 24);

  doc.autoTable({
    startY: 28,
    head: [summaryData.headers.map(normalizePolishToAscii)],
    body: summaryData.bodyRows.map(row => row.map(normalizePolishToAscii)),
    theme: 'grid',
    styles: { fontSize: 9, cellPadding: 2.5 },
    headStyles: { fillColor: [30, 58, 138], textColor: 255 }
  });

  if (scope === 'full' && tableData) {
    doc.addPage();
    doc.setFontSize(12);
    doc.text(normalizePolishToAscii(`Zakladka: Tabela - ${monthName} ${year}`), 14, 16);

    doc.autoTable({
      startY: 22,
      head: [tableData.headers.map(normalizePolishToAscii)],
      body: tableData.bodyRows.map(row => row.map(normalizePolishToAscii)),
      theme: 'striped',
      styles: { fontSize: 8, cellPadding: 2 },
      headStyles: { fillColor: [30, 58, 138], textColor: 255 }
    });
  }

  const suffix = (scope === 'full') ? 'Podsum_i_Tabela' : 'Podsum_i_Wykaz';
  const fileName = `Ewidencja_${monthName}_${year}_${suffix}.pdf`;
  doc.save(fileName);
}

// Aktualizacja tabeli podglądu na stronie
function updatePreview() {
  const year = parseInt(document.getElementById('yearSelect').value, 10);
  const month = parseInt(document.getElementById('monthSelect').value, 10);
  const summaryData = getMonthlySummaryData(year, month);

  const thead = document.querySelector('#summaryPreviewTable thead');
  const tbody = document.querySelector('#summaryPreviewTable tbody');

  thead.innerHTML = `<tr>${summaryData.headers.map(h => `<th>${h}</th>`).join('')}</tr>`;
  tbody.innerHTML = summaryData.bodyRows
    .map(row => `<tr>${row.map(cell => `<td>${cell}</td>`).join('')}</tr>`)
    .join('');
}

// Obsługa wczytania pliku .xlsx przez użytkownika
function handleFileUpload(event) {
  const file = event.target.files[0];
  if (!file) return;

  const reader = new FileReader();
  reader.onload = function (e) {
    const data = new Uint8Array(e.target.result);
    loadedWorkbook = XLSX.read(data, { type: 'array' });
    const sheetsInfo = loadedWorkbook.SheetNames.join(', ');
    document.getElementById('previewStatus').textContent =
      `Wczytano plik: ${file.name} (arkusze: ${sheetsInfo})`;
    updatePreview();
  };
  reader.readAsArrayBuffer(file);
}

// Inicjalizacja aplikacji
document.addEventListener('DOMContentLoaded', () => {
  document.getElementById('appEditionSelect').addEventListener('change', (e) => {
    changeAppEdition(e.target.value);
  });
  document.getElementById('yearSelect').addEventListener('change', updatePreview);
  document.getElementById('monthSelect').addEventListener('change', updatePreview);
  document.getElementById('excelFileInput').addEventListener('change', handleFileUpload);

  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('sw.js').catch(() => {});
  }

  renderExportControls();
  updatePreview();
});
