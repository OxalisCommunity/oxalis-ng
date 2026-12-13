package network.oxalis.ng.commons.lookup;

import com.google.common.base.Ticker;
import network.oxalis.vefa.peppol.common.code.Service;
import network.oxalis.vefa.peppol.common.lang.EndpointNotFoundException;
import network.oxalis.vefa.peppol.common.model.DocumentTypeIdentifier;
import network.oxalis.vefa.peppol.common.model.Endpoint;
import network.oxalis.vefa.peppol.common.model.ParticipantIdentifier;
import network.oxalis.vefa.peppol.common.model.ProcessIdentifier;
import network.oxalis.vefa.peppol.common.model.ProcessMetadata;
import network.oxalis.vefa.peppol.common.model.ServiceInformation;
import network.oxalis.vefa.peppol.common.model.ServiceMetadata;
import network.oxalis.vefa.peppol.common.model.Signed;
import network.oxalis.vefa.peppol.common.model.TransportProfile;
import network.oxalis.vefa.peppol.common.model.Unsigned;
import network.oxalis.vefa.peppol.lookup.LookupClient;
import network.oxalis.vefa.peppol.lookup.LookupClientBuilder;
import network.oxalis.vefa.peppol.lookup.api.FetcherResponse;
import network.oxalis.vefa.peppol.lookup.api.LookupException;
import network.oxalis.vefa.peppol.lookup.api.MetadataFetcher;
import network.oxalis.vefa.peppol.lookup.api.MetadataLocator;
import network.oxalis.vefa.peppol.lookup.api.MetadataProvider;
import network.oxalis.vefa.peppol.lookup.api.MetadataReader;
import network.oxalis.vefa.peppol.lookup.api.NotFoundException;
import network.oxalis.vefa.peppol.mode.Mode;
import network.oxalis.vefa.peppol.security.api.CertificateValidator;
import network.oxalis.vefa.peppol.security.lang.PeppolSecurityException;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.io.FileNotFoundException;
import java.net.URI;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotSame;
import static org.testng.Assert.assertSame;
import static org.testng.Assert.assertTrue;
import static org.testng.Assert.expectThrows;

public class CachingLookupClientTest {

    private static final Duration REGISTERED = Duration.ofSeconds(300);

    private static final Duration NOT_REGISTERED = Duration.ofSeconds(60);

    private static final Duration FAILURE = Duration.ofSeconds(10);

    private static final ParticipantIdentifier PARTICIPANT = ParticipantIdentifier.of("0002:123456789");

    private static final DocumentTypeIdentifier DOCUMENT_TYPE = DocumentTypeIdentifier.of("urn:test:invoice");

    private static final DocumentTypeIdentifier OTHER_DOCUMENT_TYPE = DocumentTypeIdentifier.of("urn:test:order");

    private static final ProcessIdentifier PROCESS = ProcessIdentifier.of("urn:test:process");

    private static final URI SMP_LOCATION = URI.create("http://smp.example.com/");

    private MetadataLocator locator;

    private MetadataProvider provider;

    private MetadataFetcher fetcher;

    private MetadataReader reader;

    private CertificateValidator certificateValidator;

    private FakeTicker ticker;

    private Endpoint endpoint;

    private ServiceMetadata serviceMetadata;

    @BeforeMethod
    public void setUp() throws Exception {
        locator = mock(MetadataLocator.class);
        provider = mock(MetadataProvider.class);
        fetcher = mock(MetadataFetcher.class);
        reader = mock(MetadataReader.class);
        certificateValidator = mock(CertificateValidator.class);
        ticker = new FakeTicker();

        endpoint = Endpoint.of(TransportProfile.PEPPOL_AS4_2_0, URI.create("https://ap.example.com/as4"),
                mock(X509Certificate.class));
        serviceMetadata = ServiceMetadata.of(ServiceInformation.of(PARTICIPANT, DOCUMENT_TYPE,
                List.of(ProcessMetadata.of(PROCESS, endpoint))));

        when(locator.lookup(any(ParticipantIdentifier.class))).thenReturn(SMP_LOCATION);
        when(provider.resolveServiceMetadata(any(), any(), any())).thenReturn(List.of(SMP_LOCATION));
        when(fetcher.fetch(anyList())).thenReturn(mock(FetcherResponse.class));
        when(reader.parseServiceMetadata(any())).thenReturn(Unsigned.of(serviceMetadata));
    }

    @Test
    public void cachesRegisteredParticipant() throws Exception {
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE);

        assertSame(client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE), serviceMetadata);
        ticker.advance(REGISTERED.minusSeconds(1));
        assertSame(client.getServiceMetadata(ParticipantIdentifier.of("0002:123456789"), DOCUMENT_TYPE),
                serviceMetadata);

        verify(locator, times(1)).lookup(any(ParticipantIdentifier.class));
    }

    @Test
    public void reloadsRegisteredParticipantAfterTimeToLive() throws Exception {
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE);

        client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE);
        ticker.advance(REGISTERED);
        client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE);

        verify(locator, times(2)).lookup(any(ParticipantIdentifier.class));
    }

    @Test
    public void cachesPerDocumentType() throws Exception {
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE);

        client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE);
        client.getServiceMetadata(PARTICIPANT, OTHER_DOCUMENT_TYPE);
        client.getServiceMetadata(PARTICIPANT, OTHER_DOCUMENT_TYPE);

        verify(locator, times(2)).lookup(any(ParticipantIdentifier.class));
    }

    @Test
    public void getEndpointUsesCachedServiceMetadataAndStillValidatesEndpoint() throws Exception {
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE);

        assertSame(client.getEndpoint(PARTICIPANT, DOCUMENT_TYPE, PROCESS, TransportProfile.PEPPOL_AS4_2_0), endpoint);
        assertSame(client.getEndpoint(PARTICIPANT, DOCUMENT_TYPE, PROCESS, TransportProfile.PEPPOL_AS4_2_0), endpoint);

        verify(locator, times(1)).lookup(any(ParticipantIdentifier.class));
        verify(certificateValidator, times(2)).validate(Service.AP, endpoint.getCertificate());
    }

    @Test
    public void getEndpointReportsUnsupportedProcessFromCache() throws Exception {
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE);
        ProcessIdentifier otherProcess = ProcessIdentifier.of("urn:test:other-process");

        expectThrows(EndpointNotFoundException.class, () -> client.getEndpoint(PARTICIPANT, DOCUMENT_TYPE,
                otherProcess, TransportProfile.PEPPOL_AS4_2_0));
        expectThrows(EndpointNotFoundException.class, () -> client.getEndpoint(PARTICIPANT, DOCUMENT_TYPE,
                otherProcess, TransportProfile.PEPPOL_AS4_2_0));

        verify(locator, times(1)).lookup(any(ParticipantIdentifier.class));
    }

    @Test
    public void cachesParticipantNotRegisteredInSmlForNotRegisteredTimeToLive() throws Exception {
        NotFoundException notFound = new NotFoundException("not registered in SML");
        when(locator.lookup(any(ParticipantIdentifier.class))).thenThrow(notFound);
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE);

        LookupException first = expectThrows(NotFoundException.class,
                () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
        ticker.advance(NOT_REGISTERED.minusSeconds(1));
        LookupException second = expectThrows(NotFoundException.class,
                () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));

        assertNotSame(first, second);
        assertSame(first.getCause(), notFound);
        assertSame(second.getCause(), notFound);
        assertEquals(second.getMessage(), notFound.getMessage());
        verify(locator, times(1)).lookup(any(ParticipantIdentifier.class));

        ticker.advance(Duration.ofSeconds(1));
        expectThrows(LookupException.class, () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
        verify(locator, times(2)).lookup(any(ParticipantIdentifier.class));
    }

    @Test
    public void cachesDocumentTypeNotRegisteredInSmpForNotRegisteredTimeToLive() throws Exception {
        when(fetcher.fetch(anyList())).thenThrow(new FileNotFoundException("HTTP 404"));
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE);

        LookupException e = expectThrows(LookupException.class,
                () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
        assertTrue(e.getCause().getCause() instanceof FileNotFoundException);
        ticker.advance(FAILURE);
        expectThrows(LookupException.class, () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
        verify(fetcher, times(1)).fetch(anyList());

        ticker.advance(NOT_REGISTERED);
        expectThrows(LookupException.class, () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
        verify(fetcher, times(2)).fetch(anyList());
    }

    @Test
    public void cachesTransientFailureForFailureTimeToLive() throws Exception {
        when(locator.lookup(any(ParticipantIdentifier.class)))
                .thenThrow(new LookupException("SML unreachable"))
                .thenReturn(SMP_LOCATION);
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE);

        expectThrows(LookupException.class, () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
        ticker.advance(FAILURE.minusSeconds(1));
        expectThrows(LookupException.class, () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
        verify(locator, times(1)).lookup(any(ParticipantIdentifier.class));

        ticker.advance(Duration.ofSeconds(1));
        assertSame(client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE), serviceMetadata);
        verify(locator, times(2)).lookup(any(ParticipantIdentifier.class));
    }

    @Test
    public void cachesUntrustedSmpForFailureTimeToLive() throws Exception {
        X509Certificate smpCertificate = mock(X509Certificate.class);
        PeppolSecurityException untrusted = new PeppolSecurityException("untrusted SMP certificate");
        when(reader.parseServiceMetadata(any())).thenReturn(Signed.of(serviceMetadata, smpCertificate));
        doThrow(untrusted).when(certificateValidator).validate(eq(Service.SMP), eq(smpCertificate));
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE);

        PeppolSecurityException first = expectThrows(PeppolSecurityException.class,
                () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
        PeppolSecurityException second = expectThrows(PeppolSecurityException.class,
                () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
        assertNotSame(first, second);
        assertSame(first.getCause(), untrusted);
        assertSame(second.getCause(), untrusted);
        verify(locator, times(1)).lookup(any(ParticipantIdentifier.class));

        ticker.advance(FAILURE);
        expectThrows(PeppolSecurityException.class, () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
        verify(locator, times(2)).lookup(any(ParticipantIdentifier.class));
    }

    @Test
    public void zeroTimeToLiveDisablesCachingOfThatOutcome() throws Exception {
        when(locator.lookup(any(ParticipantIdentifier.class)))
                .thenThrow(new LookupException("SML unreachable"))
                .thenThrow(new LookupException("SML unreachable"))
                .thenReturn(SMP_LOCATION);
        LookupClient client = client(REGISTERED, NOT_REGISTERED, Duration.ZERO);

        expectThrows(LookupException.class, () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
        expectThrows(LookupException.class, () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
        client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE);
        client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE);

        verify(locator, times(3)).lookup(any(ParticipantIdentifier.class));
    }

    @Test
    public void zeroTimeToLiveEverywhereDisablesCaching() throws Exception {
        LookupClient client = client(Duration.ZERO, Duration.ZERO, Duration.ZERO);

        client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE);
        client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE);

        verify(locator, times(2)).lookup(any(ParticipantIdentifier.class));
    }

    @Test
    public void runtimeExceptionsAreNotCached() throws Exception {
        when(locator.lookup(any(ParticipantIdentifier.class)))
                .thenThrow(new IllegalStateException("boom"))
                .thenReturn(SMP_LOCATION);
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE);

        IllegalStateException e = expectThrows(IllegalStateException.class,
                () -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
        assertEquals(e.getMessage(), "boom");
        assertSame(client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE), serviceMetadata);
    }

    @Test
    public void classifiesNotRegisteredLookupFailures() {
        assertTrue(CachingLookupClient.isNotRegistered(new NotFoundException("not in SML")));
        assertTrue(CachingLookupClient.isNotRegistered(
                new LookupException("not in SMP", new FileNotFoundException("404"))));
        assertTrue(!CachingLookupClient.isNotRegistered(new LookupException("SMP unreachable")));
    }

    @Test
    public void concurrentLookupsOfSameKeyShareOneSmpRequest() throws Exception {
        int threads = 16;
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger smpRequests = new AtomicInteger();
        when(locator.lookup(any(ParticipantIdentifier.class))).thenAnswer(invocation -> {
            smpRequests.incrementAndGet();
            loading.countDown();

            assertTrue(release.await(10, TimeUnit.SECONDS));
            return SMP_LOCATION;
        });
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE);

        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            List<Future<ServiceMetadata>> results = new ArrayList<>();
            results.add(executor.submit(() -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE)));
            assertTrue(loading.await(10, TimeUnit.SECONDS));
            for (int i = 1; i < threads; i++) {
                results.add(executor.submit(() -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE)));
            }
            release.countDown();

            for (Future<ServiceMetadata> result : results) {
                assertSame(result.get(10, TimeUnit.SECONDS), serviceMetadata);
            }
        } finally {
            release.countDown();
            executor.shutdownNow();
        }

        assertEquals(smpRequests.get(), 1);
    }

    @Test
    public void concurrentLookupsOfSameFailingKeyShareOneSmpRequest() throws Exception {
        int threads = 16;
        CountDownLatch loading = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger smpRequests = new AtomicInteger();
        when(locator.lookup(any(ParticipantIdentifier.class))).thenAnswer(invocation -> {
            smpRequests.incrementAndGet();
            loading.countDown();
            assertTrue(release.await(10, TimeUnit.SECONDS));
            throw new LookupException("SML unreachable");
        });
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE);

        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Object>> results = new ArrayList<>();
            results.add(executor.submit(() -> lookupOutcome(client)));
            assertTrue(loading.await(10, TimeUnit.SECONDS));
            for (int i = 1; i < threads; i++) {
                results.add(executor.submit(() -> lookupOutcome(client)));
            }
            release.countDown();

            List<Object> failures = new ArrayList<>();
            for (Future<Object> result : results) {
                failures.add(result.get(10, TimeUnit.SECONDS));
            }
            assertEquals(failures.stream().distinct().count(), (long) threads, "each caller gets its own exception");
        } finally {
            release.countDown();
            executor.shutdownNow();
        }

        assertEquals(smpRequests.get(), 1);
    }

    @Test
    public void concurrentLookupsOfDifferentKeysDoNotBlockEachOther() throws Exception {
        CountDownLatch bothLoading = new CountDownLatch(2);
        when(locator.lookup(any(ParticipantIdentifier.class))).thenAnswer(invocation -> {
            bothLoading.countDown();

            assertTrue(bothLoading.await(10, TimeUnit.SECONDS));
            return SMP_LOCATION;
        });
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<ServiceMetadata> invoice = executor.submit(() -> client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE));
            Future<ServiceMetadata> order =
                    executor.submit(() -> client.getServiceMetadata(PARTICIPANT, OTHER_DOCUMENT_TYPE));

            assertSame(invoice.get(10, TimeUnit.SECONDS), serviceMetadata);
            assertSame(order.get(10, TimeUnit.SECONDS), serviceMetadata);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void maximumSizeLimitsNumberOfCachedLookups() throws Exception {
        LookupClient client = client(REGISTERED, NOT_REGISTERED, FAILURE, 2);

        for (int i = 0; i < 10; i++) {
            client.getServiceMetadata(ParticipantIdentifier.of("0002:" + i), DOCUMENT_TYPE);
        }
        verify(locator, times(10)).lookup(any(ParticipantIdentifier.class));

        client.getServiceMetadata(ParticipantIdentifier.of("0002:0"), DOCUMENT_TYPE);
        verify(locator, times(11)).lookup(any(ParticipantIdentifier.class));
    }

    @Test
    public void negativeMaximumSizeIsRejected() {
        expectThrows(IllegalArgumentException.class, () -> client(REGISTERED, NOT_REGISTERED, FAILURE, -1));
    }

    private Object lookupOutcome(LookupClient client) {
        try {
            client.getServiceMetadata(PARTICIPANT, DOCUMENT_TYPE);
            return "no failure";
        } catch (LookupException | PeppolSecurityException e) {
            return e;
        }
    }

    private LookupClient client(Duration registered, Duration notRegistered, Duration failure) {
        return client(registered, notRegistered, failure, 1000);
    }

    private LookupClient client(Duration registered, Duration notRegistered, Duration failure, long maximumSize) {
        LookupClientBuilder builder = LookupClientBuilder.newInstance(Mode.of(Mode.TEST))
                .locator(locator)
                .provider(provider)
                .fetcher(fetcher)
                .reader(reader)
                .certificateValidator(certificateValidator);
        return new CachingLookupClient(builder, new LookupCacheTimeToLive(registered, notRegistered, failure),
                maximumSize, ticker);
    }

    private static final class FakeTicker extends Ticker {

        private final AtomicLong nanos = new AtomicLong();

        @Override
        public long read() {
            return nanos.get();
        }

        void advance(Duration duration) {
            nanos.addAndGet(duration.toNanos());
        }
    }
}
