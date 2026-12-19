package com.ferra.directchat;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.security.KeyStore;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;

/** Android Keystore protects stored contact data, messages and the discovery key. */
final class Vault {
    final SharedPreferences prefs;
    final SecretKey key;
    Vault(Context context) throws Exception {
        prefs=context.getSharedPreferences("directchat_v2",Context.MODE_PRIVATE);
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        String alias="directchat.storage.v2";
        if(!ks.containsAlias(alias)){
            KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
            gen.generateKey();
        }
        key=(SecretKey)ks.getKey(alias,null);
    }
    SecretKey backupKey() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        String alias="yapon.local.backup.v32";
        if(!ks.containsAlias(alias)){
            KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
            gen.generateKey();
        }
        return (SecretKey)ks.getKey(alias,null);
    }
    /** Software data key for high-volume media, wrapped by the original Keystore key.
     * Newly written media uses this random key only; old media keeps its original format. */
    SecretKey mediaKey() throws Exception {
        byte[] raw=get("media_key_v20");
        if(raw==null){raw=SignalCrypto.random(32);try{put("media_key_v20",raw);}catch(Exception e){Arrays.fill(raw,(byte)0);throw e;}}
        try{if(raw.length!=32)throw new GeneralSecurityException("Chiave media non valida");return new SecretKeySpec(raw,"AES");}
        finally{Arrays.fill(raw,(byte)0);}
    }
    byte[] get(String name) throws Exception {
        String stored=prefs.getString(name,null); if(stored==null)return null;
        byte[] b=Base64.getDecoder().decode(stored); if(b.length<28)throw new IllegalStateException("Archivio non valido");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Arrays.copyOf(b,12)));
        c.updateAAD(SignalCrypto.bytes(name));return c.doFinal(Arrays.copyOfRange(b,12,b.length));
    }
    void put(String name,byte[] data) throws Exception {
        putAll(java.util.Collections.singletonMap(name,data));
    }
    void putAll(java.util.Map<String,byte[]> values)throws Exception{
        SharedPreferences.Editor editor=prefs.edit();
        for(java.util.Map.Entry<String,byte[]> entry:values.entrySet())editor.putString(entry.getKey(),encrypt(entry.getKey(),entry.getValue()));
        if(!editor.commit())throw new IllegalStateException("Salvataggio non riuscito");
    }
    private String encrypt(String name,byte[] data)throws Exception {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key);
        c.updateAAD(SignalCrypto.bytes(name));byte[] enc=c.doFinal(data),iv=c.getIV();
        if(iv.length!=12)throw new IllegalStateException("IV non valido");
        byte[] all=new byte[iv.length+enc.length];System.arraycopy(iv,0,all,0,iv.length);System.arraycopy(enc,0,all,iv.length,enc.length);
        return Base64.getEncoder().encodeToString(all);
    }
}
