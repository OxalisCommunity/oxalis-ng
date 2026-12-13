package network.oxalis.ng.commons.mode;

import network.oxalis.ng.api.settings.DefaultValue;
import network.oxalis.ng.api.settings.Path;
import network.oxalis.ng.api.settings.Title;

/**
 * Timeouts (milliseconds) of the HTTP requests made to fetch OCSP responses and CRLs while validating certificates.
 * They apply to each phase of a request (connect, read) and not to the request as a whole, and a validation may try
 * OCSP and then CRL, so one validation can take longer than a single timeout.
 */
@Title("Certificate")
public enum CertificateConf {

    @Path("oxalis.certificate.timeout.connect")
    @DefaultValue("10000")
    TIMEOUT_CONNECT,

    @Path("oxalis.certificate.timeout.read")
    @DefaultValue("10000")
    TIMEOUT_READ,

    /**
     * Maximum time to wait for a connection from the pool, same semantic as {@code oxalis.http.timeout.socket}.
     */
    @Path("oxalis.certificate.timeout.socket")
    @DefaultValue("10000")
    TIMEOUT_SOCKET,

}
