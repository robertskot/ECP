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
    let binary = '';
    const chunkSize = 0x2000;
    for (let i = 0; i < bytes.length; i += chunkSize) {
      const sub = bytes.subarray(i, Math.min(i + chunkSize, bytes.length));
      binary += String.fromCharCode.apply(null, sub);
    }
    return btoa(binary);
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
  async sendBytesChunked(uri, bufferOrTypedArray, chunkBytes = 32768) {
    const saf = this.getSafPlugin();
    if (!saf || typeof saf.writeBase64Chunk !== 'function') {
      throw new Error('Brak natywnego pluginu NativeFileSAF.writeBase64Chunk');
    }
    const bytes = bufferOrTypedArray instanceof Uint8Array
      ? bufferOrTypedArray
      : new Uint8Array(bufferOrTypedArray);
    const total = bytes.length;
    if (total === 0) {
      await saf.writeBase64Chunk({ uri, base64: '', firstChunk: true, lastChunk: true });
      return;
    }
    for (let offset = 0; offset < total; offset += chunkBytes) {
      const end = Math.min(offset + chunkBytes, total);
      const sub = bytes.subarray(offset, end);
      const b64 = this.arrayBufferToBase64(sub);
      await saf.writeBase64Chunk({
        uri,
        base64: b64,
        firstChunk: offset === 0,
        lastChunk: end >= total
      });
    }
  },

  async overwriteNativeUri(uri, data) {
    const saf = this.getSafPlugin();
    if (!saf || typeof saf.writeBase64Chunk !== 'function') {
      throw new Error('Brak natywnego pluginu NativeFileSAF.writeBase64Chunk');
    }
    if (!uri) {
      throw new Error('Brak URI pliku do nadpisania');
    }
    if (typeof data === 'string') {
      const clean = data.includes(',') ? data.split(',')[1] : data;
      await saf.writeBase64Chunk({ uri, base64: clean, firstChunk: true, lastChunk: true });
      return { success: true, uri };
    }
    await this.sendBytesChunked(uri, data);
    return { success: true, uri };
  },

  /**
   * Otwiera systemowy selektor zapisu Androida (ACTION_CREATE_DOCUMENT) i zapisuje plik.
   */
  async saveWithSystemPicker(fileName, data, mimeType = 'application/octet-stream') {
    const saf = this.getSafPlugin();
    if (!saf || typeof saf.pickSaveUri !== 'function' || typeof saf.writeBase64Chunk !== 'function') {
      throw new Error('Brak natywnego pluginu NativeFileSAF strumieniowego zapisu');
    }
    const picked = await saf.pickSaveUri({ fileName, mimeType });
    if (!picked || picked.cancelled || !picked.uri) {
      return { cancelled: true };
    }
    if (typeof data === 'string') {
      const clean = data.includes(',') ? data.split(',')[1] : data;
      await saf.writeBase64Chunk({ uri: picked.uri, base64: clean, firstChunk: true, lastChunk: true });
    } else {
      await this.sendBytesChunked(picked.uri, data);
    }
    return {
      cancelled: false,
      uri: picked.uri,
      name: picked.name || fileName
    };
  },

  /**
   * Zapisuje plik (XLSX lub PDF) w natywnej aplikacji Android (przez SAF) lub pobiera w przegladarce.
   */
  async saveFile(fileName, data, mimeType = 'application/octet-stream') {
    let cleanBase64 = this.toCleanBase64(data);

    if (this.isNative()) {
      const saf = this.getSafPlugin();
      if (!saf || typeof saf.pickSaveUri !== 'function' || typeof saf.writeBase64Chunk !== 'function') {
        cleanBase64 = null;
        throw new Error('Brak natywnego pluginu NativeFileSAF strumieniowego zapisu');
      }
      try {
        const picked = await saf.pickSaveUri({ fileName, mimeType });
        if (!picked || picked.cancelled || !picked.uri) {
          return { cancelled: true, uri: null };
        }
        if (typeof data === 'string') {
          await saf.writeBase64Chunk({ uri: picked.uri, base64: cleanBase64, firstChunk: true, lastChunk: true });
        } else {
          await this.sendBytesChunked(picked.uri, data);
        }
        return { cancelled: false, uri: picked.uri, name: picked.name || fileName };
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
  async clearAppCache() {
    if ('caches' in window) {
      try {
        const keys = await caches.keys();
        await Promise.all(keys.map((k) => caches.delete(k)));
      } catch (e) {}
    }
    if ('serviceWorker' in navigator) {
      try {
        const regs = await navigator.serviceWorker.getRegistrations();
        await Promise.all(regs.map((r) => r.unregister()));
      } catch (e) {}
    }
    if (this.isNative()) {
      const saf = this.getSafPlugin();
      if (saf && typeof saf.clearAppCache === 'function') {
        try {
          await saf.clearAppCache();
        } catch (e) {}
      }
    }
    return true;
  },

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
  ,
  async sendReportEmail({ to = '', subject = '', body = '', fileName = 'Raport_ECP.xlsx', data = '', mimeType = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }) {
    const cleanBase64 = this.toCleanBase64(data);
    if (!cleanBase64) {
      throw new Error('Brak zawartości pliku załącznika');
    }
    if (this.isNative()) {
      const saf = this.getSafPlugin();
      if (!saf || typeof saf.sendMailWithAttachment !== 'function') {
        throw new Error('Brak natywnego pluginu NativeFileSAF.sendMailWithAttachment');
      }
      return await saf.sendMailWithAttachment({
        to,
        subject,
        body,
        fileName,
        mimeType,
        base64: cleanBase64
      });
    }
    const bytes = new Uint8Array(this.base64ToArrayBuffer(cleanBase64));
    const blob = new Blob([bytes], { type: mimeType });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = fileName;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    setTimeout(() => URL.revokeObjectURL(url), 5000);
    window.location.href = `mailto:${encodeURIComponent(to || '')}?subject=${encodeURIComponent(subject || '')}&body=${encodeURIComponent(body || '')}`;
    return { success: true, fallback: true, fileName };
  },

  async requestNotificationPermission() {
    if (this.isNative()) {
      const saf = this.getSafPlugin();
      if (saf && typeof saf.requestNotificationPermission === 'function') {
        return await saf.requestNotificationPermission();
      }
    }
    if (typeof Notification !== 'undefined' && typeof Notification.requestPermission === 'function') {
      const perm = await Notification.requestPermission();
      return { granted: perm === 'granted' };
    }
    return { granted: false };
  },

  async showWorkReminderNotification({ title, text, dateStr = '', notifId = 1701 }) {
    if (this.isNative()) {
      const saf = this.getSafPlugin();
      if (saf && typeof saf.showWorkReminderNotification === 'function') {
        return await saf.showWorkReminderNotification({ title, text, dateStr, notifId });
      }
    }
    if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
      try {
        new Notification(title, { body: text });
        return { shown: true };
      } catch (e) {}
    }
    return { shown: false };
  },

  async openNotificationSettings() {
    if (this.isNative()) {
      const saf = this.getSafPlugin();
      if (saf && typeof saf.openNotificationSettings === 'function') {
        return await saf.openNotificationSettings();
      }
    }
    return { opened: false };
  },

  async openBatterySettings() {
    if (this.isNative()) {
      const saf = this.getSafPlugin();
      if (saf && typeof saf.openBatterySettings === 'function') {
        return await saf.openBatterySettings();
      }
    }
    return { opened: false };
  },

  async syncBackgroundReminderSchedule(payload) {
    if (this.isNative()) {
      const saf = this.getSafPlugin();
      if (saf && typeof saf.syncBackgroundReminderSchedule === 'function') {
        return await saf.syncBackgroundReminderSchedule({
          enabled: Boolean(payload && payload.enabled),
          startHour: Number(payload && payload.startHour != null ? payload.startHour : 8),
          endHour: Number(payload && payload.endHour != null ? payload.endHour : 16),
          workDatesJson: JSON.stringify((payload && payload.workDatesMap) || {}),
          yearStr: String((payload && payload.yearStr) || new Date().getFullYear()),
          newYearFirstWorkDate: String((payload && payload.newYearFirstWorkDate) || ''),
          newYearGenerated: Boolean(payload && payload.newYearGenerated)
        });
      }
    }
    return { synced: false };
  }
};
