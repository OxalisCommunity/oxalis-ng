package network.oxalis.ng.commons.lookup;

import com.google.common.base.Ticker;
import com.google.inject.Provides;
import com.google.inject.Singleton;
import network.oxalis.ng.api.settings.Settings;
import network.oxalis.ng.commons.guice.OxalisModule;
import network.oxalis.ng.commons.mode.OxalisCertificateValidator;
import network.oxalis.vefa.peppol.common.lang.PeppolLoadingException;
import network.oxalis.vefa.peppol.lookup.LookupClient;
import network.oxalis.vefa.peppol.lookup.LookupClientBuilder;
import network.oxalis.vefa.peppol.lookup.api.MetadataFetcher;
import network.oxalis.vefa.peppol.lookup.api.MetadataLocator;
import network.oxalis.vefa.peppol.lookup.api.MetadataProvider;
import network.oxalis.vefa.peppol.lookup.api.MetadataReader;
import network.oxalis.vefa.peppol.mode.Mode;
import network.oxalis.vefa.peppol.security.api.CertificateValidator;

/**
 * Provides a single {@link LookupClient} shared by inbound and outbound processing, so that SMP lookups reuse the
 * Oxalis HTTP client and the cached {@link OxalisCertificateValidator}, and SMP service metadata is cached as
 * configured by {@link LookupConf}.
 */
public class LookupClientModule extends OxalisModule {

    @Override
    protected void configure() {
        bindSettings(LookupConf.class);

        bind(MetadataFetcher.class)
                .to(OxalisApacheFetcher.class);
    }

    @Provides
    @Singleton
    protected LookupClient providesLookupClient(Mode mode, OxalisCertificateValidator certificateValidator,
                                                MetadataFetcher fetcher, Settings<LookupConf> settings)
            throws PeppolLoadingException {
        LookupClientBuilder builder = newBuilder(mode, fetcher, certificateValidator);

        return new CachingLookupClient(builder, LookupCacheTimeToLive.of(settings),
                settings.getInt(LookupConf.CACHE_MAXIMUM_SIZE), Ticker.systemTicker());
    }

    /**
     * Resolves the same components as {@link LookupClientBuilder#build()}, which only does so when instantiating a
     * plain {@link LookupClient}.
     */
    static LookupClientBuilder newBuilder(Mode mode, MetadataFetcher fetcher,
                                          CertificateValidator certificateValidator)
            throws PeppolLoadingException {
        return LookupClientBuilder.newInstance(mode)
                .locator(mode.initiate("lookup.locator.class", MetadataLocator.class))
                .provider(mode.initiate("lookup.provider.class", MetadataProvider.class))
                .reader(mode.initiate("lookup.reader.class", MetadataReader.class))
                .fetcher(fetcher)
                .certificateValidator(certificateValidator);
    }
}
