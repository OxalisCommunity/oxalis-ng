package network.oxalis.ng.as4.util;

import lombok.experimental.UtilityClass;
import network.oxalis.ng.as4.lang.OxalisAs4Exception;

import javax.xml.datatype.DatatypeConfigurationException;
import javax.xml.datatype.DatatypeConstants;
import javax.xml.datatype.DatatypeFactory;
import javax.xml.datatype.XMLGregorianCalendar;
import java.time.Instant;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.TimeZone;

@UtilityClass
public class XMLUtil {

    /**
     * Converts to an {@link XMLGregorianCalendar} in UTC (serialized with a trailing "Z"), as required for
     * ebMS 3.0 timestamps in the Peppol network, independent of the time zone of the JVM.
     */
    public static XMLGregorianCalendar dateToXMLGeorgianCalendar(Date date) throws OxalisAs4Exception {
        try {
            GregorianCalendar gc = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
            gc.setTime(date);

            return DatatypeFactory.newInstance().newXMLGregorianCalendar(gc);
        } catch (DatatypeConfigurationException e) {
            throw new OxalisAs4Exception("Unable to convert timestamp to XML", e);
        }
    }

    /**
     * Converts a received {@link XMLGregorianCalendar} to an {@link Instant} (always UTC-based). A value without
     * time zone is interpreted as UTC, as mandated for ebMS 3.0 timestamps, instead of using the JVM default zone.
     */
    public static Instant xmlToInstant(XMLGregorianCalendar xmlDate) {
        if (xmlDate == null) {
            return null;
        }

        XMLGregorianCalendar calendar = xmlDate;
        if (calendar.getTimezone() == DatatypeConstants.FIELD_UNDEFINED) {
            calendar = (XMLGregorianCalendar) xmlDate.clone();
            calendar.setTimezone(0);
        }
        return calendar.toGregorianCalendar().toInstant();
    }
}
