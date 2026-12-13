package network.oxalis.ng.commons.lookup;

import com.google.common.base.Throwables;
import com.google.common.base.Ticker;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.util.concurrent.ExecutionError;
import com.google.common.util.concurrent.UncheckedExecutionException;
import lombok.EqualsAndHashCode;
import lombok.extern.slf4j.Slf4j;
import network.oxalis.vefa.peppol.common.model.DocumentTypeIdentifier;
import network.oxalis.vefa.peppol.common.model.ParticipantIdentifier;
import network.oxalis.vefa.peppol.common.model.ServiceMetadata;
import network.oxalis.vefa.peppol.lookup.LookupClient;
import network.oxalis.vefa.peppol.lookup.LookupClientBuilder;
import network.oxalis.vefa.peppol.lookup.api.LookupException;
import network.oxalis.vefa.peppol.lookup.api.NotFoundException;
import network.oxalis.vefa.peppol.security.lang.PeppolSecurityException;

import java.io.FileNotFoundException;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutionException;

/**
 * {@link LookupClient} caching the SMP service metadata per participant and document type, so that every caller
 * (outbound, inbound receiver check, MLS_TO validation...) avoids repeating SML resolution, SMP download and SMP
 * signature validation. Endpoint selection and AP certificate validation still run on each call.
 * <p>
 * Each outcome has its own time to live: participant registered, participant not registered (SML or SMP answered
 * "not found") and transient failure. Concurrent lookups of the same key share a single SMP request.
 * Cached failures are rethrown as the original exception instance.
 */
@Slf4j
class CachingLookupClient extends LookupClient {

    private final LookupCacheTimeToLive timeToLive;

    private final Ticker ticker;

    private final Cache<ServiceMetadataKey, CachedLookup> cache;

    CachingLookupClient(LookupClientBuilder builder, LookupCacheTimeToLive timeToLive, long maximumSize,
                        Ticker ticker) {
        super(builder);
        if (maximumSize < 0) {
            throw new IllegalArgumentException("Lookup cache maximum size must not be negative: " + maximumSize);
        }
        this.timeToLive = Objects.requireNonNull(timeToLive, "timeToLive");
        this.ticker = Objects.requireNonNull(ticker, "ticker");
        this.cache = CacheBuilder.newBuilder()
                .maximumSize(maximumSize)
                .expireAfterWrite(timeToLive.longest())
                .ticker(ticker)
                .build();
    }

    @Override
    public ServiceMetadata getServiceMetadata(ParticipantIdentifier participantIdentifier,
                                              DocumentTypeIdentifier documentTypeIdentifier)
            throws LookupException, PeppolSecurityException {
        return lookup(new ServiceMetadataKey(participantIdentifier, documentTypeIdentifier)).get();
    }

    private CachedLookup lookup(ServiceMetadataKey key) {
        CachedLookup cached = cache.getIfPresent(key);
        if (cached != null && cached.isExpired(ticker.read())) {
            cache.asMap().remove(key, cached);
        }

        CachedLookup result = load(key);
        if (result.isExpired(ticker.read())) {
            cache.asMap().remove(key, result);
        }
        return result;
    }

    private CachedLookup load(ServiceMetadataKey key) {
        try {
            return cache.get(key, () -> fetch(key));
        } catch (ExecutionException | UncheckedExecutionException | ExecutionError e) {
            Throwables.throwIfUnchecked(e.getCause());
            throw new IllegalStateException(e.getCause());
        }
    }

    private CachedLookup fetch(ServiceMetadataKey key) {
        long now = ticker.read();
        try {
            ServiceMetadata serviceMetadata = super.getServiceMetadata(key.participant, key.documentType);
            return CachedLookup.success(serviceMetadata, expiresAt(now, timeToLive.getRegistered()));
        } catch (LookupException e) {
            Duration failureTimeToLive = isNotRegistered(e) ? timeToLive.getNotRegistered() : timeToLive.getFailure();
            log.debug("SMP lookup of {} failed, caching the failure for {}: {}", key, failureTimeToLive, e.getMessage());
            return CachedLookup.failure(e, expiresAt(now, failureTimeToLive));
        } catch (PeppolSecurityException e) {
            log.debug("SMP lookup of {} failed, caching the failure for {}: {}", key, timeToLive.getFailure(),
                    e.getMessage());
            return CachedLookup.failure(e, expiresAt(now, timeToLive.getFailure()));
        }
    }

    /**
     * SML has no record for the participant ({@link NotFoundException}) or SMP answered HTTP 404 for the document
     * type ({@link FileNotFoundException} from the fetcher).
     */
    static boolean isNotRegistered(LookupException e) {
        return e instanceof NotFoundException || e.getCause() instanceof FileNotFoundException;
    }

    private static long expiresAt(long now, Duration timeToLive) {
        return now + timeToLive.toNanos();
    }

    @EqualsAndHashCode
    private static final class ServiceMetadataKey {

        private final ParticipantIdentifier participant;

        private final DocumentTypeIdentifier documentType;

        private ServiceMetadataKey(ParticipantIdentifier participant, DocumentTypeIdentifier documentType) {
            this.participant = Objects.requireNonNull(participant, "participantIdentifier");
            this.documentType = Objects.requireNonNull(documentType, "documentTypeIdentifier");
        }

        @Override
        public String toString() {
            return participant + " / " + documentType;
        }
    }

    private static final class CachedLookup {

        private final ServiceMetadata serviceMetadata;

        private final LookupException lookupException;

        private final PeppolSecurityException securityException;

        private final long expiresAtNanos;

        private CachedLookup(ServiceMetadata serviceMetadata, LookupException lookupException,
                             PeppolSecurityException securityException, long expiresAtNanos) {
            this.serviceMetadata = serviceMetadata;
            this.lookupException = lookupException;
            this.securityException = securityException;
            this.expiresAtNanos = expiresAtNanos;
        }

        static CachedLookup success(ServiceMetadata serviceMetadata, long expiresAtNanos) {
            return new CachedLookup(serviceMetadata, null, null, expiresAtNanos);
        }

        static CachedLookup failure(LookupException e, long expiresAtNanos) {
            return new CachedLookup(null, e, null, expiresAtNanos);
        }

        static CachedLookup failure(PeppolSecurityException e, long expiresAtNanos) {
            return new CachedLookup(null, null, e, expiresAtNanos);
        }

        boolean isExpired(long nowNanos) {
            return nowNanos - expiresAtNanos >= 0;
        }

        ServiceMetadata get() throws LookupException, PeppolSecurityException {
            if (lookupException != null) {
                throw lookupException instanceof NotFoundException
                        ? new NotFoundException(lookupException.getMessage(), lookupException)
                        : new LookupException(lookupException.getMessage(), lookupException);
            }
            if (securityException != null) {
                throw new PeppolSecurityException(securityException.getMessage(), securityException);
            }
            return serviceMetadata;
        }
    }
}
