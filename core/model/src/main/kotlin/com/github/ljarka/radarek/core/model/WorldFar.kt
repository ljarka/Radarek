package com.github.ljarka.radarek.core.model

// Places outside Europe, a part of [World]. Countries without ordinary flights, because of a war or its risk, are left out.

internal val ASIA = World.Continent(
    "Azja",
    country(
        "Turcja",
        "IST Stambuł,SAW Stambuł Sabiha,AYT Antalya,ADB Izmir,DLM Dalaman,BJV Bodrum,ESB Ankara," +
            "ASR Kayseri (Kapadocja),TZX Trabzon",
    ),
    country("Gruzja", "KUT Kutaisi,TBS Tbilisi,BUS Batumi"),
    country("Armenia", "EVN Erywań,LWN Giumri"),
    country("Azerbejdżan", "GYD Baku"),
    country("Izrael", "TLV Tel Awiw,ETM Ejlat Ramon"),
    country("Jordania", "AMM Amman,AQJ Akaba"),
    country("Liban", "BEY Bejrut"),
    country(
        "Zjednoczone Emiraty Arabskie",
        "DXB Dubaj,DWC Dubaj Al Maktoum,AUH Abu Zabi,SHJ Szardża,RKT Ras al-Chajma",
    ),
    country("Arabia Saudyjska", "RUH Rijad,JED Dżudda,DMM Dammam,MED Medyna"),
    country("Katar", "DOH Doha"),
    country("Bahrajn", "BAH Manama"),
    country("Kuwejt", "KWI Kuwejt"),
    country("Oman", "MCT Maskat,SLL Salala"),
    country("Uzbekistan", "TAS Taszkent,SKD Samarkanda,BHK Buchara,UGC Urgencz (Chiwa)"),
    country("Kazachstan", "ALA Ałmaty,NQZ Astana"),
    country("Kirgistan", "BSZ Biszkek,OSS Osz"),
    country("Tadżykistan", "DYU Duszanbe"),
    country("Turkmenistan", "ASB Aszchabad"),
    country("Mongolia", "UBN Ułan Bator"),
    country(
        "Chiny",
        "PEK Pekin,PKX Pekin Daxing,PVG Szanghaj Pudong,SHA Szanghaj Hongqiao,CAN Kanton,SZX Shenzhen," +
            "CTU Chengdu,TFU Chengdu Tianfu,CKG Chongqing,XIY Xi'an,KMG Kunming,HGH Hangzhou,XMN Xiamen," +
            "SYX Sanya",
    ),
    country("Hongkong", "HKG Hongkong"),
    country("Makau", "MFM Makau"),
    country("Tajwan", "TPE Tajpej,KHH Kaohsiung"),
    country("Japonia", "NRT Tokio Narita,HND Tokio Haneda,KIX Osaka,NGO Nagoja,FUK Fukuoka,CTS Sapporo,OKA Okinawa"),
    country("Korea Południowa", "ICN Seul,GMP Seul Gimpo,PUS Pusan,CJU Czedżu"),
    country(
        "Indie",
        "DEL Delhi,BOM Bombaj,BLR Bengaluru,MAA Ćennaj,CCU Kalkuta,HYD Hajdarabad,COK Koczin," +
            "TRV Thiruvananthapuram,GOI Goa Dabolim,GOX Goa Mopa,JAI Dżajpur,ATQ Amritsar",
    ),
    country("Pakistan", "ISB Islamabad,LHE Lahore,KHI Karaczi"),
    country("Nepal", "KTM Katmandu"),
    country("Bhutan", "PBH Paro"),
    country("Bangladesz", "DAC Dhaka"),
    country("Sri Lanka", "CMB Kolombo"),
    country("Malediwy", "MLE Malediwy"),
    country("Tajlandia", "BKK Bangkok,DMK Bangkok Don Mueang,HKT Phuket,CNX Chiang Mai,KBV Krabi,USM Koh Samui"),
    country("Wietnam", "SGN Ho Chi Minh,HAN Hanoi,DAD Da Nang,PQC Phu Quoc,CXR Nha Trang"),
    country("Kambodża", "KTI Phnom Penh,SAI Siem Reap (Angkor)"),
    country("Laos", "VTE Wientian,LPQ Luang Prabang"),
    country("Mjanma", "RGN Rangun"),
    country("Malezja", "KUL Kuala Lumpur,PEN Penang,LGK Langkawi,BKI Kota Kinabalu,KCH Kuching"),
    country("Singapur", "SIN Singapur"),
    country(
        "Indonezja",
        "CGK Dżakarta,DPS Bali,YIA Yogyakarta,SUB Surabaja,LOP Lombok,LBJ Komodo (Labuan Bajo),KNO Medan",
    ),
    country("Brunei", "BWN Bandar Seri Begawan"),
    country("Filipiny", "MNL Manila,CEB Cebu,CRK Clark,PPS Palawan,KLO Boracay (Kalibo)"),
    country("Timor Wschodni", "DIL Dili"),
)

internal val AFRICA = World.Continent(
    "Afryka",
    country(
        "Maroko",
        "RAK Marrakesz,AGA Agadir,FEZ Fez,CMN Casablanca,TNG Tanger,RBA Rabat,NDR Nador,OUD Wadżda," +
            "ESU As-Suwajra",
    ),
    country("Algieria", "ALG Algier,ORN Oran,CZL Konstantyna"),
    country("Tunezja", "TUN Tunis,MIR Monastyr,NBE Enfidha,DJE Dżerba"),
    country("Egipt", "CAI Kair,HRG Hurghada,SSH Szarm el-Szejk,RMF Marsa Alam,LXR Luksor,ASW Asuan"),
    country("Wyspy Zielonego Przylądka", "SID Sal,BVC Boa Vista,RAI Praia,VXE São Vicente"),
    country("Senegal", "DSS Dakar"),
    country("Gambia", "BJL Bandżul"),
    country("Gwinea Bissau", "OXB Bissau"),
    country("Gwinea", "CKY Konakry"),
    country("Sierra Leone", "FNA Freetown"),
    country("Liberia", "ROB Monrovia"),
    country("Wybrzeże Kości Słoniowej", "ABJ Abidżan"),
    country("Ghana", "ACC Akra"),
    country("Togo", "LFW Lomé"),
    country("Benin", "COO Kotonu"),
    country("Nigeria", "LOS Lagos,ABV Abudża"),
    country("Mauretania", "NKC Nawakszut"),
    country("Czad", "NDJ Ndżamena"),
    country("Kamerun", "DLA Duala,NSI Jaunde"),
    country("Gwinea Równikowa", "SSG Malabo"),
    country("Gabon", "LBV Libreville"),
    country("Kongo", "BZV Brazzaville"),
    country("Demokratyczna Republika Konga", "FIH Kinszasa"),
    country("Wyspy Świętego Tomasza i Książęca", "TMS São Tomé"),
    country("Angola", "LAD Luanda"),
    country("Etiopia", "ADD Addis Abeba"),
    country("Dżibuti", "JIB Dżibuti"),
    country("Erytrea", "ASM Asmara"),
    country("Kenia", "MBA Mombasa,NBO Nairobi"),
    country("Zanzibar i Tanzania", "ZNZ Zanzibar,DAR Dar es Salaam,JRO Kilimandżaro"),
    country("Uganda", "EBB Entebbe"),
    country("Rwanda", "KGL Kigali"),
    country("Burundi", "BJM Bużumbura"),
    country("Zambia", "LUN Lusaka,LVI Livingstone (Wodospady Wiktorii)"),
    country("Zimbabwe", "HRE Harare,VFA Wodospady Wiktorii"),
    country("Malawi", "LLW Lilongwe"),
    country("Mozambik", "MPM Maputo"),
    country("Botswana", "GBE Gaborone,MUB Maun"),
    country("Namibia", "WDH Windhuk,WVB Walvis Bay"),
    country("Republika Południowej Afryki", "JNB Johannesburg,CPT Kapsztad,DUR Durban,MQP Park Krugera (Mbombela)"),
    country("Eswatini", "SHO Manzini"),
    country("Lesotho", "MSU Maseru"),
    country("Madagaskar", "TNR Antananarywa,NOS Nosy Be"),
    country("Mauritius", "MRU Mauritius"),
    country("Reunion", "RUN Reunion"),
    country("Seszele", "SEZ Mahé"),
    country("Komory", "HAH Moroni"),
)

internal val NORTH_AMERICA = World.Continent(
    "Ameryka Północna",
    country(
        "Stany Zjednoczone",
        "JFK Nowy Jork JFK,EWR Nowy Jork Newark,LGA Nowy Jork LaGuardia,BOS Boston,PHL Filadelfia," +
            "IAD Waszyngton Dulles,BWI Baltimore,CLT Charlotte,ATL Atlanta,MCO Orlando,TPA Tampa,MIA Miami," +
            "FLL Fort Lauderdale,MSY Nowy Orlean,BNA Nashville,DTW Detroit,ORD Chicago,MSP Minneapolis," +
            "DFW Dallas,IAH Houston,AUS Austin,DEN Denver,SLC Salt Lake City,PHX Phoenix,LAS Las Vegas," +
            "LAX Los Angeles,SAN San Diego,SFO San Francisco,PDX Portland,SEA Seattle,ANC Anchorage," +
            "HNL Honolulu,OGG Maui",
    ),
    country(
        "Kanada",
        "YYZ Toronto,YUL Montreal,YOW Ottawa,YQB Quebec,YHZ Halifax,YWG Winnipeg,YYC Calgary," +
            "YEG Edmonton,YVR Vancouver",
    ),
    country("Grenlandia", "GOH Nuuk,JAV Ilulissat,SFJ Kangerlussuaq"),
    country(
        "Meksyk",
        "CUN Cancún,MEX Meksyk (miasto),GDL Guadalajara,MTY Monterrey,PVR Puerto Vallarta,SJD Los Cabos," +
            "TQO Tulum,CZM Cozumel,MID Mérida,OAX Oaxaca",
    ),
    country("Gwatemala", "GUA Gwatemala"),
    country("Belize", "BZE Belize"),
    country("Salwador", "SAL San Salvador"),
    country("Honduras", "SAP San Pedro Sula,RTB Roatán,XPL Tegucigalpa"),
    country("Nikaragua", "MGA Managua"),
    country("Kostaryka", "SJO San José,LIR Liberia (Guanacaste)"),
    country("Panama", "PTY Panama"),
    country("Kuba", "HAV Hawana,VRA Varadero"),
    country("Dominikana", "PUJ Punta Cana,SDQ Santo Domingo,POP Puerto Plata"),
    country("Portoryko", "SJU San Juan"),
    country("Jamajka", "MBJ Montego Bay,KIN Kingston"),
    country("Bahamy", "NAS Nassau"),
    country("Bermudy", "BDA Bermudy"),
    country("Kajmany", "GCM Grand Cayman"),
    country("Turks i Caicos", "PLS Providenciales"),
    country("Wyspy Dziewicze", "STT Saint Thomas"),
    country("Sint Maarten", "SXM Sint Maarten"),
    country("Antigua i Barbuda", "ANU Antigua"),
    country("Saint Kitts i Nevis", "SKB Saint Kitts"),
    country("Gwadelupa", "PTP Gwadelupa"),
    country("Dominika", "DOM Dominika"),
    country("Martynika", "FDF Martynika"),
    country("Saint Lucia", "UVF Saint Lucia"),
    country("Saint Vincent i Grenadyny", "SVD Saint Vincent"),
    country("Barbados", "BGI Barbados"),
    country("Grenada", "GND Grenada"),
    country("Trynidad i Tobago", "POS Port-of-Spain,TAB Tobago"),
    country("Aruba", "AUA Aruba"),
    country("Curaçao", "CUR Curaçao"),
    country("Bonaire", "BON Bonaire"),
)

internal val SOUTH_AMERICA = World.Continent(
    "Ameryka Południowa",
    country("Kolumbia", "BOG Bogota,MDE Medellín,CTG Cartagena,CLO Cali,SMR Santa Marta,ADZ San Andrés"),
    country("Wenezuela", "CCS Caracas,PMV Margarita"),
    country("Gujana", "GEO Georgetown"),
    country("Surinam", "PBM Paramaribo"),
    country("Gujana Francuska", "CAY Kajenna"),
    country("Ekwador", "UIO Quito,GYE Guayaquil,GPS Galapagos"),
    country("Peru", "LIM Lima,CUZ Cuzco (Machu Picchu),AQP Arequipa"),
    country("Boliwia", "VVI Santa Cruz,LPB La Paz,UYU Uyuni"),
    country(
        "Brazylia",
        "GRU São Paulo Guarulhos,VCP São Paulo Campinas,GIG Rio de Janeiro,BSB Brasília," +
            "CNF Belo Horizonte,SSA Salvador,REC Recife,FOR Fortaleza,NAT Natal,MCZ Maceió,BEL Belém," +
            "MAO Manaus,CWB Kurytyba,FLN Florianópolis,POA Porto Alegre,IGU Foz do Iguaçu",
    ),
    country("Paragwaj", "ASU Asunción"),
    country("Urugwaj", "MVD Montevideo"),
    country(
        "Argentyna",
        "EZE Buenos Aires Ezeiza,AEP Buenos Aires Aeroparque,COR Córdoba,MDZ Mendoza,IGR Puerto Iguazú," +
            "SLA Salta,BRC Bariloche,FTE El Calafate,USH Ushuaia",
    ),
    country("Chile", "SCL Santiago,CJC Calama (Atakama),PMC Puerto Montt,PUQ Punta Arenas,IPC Wyspa Wielkanocna"),
)

internal val OCEANIA = World.Continent(
    "Australia i Oceania",
    country(
        "Australia",
        "SYD Sydney,MEL Melbourne,BNE Brisbane,PER Perth,ADL Adelajda,OOL Gold Coast,CNS Cairns," +
            "DRW Darwin,HBA Hobart,CBR Canberra,ASP Alice Springs,AYQ Uluru",
    ),
    country("Nowa Zelandia", "AKL Auckland,WLG Wellington,CHC Christchurch,ZQN Queenstown"),
    country("Papua-Nowa Gwinea", "POM Port Moresby"),
    country("Fidżi", "NAN Nadi,SUV Suva"),
    country("Vanuatu", "VLI Port Vila"),
    country("Nowa Kaledonia", "NOU Numea"),
    country("Wyspy Salomona", "HIR Honiara"),
    country("Samoa", "APW Apia"),
    country("Tonga", "TBU Nuku'alofa"),
    country("Wyspy Cooka", "RAR Rarotonga"),
    country("Polinezja Francuska", "PPT Tahiti,BOB Bora-Bora"),
    country("Palau", "ROR Palau"),
    country("Guam", "GUM Guam"),
    country("Kiribati", "TRW Tarawa"),
    country("Mikronezja", "PNI Pohnpei"),
    country("Wyspy Marshalla", "MAJ Majuro"),
)
