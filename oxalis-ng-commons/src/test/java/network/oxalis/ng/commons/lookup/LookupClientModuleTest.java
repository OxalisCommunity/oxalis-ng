package network.oxalis.ng.commons.lookup;

import com.google.inject.Inject;
import com.google.inject.Provider;
import network.oxalis.ng.commons.guice.GuiceModuleLoader;
import network.oxalis.vefa.peppol.lookup.LookupClient;
import network.oxalis.vefa.peppol.lookup.api.MetadataFetcher;
import network.oxalis.vefa.peppol.lookup.LookupClientBuilder;
import network.oxalis.vefa.peppol.mode.Mode;
import network.oxalis.vefa.peppol.security.api.CertificateValidator;
import org.testng.Assert;
import org.testng.annotations.Guice;
import org.testng.annotations.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import static org.mockito.Mockito.mock;

@Guice(modules = {GuiceModuleLoader.class})
public class LookupClientModuleTest {

    @Inject
    private Provider<LookupClient> lookupClientProvider;

    @Inject
    private MetadataFetcher metadataFetcher;

    @Test
    public void lookupClientIsSingleton() {
        Assert.assertSame(lookupClientProvider.get(), lookupClientProvider.get());
    }

    @Test
    public void lookupClientCachesServiceMetadata() {
        Assert.assertTrue(lookupClientProvider.get() instanceof CachingLookupClient);
    }

    @Test
    public void builderResolvesSameComponentsAsVefaBuild() throws Exception {
        Mode mode = Mode.of(Mode.TEST);
        MetadataFetcher fetcher = mock(MetadataFetcher.class);
        CertificateValidator validator = mock(CertificateValidator.class);

        LookupClient vefa = LookupClientBuilder.newInstance(mode).fetcher(fetcher).build();
        LookupClient oxalis = new LookupClient(LookupClientModule.newBuilder(mode, fetcher, validator)) { };

        for (Field field : LookupClient.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            field.setAccessible(true);
            Object expected = field.get(vefa);
            Object actual = field.get(oxalis);
            if (field.getType() == MetadataFetcher.class) {
                Assert.assertSame(actual, fetcher, field.getName());
            } else if (field.getType() == CertificateValidator.class) {
                Assert.assertSame(actual, validator, field.getName());
            } else {
                Assert.assertNotNull(expected, field.getName());
                Assert.assertNotNull(actual, field.getName());
                Assert.assertEquals(actual.getClass(), expected.getClass(), field.getName());
            }
        }
    }

    @Test
    public void metadataFetcherUsesOxalisHttpClient() {
        Assert.assertTrue(metadataFetcher instanceof OxalisApacheFetcher);
    }
}
