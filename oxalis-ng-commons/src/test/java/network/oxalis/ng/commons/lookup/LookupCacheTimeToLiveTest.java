package network.oxalis.ng.commons.lookup;

import network.oxalis.ng.api.settings.Settings;
import org.testng.annotations.Test;

import java.time.Duration;
import java.util.Map;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.expectThrows;

public class LookupCacheTimeToLiveTest {

    @Test
    public void readsTimeToLiveFromSettings() {
        LookupCacheTimeToLive timeToLive = LookupCacheTimeToLive.of(new MapSettings(Map.of(
                LookupConf.CACHE_TIME_TO_LIVE, 600,
                LookupConf.CACHE_NOT_REGISTERED_TIME_TO_LIVE, 120,
                LookupConf.CACHE_FAILURE_TIME_TO_LIVE, 0)));

        assertEquals(timeToLive.getRegistered(), Duration.ofSeconds(600));
        assertEquals(timeToLive.getNotRegistered(), Duration.ofSeconds(120));
        assertEquals(timeToLive.getFailure(), Duration.ZERO);
    }

    @Test
    public void longestReturnsLargestTimeToLive() {
        assertEquals(new LookupCacheTimeToLive(Duration.ofSeconds(5), Duration.ofSeconds(60), Duration.ofSeconds(10))
                .longest(), Duration.ofSeconds(60));
    }

    @Test
    public void rejectsNegativeTimeToLive() {
        expectThrows(IllegalArgumentException.class, () -> new LookupCacheTimeToLive(
                Duration.ofSeconds(300), Duration.ofSeconds(-1), Duration.ofSeconds(10)));
    }

    @Test
    public void rejectsMissingTimeToLive() {
        expectThrows(NullPointerException.class, () -> new LookupCacheTimeToLive(
                Duration.ofSeconds(300), Duration.ofSeconds(60), null));
    }

    private static final class MapSettings implements Settings<LookupConf> {

        private final Map<LookupConf, Integer> values;

        private MapSettings(Map<LookupConf, Integer> values) {
            this.values = values;
        }

        @Override
        public String getString(LookupConf key) {
            return String.valueOf(values.get(key));
        }

        @Override
        public int getInt(LookupConf key) {
            return values.get(key);
        }
    }
}
