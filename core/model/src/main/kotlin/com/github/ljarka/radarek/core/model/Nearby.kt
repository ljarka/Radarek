package com.github.ljarka.radarek.core.model

/** Airports a bus or a train apart, so that a trip may start at one and end at another. The server has a twin. */
object Nearby {
    private val clusters = listOf(
        "BCN GRO REU",
        "BGY MXP LIN",
        "FCO CIA",
        "VCE TSF VRN",
        "PSA FLR BLQ",
        "CTA PMO TPS",
        "BRI BDS",
        "CAG OLB AHO",
        "SUF REG",
        "LTN STN LHR LGW",
        "MAN LPL LBA",
        "EDI GLA",
        "CDG BVA ORY",
        "NCE MRS",
        "BRU CRL",
        "AMS EIN RTM",
        "ARN NYO VST",
        "OSL TRF",
        "CPH MMX",
        "VIE BTS",
        "MUC FMM NUE",
        "FRA HHN",
        "CGN DUS NRN DTM",
        "ALC VLC RMU",
        "AGP GRX",
        "SVQ XRY",
        "BIO SDR VIT",
        "TFS TFN",
        "OPO SCQ",
        "LCA PFO",
        "CHQ HER",
        "KLX ATH",
        "VAR BOJ",
        "SPU ZAD",
        "DBV TIV TGD",
        "IST SAW",
        "DXB DWC AUH",
        "AGA ESU RAK",
        "TUN NBE MIR",
        "KUT BUS TBS",
        "WAW WMI RDO LCJ",
        "KRK KTW",
    ).map { it.split(' ') }

    /** Other airports near [airport], the most convenient first. */
    fun of(airport: String): List<String> =
        clusters.filter { airport in it }.flatten().distinct().filter { it != airport }
}
