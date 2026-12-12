package kitchenrush.net;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which waiter has which table.
 *
 * Several waiter threads use this at the same time. The important part is claim():
 * "is the table free? then it's mine" must happen as ONE step. If it were two steps,
 * two waiters could both see table 4 as free and both take it. ConcurrentHashMap.compute
 * runs our check-and-take as a single atomic step for that table, so exactly one wins.
 */
public class TableRegistry {

    /** How long a claim lasts after the last order. Then the table is free again. */
    public static final Duration HOLD = Duration.ofMinutes(5);

    private record Claim(Object owner, String waiterName, Instant expires) {
        boolean expired(Instant now) {
            return !now.isBefore(expires);
        }
    }

    private final Map<Integer, Claim> claims = new ConcurrentHashMap<>();
    private final Clock clock;

    public TableRegistry() {
        this(Clock.systemUTC());
    }

    public TableRegistry(Clock clock) {
        this.clock = clock;
    }

    /**
     * Tries to give the table to this owner (also works to extend your own claim).
     * @return null if the owner now has the table, otherwise the name of the waiter who has it
     */
    public String claim(int table, Object owner, String waiterName) {
        Instant now = clock.instant();
        Claim result = claims.compute(table, (t, current) -> {
            if (current == null || current.expired(now) || current.owner() == owner) {
                return new Claim(owner, waiterName, now.plus(HOLD));
            }
            return current; // someone else has it: leave it alone
        });
        return result.owner() == owner ? null : result.waiterName();
    }

    public boolean holds(int table, Object owner) {
        Claim claim = claims.get(table);
        return claim != null && claim.owner() == owner && !claim.expired(clock.instant());
    }

    /** Gives the table back, but only if this owner actually has it. */
    public boolean release(int table, Object owner) {
        boolean[] released = {false};
        claims.computeIfPresent(table, (t, claim) -> {
            if (claim.owner() == owner) {
                released[0] = true;
                return null; // returning null removes the entry
            }
            return claim;
        });
        return released[0];
    }

    /** Frees every table this owner had (used when a waiter disconnects). */
    public void releaseAll(Object owner) {
        claims.values().removeIf(claim -> claim.owner() == owner);
    }

    /** The tables this owner holds right now (expired claims left out), lowest first. */
    public List<Integer> tablesOf(Object owner) {
        Instant now = clock.instant();
        List<Integer> result = new ArrayList<>();
        claims.forEach((table, claim) -> {
            if (claim.owner() == owner && !claim.expired(now)) {
                result.add(table);
            }
        });
        Collections.sort(result);
        return result;
    }

    /** Table number to waiter name, for tables that are currently taken. */
    public Map<Integer, String> taken() {
        Instant now = clock.instant();
        Map<Integer, String> result = new TreeMap<>();
        claims.forEach((table, claim) -> {
            if (!claim.expired(now)) {
                result.put(table, claim.waiterName());
            }
        });
        return result;
    }
}
