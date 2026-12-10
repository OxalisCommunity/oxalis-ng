/*
 * Copyright 2010-2018 Norwegian Agency for Public Management and eGovernment (Difi)
 *
 * Licensed under the EUPL, Version 1.1 or – as soon they
 * will be approved by the European Commission - subsequent
 * versions of the EUPL (the "Licence");
 *
 * You may not use this work except in compliance with the Licence.
 *
 * You may obtain a copy of the Licence at:
 *
 * https://joinup.ec.europa.eu/community/eupl/og_page/eupl
 *
 * Unless required by applicable law or agreed to in
 * writing, software distributed under the Licence is
 * distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either
 * express or implied.
 * See the Licence for the specific language governing
 * permissions and limitations under the Licence.
 */

package network.oxalis.ng.commons.mode;

import com.google.inject.Inject;
import network.oxalis.ng.api.settings.Settings;
import network.oxalis.ng.commons.guice.GuiceModuleLoader;
import network.oxalis.vefa.peppol.common.code.Service;
import network.oxalis.vefa.peppol.security.api.CertificateValidator;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.core5.util.Timeout;
import org.testng.Assert;
import org.testng.annotations.Guice;
import org.testng.annotations.Test;

import jakarta.inject.Named;
import java.security.cert.X509Certificate;
import java.util.Map;

@Guice(modules = {GuiceModuleLoader.class})
public class ModeModuleTest {

    @Inject
    private CertificateValidator certificateValidator;

    @Inject
    private X509Certificate certificate;

    @Inject
    @Named("certificate")
    private RequestConfig certificateRequestConfig;

    @Test
    public void simple() throws Exception {
        certificateValidator.validate(Service.AP, certificate);
    }

    @Test
    public void certificateRequestConfigDefaultsToTenSeconds() {
        Timeout tenSeconds = Timeout.ofMilliseconds(10_000);

        Assert.assertEquals(certificateRequestConfig.getConnectTimeout(), tenSeconds);
        Assert.assertEquals(certificateRequestConfig.getResponseTimeout(), tenSeconds);
        Assert.assertEquals(certificateRequestConfig.getConnectionRequestTimeout(), tenSeconds);
    }

    @Test
    public void certificateRequestConfigUsesConfiguredTimeouts() {
        Settings<CertificateConf> settings = new MapSettings(Map.of(
                CertificateConf.TIMEOUT_CONNECT, 1_000,
                CertificateConf.TIMEOUT_READ, 2_000,
                CertificateConf.TIMEOUT_SOCKET, 3_000));

        RequestConfig requestConfig = new ModeModule().getRequestConfig(settings);

        Assert.assertEquals(requestConfig.getConnectTimeout(), Timeout.ofMilliseconds(1_000));
        Assert.assertEquals(requestConfig.getResponseTimeout(), Timeout.ofMilliseconds(2_000));
        Assert.assertEquals(requestConfig.getConnectionRequestTimeout(), Timeout.ofMilliseconds(3_000));
    }

    private static final class MapSettings implements Settings<CertificateConf> {

        private final Map<CertificateConf, Integer> values;

        private MapSettings(Map<CertificateConf, Integer> values) {
            this.values = values;
        }

        @Override
        public String getString(CertificateConf key) {
            return String.valueOf(values.get(key));
        }

        @Override
        public int getInt(CertificateConf key) {
            return values.get(key);
        }
    }
}
