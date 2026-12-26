// Builds the map that ships inside the app. Run it only when World.kt gets a new airport or country:
//   mkdir -p /tmp/world-map && cd /tmp/world-map
//   npm install topojson-client@3 world-atlas@2 && pip download --no-deps airportsdata && unzip airportsdata-*.whl
//   NODE_PATH=node_modules node <repo>/scripts/world-map/build.js airportsdata/airports.csv
// Writes core/ui/src/main/res/raw/world_{fine,coarse}.bin and AirportPoints.kt.
// Shapes: Natural Earth (public domain) through world-atlas. Airports: airportsdata (MIT).
const fs = require('fs'), path = require('path');
const topo = require('topojson-client');
const repo = path.resolve(__dirname, '../..');
const model = path.join(repo, 'core/model/src/main/kotlin/com/github/ljarka/radarek/core/model');
const raw = path.join(repo, 'core/ui/src/main/res/raw');

// --- What the app knows: countries and airports of World.kt and WorldFar.kt
const world = ['World.kt', 'WorldFar.kt'].map(f => fs.readFileSync(path.join(model, f), 'utf8')).join('\n');
const airports = {};
for (const [, name, list] of world.matchAll(/country\(\s*"([^"]+)",\s*((?:"[^"]*"[\s+]*)+),?\s*\)/g)) {
  const text = [...list.matchAll(/"([^"]*)"/g)].map(m => m[1]).join('');
  airports[name] = text.split(',').map(a => a.slice(0, 3));
}

const POLISH = {
  Poland: 'Polska', Germany: 'Niemcy', Czechia: 'Czechy', Slovakia: 'Słowacja', Hungary: 'Węgry', Austria: 'Austria',
  Switzerland: 'Szwajcaria', Slovenia: 'Słowenia', France: 'Francja', Belgium: 'Belgia', Netherlands: 'Holandia',
  Luxembourg: 'Luksemburg', 'United Kingdom': 'Wielka Brytania', Ireland: 'Irlandia', Iceland: 'Islandia',
  Norway: 'Norwegia', Sweden: 'Szwecja', Denmark: 'Dania', Finland: 'Finlandia', 'Åland': 'Finlandia',
  'Faeroe Is.': 'Wyspy Owcze', Lithuania: 'Litwa', Latvia: 'Łotwa', Estonia: 'Estonia', Spain: 'Hiszpania',
  Portugal: 'Portugalia', Italy: 'Włochy', 'San Marino': 'Włochy', Vatican: 'Włochy', Malta: 'Malta',
  Greece: 'Grecja', Cyprus: 'Cypr', 'N. Cyprus': 'Cypr', Croatia: 'Chorwacja',
  'Bosnia and Herz.': 'Bośnia i Hercegowina', Serbia: 'Serbia', Montenegro: 'Czarnogóra', Albania: 'Albania',
  Kosovo: 'Kosowo', Macedonia: 'Macedonia Północna', Bulgaria: 'Bułgaria', Romania: 'Rumunia', Moldova: 'Mołdawia',
  Turkey: 'Turcja', Georgia: 'Gruzja', Armenia: 'Armenia', Azerbaijan: 'Azerbejdżan', Israel: 'Izrael',
  Jordan: 'Jordania', 'United Arab Emirates': 'Zjednoczone Emiraty Arabskie', 'Saudi Arabia': 'Arabia Saudyjska',
  Qatar: 'Katar', Oman: 'Oman', Thailand: 'Tajlandia', India: 'Indie', Japan: 'Japonia',
  'South Korea': 'Korea Południowa', Uzbekistan: 'Uzbekistan', Kazakhstan: 'Kazachstan', Maldives: 'Malediwy',
  'Sri Lanka': 'Sri Lanka', Morocco: 'Maroko', Tunisia: 'Tunezja', Egypt: 'Egipt',
  'Cabo Verde': 'Wyspy Zielonego Przylądka', Tanzania: 'Zanzibar i Tanzania', Kenya: 'Kenia', Mauritius: 'Mauritius',
  'United States of America': 'Stany Zjednoczone', Canada: 'Kanada', Mexico: 'Meksyk',
  'Dominican Rep.': 'Dominikana', Cuba: 'Kuba',
  Lebanon: 'Liban', Bahrain: 'Bahrajn', Kuwait: 'Kuwejt', Kyrgyzstan: 'Kirgistan', Tajikistan: 'Tadżykistan',
  Turkmenistan: 'Turkmenistan', Mongolia: 'Mongolia', China: 'Chiny', 'Hong Kong': 'Hongkong', Macao: 'Makau',
  Taiwan: 'Tajwan', Pakistan: 'Pakistan', Nepal: 'Nepal', Bhutan: 'Bhutan', Bangladesh: 'Bangladesz',
  Vietnam: 'Wietnam', Cambodia: 'Kambodża', Laos: 'Laos', Myanmar: 'Mjanma', Malaysia: 'Malezja',
  Singapore: 'Singapur', Indonesia: 'Indonezja', Brunei: 'Brunei', Philippines: 'Filipiny',
  'Timor-Leste': 'Timor Wschodni', Algeria: 'Algieria', Senegal: 'Senegal', Gambia: 'Gambia',
  'Guinea-Bissau': 'Gwinea Bissau', Guinea: 'Gwinea', 'Sierra Leone': 'Sierra Leone', Liberia: 'Liberia',
  "Côte d'Ivoire": 'Wybrzeże Kości Słoniowej', Ghana: 'Ghana', Togo: 'Togo', Benin: 'Benin', Nigeria: 'Nigeria',
  Mauritania: 'Mauretania', Chad: 'Czad', Cameroon: 'Kamerun', 'Eq. Guinea': 'Gwinea Równikowa', Gabon: 'Gabon',
  Congo: 'Kongo', 'Dem. Rep. Congo': 'Demokratyczna Republika Konga',
  'São Tomé and Principe': 'Wyspy Świętego Tomasza i Książęca', Angola: 'Angola', Ethiopia: 'Etiopia',
  Djibouti: 'Dżibuti', Eritrea: 'Erytrea', Uganda: 'Uganda', Rwanda: 'Rwanda', Burundi: 'Burundi', Zambia: 'Zambia',
  Zimbabwe: 'Zimbabwe', Malawi: 'Malawi', Mozambique: 'Mozambik', Botswana: 'Botswana', Namibia: 'Namibia',
  'South Africa': 'Republika Południowej Afryki', eSwatini: 'Eswatini', Lesotho: 'Lesotho', Madagascar: 'Madagaskar',
  Seychelles: 'Seszele', Comoros: 'Komory', Greenland: 'Grenlandia', Guatemala: 'Gwatemala', Belize: 'Belize',
  'El Salvador': 'Salwador', Honduras: 'Honduras', Nicaragua: 'Nikaragua', 'Costa Rica': 'Kostaryka',
  Panama: 'Panama', 'Puerto Rico': 'Portoryko', Jamaica: 'Jamajka', Bahamas: 'Bahamy', Bermuda: 'Bermudy',
  'Cayman Is.': 'Kajmany', 'Turks and Caicos Is.': 'Turks i Caicos', 'U.S. Virgin Is.': 'Wyspy Dziewicze',
  'Sint Maarten': 'Sint Maarten', 'Antigua and Barb.': 'Antigua i Barbuda',
  'St. Kitts and Nevis': 'Saint Kitts i Nevis', Dominica: 'Dominika', 'Saint Lucia': 'Saint Lucia',
  'St. Vin. and Gren.': 'Saint Vincent i Grenadyny', Barbados: 'Barbados', Grenada: 'Grenada',
  'Trinidad and Tobago': 'Trynidad i Tobago', Aruba: 'Aruba', 'Curaçao': 'Curaçao', Colombia: 'Kolumbia',
  Venezuela: 'Wenezuela', Guyana: 'Gujana', Suriname: 'Surinam', Ecuador: 'Ekwador', Peru: 'Peru', Bolivia: 'Boliwia',
  Brazil: 'Brazylia', Paraguay: 'Paragwaj', Uruguay: 'Urugwaj', Argentina: 'Argentyna', Chile: 'Chile',
  Russia: 'Rosja', Belarus: 'Białoruś', Ukraine: 'Ukraina', Syria: 'Syria', Yemen: 'Jemen', Iran: 'Iran', Iraq: 'Irak',
  Afghanistan: 'Afganistan', 'North Korea': 'Korea Północna', Libya: 'Libia', Sudan: 'Sudan',
  'S. Sudan': 'Sudan Południowy', Somalia: 'Somalia', 'Central African Rep.': 'Republika Środkowoafrykańska',
  Mali: 'Mali', Niger: 'Niger', 'Burkina Faso': 'Burkina Faso', Haiti: 'Haiti',
  Australia: 'Australia', 'New Zealand': 'Nowa Zelandia', 'Papua New Guinea': 'Papua-Nowa Gwinea', Fiji: 'Fidżi',
  Vanuatu: 'Vanuatu', 'New Caledonia': 'Nowa Kaledonia', 'Solomon Is.': 'Wyspy Salomona', Samoa: 'Samoa',
  Tonga: 'Tonga', 'Cook Is.': 'Wyspy Cooka', 'Fr. Polynesia': 'Polinezja Francuska', Palau: 'Palau', Guam: 'Guam',
  Kiribati: 'Kiribati', Micronesia: 'Mikronezja', 'Marshall Is.': 'Wyspy Marshalla',
};
/** Natural Earth draws them as parts of France and the Netherlands. */
const OVERSEAS = ['Gwadelupa', 'Martynika', 'Gujana Francuska', 'Reunion', 'Bonaire'];
const missing = Object.keys(airports).filter(n => ![...Object.values(POLISH), ...OVERSEAS].includes(n));
if (missing.length) throw new Error(`No shape for: ${missing}`);

/** Islands chosen on their own (Regions.zones) and far-away lands that are not a trip to the country itself. */
function zoneOf(country, [lon, lat]) {
  if (country === 'Hiszpania') return lat < 30 ? 'Wyspy Kanaryjskie' : lon > 1.1 && lat < 40.3 ? 'Baleary' : country;
  if (country === 'Portugalia') return lon < -20 ? 'Azory' : lon < -12 ? 'Madera i Porto Santo' : country;
  if (country === 'Włochy') {
    if (lat < 38.9 && lon > 11.5 && lon < 15.7) return 'Sycylia';
    return lat < 41.4 && lon < 9.9 ? 'Sardynia' : country;
  }
  if (country === 'Stany Zjednoczone') return lat < 30 && lon < -140 ? 'Hawaje' : country;
  if (country === 'Francja') {
    if (lon < -58) return lat > 15.5 ? 'Gwadelupa' : 'Martynika';
    if (lon < -45) return 'Gujana Francuska';
    return lat < -18 ? 'Reunion' : lat < 40 ? '' : country;
  }
  if (country === 'Holandia') return lon < -65 ? 'Bonaire' : lon < -10 ? '' : country;
  return country;
}

function simplify(points, tolerance) {
  const keep = new Uint8Array(points.length);
  keep[0] = keep[points.length - 1] = 1;
  const closed = points[0].join() === points[points.length - 1].join();
  const stack = [];
  if (closed && points.length > 3) {
    // A closed line has no direction to measure from: split it at its farthest point.
    let far = 0, best = -1;
    points.forEach((p, i) => { const d = Math.hypot(p[0] - points[0][0], p[1] - points[0][1]); if (d > best) { best = d; far = i; } });
    keep[far] = 1;
    stack.push([0, far], [far, points.length - 1]);
  } else stack.push([0, points.length - 1]);
  while (stack.length) {
    const [a, b] = stack.pop(), [ax, ay] = points[a], dx = points[b][0] - ax, dy = points[b][1] - ay;
    const length = Math.hypot(dx, dy) || 1;
    let best = tolerance, at = -1;
    for (let i = a + 1; i < b; i++) {
      const d = Math.abs(dy * (points[i][0] - ax) - dx * (points[i][1] - ay)) / length;
      if (d > best) { best = d; at = i; }
    }
    if (at > 0) { keep[at] = 1; stack.push([a, at], [at, b]); }
  }
  const kept = points.filter((_, i) => keep[i]);
  return closed && kept.length < 4 ? points : kept;
}

/** Land across the 180th meridian goes on past it, instead of jumping to the other end of the map. */
function unrolled(ring) {
  let turn = 0;
  return ring.map(([lon, lat], i) => {
    const step = i ? lon - ring[i - 1][0] : 0;
    if (step > 180) turn -= 360; else if (step < -180) turn += 360;
    return [lon + turn, lat];
  });
}

const area = ring => Math.abs(ring.reduce((sum, [x, y], i) => {
  const [u, v] = ring[(i + 1) % ring.length];
  return sum + x * v - u * y;
}, 0) / 2);
const inside = ([x, y], ring) => ring.reduce((is, [ax, ay], i) => {
  const [bx, by] = ring[(i + ring.length - 1) % ring.length];
  return (ay > y) !== (by > y) && x < ((bx - ax) * (y - ay)) / (by - ay) + ax ? !is : is;
}, false);
const edgeDistance = ([x, y], ring) => Math.min(...ring.map(([ax, ay], i) => {
  const [bx, by] = ring[(i + 1) % ring.length], dx = bx - ax, dy = by - ay;
  const t = Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy || 1)));
  return Math.hypot(x - ax - t * dx, y - ay - t * dy);
}));

/** The point farthest from the border: a name put there stays inside. */
function middle(ring) {
  const xs = ring.map(p => p[0]), ys = ring.map(p => p[1]);
  const x0 = Math.min(...xs), x1 = Math.max(...xs), y0 = Math.min(...ys), y1 = Math.max(...ys);
  let best = [(x0 + x1) / 2, (y0 + y1) / 2], far = -1;
  for (let i = 1; i < 40; i++) for (let j = 1; j < 40; j++) {
    const p = [x0 + ((x1 - x0) * i) / 40, y0 + ((y1 - y0) * j) / 40];
    if (!inside(p, ring)) continue;
    const d = edgeDistance(p, ring);
    if (d > far) { far = d; best = p; }
  }
  return best;
}

function shapes(detail, tolerance, smallest) {
  const atlas = JSON.parse(fs.readFileSync(require.resolve(`world-atlas/countries-${detail}.json`)));
  const { scale, translate } = atlas.transform;
  atlas.arcs = atlas.arcs.map(arc => {
    let x = 0, y = 0;
    const points = arc.map(([dx, dy]) => [(x += dx) * scale[0] + translate[0], (y += dy) * scale[1] + translate[1]]);
    return simplify(points, tolerance);
  });
  delete atlas.transform;
  const all = atlas.objects.countries.geometries;
  // Natural Earth draws Crimea with Russia; it belongs to Ukraine.
  const russia = all.find(g => g.properties.name === 'Russia'), ukraine = all.find(g => g.properties.name === 'Ukraine');
  const crimea = russia.arcs.findIndex(arcs => inside([34.2, 45.3], topo.feature(atlas, { type: 'Polygon', arcs }).geometry.coordinates[0]));
  if (crimea >= 0) {
    const [arcs] = russia.arcs.splice(crimea, 1);
    const joined = topo.mergeArcs(atlas, [ukraine, { type: 'Polygon', arcs }]);
    ukraine.type = joined.type; ukraine.arcs = joined.arcs;
  }
  return all.flatMap(g => {
    const { name } = g.properties;
    if (name === 'Antarctica') return [];
    const { type, coordinates } = topo.feature(atlas, g).geometry;
    const country = POLISH[name] || '';
    return (type === 'Polygon' ? [coordinates] : coordinates)
      .map(rings => rings.map(r => unrolled(r).slice(0, -1)).filter(r => r.length >= 3))
      .filter(rings => rings.length && area(rings[0]) > (country ? 0 : smallest))
      .map(rings => ({ zone: country && zoneOf(country, rings[0][0]), rings }));
  });
}

/** zones: name, middle, size; then polygons: zone index (or -1), rings of (longitude, latitude) * 100. */
function write(file, list) {
  const names = [...new Set(list.map(s => s.zone).filter(Boolean))];
  const out = [];
  const short = n => { const b = Buffer.alloc(2); b.writeInt16BE(n); out.push(b); };
  const text = s => { const b = Buffer.from(s, 'utf8'); short(b.length); out.push(b); };
  const point = ([lon, lat]) => { short(Math.round(lon * 100)); short(Math.round(lat * 100)); };
  short(names.length);
  for (const name of names) {
    const own = list.filter(s => s.zone === name).map(s => s.rings[0]);
    const largest = own.reduce((a, b) => (area(b) > area(a) ? b : a));
    text(name);
    point(middle(largest));
    short(Math.max(1, Math.round(Math.min(32000, own.reduce((sum, r) => sum + area(r), 0) * 10))));
  }
  short(list.length);
  for (const { zone, rings } of list) {
    short(names.indexOf(zone));
    short(rings.length);
    for (const ring of rings) { short(ring.length); ring.forEach(point); }
  }
  fs.mkdirSync(raw, { recursive: true });
  fs.writeFileSync(path.join(raw, file), Buffer.concat(out));
  console.log(file, Buffer.concat(out).length, 'bytes', list.flatMap(s => s.rings.flat()).length, 'points', names.length, 'zones');
}

const fine = shapes('50m', 0.02, 0.02);
write('world_fine.bin', fine);
write('world_coarse.bin', shapes('110m', 0.1, 0.5));

// --- Where the airports are, checked against the shape of their country
const rows = {};
for (const line of fs.readFileSync(process.argv[2], 'utf8').split('\n').slice(1)) {
  const cells = [...line.matchAll(/"([^"]*)"|([^,]+)/g)].map(m => m[1] ?? m[2]);
  if (cells[1]) rows[cells[1]] = [Number(cells[8]), Number(cells[7])];
}
const lines = [];
for (const [country, codes] of Object.entries(airports)) {
  const own = fine.filter(s => s.zone && (s.zone === country || zoneOf(country, s.rings[0][0]) === s.zone));
  for (const code of codes) {
    const at = rows[code];
    if (!at) { console.error('NO POINT', code, country); continue; }
    const away = Math.min(...own.map(s => (inside(at, s.rings[0]) ? 0 : edgeDistance(at, s.rings[0]))));
    if (away > 0.3) console.error('FAR FROM ITS COUNTRY', code, country, at, away.toFixed(2));
    lines.push(`${code} ${at[1].toFixed(2)} ${at[0].toFixed(2)}`);
  }
}
const table = [];
for (let i = 0; i < lines.length; i += 5) table.push(`            "${lines.slice(i, i + 5).join(',')}`);
fs.writeFileSync(path.join(model, 'AirportPoints.kt'), `package com.github.ljarka.radarek.core.model

/** A place on the globe, in degrees. */
data class GeoPoint(val lat: Double, val lon: Double)

/** Where every airport of [World] is. Written by scripts/world-map/build.js, not by hand. */
internal object AirportPoints {
    val all: Map<String, GeoPoint> =
        (
${table.join('," +\n')}"
            ).split(',').associate { row ->
            val (code, lat, lon) = row.split(' ')
            code to GeoPoint(lat.toDouble(), lon.toDouble())
        }
}
`);
console.log(lines.length, 'airports');
