package com.github.ljarka.radarek.core.model

/** Airports from the largest, by passengers a year (Wikidata). Written by scripts/world-map/airport-sizes.py. */
object AirportSizes {
    private val places: Map<String, Int> =
        (
            "DXB HND ORD IST LHR DEL ICN LAX CDG AMS MAD BKK JFK FRA BCN MIA FCO EWR SAW YYZ MUC LGW NRT AYT " +
                "JED DOH DUB PMI CUN ZRH VIE CPH ORY MXP LIS CAI RUH AGP BER MAN STN AUH ATH OSL WAW TLV ALC BRU " +
                "ARN GVA PRG BUD HKT OTP BGY HEL DUS LPA HAM ESB LTN NAP OPO ADB CTA NCE VCE VLC ALA HRG EDI BLQ " +
                "LIN KRK TFS LYS CMB CGN SVQ BHX PUJ NBO MRS IBZ STR SSH ACE BEG NQZ CRL HER SOF BRI BRS AMM KEF " +
                "CMN GDN TIA PMO BIO BSL TLS FUE EIN BGO GLA MCT TUN LCA PSA SKG RHO MLA NTE HAV BOD DLM TFN TBS " +
                "RIX HAJ KTW CAG LUX TRN WRO RAK BFS GYD BVA NUE GOT TAS POZ NCL PRN BJV CIA VNO MAH MRU TRD CFU " +
                "BLL EVN CLJ SVG FLR LPL CHQ LBA SCQ FNC FMM EMA PFO BDS OLB WMI ZAG RMO VRN SPU SKP RMF KGS TLL " +
                "JTR TSF SUF DTM IAS ORK TOS FAO GRO DBV RTM OVD DJE ABZ ZTH VAR HHN PDL KUT BOJ FKB SZG AGA LIL " +
                "MPL TRF JMK AJA TGD TRS AHO MIR GOA LEJ BRE BIA MBA TSR NBE TNG AAL SNN BTS SJJ SID FEZ SPC MMX " +
                "BUS KUN SDR ZAD DWC NRN LJU ZNZ BIQ SXB AES XRY LLA REU GRX FSC TPS INN RBA PSR CWL OUD TIV RMU " +
                "DRS NDR GRZ KSC EFL LEI PVK SCV RVN BOH RZE NOC SBZ ZAZ HAU BVC AOI TER CRA NYO PEG JSI SKD TZL " +
                "BRQ SMI BCM BZG MJT FAE SZZ AAR PGF PUY INI LCJ KLX BNX OSR VIT DEB CCF AOK PLQ MST KVA OHD PDV " +
                "BZR RMI REG GNB LNZ PXO KLU TMP RJK LWN TKU LUZ PMF KIR RDO PED ESU VST SZY TAT VOL OMO CDT AQJ " +
                "MLE VRA"
            ).split(' ').withIndex().associate { (place, code) -> code to place }

    val known: Set<String> get() = places.keys

    fun largestFirst(airports: Collection<String>): List<String> = airports.sortedBy { places[it] ?: Int.MAX_VALUE }
}
