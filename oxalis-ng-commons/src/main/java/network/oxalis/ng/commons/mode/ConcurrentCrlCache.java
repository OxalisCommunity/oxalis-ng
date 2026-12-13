package network.oxalis.ng.commons.mode;

import network.oxalis.commons.certvalidator.api.CrlCache;

import java.security.cert.X509CRL;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory {@link CrlCache} safe to share between threads.
 * <p>
 * The singleton certificate validator is used by inbound and outbound threads at the same time, while the library's
 * {@code SimpleCrlCache} keeps its CRLs in an unsynchronized {@code TreeMap}.
 */
public class ConcurrentCrlCache implements CrlCache {

    private final Map<String, X509CRL> storage = new ConcurrentHashMap<>();

    @Override
    public X509CRL get(String url) {
        return url == null ? null : storage.get(url);
    }

    @Override
    public void set(String url, X509CRL crl) {
        if (url == null) {
            return;
        }
        if (crl == null) {
            storage.remove(url);
        } else {
            storage.put(url, crl);
        }
    }
}
