package network.oxalis.ng.commons.mode;

import org.testng.annotations.Test;

import java.security.cert.X509CRL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.mockito.Mockito.mock;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;

public class ConcurrentCrlCacheTest {

    @Test
    public void storesAndRemovesCrl() {
        ConcurrentCrlCache cache = new ConcurrentCrlCache();
        X509CRL crl = mock(X509CRL.class);

        assertNull(cache.get("http://crl.example.com/a.crl"));
        cache.set("http://crl.example.com/a.crl", crl);
        assertSame(cache.get("http://crl.example.com/a.crl"), crl);

        cache.set("http://crl.example.com/a.crl", null);
        assertNull(cache.get("http://crl.example.com/a.crl"));
    }

    @Test
    public void ignoresNullUrl() {
        ConcurrentCrlCache cache = new ConcurrentCrlCache();

        cache.set(null, mock(X509CRL.class));

        assertNull(cache.get(null));
    }

    @Test
    public void modeModuleUsesThreadSafeCache() {
        // Validation runs on inbound and outbound threads at the same time, the cache must be safe for that.
        assertTrue(ModeModule.newCrlCache() instanceof ConcurrentCrlCache);
    }

    @Test
    public void survivesConcurrentReadsWritesAndRemovals() throws Exception {
        int threads = 16;
        int urls = 50;
        int rounds = 5_000;
        ConcurrentCrlCache cache = new ConcurrentCrlCache();
        X509CRL crl = mock(X509CRL.class);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> results = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                int thread = t;
                results.add(executor.submit(() -> {
                    start.await();
                    for (int i = 0; i < rounds; i++) {
                        String url = "http://crl.example.com/" + ((i * 31 + thread) % urls) + ".crl";
                        cache.set(url, i % 3 == 0 ? null : crl);
                        X509CRL found = cache.get(url);
                        // Another thread may remove it in between, but it must never be something else.
                        assertTrue(found == null || found == crl);
                    }
                    return null;
                }));
            }
            start.countDown();

            for (Future<?> result : results) {
                result.get(60, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        // Still consistent and usable afterwards.
        cache.set("http://crl.example.com/final.crl", crl);
        assertEquals(cache.get("http://crl.example.com/final.crl"), crl);
    }
}