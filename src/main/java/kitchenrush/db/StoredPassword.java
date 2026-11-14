package kitchenrush.db;

/**
 * What we keep for the manager password. Never the password itself, only:
 *  - salt:       random bytes made when the password was set
 *  - hash:       SHA-256 of (salt + password), repeated `iterations` times
 *  - iterations: how many times we hashed, so a slower setting can be used later
 */
public record StoredPassword(byte[] salt, byte[] hash, int iterations) {
}
