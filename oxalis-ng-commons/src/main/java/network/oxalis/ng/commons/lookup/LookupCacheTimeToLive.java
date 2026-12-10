package network.oxalis.ng.commons.lookup;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import network.oxalis.ng.api.settings.Settings;

import java.time.Duration;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Time to live of each lookup outcome cached by {@link CachingLookupClient}.
 */
@Getter
@ToString
@EqualsAndHashCode
final class LookupCacheTimeToLive {

    private final Duration registered;

    private final Duration notRegistered;

    private final Duration failure;

    LookupCacheTimeToLive(Duration registered, Duration notRegistered, Duration failure) {
        this.registered = requireNonNegative(registered, "registered");
        this.notRegistered = requireNonNegative(notRegistered, "notRegistered");
        this.failure = requireNonNegative(failure, "failure");
    }

    static LookupCacheTimeToLive of(Settings<LookupConf> settings) {
        return new LookupCacheTimeToLive(
                Duration.ofSeconds(settings.getInt(LookupConf.CACHE_TIME_TO_LIVE)),
                Duration.ofSeconds(settings.getInt(LookupConf.CACHE_NOT_REGISTERED_TIME_TO_LIVE)),
                Duration.ofSeconds(settings.getInt(LookupConf.CACHE_FAILURE_TIME_TO_LIVE)));
    }

    Duration longest() {
        return Stream.of(registered, notRegistered, failure)
                .max(Duration::compareTo)
                .orElseThrow();
    }

    private static Duration requireNonNegative(Duration timeToLive, String name) {
        Objects.requireNonNull(timeToLive, name);
        if (timeToLive.isNegative()) {
            throw new IllegalArgumentException(
                    String.format("Lookup cache time to live '%s' must not be negative: %s", name, timeToLive));
        }
        return timeToLive;
    }
}
