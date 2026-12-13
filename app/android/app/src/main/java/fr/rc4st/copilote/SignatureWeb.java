package fr.rc4st.copilote;

import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;

/**
 * Audit, lot 1 (13/12/2026) : une mise à jour de l'intérieur n'est installée que si son manifeste est signé
 * par la clé de Nestor (ECDSA P-256, clé publique dans res/raw/nestor_signature.der) et que chaque fichier
 * correspond à l'empreinte écrite dans ce manifeste. Java pur : vérifié par un test hors Android.
 */
final class SignatureWeb {
    private SignatureWeb() {}

    static boolean signee(byte[] manifeste, byte[] signatureDer, byte[] clePubliqueDer) {
        try {
            PublicKey k = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(clePubliqueDer));
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initVerify(k);
            s.update(manifeste);
            return s.verify(signatureDer);
        } catch (Exception e) {
            return false;
        }
    }

    static String empreinte(byte[] b) throws Exception {
        byte[] h = MessageDigest.getInstance("SHA-256").digest(b);
        StringBuilder sb = new StringBuilder(64);
        for (byte x : h) sb.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16));
        return sb.toString();
    }
}
