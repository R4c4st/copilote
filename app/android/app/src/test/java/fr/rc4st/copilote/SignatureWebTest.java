package fr.rc4st.copilote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import org.junit.Test;

/** Une page modifiée à la main (manifeste, signature ou clé) est refusée ; une page signée passe. */
public class SignatureWebTest {
    private static KeyPair paire() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        return g.generateKeyPair();
    }

    private static byte[] signe(KeyPair k, byte[] d) throws Exception {
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign(k.getPrivate());
        s.update(d);
        return s.sign();
    }

    @Test
    public void manifesteSigneAccepte() throws Exception {
        KeyPair k = paire();
        byte[] m = "{\"build\":181,\"fichiers\":{\"index.html\":\"ab\"}}".getBytes(StandardCharsets.UTF_8);
        assertTrue(SignatureWeb.signee(m, signe(k, m), k.getPublic().getEncoded()));
    }

    @Test
    public void manifesteModifieRefuse() throws Exception {
        KeyPair k = paire();
        byte[] m = "{\"build\":181,\"fichiers\":{\"index.html\":\"ab\"}}".getBytes(StandardCharsets.UTF_8);
        byte[] sig = signe(k, m);
        byte[] m2 = "{\"build\":181,\"fichiers\":{\"index.html\":\"ac\"}}".getBytes(StandardCharsets.UTF_8);
        assertFalse(SignatureWeb.signee(m2, sig, k.getPublic().getEncoded()));
    }

    @Test
    public void autreCleRefusee() throws Exception {
        KeyPair k = paire(), autre = paire();
        byte[] m = "{\"build\":181}".getBytes(StandardCharsets.UTF_8);
        assertFalse(SignatureWeb.signee(m, signe(autre, m), k.getPublic().getEncoded()));
    }

    @Test
    public void signatureAbimeeRefusee() throws Exception {
        KeyPair k = paire();
        byte[] m = "{\"build\":181}".getBytes(StandardCharsets.UTF_8);
        assertFalse(SignatureWeb.signee(m, new byte[] {1, 2, 3}, k.getPublic().getEncoded()));
        assertFalse(SignatureWeb.signee(m, signe(k, m), new byte[] {1, 2, 3}));
    }

    @Test
    public void empreinteSha256() throws Exception {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            SignatureWeb.empreinte("abc".getBytes(StandardCharsets.UTF_8)));
    }
}
