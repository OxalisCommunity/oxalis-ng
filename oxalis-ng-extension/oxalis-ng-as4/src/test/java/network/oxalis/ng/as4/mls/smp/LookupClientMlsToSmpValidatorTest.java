package network.oxalis.ng.as4.mls.smp;

import network.oxalis.vefa.peppol.common.lang.EndpointNotFoundException;
import network.oxalis.vefa.peppol.common.model.Endpoint;
import network.oxalis.vefa.peppol.common.model.MlsToIdentifier;
import network.oxalis.vefa.peppol.common.model.ParticipantIdentifier;
import network.oxalis.vefa.peppol.common.model.ProcessIdentifier;
import network.oxalis.vefa.peppol.common.model.Scheme;
import network.oxalis.vefa.peppol.common.model.TransportProfile;
import network.oxalis.vefa.peppol.lookup.LookupClient;
import network.oxalis.vefa.peppol.lookup.api.LookupException;
import network.oxalis.vefa.peppol.security.lang.PeppolSecurityException;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

public class LookupClientMlsToSmpValidatorTest {

    private static final MlsToIdentifier MLS_TO = MlsToIdentifier.of("0242:987654");

    private LookupClient lookupClient;

    private LookupClientMlsToSmpValidator validator;

    @BeforeMethod
    public void setUp() {
        lookupClient = mock(LookupClient.class);
        validator = new LookupClientMlsToSmpValidator(lookupClient);
    }

    @Test
    public void returnsTrueWhenEndpointFound() throws Exception {
        when(lookupClient.getEndpoint(any(), any(), any(), any())).thenReturn(mock(Endpoint.class));

        assertTrue(validator.isRegisteredForMls(MLS_TO));
    }

    @Test
    public void returnsFalseWhenParticipantNotRegisteredForMls() throws Exception {
        when(lookupClient.getEndpoint(any(), any(), any(), any()))
                .thenThrow(new EndpointNotFoundException("not registered for MLS document type"));

        assertFalse(validator.isRegisteredForMls(MLS_TO));
    }

    @Test
    public void returnsFalseWhenSmpLookupFails() throws Exception {
        when(lookupClient.getEndpoint(any(), any(), any(), any()))
                .thenThrow(new LookupException("SML/SMP unreachable"));

        assertFalse(validator.isRegisteredForMls(MLS_TO));
    }

    @Test
    public void returnsFalseWhenSmpResponseIsUntrusted() throws Exception {
        when(lookupClient.getEndpoint(any(), any(), any(), any()))
                .thenThrow(new PeppolSecurityException("untrusted certificate"));

        assertFalse(validator.isRegisteredForMls(MLS_TO));
    }

    @Test
    public void looksUpMlsDocumentTypeForMlsToParticipant() throws Exception {
        when(lookupClient.getEndpoint(any(), any(), any(), any())).thenReturn(mock(Endpoint.class));

        validator.isRegisteredForMls(MLS_TO);

        verify(lookupClient).getEndpoint(
                eq(ParticipantIdentifier.of("0242:987654")),
                argThat(documentType -> documentType.getIdentifier().endsWith("urn:peppol:edec:mls:1.0::2.1")),
                eq(ProcessIdentifier.of("urn:peppol:edec:mls", Scheme.of("cenbii-procid-ubl"))),
                eq(TransportProfile.PEPPOL_AS4_2_0));
    }

    @Test
    public void delegatesEveryCallToSharedLookupClient() throws Exception {
        when(lookupClient.getEndpoint(any(), any(), any(), any()))
                .thenThrow(new LookupException("SML/SMP unreachable"))
                .thenReturn(mock(Endpoint.class));

        assertFalse(validator.isRegisteredForMls(MLS_TO));
        assertTrue(validator.isRegisteredForMls(MLS_TO));

        verify(lookupClient, times(2)).getEndpoint(any(), any(), any(), any());
    }
}
