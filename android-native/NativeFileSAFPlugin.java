package pl.robertskot.ewidencjaczasupracy;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.util.Base64;

import androidx.activity.result.ActivityResult;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

@CapacitorPlugin(name = "NativeFileSAF")
public class NativeFileSAFPlugin extends Plugin {

    private File pendingExportFile = null;
    private final java.util.Map<String, OutputStream> openStreams = new java.util.concurrent.ConcurrentHashMap<>();

    @PluginMethod
    public void openDocument(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION |
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        );

        JSArray mimeTypesArr = call.getArray("mimeTypes");
        if (mimeTypesArr != null && mimeTypesArr.length() > 0) {
            try {
                String[] mimes = new String[mimeTypesArr.length()];
                for (int i = 0; i < mimeTypesArr.length(); i++) {
                    mimes[i] = mimeTypesArr.getString(i);
                }
                intent.putExtra(Intent.EXTRA_MIME_TYPES, mimes);
            } catch (Exception ignored) {}
        }

        startActivityForResult(call, intent, "handleOpenResult");
    }

    @ActivityCallback
    private void handleOpenResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result == null || result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
            JSObject ret = new JSObject();
            ret.put("cancelled", true);
            call.resolve(ret);
            return;
        }

        Uri uri = result.getData().getData();
        if (uri == null) {
            JSObject ret = new JSObject();
            ret.put("cancelled", true);
            call.resolve(ret);
            return;
        }

        try {
            int takeFlags = result.getData().getFlags() &
                (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if (takeFlags == 0) {
                takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
            }
            getContext().getContentResolver().takePersistableUriPermission(uri, takeFlags);
        } catch (Exception ignored) {}

        try {
            InputStream is = getContext().getContentResolver().openInputStream(uri);
            if (is == null) {
                call.reject("Nie mozna otworzyc strumienia pliku");
                return;
            }
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] data = new byte[16384];
            int nRead;
            while ((nRead = is.read(data, 0, data.length)) != -1) {
                buffer.write(data, 0, nRead);
            }
            is.close();

            String b64 = Base64.encodeToString(buffer.toByteArray(), Base64.NO_WRAP);
            String displayName = queryDisplayName(uri);

            JSObject ret = new JSObject();
            ret.put("cancelled", false);
            ret.put("uri", uri.toString());
            ret.put("name", displayName);
            ret.put("base64", b64);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Blad odczytu pliku: " + e.getMessage());
        }
    }

    @PluginMethod
    public void writeUri(PluginCall call) {
        String uriStr = call.getString("uri");
        String b64 = call.getString("base64");
        if (uriStr == null || b64 == null) {
            call.reject("Brak uri lub danych base64");
            return;
        }

        try {
            Uri uri = Uri.parse(uriStr);
            byte[] bytes = Base64.decode(b64, Base64.DEFAULT);

            boolean written = false;
            try (ParcelFileDescriptor pfd = getContext().getContentResolver().openFileDescriptor(uri, "rwt")) {
                if (pfd != null) {
                    try (FileOutputStream fos = new FileOutputStream(pfd.getFileDescriptor())) {
                        fos.write(bytes);
                        fos.getChannel().truncate(bytes.length);
                        fos.flush();
                        written = true;
                    }
                }
            } catch (Exception ignored) {}

            if (!written) {
                try (OutputStream os = getContext().getContentResolver().openOutputStream(uri, "wt")) {
                    if (os != null) {
                        os.write(bytes);
                        os.flush();
                        written = true;
                    }
                }
            }

            if (!written) {
                call.reject("Plik jest tylko do odczytu — wybierz lokalizacje zapisu");
                return;
            }

            JSObject ret = new JSObject();
            ret.put("success", true);
            ret.put("uri", uriStr);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Blad nadpisywania pliku: " + e.getMessage());
        }
    }

    @PluginMethod
    public void createDocument(PluginCall call) {
        try {
            String fileName = call.getString("fileName", "EwidencjaCzasuPracy.xlsx");
            String mimeType = call.getString("mimeType", "application/octet-stream");
            String b64 = call.getString("base64");
            if (b64 == null || b64.isEmpty()) {
                call.reject("Brak danych pliku");
                return;
            }

            if (this.pendingExportFile != null && this.pendingExportFile.exists()) {
                try { this.pendingExportFile.delete(); } catch (Exception ignored) {}
                this.pendingExportFile = null;
            }

            File exportDir = new File(getContext().getFilesDir(), "exports");
            if (!exportDir.exists()) {
                exportDir.mkdirs();
            }
            File outFile = new File(exportDir, "export_pending.bin");
            byte[] decoded = Base64.decode(b64, Base64.DEFAULT);
            try (FileOutputStream fos = new FileOutputStream(outFile, false)) {
                fos.write(decoded);
                fos.flush();
            }
            decoded = null;
            this.pendingExportFile = outFile;

            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType(mimeType);
            intent.putExtra(Intent.EXTRA_TITLE, fileName);
            intent.addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION |
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            );

            startActivityForResult(call, intent, "handleCreateResult");
        } catch (Throwable e) {
            if (this.pendingExportFile != null && this.pendingExportFile.exists()) {
                try { this.pendingExportFile.delete(); } catch (Exception ignored) {}
                this.pendingExportFile = null;
            }
            call.reject("Blad przygotowania pliku do zapisu: " + e.getMessage());
        }
    }

    @ActivityCallback
    private void handleCreateResult(PluginCall call, ActivityResult result) {
        File exportFile = this.pendingExportFile;
        this.pendingExportFile = null;

        try {
            if (call == null) return;

            if (result == null || result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
                JSObject ret = new JSObject();
                ret.put("cancelled", true);
                call.resolve(ret);
                return;
            }

            Uri uri = result.getData().getData();
            if (uri == null) {
                JSObject ret = new JSObject();
                ret.put("cancelled", true);
                call.resolve(ret);
                return;
            }

            if (exportFile == null || !exportFile.exists() || exportFile.length() == 0) {
                call.reject("Brak danych pliku do zapisu");
                return;
            }

            try {
                getContext().getContentResolver().takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                );
            } catch (Exception ignored) {}

            try (InputStream is = new FileInputStream(exportFile);
                 OutputStream os = getContext().getContentResolver().openOutputStream(uri, "wt")) {
                if (os == null) {
                    call.reject("Nie mozna zapisac w wybranej lokalizacji");
                    return;
                }
                byte[] buf = new byte[8192];
                int nRead;
                while ((nRead = is.read(buf)) != -1) {
                    os.write(buf, 0, nRead);
                }
                os.flush();
            }

            JSObject ret = new JSObject();
            ret.put("cancelled", false);
            ret.put("uri", uri.toString());
            ret.put("name", queryDisplayName(uri));
            call.resolve(ret);
        } catch (Throwable e) {
            if (call != null) {
                call.reject("Blad zapisu pliku: " + e.getMessage());
            }
        } finally {
            if (exportFile != null && exportFile.exists()) {
                try { exportFile.delete(); } catch (Exception ignored) {}
            }
        }
    }


    @PluginMethod
    public void pickSaveUri(PluginCall call) {
        try {
            String fileName = call.getString("fileName", "EwidencjaCzasuPracy.xlsx");
            String mimeType = call.getString("mimeType", "application/octet-stream");
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType(mimeType);
            intent.putExtra(Intent.EXTRA_TITLE, fileName);
            intent.addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION |
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            );
            startActivityForResult(call, intent, "handlePickSaveResult");
        } catch (Throwable e) {
            call.reject("Blad otwierania okna zapisu: " + e.getMessage());
        }
    }

    @ActivityCallback
    private void handlePickSaveResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result == null || result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
            JSObject ret = new JSObject();
            ret.put("cancelled", true);
            call.resolve(ret);
            return;
        }
        Uri uri = result.getData().getData();
        if (uri == null) {
            JSObject ret = new JSObject();
            ret.put("cancelled", true);
            call.resolve(ret);
            return;
        }
        try {
            getContext().getContentResolver().takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            );
        } catch (Exception ignored) {}
        JSObject ret = new JSObject();
        ret.put("cancelled", false);
        ret.put("uri", uri.toString());
        ret.put("name", queryDisplayName(uri));
        call.resolve(ret);
    }

    @PluginMethod
    public void writeBase64Chunk(PluginCall call) {
        String uriStr = call.getString("uri");
        String chunkB64 = call.getString("base64");
        boolean firstChunk = Boolean.TRUE.equals(call.getBoolean("firstChunk", false));
        boolean lastChunk = Boolean.TRUE.equals(call.getBoolean("lastChunk", false));

        if (uriStr == null || uriStr.isEmpty()) {
            call.reject("Brak URI docelowego");
            return;
        }

        try {
            OutputStream os = openStreams.get(uriStr);
            if (firstChunk || os == null) {
                if (os != null) {
                    try { os.close(); } catch (Exception ignored) {}
                    openStreams.remove(uriStr);
                }
                Uri uri = Uri.parse(uriStr);
                os = getContext().getContentResolver().openOutputStream(uri, "wt");
                if (os == null) {
                    call.reject("Nie mozna otworzyc pliku do zapisu");
                    return;
                }
                openStreams.put(uriStr, os);
            }

            if (chunkB64 != null && !chunkB64.isEmpty()) {
                byte[] decoded = Base64.decode(chunkB64, Base64.DEFAULT);
                os.write(decoded, 0, decoded.length);
            }

            if (lastChunk) {
                os.flush();
                os.close();
                openStreams.remove(uriStr);
            }

            JSObject ret = new JSObject();
            ret.put("success", true);
            call.resolve(ret);
        } catch (Throwable e) {
            OutputStream badOs = openStreams.remove(uriStr);
            if (badOs != null) {
                try { badOs.close(); } catch (Exception ignored) {}
            }
            call.reject("Blad zapisu porcji danych: " + e.getMessage());
        }
    }

    private void deleteDirContents(File dir) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                deleteDirContents(child);
            }
            try {
                child.delete();
            } catch (Exception ignored) {}
        }
    }

    @PluginMethod
    public void clearAppCache(PluginCall call) {
        try {
            Context ctx = getContext();
            if (ctx != null) {
                deleteDirContents(ctx.getCacheDir());
                File extCache = ctx.getExternalCacheDir();
                if (extCache != null) {
                    deleteDirContents(extCache);
                }
            }
            Activity activity = getActivity();
            if (activity != null && getBridge() != null && getBridge().getWebView() != null) {
                activity.runOnUiThread(() -> {
                    try {
                        getBridge().getWebView().clearCache(true);
                    } catch (Exception ignored) {}
                });
            }
            JSObject ret = new JSObject();
            ret.put("cleared", true);
            call.resolve(ret);
        } catch (Throwable e) {
            call.reject("Blad czyszczenia pamieci podrecznej: " + e.getMessage());
        }
    }

    @PluginMethod
    public void exitApp(PluginCall call) {
        try {
            Activity activity = getActivity();
            JSObject ret = new JSObject();
            ret.put("closing", true);
            call.resolve(ret);
            if (activity != null) {
                activity.runOnUiThread(() -> {
                    try {
                        activity.finishAffinity();
                    } catch (Exception ignored) {
                        activity.finish();
                    }
                });
            }
        } catch (Throwable e) {
            call.reject("Blad zamykania aplikacji: " + e.getMessage());
        }
    }

    private String queryDisplayName(Uri uri) {
        String result = "EwidencjaCzasuPracy.xlsx";
        try (Cursor cursor = getContext().getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String name = cursor.getString(idx);
                    if (name != null && !name.isEmpty()) {
                        result = name;
                    }
                }
            }
        } catch (Exception ignored) {}
        return result;
    }

            @PluginMethod
    public void updateTodayWidgetData(PluginCall call) {
        try {
            Context ctx = getContext();
            if (ctx == null) {
                call.resolve();
                return;
            }
            android.content.SharedPreferences prefs = ctx.getSharedPreferences("ecp_today_widget_prefs", Context.MODE_PRIVATE);
            String queuedJson = prefs.getString("pending_day_edits_json", "[]");
            boolean hasPending = prefs.getBoolean("pending_dirty", false);
            String pendingDate = prefs.getString("today_date", "");
            String pendingIn = prefs.getString("today_in_time", "");
            String pendingOut = prefs.getString("today_out_time", "");
            long pendingTs = prefs.getLong("updated_at", 0L);

            com.getcapacitor.JSObject ret = new com.getcapacitor.JSObject();
            ret.put("hasPendingEdit", hasPending);
            ret.put("pendingDate", pendingDate != null ? pendingDate : "");
            ret.put("pendingInTime", pendingIn != null ? pendingIn : "");
            ret.put("pendingOutTime", pendingOut != null ? pendingOut : "");
            ret.put("pendingUpdatedAt", pendingTs);
            ret.put("queuedEditsJson", queuedJson != null ? queuedJson : "[]");

            android.content.SharedPreferences.Editor ed = prefs.edit();
            String vDate = call.getString("date");
            if (vDate != null && !vDate.equals(pendingDate)) {
                ed.putString("today_date", vDate);
            }
            if (!hasPending) {
                if (vDate != null) ed.putString("today_date", vDate);
                String vDayMeta = call.getString("dayMeta");
                if (vDayMeta != null) ed.putString("today_day_meta", vDayMeta);
                String vStatus = call.getString("status");
                if (vStatus != null) ed.putString("today_status", vStatus);
                String vIn = call.getString("inTime");
                if (vIn != null) ed.putString("today_in_time", vIn);
                String vOut = call.getString("outTime");
                if (vOut != null) ed.putString("today_out_time", vOut);
                String vWorkTime = call.getString("workTime");
                if (vWorkTime != null) ed.putString("today_work_time", vWorkTime);
                String vEarly = call.getString("earlyStart");
                if (vEarly != null) ed.putString("today_early_start", vEarly);
                Integer vStartHour = call.getInt("workStartHour");
                if (vStartHour != null) ed.putInt("work_start_hour", vStartHour);
                Boolean vRoundEn = call.getBoolean("roundEnabled");
                if (vRoundEn != null) ed.putBoolean("round_enabled", vRoundEn);
                Integer vRoundStep = call.getInt("roundStep");
                if (vRoundStep != null) ed.putInt("round_step", vRoundStep);
                String vRoundMode = call.getString("roundMode");
                if (vRoundMode != null) ed.putString("round_mode", vRoundMode);
            } else {
                if (vDate != null) ed.putString("today_date", vDate);
                String vDayMeta = call.getString("dayMeta");
                if (vDayMeta != null) ed.putString("today_day_meta", vDayMeta);
                String vStatus = call.getString("status");
                if (vStatus != null) ed.putString("today_status", vStatus);
                String vEarly = call.getString("earlyStart");
                if (vEarly != null) ed.putString("today_early_start", vEarly);
                Integer vStartHour = call.getInt("workStartHour");
                if (vStartHour != null) ed.putInt("work_start_hour", vStartHour);
                Boolean vRoundEn = call.getBoolean("roundEnabled");
                if (vRoundEn != null) ed.putBoolean("round_enabled", vRoundEn);
                Integer vRoundStep = call.getInt("roundStep");
                if (vRoundStep != null) ed.putInt("round_step", vRoundStep);
                String vRoundMode = call.getString("roundMode");
                if (vRoundMode != null) ed.putString("round_mode", vRoundMode);
                ed.putBoolean("pending_dirty", false);
            }
            String vCalDaysJson = call.getString("calendarDaysJson");
            if (vCalDaysJson != null && !vCalDaysJson.isEmpty()) {
                ed.putString("calendar_days_json", vCalDaysJson);
            }
            ed.putString("pending_day_edits_json", "[]");
            ed.apply();

            try {
                Class<?> providerCls = Class.forName("pl.robertskot.ewidencjaczasupracy.EcpTodayWidgetProvider");
                java.lang.reflect.Method refreshMethod = providerCls.getMethod("refreshAllWidgets", Context.class);
                refreshMethod.invoke(null, ctx);
            } catch (Exception ignored) {
            }

            try {
                Class<?> calProviderCls = Class.forName("pl.robertskot.ewidencjaczasupracy.EcpCalendarWidgetProvider");
                java.lang.reflect.Method calRefreshMethod = calProviderCls.getMethod("refreshAllWidgets", Context.class);
                calRefreshMethod.invoke(null, ctx);
            } catch (Exception ignored) {
            }

            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Widget update error: " + e.getMessage());
        }
    }

    @PluginMethod
    public void sendMailWithAttachment(PluginCall call) {
        try {
            Context ctx = getContext();
            Activity act = getActivity();
            if (ctx == null) {
                call.reject("Brak kontekstu aplikacji");
                return;
            }

            String toEmail = call.getString("to", "");
            String subject = call.getString("subject", "Raport ECP");
            String body = call.getString("body", "");
            String fileName = call.getString("fileName", "Raport_ECP.xlsx");
            String mimeType = call.getString("mimeType", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            String rawData = call.getString("base64", "");
            if (rawData == null || rawData.isEmpty()) {
                rawData = call.getString("data", "");
            }
            if (rawData != null && rawData.contains(",")) {
                rawData = rawData.substring(rawData.indexOf(",") + 1);
            }
            if (rawData != null) {
                rawData = rawData.replaceAll("\\s+", "");
            }
            if (rawData == null || rawData.isEmpty()) {
                call.reject("Brak danych załącznika");
                return;
            }

            byte[] bytes = Base64.decode(rawData, Base64.DEFAULT);
            if (bytes == null || bytes.length == 0) {
                call.reject("Pusty plik załącznika");
                return;
            }

            File cacheDir = new File(ctx.getCacheDir(), "mail_reports");
            if (!cacheDir.exists() && !cacheDir.mkdirs()) {
                call.reject("Nie można utworzyć katalogu załączników");
                return;
            }

            String safeName = fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
            if (safeName.isEmpty()) {
                safeName = mimeType.contains("pdf") ? "Raport_ECP.pdf" : "Raport_ECP.xlsx";
            }
            File outFile = new File(cacheDir, safeName);
            try (FileOutputStream fos = new FileOutputStream(outFile, false)) {
                fos.write(bytes);
                fos.flush();
            }

            String authority = ctx.getPackageName() + ".fileprovider";
            Uri contentUri = androidx.core.content.FileProvider.getUriForFile(ctx, authority, outFile);

            Intent sendIntent = new Intent(Intent.ACTION_SEND);
            sendIntent.setType(mimeType);
            if (toEmail != null && !toEmail.trim().isEmpty()) {
                sendIntent.putExtra(Intent.EXTRA_EMAIL, new String[]{toEmail.trim()});
            }
            sendIntent.putExtra(Intent.EXTRA_SUBJECT, subject);
            sendIntent.putExtra(Intent.EXTRA_TEXT, body);
            sendIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
            sendIntent.putExtra(Intent.EXTRA_TITLE, safeName);
            sendIntent.setClipData(android.content.ClipData.newRawUri(safeName, contentUri));
            sendIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            java.util.List<android.content.pm.ResolveInfo> targets =
                ctx.getPackageManager().queryIntentActivities(sendIntent, 0);
            if (targets != null) {
                for (android.content.pm.ResolveInfo ri : targets) {
                    if (ri != null && ri.activityInfo != null) {
                        ctx.grantUriPermission(ri.activityInfo.packageName, contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    }
                }
            }

            Intent chooser = Intent.createChooser(sendIntent, "Wyślij raport e-mailem");
            chooser.setClipData(android.content.ClipData.newRawUri(safeName, contentUri));
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            if (act != null) {
                act.startActivity(chooser);
            } else {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(chooser);
            }

            JSObject ret = new JSObject();
            ret.put("success", true);
            ret.put("fileName", safeName);
            call.resolve(ret);
        } catch (Throwable e) {
            call.reject("Błąd wysyłki załącznika: " + e.getMessage());
        }
    }
}
