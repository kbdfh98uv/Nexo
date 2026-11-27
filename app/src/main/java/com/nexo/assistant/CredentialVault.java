package com.nexo.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Local-only credentials: AES-GCM encrypted with a non-exportable Android Keystore key. */
final class CredentialVault {
    private final String ALIAS;
    private static final String PREF="nexo_credentials";
    private final String VALUE;
    private final SharedPreferences prefs;
    CredentialVault(Context context){this(context,"Gemini","gemini_v1");}
    CredentialVault(Context context,String provider,String value){ALIAS="NexoAI."+provider+".AES.v1";VALUE=value;prefs=context.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
    private SecretKey key(boolean create) throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        java.security.Key existing=store.getKey(ALIAS,null);
        if(existing instanceof SecretKey)return (SecretKey)existing;
        if(!create)throw new java.security.KeyStoreException("Credential key unavailable");
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setRandomizedEncryptionRequired(true).build());
        return generator.generateKey();
    }
    String read() throws Exception {
        String stored=prefs.getString(VALUE,null);if(stored==null)return "";
        String[] parts=stored.split(":",-1);if(parts.length!=2)throw new java.io.IOException("Invalid credential format");
        byte[] iv=Base64.decode(parts[0],Base64.NO_WRAP),data=Base64.decode(parts[1],Base64.NO_WRAP);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,iv));
        return new String(cipher.doFinal(data),StandardCharsets.UTF_8);
    }
    private String encrypt(String value) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(true));
        byte[] data=cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(data,Base64.NO_WRAP);
    }
    String account(String fallback){return prefs.getString("cloudflare_account_v1",fallback);}
    void writeCloud(String value,String account)throws Exception{
        SharedPreferences.Editor editor=prefs.edit();if(value.isEmpty())editor.remove(VALUE);else editor.putString(VALUE,encrypt(value));
        if(!editor.putString("cloudflare_account_v1",account).commit())throw new java.io.IOException("Credential save failed");
    }
    static void importBoth(CredentialVault gemini,CredentialVault cloud,ApiImport input)throws Exception{
        String first=gemini.encrypt(input.gemini),second=cloud.encrypt(input.cloudflare);
        if(!gemini.prefs.edit().putString(gemini.VALUE,first).putString(cloud.VALUE,second).putString("cloudflare_account_v1",input.account).commit())throw new java.io.IOException("Credential import failed");
    }
    void write(String value) throws Exception {
        if(value.isEmpty()){if(!prefs.edit().remove(VALUE).commit())throw new java.io.IOException("Credential removal failed");return;}
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(true));
        byte[] data=cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
        String encoded=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(data,Base64.NO_WRAP);
        if(!prefs.edit().putString(VALUE,encoded).commit())throw new java.io.IOException("Credential save failed");
    }
}
