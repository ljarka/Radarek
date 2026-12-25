package com.github.ljarka.radarek.core.model

/** Airports by country, as people pick a place to go. Only places reachable from Poland or Berlin with ease. */
internal object World {
    class Continent(val name: String, vararg val countries: Country)

    class Country(val name: String, val airports: Map<String, String>)

    val continents = listOf(
        Continent(
            "Europa",
            country(
                "Polska",
                "WAW Warszawa Chopin,WMI Warszawa Modlin,RDO Radom,LUZ Lublin,LCJ Łódź,KRK Kraków," +
                    "KTW Katowice,GDN Gdańsk,WRO Wrocław,POZ Poznań,RZE Rzeszów,SZZ Szczecin,BZG Bydgoszcz," +
                    "SZY Olsztyn-Mazury",
            ),
            country(
                "Niemcy",
                "BER Berlin,MUC Monachium,FMM Memmingen,NUE Norymberga,FRA Frankfurt,HHN Frankfurt Hahn," +
                    "CGN Kolonia,DUS Düsseldorf,NRN Weeze,DTM Dortmund,HAM Hamburg,BRE Brema,HAJ Hanower," +
                    "LEJ Lipsk,DRS Drezno,STR Stuttgart,FKB Karlsruhe",
            ),
            country("Czechy", "PRG Praga,BRQ Brno,OSR Ostrawa,PED Pardubice"),
            country("Słowacja", "BTS Bratysława,KSC Koszyce,TAT Poprad"),
            country("Węgry", "BUD Budapeszt,DEB Debreczyn"),
            country("Austria", "VIE Wiedeń,SZG Salzburg,INN Innsbruck,GRZ Graz,LNZ Linz,KLU Klagenfurt"),
            country("Szwajcaria", "ZRH Zurych,BSL Bazylea,GVA Genewa"),
            country("Słowenia", "LJU Lublana"),
            country(
                "Francja",
                "BVA Paryż Beauvais,CDG Paryż de Gaulle,ORY Paryż Orly,MRS Marsylia,NCE Nicea,LYS Lyon," +
                    "GNB Grenoble,TLS Tuluza,BOD Bordeaux,NTE Nantes,LIL Lille,MPL Montpellier,BZR Béziers," +
                    "PGF Perpignan,CCF Carcassonne,BIQ Biarritz,SXB Strasburg,AJA Ajaccio,BIA Bastia,FSC Figari",
            ),
            country("Belgia", "CRL Bruksela Charleroi,BRU Bruksela"),
            country("Holandia", "AMS Amsterdam,EIN Eindhoven,RTM Rotterdam,MST Maastricht"),
            country("Luksemburg", "LUX Luksemburg"),
            country(
                "Wielka Brytania",
                "LTN Londyn Luton,STN Londyn Stansted,LHR Londyn Heathrow,LGW Londyn Gatwick,MAN Manchester," +
                    "LPL Liverpool,LBA Leeds,BHX Birmingham,EMA East Midlands,BRS Bristol,BOH Bournemouth," +
                    "NCL Newcastle,EDI Edynburg,GLA Glasgow,ABZ Aberdeen,CWL Cardiff,BFS Belfast",
            ),
            country("Irlandia", "DUB Dublin,ORK Cork,SNN Shannon,NOC Knock,KIR Kerry"),
            country("Islandia", "KEF Reykjavik"),
            country(
                "Norwegia",
                "OSL Oslo,TRF Oslo Torp,BGO Bergen,SVG Stavanger,HAU Haugesund,TRD Trondheim,AES Ålesund," +
                    "TOS Tromsø",
            ),
            country(
                "Szwecja",
                "ARN Sztokholm Arlanda,NYO Sztokholm Skavsta,VST Sztokholm Västerås,GOT Göteborg,MMX Malmö," +
                    "LLA Luleå",
            ),
            country("Dania", "CPH Kopenhaga,BLL Billund,AAR Aarhus,AAL Aalborg"),
            country("Finlandia", "HEL Helsinki,TKU Turku,TMP Tampere,RVN Rovaniemi"),
            country("Wyspy Owcze", "FAE Wyspy Owcze"),
            country("Litwa", "VNO Wilno,KUN Kowno,PLQ Połąga"),
            country("Łotwa", "RIX Ryga"),
            country("Estonia", "TLL Tallinn"),
            country(
                "Hiszpania",
                "BCN Barcelona,GRO Girona,REU Reus,MAD Madryt,VLC Walencja,CDT Castellón,ALC Alicante," +
                    "RMU Murcja,AGP Malaga,LEI Almería,GRX Granada,SVQ Sewilla,XRY Jerez,BIO Bilbao," +
                    "SDR Santander,ZAZ Saragossa,SCQ Santiago de Compostela,OVD Asturia,VIT Vitoria,PMI Palma," +
                    "IBZ Ibiza,MAH Minorka,TFS Teneryfa Południe,TFN Teneryfa Północ,LPA Gran Canaria," +
                    "ACE Lanzarote,FUE Fuerteventura,SPC La Palma",
            ),
            country(
                "Portugalia",
                "LIS Lizbona,OPO Porto,FAO Faro,FNC Madera,PXO Porto Santo,PDL Ponta Delgada,TER Terceira",
            ),
            country(
                "Włochy",
                "BGY Bergamo,MXP Mediolan Malpensa,LIN Mediolan Linate,FCO Rzym Fiumicino,CIA Rzym Ciampino," +
                    "NAP Neapol,BLQ Bolonia,PSA Piza,FLR Florencja,BRI Bari,BDS Brindisi,SUF Lamezia Terme," +
                    "REG Reggio di Calabria,VCE Wenecja,TSF Treviso,VRN Werona,TRS Triest,TRN Turyn,GOA Genua," +
                    "PMF Parma,RMI Rimini,AOI Ankona,PSR Pescara,PEG Perugia,CTA Katania,PMO Palermo," +
                    "TPS Trapani,CAG Cagliari,OLB Olbia,AHO Alghero",
            ),
            country("Malta", "MLA Malta"),
            country(
                "Grecja",
                "ATH Ateny,SKG Saloniki,KVA Kawala,PVK Preweza,KLX Kalamata,VOL Wolos,CHQ Chania," +
                    "HER Heraklion,RHO Rodos,KGS Kos,AOK Karpathos,CFU Korfu,ZTH Zakintos,EFL Kefalonia," +
                    "JTR Santoryn,JMK Mykonos,JSI Skiatos,SMI Samos,MJT Lesbos",
            ),
            country("Cypr", "LCA Larnaka,PFO Pafos"),
            country("Chorwacja", "ZAG Zagrzeb,SPU Split,DBV Dubrownik,ZAD Zadar,PUY Pula,RJK Rijeka"),
            country("Bośnia i Hercegowina", "SJJ Sarajewo,TZL Tuzla,OMO Mostar,BNX Banja Luka"),
            country("Serbia", "BEG Belgrad,INI Nisz"),
            country("Czarnogóra", "TGD Podgorica,TIV Tivat"),
            country("Albania", "TIA Tirana"),
            country("Kosowo", "PRN Prisztina"),
            country("Macedonia Północna", "SKP Skopje,OHD Ochryda"),
            country("Bułgaria", "SOF Sofia,VAR Warna,BOJ Burgas,PDV Płowdiw"),
            country(
                "Rumunia",
                "OTP Bukareszt,CLJ Kluż-Napoka,TSR Temeszwar,IAS Jassy,SBZ Sybin,CRA Krajowa,BCM Bacău," +
                    "SCV Suczawa",
            ),
            country("Mołdawia", "RMO Kiszyniów"),
        ),
        Continent(
            "Azja",
            country(
                "Turcja",
                "IST Stambuł,SAW Stambuł Sabiha,AYT Antalya,ADB Izmir,DLM Dalaman,BJV Bodrum,ESB Ankara",
            ),
            country("Gruzja", "KUT Kutaisi,TBS Tbilisi,BUS Batumi"),
            country("Armenia", "EVN Erywań,LWN Giumri"),
            country("Azerbejdżan", "GYD Baku"),
            country("Izrael", "TLV Tel Awiw"),
            country("Jordania", "AMM Amman,AQJ Akaba"),
            country("Zjednoczone Emiraty Arabskie", "DXB Dubaj,DWC Dubaj Al Maktoum,AUH Abu Zabi"),
            country("Arabia Saudyjska", "RUH Rijad,JED Dżudda"),
            country("Katar", "DOH Doha"),
            country("Oman", "MCT Maskat"),
            country("Tajlandia", "BKK Bangkok,HKT Phuket"),
            country("Indie", "DEL Delhi"),
            country("Japonia", "NRT Tokio Narita,HND Tokio Haneda"),
            country("Korea Południowa", "ICN Seul"),
            country("Uzbekistan", "TAS Taszkent,SKD Samarkanda"),
            country("Kazachstan", "ALA Ałmaty,NQZ Astana"),
            country("Malediwy", "MLE Malediwy"),
            country("Sri Lanka", "CMB Kolombo"),
        ),
        Continent(
            "Afryka",
            country(
                "Maroko",
                "RAK Marrakesz,AGA Agadir,FEZ Fez,CMN Casablanca,TNG Tanger,RBA Rabat,NDR Nador,OUD Wadżda," +
                    "ESU As-Suwajra",
            ),
            country("Tunezja", "TUN Tunis,MIR Monastyr,NBE Enfidha,DJE Dżerba"),
            country("Egipt", "CAI Kair,HRG Hurghada,SSH Szarm el-Szejk,RMF Marsa Alam"),
            country("Wyspy Zielonego Przylądka", "SID Sal,BVC Boa Vista"),
            country("Zanzibar i Tanzania", "ZNZ Zanzibar"),
            country("Kenia", "MBA Mombasa,NBO Nairobi"),
            country("Mauritius", "MRU Mauritius"),
        ),
        Continent(
            "Ameryka Północna",
            country(
                "Stany Zjednoczone",
                "JFK Nowy Jork JFK,EWR Nowy Jork Newark,ORD Chicago,MIA Miami,LAX Los Angeles",
            ),
            country("Kanada", "YYZ Toronto"),
            country("Meksyk", "CUN Cancún"),
            country("Dominikana", "PUJ Punta Cana"),
            country("Kuba", "HAV Hawana,VRA Varadero"),
        ),
    )

    /** Written as "code name, code name" to keep the table readable. */
    private fun country(name: String, airports: String) =
        Country(name, airports.split(',').associate { it.substringBefore(' ') to it.substringAfter(' ') })
}
