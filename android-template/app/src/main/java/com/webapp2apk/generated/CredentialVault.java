package com.webapp2apk.generated;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Saved sign-ins, ONE PER LOGIN PAGE (e.g. admin login, prefect login, ...), encrypted at rest with a key held in the
 * Android Keystore. The page is identified by "host/path" (see {@link #keyFor}), so each login page gets exactly the
 * details that belong to it, and they can be edited or deleted one by one from Settings.
 */
final class CredentialVault {

    private static final String PREFS_NAME = "secure_credentials_v2";
    private static final String U = "u|";
    private static final String P = "p|";

    private CredentialVault() {
    }

    private static SharedPreferences prefs(Context context) throws Exception {
        MasterKey masterKey = new MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build();
        return EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        );
    }

    /** "host/path" of a login page address, lower-case, without query or fragment. */
    static String keyFor(String url) {
        try {
            android.net.Uri u = android.net.Uri.parse(url);
            String host = u.getHost() == null ? "" : u.getHost().toLowerCase();
            String path = u.getPath() == null || u.getPath().isEmpty() ? "/" : u.getPath().toLowerCase();
            return host + path;
        } catch (Exception e) {
            return null;
        }
    }

    static void save(Context context, String key, String username, String password) {
        if (key == null || username == null || password == null || username.isEmpty() || password.isEmpty()) return;
        try {
            prefs(context).edit().putString(U + key, username).putString(P + key, password).apply();
        } catch (Exception ignored) {
        }
    }

    /** Returns {username, password} saved for this login page, or null. */
    static String[] get(Context context, String key) {
        if (key == null) return null;
        try {
            SharedPreferences p = prefs(context);
            String u = p.getString(U + key, null);
            String pw = p.getString(P + key, null);
            if (u == null || pw == null) return null;
            return new String[]{u, pw};
        } catch (Exception e) {
            return null;
        }
    }

    /** Edit: new username, and a new password only when one is given (null/empty keeps the old one). */
    static void update(Context context, String key, String username, String passwordOrNull) {
        if (key == null || username == null || username.isEmpty()) return;
        try {
            SharedPreferences p = prefs(context);
            String oldPw = p.getString(P + key, null);
            String pw = (passwordOrNull == null || passwordOrNull.isEmpty()) ? oldPw : passwordOrNull;
            if (pw == null) return;
            p.edit().putString(U + key, username).putString(P + key, pw).apply();
        } catch (Exception ignored) {
        }
    }

    static void clear(Context context, String key) {
        if (key == null) return;
        try {
            prefs(context).edit().remove(U + key).remove(P + key).apply();
        } catch (Exception ignored) {
        }
    }

    static void clearAll(Context context) {
        try {
            prefs(context).edit().clear().apply();
        } catch (Exception ignored) {
        }
    }

    /** All saved logins as {key, username} (passwords are never listed). */
    static List<String[]> list(Context context) {
        List<String[]> out = new ArrayList<>();
        try {
            for (Map.Entry<String, ?> e : prefs(context).getAll().entrySet()) {
                if (e.getKey().startsWith(U) && e.getValue() instanceof String) {
                    out.add(new String[]{e.getKey().substring(U.length()), (String) e.getValue()});
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}
