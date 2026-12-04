package network.oxalis.ng.as4.util;

import org.testng.Assert;
import org.testng.annotations.Test;

import javax.xml.datatype.DatatypeFactory;
import javax.xml.datatype.XMLGregorianCalendar;
import java.time.Instant;
import java.util.Date;
import java.util.TimeZone;

public class XMLUtilTest {

    private static final Instant EXPECTED = Instant.parse("2026-12-02T05:35:33.786Z");

    @Test
    public void dateIsWrittenAsUtcRegardlessOfJvmTimeZone() throws Exception {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));

            XMLGregorianCalendar xml = XMLUtil.dateToXMLGeorgianCalendar(Date.from(EXPECTED));

            Assert.assertEquals(xml.getTimezone(), 0);
            Assert.assertEquals(xml.toXMLFormat(), "2026-12-02T05:35:33.786Z");
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void offsetTimestampIsConvertedToCorrectInstant() throws Exception {
        XMLGregorianCalendar xml = DatatypeFactory.newInstance().newXMLGregorianCalendar("2026-12-02T11:05:33.786+05:30");
        Assert.assertEquals(XMLUtil.xmlToInstant(xml), EXPECTED);
    }

    @Test
    public void utcTimestampIsConvertedToCorrectInstant() throws Exception {
        XMLGregorianCalendar xml = DatatypeFactory.newInstance().newXMLGregorianCalendar("2026-12-02T05:35:33.786Z");
        Assert.assertEquals(XMLUtil.xmlToInstant(xml), EXPECTED);
    }

    @Test
    public void timestampWithoutZoneIsInterpretedAsUtcNotJvmZone() throws Exception {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));

            XMLGregorianCalendar xml = DatatypeFactory.newInstance().newXMLGregorianCalendar("2026-12-02T05:35:33.786");
            Assert.assertEquals(XMLUtil.xmlToInstant(xml), EXPECTED);
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void nullIsHandled() {
        Assert.assertNull(XMLUtil.xmlToInstant(null));
    }
}
