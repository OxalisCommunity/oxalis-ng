package network.oxalis.ng.as4.inbound;

import network.oxalis.ng.as4.lang.OxalisAs4Exception;
import org.oasis_open.docs.ebxml_msg.ebms.v3_0.ns.core._200704.PartInfo;
import org.oasis_open.docs.ebxml_msg.ebms.v3_0.ns.core._200704.PartProperties;
import org.oasis_open.docs.ebxml_msg.ebms.v3_0.ns.core._200704.PayloadInfo;
import org.oasis_open.docs.ebxml_msg.ebms.v3_0.ns.core._200704.Property;
import network.oxalis.ng.as4.util.AS4ErrorCode;
import org.testng.annotations.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.zip.ZipException;

import static org.testng.Assert.*;

public class As4InboundHandlerTest {

    @Test()
    public void testValidateMessageId_withValidHref() throws Exception{

        Property property = new Property();
        property.setName("MimeType");
        property.setValue("Dummy");

        PartProperties partProperties = new PartProperties();
        partProperties.getProperty().add(property);

        PartInfo partInfo = new PartInfo();
        partInfo.setHref("cid:attachedPayload");
        partInfo.setPartProperties(partProperties);

        PayloadInfo payloadInfo = new PayloadInfo();
        payloadInfo.getPartInfo().add(partInfo);

        As4InboundHandler.validatePayloads(payloadInfo);
    }

    @Test( expectedExceptions = {OxalisAs4Exception.class} )
    public void testValidateMessageId_withInvalidHref() throws Exception{
        PartInfo partInfo = new PartInfo();
        partInfo.setHref("http://difi.no");

        PayloadInfo payloadInfo = new PayloadInfo();
        payloadInfo.getPartInfo().add(partInfo);

        As4InboundHandler.validatePayloads(payloadInfo);

        fail();
    }

    private static void launder(Exception e) throws Throwable {
        As4InboundHandler handler = new As4InboundHandler(null, null, null, null, null, null, null, null, null, null, null);
        Method method = As4InboundHandler.class.getDeclaredMethod("launderZipException", String.class, Exception.class);
        method.setAccessible(true);
        try {
            method.invoke(handler, "cid:payload", e);
        } catch (InvocationTargetException ex) {
            throw ex.getCause();
        }
    }

    @Test
    public void launderZipExceptionFindsZipExceptionNestedDeeply() throws Throwable {
        ZipException zip = new ZipException("Not in GZIP format");
        Exception nested = new Exception("outer", new RuntimeException("middle", new RuntimeException("inner", zip)));

        try {
            launder(nested);
            fail("Expected OxalisAs4Exception");
        } catch (OxalisAs4Exception ex) {
            assertEquals(ex.getErrorCode(), AS4ErrorCode.EBMS_0303);
            assertSame(ex.getCause(), zip);
        }
    }

    @Test
    public void launderZipExceptionIgnoresNonZipCauseChain() throws Throwable {
        // Must not throw: caller then throws its own generic error.
        launder(new Exception("outer", new RuntimeException("inner")));
    }
}
