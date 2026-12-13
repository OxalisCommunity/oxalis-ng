package network.oxalis.ng.commons.lookup;

import network.oxalis.ng.api.settings.DefaultValue;
import network.oxalis.ng.api.settings.Path;
import network.oxalis.ng.api.settings.Title;

/**
 * Time to live (seconds) of the SMP service metadata cached by the shared {@code LookupClient}. 0 disables caching
 * for the given outcome.
 */
@Title("Lookup")
public enum LookupConf {

    /**
     * Participant registered for the document type.
     */
    @Path("oxalis.lookup.cache.time_to_live")
    @DefaultValue("300")
    CACHE_TIME_TO_LIVE,

    /**
     * Participant not registered in SML, or not registered for the document type in SMP.
     */
    @Path("oxalis.lookup.cache.not_registered.time_to_live")
    @DefaultValue("60")
    CACHE_NOT_REGISTERED_TIME_TO_LIVE,

    /**
     * Transient failure (SML/SMP unreachable, unexpected SMP response, untrusted SMP certificate...).
     */
    @Path("oxalis.lookup.cache.failure.time_to_live")
    @DefaultValue("10")
    CACHE_FAILURE_TIME_TO_LIVE,

    /**
     * Maximum number of participant and document type combinations kept in the cache, whatever their outcome.
     */
    @Path("oxalis.lookup.cache.maximum_size")
    @DefaultValue("1000")
    CACHE_MAXIMUM_SIZE,

}
