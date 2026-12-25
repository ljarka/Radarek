package com.github.ljarka.radarek.core.model

/** Polish city names for the codes people meet most; any other code is shown as it is. */
object Places {
    private val cities = mapOf(
        "WAW" to "Warszawa Chopin", "WMI" to "Warszawa Modlin", "RDO" to "Radom", "LUZ" to "Lublin", "LCJ" to "Łódź",
        "KRK" to "Kraków", "KTW" to "Katowice", "GDN" to "Gdańsk", "WRO" to "Wrocław", "POZ" to "Poznań",
        "RZE" to "Rzeszów", "SZZ" to "Szczecin", "BZG" to "Bydgoszcz", "SZY" to "Olsztyn-Mazury",
        "BCN" to "Barcelona", "GRO" to "Girona", "AGP" to "Malaga", "ALC" to "Alicante", "PMI" to "Palma",
        "VLC" to "Walencja", "SVQ" to "Sewilla", "MAD" to "Madryt", "BIO" to "Bilbao", "IBZ" to "Ibiza",
        "TFS" to "Teneryfa", "LPA" to "Gran Canaria", "ACE" to "Lanzarote", "FUE" to "Fuerteventura",
        "LIS" to "Lizbona", "OPO" to "Porto", "FAO" to "Faro", "FNC" to "Madera", "MLA" to "Malta",
        "ATH" to "Ateny", "SKG" to "Saloniki", "CHQ" to "Chania", "HER" to "Heraklion", "RHO" to "Rodos",
        "CFU" to "Korfu", "LCA" to "Larnaka", "PFO" to "Pafos", "BGY" to "Bergamo", "MXP" to "Mediolan Malpensa",
        "LIN" to "Mediolan Linate", "FCO" to "Rzym Fiumicino", "CIA" to "Rzym Ciampino", "NAP" to "Neapol",
        "BLQ" to "Bolonia", "PSA" to "Piza", "BRI" to "Bari", "CTA" to "Katania", "PMO" to "Palermo",
        "VCE" to "Wenecja", "TSF" to "Treviso", "TRN" to "Turyn", "CAG" to "Cagliari", "OLB" to "Olbia",
        "LTN" to "Londyn Luton", "STN" to "Londyn Stansted", "LHR" to "Londyn Heathrow", "LGW" to "Londyn Gatwick",
        "MAN" to "Manchester", "EDI" to "Edynburg", "DUB" to "Dublin", "BVA" to "Paryż Beauvais",
        "CDG" to "Paryż de Gaulle", "ORY" to "Paryż Orly", "MRS" to "Marsylia", "NCE" to "Nicea",
        "CRL" to "Bruksela Charleroi",
        "BRU" to "Bruksela", "AMS" to "Amsterdam", "EIN" to "Eindhoven", "BER" to "Berlin", "MUC" to "Monachium",
        "FRA" to "Frankfurt", "VIE" to "Wiedeń", "ZRH" to "Zurych", "BSL" to "Bazylea", "GVA" to "Genewa",
        "PRG" to "Praga", "BUD" to "Budapeszt", "SOF" to "Sofia", "VAR" to "Warna", "BOJ" to "Burgas",
        "OTP" to "Bukareszt",
        "SPU" to "Split", "DBV" to "Dubrownik", "ZAD" to "Zadar", "TIA" to "Tirana", "TGD" to "Podgorica",
        "TIV" to "Tivat",
        "CPH" to "Kopenhaga", "ARN" to "Sztokholm Arlanda", "NYO" to "Sztokholm Skavsta", "OSL" to "Oslo",
        "BGO" to "Bergen",
        "HEL" to "Helsinki", "RIX" to "Ryga", "TLL" to "Tallinn", "VNO" to "Wilno", "KEF" to "Reykjavik",
        "IST" to "Stambuł", "AYT" to "Antalya", "TLV" to "Tel Awiw", "RAK" to "Marrakesz", "AGA" to "Agadir",
        "KUT" to "Kutaisi", "TBS" to "Tbilisi", "EVN" to "Erywań", "AUH" to "Abu Zabi", "DXB" to "Dubaj",
    )

    private val airlines = mapOf(
        "FR" to "Ryanair",
        "W6" to "Wizz Air",
        "W4" to "Wizz Air",
        "W9" to "Wizz Air",
        "LO" to "LOT",
    )

    private val sources = mapOf(
        "ryanair" to "ryanair.com",
        "wizzair" to "wizzair.com",
        "lot" to "lot.com",
        "google" to "Google Flights",
        SourceIds.MANUAL to "cena wpisana ręcznie",
        SourceIds.FAKE to "dane testowe",
    )

    private val iata = Regex("[A-Z]{3}")

    fun city(code: String): String = cities[code] ?: code

    fun airline(code: String): String = airlines[code] ?: code

    /** Where a price comes from, by [FlightOffer.sourceId]. */
    fun source(id: String): String = sources[id] ?: id

    /** The code in capitals, or null when [text] cannot be an IATA airport code. */
    fun airportCode(text: String): String? = text.trim().uppercase().takeIf(iata::matches)
}
