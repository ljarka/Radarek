"""Airports a bus or a train apart. The twin of `Nearby` in the app; a test compares them."""

CLUSTERS = [line.split() for line in """
BCN GRO REU
BGY MXP LIN
FCO CIA
VCE TSF VRN
PSA FLR BLQ
CTA PMO TPS
BRI BDS
CAG OLB AHO
SUF REG
LTN STN LHR LGW
MAN LPL LBA
EDI GLA
CDG BVA ORY
NCE MRS
BRU CRL
AMS EIN RTM
ARN NYO VST
OSL TRF
CPH MMX
VIE BTS
MUC FMM NUE
FRA HHN
CGN DUS NRN DTM
ALC VLC RMU
AGP GRX
SVQ XRY
BIO SDR VIT
TFS TFN
OPO SCQ
LCA PFO
CHQ HER
KLX ATH
VAR BOJ
SPU ZAD
DBV TIV TGD
IST SAW
DXB DWC AUH
AGA ESU RAK
TUN NBE MIR
KUT BUS TBS
WAW WMI RDO LCJ
KRK KTW
""".strip().splitlines()]


def near(airport: str) -> list[str]:
    return [other for cluster in CLUSTERS if airport in cluster for other in cluster if other != airport]
