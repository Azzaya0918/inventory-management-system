package mn.inventory.service;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

final class PasswordHasher {
    private static final int ITERATIONS = 600_000;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BITS = 256;
    private static final SecureRandom RANDOM = new SecureRandom();

    String hash(char[] password) {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] derived = derive(password, salt);
        try {
            return "pbkdf2-sha256$" + ITERATIONS + "$" + Base64.getEncoder().encodeToString(salt)
                    + "$" + Base64.getEncoder().encodeToString(derived);
        } finally {
            Arrays.fill(derived, (byte) 0);
        }
    }

    boolean matches(char[] password, String stored) {
        String[] fields = stored.split("\\$", -1);
        if (fields.length != 4 || !"pbkdf2-sha256".equals(fields[0])
                || !Integer.toString(ITERATIONS).equals(fields[1])) {
            throw new IllegalStateException("Invalid stored password format");
        }
        byte[] salt = Base64.getDecoder().decode(fields[2]);
        byte[] expected = Base64.getDecoder().decode(fields[3]);
        if (salt.length != SALT_BYTES || expected.length != HASH_BITS / Byte.SIZE) {
            throw new IllegalStateException("Invalid stored password length");
        }
        byte[] derived = derive(password, salt);
        try {
            return MessageDigest.isEqual(expected, derived);
        } finally {
            Arrays.fill(derived, (byte) 0);
        }
    }

    void checkUnknownUser(char[] password) {
        byte[] derived = derive(password, new byte[SALT_BYTES]);
        Arrays.fill(derived, (byte) 0);
    }

    private byte[] derive(char[] password, byte[] salt) {
        PBEKeySpec specification = new PBEKeySpec(password, salt, ITERATIONS, HASH_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(specification).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Password hashing unavailable", e);
        } finally {
            specification.clearPassword();
        }
    }
}
