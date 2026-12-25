package ir.promptmate.app.security;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Stores API keys encrypted with AES-256-GCM.
 * The encryption key is generated inside Android Keystore and never leaves it.
 * Only ciphertext and IV are written to private SharedPreferences.
 */
public final class SecretVault {
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String ALIAS = "promptmate_vault_key_v1";
    private static final String PREFS = "pm_secrets"; // private, excluded from backup
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;

    private final SharedPreferences prefs;
    private final Context app;

    public SecretVault(Context context) {
        this.app = context.getApplicationContext();
        this.prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Returns false when the value could not be encrypted or saved, so callers never claim a false success. */
    public synchronized boolean putSecret(String name, String value) {
        if (name == null || name.isEmpty()) return false;
        if (value == null || value.trim().isEmpty()) {
            prefs.edit().remove(name).apply();
            return true;
        }
        String enc = encrypt(value.trim());
        if (enc == null) return false;
        prefs.edit().putString(name, enc).apply();
        return true;
    }

    public synchronized String getSecret(String name) {
        if (name == null) return "";
        String stored = prefs.getString(name, "");
        if (stored == null || stored.isEmpty()) return "";
        String dec = decrypt(stored);
        return dec == null ? "" : dec;
    }

    public synchronized boolean hasSecret(String name) {
        return !getSecret(name).isEmpty();
    }

    public String mask(String secret) {
        if (secret == null || secret.isEmpty()) return "";
        if (secret.length() <= 4) return "••••";
        return "••••" + secret.substring(secret.length() - 4);
    }

    private SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance(KEYSTORE);
        ks.load(null);
        if (ks.containsAlias(ALIAS)) {
            KeyStore.Entry entry = ks.getEntry(ALIAS, null);
            if (entry instanceof KeyStore.SecretKeyEntry) {
                return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
            }
        }
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build();
        kg.init(spec);
        return kg.generateKey();
    }

    private String encrypt(String plain) {
        try {
            Cipher c = Cipher.getInstance(TRANSFORMATION);
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = c.getIV();
            byte[] ct = c.doFinal(plain.getBytes("UTF-8"));
            return "v1:" + Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP);
        } catch (Exception e) {
            return null;
        }
    }

    private String decrypt(String stored) {
        try {
            if (!stored.startsWith("v1:")) return null;
            String[] parts = stored.split(":");
            if (parts.length != 3) return null;
            byte[] iv = Base64.decode(parts[1], Base64.NO_WRAP);
            byte[] ct = Base64.decode(parts[2], Base64.NO_WRAP);
            if (iv.length != IV_LEN) return null;
            Cipher c = Cipher.getInstance(TRANSFORMATION);
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, iv));
            return new String(c.doFinal(ct), "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }
}
