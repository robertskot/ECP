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

    private File pendingTempFile = null;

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

            if (this.pendingTempFile != null && this.pendingTempFile.exists()) {
                this.pendingTempFile.delete();
            }

            File tempFile = File.createTempFile("saf_export_", ".tmp", getContext().getCacheDir());
            byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
            try (FileOutputStream fos = new FileOutputStream(tempFile)) {
                fos.write(bytes);
                fos.flush();
            }
            this.pendingTempFile = tempFile;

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
            if (this.pendingTempFile != null && this.pendingTempFile.exists()) {
                this.pendingTempFile.delete();
                this.pendingTempFile = null;
            }
            call.reject("Blad przygotowania pliku do zapisu: " + e.getMessage());
        }
    }

    @ActivityCallback
    private void handleCreateResult(PluginCall call, ActivityResult result) {
        File tempFile = this.pendingTempFile;
        this.pendingTempFile = null;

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

            if (tempFile == null || !tempFile.exists()) {
                call.reject("Brak tymczasowego pliku z danymi do zapisu");
                return;
            }

            try {
                getContext().getContentResolver().takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                );
            } catch (Exception ignored) {}

            try (InputStream is = new FileInputStream(tempFile);
                 OutputStream os = getContext().getContentResolver().openOutputStream(uri, "wt")) {
                if (os == null) {
                    call.reject("Nie mozna zapisac w wybranej lokalizacji");
                    return;
                }
                byte[] buf = new byte[16384];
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
            if (tempFile != null && tempFile.exists()) {
                tempFile.delete();
            }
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
                        activity.moveTaskToBack(true);
                    } catch (Exception ignored) {}
                    try {
                        activity.finishAffinity();
                    } catch (Exception ignored) {
                        try {
                            activity.finish();
                        } catch (Exception ignored2) {}
                    }
                    new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                        try {
                            android.os.Process.killProcess(android.os.Process.myPid());
                        } catch (Exception ignored) {}
                    }, 200);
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
            ed.putString("pending_day_edits_json", "[]");
            ed.apply();

            try {
                Class<?> providerCls = Class.forName("pl.robertskot.ewidencjaczasupracy.EcpTodayWidgetProvider");
                java.lang.reflect.Method refreshMethod = providerCls.getMethod("refreshAllWidgets", Context.class);
                refreshMethod.invoke(null, ctx);
            } catch (Exception ignored) {
            }

            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Widget update error: " + e.getMessage());
        }
    }

    @PluginMethod
    public void installApk(PluginCall call) {
        try {
            String fileName = call.getString("fileName", "EwidencjaCzasuPracy-update.apk");
            String b64 = call.getString("base64");
            if (b64 == null || b64.isEmpty()) {
                call.reject("Brak danych pliku APK");
                return;
            }

            Context ctx = getContext();
            Activity activity = getActivity();
            if (ctx == null || activity == null) {
                call.reject("Brak kontekstu aktywnosci");
                return;
            }

            String safeName = fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
            if (!safeName.toLowerCase().endsWith(".apk")) {
                safeName = safeName + ".apk";
            }

            File updatesDir = new File(ctx.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), "updates");
            if (!updatesDir.exists() && !updatesDir.mkdirs()) {
                updatesDir = new File(ctx.getCacheDir(), "updates");
                if (!updatesDir.exists()) {
                    updatesDir.mkdirs();
                }
            }

            File apkFile = new File(updatesDir, safeName);
            byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
            try (FileOutputStream fos = new FileOutputStream(apkFile)) {
                fos.write(bytes);
                fos.flush();
            }

            Uri apkUri = androidx.core.content.FileProvider.getUriForFile(
                ctx,
                ctx.getPackageName() + ".fileprovider",
                apkFile
            );

            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

            activity.startActivity(intent);

            JSObject ret = new JSObject();
            ret.put("started", true);
            ret.put("fileName", safeName);
            call.resolve(ret);
        } catch (Throwable e) {
            call.reject("Blad uruchamiania instalatora APK: " + e.getMessage());
        }
    }
}
