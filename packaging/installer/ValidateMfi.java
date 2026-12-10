import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.interfaces.ECPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import io.github.numberonebot.chairplay.mfi.DemoMfiBundle;

/** Source-launched with JDK 17 during packaging only. Mirrors LocalMfiAuthenticationClient's input checks;
 * proves key consistency, not Apple trust. Never prints input bytes or parser exception details. */
class ValidateMfi {
    private static byte[] read(Path directory, String name) throws Exception {
        try (var input = Files.newInputStream(directory.resolve(name))) {
            var bytes = input.readNBytes(16385);
            if (bytes.length == 0 || bytes.length > 16384) throw new IllegalArgumentException();
            return bytes;
        }
    }

    public static void main(String[] args) {
        try {
            if (args.length < 1 || args.length > 2) throw new IllegalArgumentException();
            DemoMfiBundle pair;
            boolean checkBundle = args[0].equals("--check-bundle");
            if (checkBundle) {
                pair = DemoMfiBundle.read(Path.of(args[1]));
            } else if (args[0].equals("--from-env")) {
                pair = new DemoMfiBundle(secret("MFI_PRIVATE_KEY_B64"), secret("MFI_CERTIFICATE_B64"));
            } else {
                var directory = Path.of(args[0]);
                pair = new DemoMfiBundle(read(directory, "identity.pk8"), read(directory, "certificate.p7b"));
            }
            try {
                validate(pair);
                if (!checkBundle && args.length == 2) pair.write(Path.of(args[1]));
            } finally {
                Arrays.fill(pair.identity(), (byte) 0);
            }
            System.out.println("MFi packaging input validated (key consistency only).");
        } catch (Exception error) {
            System.err.println("Invalid MFi input or output: expected a matching P-256 PKCS#8 key and one X.509 certificate, each 1–16384 bytes.");
            System.exit(1);
        }
    }

    private static byte[] secret(String name) {
        return Base64.getDecoder().decode(System.getenv(name).replaceAll("\\s", ""));
    }

    private static void validate(DemoMfiBundle pair) throws Exception {
        var key = KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(pair.identity()));
        var certificates = CertificateFactory.getInstance("X.509").generateCertificates(
            new java.io.ByteArrayInputStream(pair.certificate()));
        if (certificates.size() != 1) throw new IllegalArgumentException();
        var publicKey = (ECPublicKey) certificates.iterator().next().getPublicKey();
        if (!publicKey.getParams().getOrder().toString(16).equals(
                "ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551")) {
            throw new IllegalArgumentException();
        }
        var challenge = new byte[32];
        new SecureRandom().nextBytes(challenge);
        var signer = Signature.getInstance("NONEwithECDSA");
        signer.initSign(key);
        signer.update(challenge);
        var signature = signer.sign();
        signer.initVerify(publicKey);
        signer.update(challenge);
        if (!signer.verify(signature)) throw new IllegalArgumentException();
    }
}
