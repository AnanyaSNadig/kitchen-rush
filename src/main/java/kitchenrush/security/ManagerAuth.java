package kitchenrush.security;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;

import kitchenrush.db.ManagerStore;
import kitchenrush.db.StoredPassword;

/**
 * The manager password: setting it, checking it, and remembering that the manager
 * is logged in for a short while.
 *
 * How the password is protected:
 *  - We never store the password, only a hash of it. SHA-256 is one-way, so the
 *    hash can't be turned back into the password.
 *  - A random salt is mixed in before hashing, so two kitchens with the same password
 *    get different hashes, and precomputed tables of common passwords don't work.
 *  - The hash is repeated 100,000 times. That's still fast for one login, but very
 *    slow for someone trying millions of guesses. (PBKDF2 or bcrypt would be the
 *    standard choice in a real product; we use plain SHA-256 to show the idea.)
 *  - Hashes are compared with MessageDigest.isEqual, which takes the same time no
 *    matter where the bytes differ, so timing can't leak how close a guess was.
 *  - After 3 wrong tries, login is blocked for 30 seconds.
 */
public class ManagerAuth {

    public static final int MIN_LENGTH = 6;
    public static final int MAX_TRIES = 3;
    public static final Duration LOCKOUT = Duration.ofSeconds(30);
    public static final Duration SESSION = Duration.ofMinutes(2);

    private static final int ITERATIONS = 100_000;
    private static final int SALT_BYTES = 16;

    public enum Result { OK, WRONG, LOCKED_OUT }

    private final ManagerStore store;
    private final Clock clock; // passed in so tests can fake the time
    private final SecureRandom random = new SecureRandom();

    private StoredPassword stored;      // null until a password is set
    private int failedTries = 0;
    private Instant lockedOutUntil = Instant.MIN;
    private Instant unlockedUntil = Instant.MIN;

    public ManagerAuth(ManagerStore store) throws SQLException {
        this(store, Clock.systemUTC());
    }

    public ManagerAuth(ManagerStore store, Clock clock) throws SQLException {
        this.store = store;
        this.clock = clock;
        this.stored = store.load().orElse(null);
    }

    public synchronized boolean hasPassword() {
        return stored != null;
    }

    /**
     * Sets a new manager password. Allowed the first time, or later only while the
     * manager is unlocked (so nobody can just overwrite it). Unlocks the manager.
     */
    public synchronized void setPassword(char[] password) throws SQLException {
        if (stored != null && !isUnlocked()) {
            throw new IllegalStateException("Log in as manager before changing the password");
        }
        if (password.length < MIN_LENGTH) {
            throw new IllegalArgumentException("The password needs at least " + MIN_LENGTH + " characters");
        }
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt); // SecureRandom: unpredictable, unlike java.util.Random
        StoredPassword newPassword = new StoredPassword(salt, hash(password, salt, ITERATIONS), ITERATIONS);
        store.save(newPassword); // save first: only switch over if the database write worked
        stored = newPassword;
        failedTries = 0;
        unlockedUntil = now().plus(SESSION);
    }

    /** Checks a password attempt. On success the manager stays unlocked for SESSION. */
    public synchronized Result unlock(char[] attempt) {
        if (stored == null) {
            throw new IllegalStateException("No manager password has been set yet");
        }
        if (isLockedOut()) {
            return Result.LOCKED_OUT;
        }
        byte[] attemptHash = hash(attempt, stored.salt(), stored.iterations());
        if (MessageDigest.isEqual(attemptHash, stored.hash())) {
            failedTries = 0;
            unlockedUntil = now().plus(SESSION);
            return Result.OK;
        }
        failedTries++;
        if (failedTries >= MAX_TRIES) {
            failedTries = 0;
            lockedOutUntil = now().plus(LOCKOUT);
            return Result.LOCKED_OUT;
        }
        return Result.WRONG;
    }

    public synchronized boolean isUnlocked() {
        return now().isBefore(unlockedUntil);
    }

    public synchronized void lock() {
        unlockedUntil = Instant.MIN;
    }

    public synchronized boolean isLockedOut() {
        return now().isBefore(lockedOutUntil);
    }

    public synchronized int triesLeft() {
        return MAX_TRIES - failedTries;
    }

    /** Time left in the manager session (zero if locked). */
    public synchronized Duration sessionLeft() {
        return isUnlocked() ? Duration.between(now(), unlockedUntil) : Duration.ZERO;
    }

    /** Time left before login is allowed again (zero if not locked out). */
    public synchronized Duration lockoutLeft() {
        return isLockedOut() ? Duration.between(now(), lockedOutUntil) : Duration.ZERO;
    }

    private Instant now() {
        return clock.instant();
    }

    /** SHA-256 of (salt + password), then hashed again (iterations - 1) more times. */
    static byte[] hash(char[] password, byte[] salt, int iterations) {
        byte[] passwordBytes = toBytes(password);
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            sha256.update(salt);
            sha256.update(passwordBytes);
            byte[] hash = sha256.digest(); // digest() also resets it for the next round
            for (int i = 1; i < iterations; i++) {
                hash = sha256.digest(hash);
            }
            return hash;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java runtime must support SHA-256", e);
        } finally {
            Arrays.fill(passwordBytes, (byte) 0); // don't leave the password lying around in memory
        }
    }

    /** char[] to UTF-8 bytes without making a String (Strings can't be wiped from memory). */
    private static byte[] toBytes(char[] chars) {
        ByteBuffer buffer = StandardCharsets.UTF_8.encode(CharBuffer.wrap(chars));
        byte[] bytes = Arrays.copyOfRange(buffer.array(), buffer.position(), buffer.limit());
        Arrays.fill(buffer.array(), (byte) 0);
        return bytes;
    }
}
