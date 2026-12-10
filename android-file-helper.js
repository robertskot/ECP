// Pomocnik do odczytu i zapisu plikow (.xlsx i .pdf) w aplikacji Android APK (Capacitor + NativeFileSAF)
window.AndroidFileHelper = {
  isNative() {
    return Boolean(
      window.Capacitor &&
      typeof window.Capacitor.isNativePlatform === 'function' &&
      window.Capacitor.isNativePlatform()
    );
  },

  getSafPlugin() {
    if (!this.isNative()) return null;
    const cap = window.Capacitor;
    if (cap && cap.Plugins && cap.Plugins.NativeFileSAF) {
      return cap.Plugins.NativeFileSAF;
    }
    if (cap && typeof cap.registerPlugin === 'function') {
      if (!this._cachedSafPlugin) {
        this._cachedSafPlugin = cap.registerPlugin('NativeFileSAF');
      }
      return this._cachedSafPlugin;
    }
    return null;
  },

  arrayBufferToBase64(bufferOrTypedArray) {
    const bytes = bufferOrTypedArray instanceof Uint8Array
      ? bufferOrTypedArray
      : new Uint8Array(bufferOrTypedArray);
    const chunks = [];
    const chunkSize = 0x4000;
    for (let i = 0; i < bytes.length; i += chunkSize) {
      const sub = bytes.subarray(i, i + chunkSize);
      chunks.push(String.fromCharCode.apply(null, sub));
    }
    return btoa(chunks.join(''));
  },

  base64ToArrayBuffer(base64) {
    const clean = base64.includes(',') ? base64.split(',')[1] : base64;
    const binary = atob(clean);
    const len = binary.length;
    const bytes = new Uint8Array(len);
    for (let i = 0; i < len; i++) {
      bytes[i] = binary.charCodeAt(i);
    }
    return bytes.buffer;
  },

  toCleanBase64(data) {
    if (typeof data === 'string') {
      return data.includes(',') ? data.split(',')[1] : data;
    }
    if (data instanceof ArrayBuffer || ArrayBuffer.isView(data)) {
      return this.arrayBufferToBase64(data);
    }
    throw new Error('Nieobslugiwany format danych pliku');
  },

  /**
   * Nadpisuje istniejacy plik po URI (Android SAF) bez wymagania uprawnien do pamieci.
   */
  async overwriteNativeUri(uri, data) {
    const saf = this.getSafPlugin();
    if (!saf || typeof saf.writeUri !== 'function') {
      throw new Error('Brak natywnego pluginu NativeFileSAF.writeUri');
    }
    if (!uri) {
      throw new Error('Brak URI pliku do nadpisania');
    }
    const base64 = this.toCleanBase64(data);
    const res = await saf.writeUri({ uri, base64 });
    if (!res || res.success !== true) {
      throw new Error('Nie udalo sie nadpisac pliku');
    }
    return res;
  },

  /**
   * Otwiera systemowy selektor zapisu Androida (ACTION_CREATE_DOCUMENT) i zapisuje plik.
   */
  async saveWithSystemPicker(fileName, data, mimeType = 'application/octet-stream') {
    const saf = this.getSafPlugin();
    if (!saf || typeof saf.createDocument !== 'function') {
      throw new Error('Brak natywnego pluginu NativeFileSAF.createDocument');
    }
    const base64 = this.toCleanBase64(data);
    const res = await saf.createDocument({ fileName, mimeType, base64 });
    if (!res || res.cancelled) {
      return { cancelled: true };
    }
    return {
      cancelled: false,
      uri: res.uri || null,
      name: res.name || fileName
    };
  },

  /**
   * Zapisuje plik (XLSX lub PDF) w natywnej aplikacji Android (przez SAF) lub pobiera w przegladarce.
   */
  async saveFile(fileName, data, mimeType = 'application/octet-stream') {
    let cleanBase64 = this.toCleanBase64(data);

    if (this.isNative()) {
      const saf = this.getSafPlugin();
      if (!saf || typeof saf.createDocument !== 'function') {
        cleanBase64 = null;
        throw new Error('Brak natywnego pluginu NativeFileSAF do zapisu pliku');
      }
      try {
        const res = await saf.createDocument({
          fileName,
          mimeType,
          base64: cleanBase64
        });
        cleanBase64 = null;
        if (res && res.cancelled) {
          return { cancelled: true, uri: null };
        }
        return { cancelled: false, uri: res ? res.uri : null, name: res ? res.name : fileName };
      } finally {
        cleanBase64 = null;
      }
    }

    const link = document.createElement('a');
    link.href = `data:${mimeType};base64,${cleanBase64}`;
    link.download = fileName;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    return { cancelled: false, uri: null, name: fileName };
  },

  /**
   * Otwiera systemowy selektor plikow Androida (SAF ACTION_OPEN_DOCUMENT) i zwraca { name, uri, buffer }.
   */
  async pickExcelFile() {
    const saf = this.getSafPlugin();
    if (saf && typeof saf.openDocument === 'function') {
      const res = await saf.openDocument({
        mimeTypes: [
          'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
          'application/vnd.ms-excel',
          'application/octet-stream'
        ]
      });
      if (!res || res.cancelled || !res.base64) {
        return null;
      }
      return {
        name: res.name || 'EwidencjaCzasuPracy.xlsx',
        uri: res.uri || null,
        buffer: this.base64ToArrayBuffer(res.base64)
      };
    }

    return new Promise((resolve) => {
      const input = document.createElement('input');
      input.type = 'file';
      input.accept = '.xlsx,.xls,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,application/vnd.ms-excel';
      input.style.display = 'none';

      input.addEventListener('change', () => {
        const file = input.files && input.files[0];
        document.body.removeChild(input);
        if (!file) {
          resolve(null);
          return;
        }
        const reader = new FileReader();
        reader.onload = () => resolve({ name: file.name, uri: null, buffer: reader.result });
        reader.onerror = () => resolve(null);
        reader.readAsArrayBuffer(file);
      });

      document.body.appendChild(input);
      input.click();
    });
  },

  /**
   * Natywnie zamyka aktywnosc aplikacji Android (finishAffinity).
   */
  async exitApp() {
    if (!this.isNative()) return false;
    const saf = this.getSafPlugin();
    if (saf && typeof saf.exitApp === 'function') {
      await saf.exitApp();
      return true;
    }
    const appPlugin = window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.App;
    if (appPlugin && typeof appPlugin.exitApp === 'function') {
      await appPlugin.exitApp();
      return true;
    }
    return false;
  }

  /**
   * Uruchamia natywny instalator pakietu APK w Androidzie przez FileProvider.
   */
  async installApk(fileName, data) {
    if (!this.isNative()) return false;
    const saf = this.getSafPlugin();
    if (!saf || typeof saf.installApk !== 'function') {
      return false;
    }
    const base64 = this.toCleanBase64(data);
    const res = await saf.installApk({ fileName, base64 });
    return Boolean(res && res.started);
  },
};
