package recon

import (
	"fmt"
	"regexp"
	"strings"
)

// PTRHint captures geographic and infrastructure signals extracted from a reverse DNS (PTR) hostname.
type PTRHint struct {
	AirportCode string
	SiteCode    string
	CityHint    string
	Lat         float64
	Lon         float64
	HasCoords   bool
	Description string
}

type metroEntry struct {
	City string
	Lat  float64
	Lon  float64
}

// KnownIATAHubs maps 3-letter IATA / metro codes and DC site tokens to approximate coordinates.
var KnownIATAHubs = map[string]metroEntry{
	// Spain & Portugal
	"MAD": {City: "Madrid", Lat: 40.4168, Lon: -3.7038},
	"BCN": {City: "Barcelona", Lat: 41.3851, Lon: 2.1734},
	"VLC": {City: "Valencia", Lat: 39.4699, Lon: -0.3763},
	"SVQ": {City: "Sevilla", Lat: 37.3891, Lon: -5.9845},
	"BIO": {City: "Bilbao", Lat: 43.2630, Lon: -2.9350},
	"AGP": {City: "Málaga", Lat: 36.7213, Lon: -4.4214},
	"ZAZ": {City: "Zaragoza", Lat: 41.6488, Lon: -0.8891},
	"ALC": {City: "Alicante", Lat: 38.3452, Lon: -0.4810},
	"PMI": {City: "Palma de Mallorca", Lat: 39.5696, Lon: 2.6502},
	"LPA": {City: "Las Palmas", Lat: 28.1235, Lon: -15.4363},
	"TFN": {City: "Tenerife", Lat: 28.4636, Lon: -16.2518},
	"TFS": {City: "Tenerife", Lat: 28.4636, Lon: -16.2518},
	"SCQ": {City: "Santiago de Compostela", Lat: 42.8782, Lon: -8.5448},
	"OVD": {City: "Oviedo", Lat: 43.3619, Lon: -5.8494},
	"GRX": {City: "Granada", Lat: 37.1773, Lon: -3.5986},
	"LIS": {City: "Lisbon", Lat: 38.7223, Lon: -9.1393},
	"OPO": {City: "Porto", Lat: 41.1579, Lon: -8.6291},

	// Western, Central & Northern Europe
	"FRA": {City: "Frankfurt", Lat: 50.1109, Lon: 8.6821},
	"MUC": {City: "Munich", Lat: 48.1351, Lon: 11.5820},
	"BER": {City: "Berlin", Lat: 52.5200, Lon: 13.4050},
	"HAM": {City: "Hamburg", Lat: 53.5511, Lon: 9.9937},
	"DUS": {City: "Düsseldorf", Lat: 51.2277, Lon: 6.7735},
	"STR": {City: "Stuttgart", Lat: 48.7758, Lon: 9.1829},
	"AMS": {City: "Amsterdam", Lat: 52.3676, Lon: 4.9041},
	"LHR": {City: "London", Lat: 51.5074, Lon: -0.1278},
	"LON": {City: "London", Lat: 51.5074, Lon: -0.1278},
	"MAN": {City: "Manchester", Lat: 53.4808, Lon: -2.2426},
	"EDI": {City: "Edinburgh", Lat: 55.9533, Lon: -3.1883},
	"DUB": {City: "Dublin", Lat: 53.3498, Lon: -6.2603},
	"CDG": {City: "Paris", Lat: 48.8566, Lon: 2.3522},
	"PAR": {City: "Paris", Lat: 48.8566, Lon: 2.3522},
	"MRS": {City: "Marseille", Lat: 43.2965, Lon: 5.3698},
	"LYS": {City: "Lyon", Lat: 45.7640, Lon: 4.8357},
	"BRU": {City: "Brussels", Lat: 50.8503, Lon: 4.3517},
	"ZRH": {City: "Zurich", Lat: 47.3769, Lon: 8.5417},
	"GVA": {City: "Geneva", Lat: 46.2044, Lon: 6.1432},
	"VIE": {City: "Vienna", Lat: 48.2082, Lon: 16.3738},
	"MIL": {City: "Milan", Lat: 45.4642, Lon: 9.1900},
	"MXP": {City: "Milan", Lat: 45.4642, Lon: 9.1900},
	"LIN": {City: "Milan", Lat: 45.4642, Lon: 9.1900},
	"FCO": {City: "Rome", Lat: 41.9028, Lon: 12.4964},
	"ARN": {City: "Stockholm", Lat: 59.3293, Lon: 18.0686},
	"STO": {City: "Stockholm", Lat: 59.3293, Lon: 18.0686},
	"HEL": {City: "Helsinki", Lat: 60.1699, Lon: 24.9384},
	"CPH": {City: "Copenhagen", Lat: 55.6761, Lon: 12.5683},
	"OSL": {City: "Oslo", Lat: 59.9139, Lon: 10.7522},
	"WAW": {City: "Warsaw", Lat: 52.2297, Lon: 21.0122},
	"PRG": {City: "Prague", Lat: 50.0755, Lon: 14.4378},
	"BUD": {City: "Budapest", Lat: 47.4979, Lon: 19.0402},
	"OTP": {City: "Bucharest", Lat: 44.4268, Lon: 26.1025},
	"SOF": {City: "Sofia", Lat: 42.6977, Lon: 23.3219},
	"ATH": {City: "Athens", Lat: 37.9838, Lon: 23.7275},
	"ZAG": {City: "Zagreb", Lat: 45.8150, Lon: 15.9819},

	// Americas
	"IAD": {City: "Ashburn", Lat: 39.0180, Lon: -77.4590},
	"DCA": {City: "Washington", Lat: 38.9072, Lon: -77.0369},
	"JFK": {City: "New York", Lat: 40.7128, Lon: -74.0060},
	"LGA": {City: "New York", Lat: 40.7128, Lon: -74.0060},
	"EWR": {City: "Newark", Lat: 40.7357, Lon: -74.1724},
	"NYC": {City: "New York", Lat: 40.7128, Lon: -74.0060},
	"BOS": {City: "Boston", Lat: 42.3601, Lon: -71.0589},
	"ORD": {City: "Chicago", Lat: 41.8781, Lon: -87.6298},
	"DFW": {City: "Dallas", Lat: 32.7767, Lon: -96.7970},
	"ATL": {City: "Atlanta", Lat: 33.7490, Lon: -84.3880},
	"MIA": {City: "Miami", Lat: 25.7617, Lon: -80.1918},
	"SFO": {City: "San Francisco", Lat: 37.7749, Lon: -122.4194},
	"SJC": {City: "San Jose", Lat: 37.3382, Lon: -121.8863},
	"LAX": {City: "Los Angeles", Lat: 34.0522, Lon: -118.2437},
	"SEA": {City: "Seattle", Lat: 47.6062, Lon: -122.3321},
	"DEN": {City: "Denver", Lat: 39.7392, Lon: -104.9903},
	"PHX": {City: "Phoenix", Lat: 33.4484, Lon: -112.0740},
	"YYZ": {City: "Toronto", Lat: 43.6532, Lon: -79.3832},
	"YUL": {City: "Montreal", Lat: 45.5017, Lon: -73.5673},
	"BHS": {City: "Beauharnois", Lat: 45.3167, Lon: -73.8667},
	"GRU": {City: "São Paulo", Lat: -23.5505, Lon: -46.6333},
	"GIG": {City: "Rio de Janeiro", Lat: -22.9068, Lon: -43.1729},
	"EZE": {City: "Buenos Aires", Lat: -34.6037, Lon: -58.3816},
	"SCL": {City: "Santiago", Lat: -33.4489, Lon: -70.6693},
	"BOG": {City: "Bogotá", Lat: 4.7110, Lon: -74.0721},
	"MEX": {City: "Mexico City", Lat: 19.4326, Lon: -99.1332},

	// Asia-Pacific & MEA
	"NRT": {City: "Tokyo", Lat: 35.6762, Lon: 139.6503},
	"HND": {City: "Tokyo", Lat: 35.6762, Lon: 139.6503},
	"TYO": {City: "Tokyo", Lat: 35.6762, Lon: 139.6503},
	"KIX": {City: "Osaka", Lat: 34.6937, Lon: 135.5023},
	"ICN": {City: "Seoul", Lat: 37.5665, Lon: 126.9780},
	"HKG": {City: "Hong Kong", Lat: 22.3193, Lon: 114.1694},
	"TPE": {City: "Taipei", Lat: 25.0330, Lon: 121.5654},
	"SIN": {City: "Singapore", Lat: 1.3521, Lon: 103.8198},
	"SGP": {City: "Singapore", Lat: 1.3521, Lon: 103.8198},
	"SYD": {City: "Sydney", Lat: -33.8688, Lon: 151.2093},
	"MEL": {City: "Melbourne", Lat: -37.8136, Lon: 144.9631},
	"BOM": {City: "Mumbai", Lat: 19.0760, Lon: 72.8777},
	"BLR": {City: "Bengaluru", Lat: 12.9716, Lon: 77.5946},
	"DXB": {City: "Dubai", Lat: 25.2048, Lon: 55.2708},
	"JNB": {City: "Johannesburg", Lat: -26.2041, Lon: 28.0473},
	"CPT": {City: "Cape Town", Lat: -33.9249, Lon: 18.4241},
}

// KnownDatacenterSites maps provider datacenter site tokens found in PTRs to exact facility coordinates.
var knownDatacenterSites = map[string]metroEntry{
	"fsn1":         {City: "Falkenstein", Lat: 50.4789, Lon: 12.3705},
	"fsn":          {City: "Falkenstein", Lat: 50.4789, Lon: 12.3705},
	"nbg1":         {City: "Nürnberg", Lat: 49.4312, Lon: 11.0264},
	"nbg":          {City: "Nürnberg", Lat: 49.4312, Lon: 11.0264},
	"hel1":         {City: "Helsinki", Lat: 60.4072, Lon: 25.0264},
	"rbx":          {City: "Roubaix", Lat: 50.6927, Lon: 3.1778},
	"gra":          {City: "Gravelines", Lat: 50.9872, Lon: 2.1245},
	"sbg":          {City: "Strasbourg", Lat: 48.5303, Lon: 7.7942},
	"lim":          {City: "Limburg", Lat: 50.3883, Lon: 8.0636},
	"nyc1":         {City: "New York", Lat: 40.7402, Lon: -74.0022},
	"nyc3":         {City: "New York", Lat: 40.7402, Lon: -74.0022},
	"ams2":         {City: "Amsterdam", Lat: 52.3906, Lon: 4.8517},
	"ams3":         {City: "Amsterdam", Lat: 52.3906, Lon: 4.8517},
	"fra1":         {City: "Frankfurt", Lat: 50.1160, Lon: 8.7300},
	"lon1":         {City: "London", Lat: 51.5113, Lon: -0.0076},
	"sfo2":         {City: "San Francisco", Lat: 37.7749, Lon: -122.4194},
	"sfo3":         {City: "San Francisco", Lat: 37.7749, Lon: -122.4194},
	"sgp1":         {City: "Singapore", Lat: 1.3521, Lon: 103.8198},
	"eu-west-1":    {City: "Dublin", Lat: 53.3498, Lon: -6.2603},
	"eu-west-2":    {City: "London", Lat: 51.5074, Lon: -0.1278},
	"eu-west-3":    {City: "Paris", Lat: 48.8566, Lon: 2.3522},
	"eu-central-1": {City: "Frankfurt", Lat: 50.1109, Lon: 8.6821},
	"eu-south-2":   {City: "Zaragoza", Lat: 41.6488, Lon: -0.8891},
	"eu-north-1":   {City: "Stockholm", Lat: 59.3293, Lon: 18.0686},
	"us-east-1":    {City: "Ashburn", Lat: 39.0180, Lon: -77.4590},
	"us-east-2":    {City: "Columbus", Lat: 39.9612, Lon: -82.9988},
	"us-west-1":    {City: "San Jose", Lat: 37.3382, Lon: -121.8863},
	"us-west-2":    {City: "Boardman", Lat: 45.8399, Lon: -119.7006},
	"ap-northeast-1": {City: "Tokyo", Lat: 35.6762, Lon: 139.6503},
	"ap-southeast-1": {City: "Singapore", Lat: 1.3521, Lon: 103.8198},
}

// Carrier city hints found in European/Spanish ISP reverse DNS hostnames.
var knownCityHints = map[string]metroEntry{
	"madrid":    {City: "Madrid", Lat: 40.4168, Lon: -3.7038},
	"barcelona": {City: "Barcelona", Lat: 41.3851, Lon: 2.1734},
	"valencia":  {City: "Valencia", Lat: 39.4699, Lon: -0.3763},
	"sevilla":   {City: "Sevilla", Lat: 37.3891, Lon: -5.9845},
	"bilbao":    {City: "Bilbao", Lat: 43.2630, Lon: -2.9350},
	"zaragoza":  {City: "Zaragoza", Lat: 41.6488, Lon: -0.8891},
	"malaga":    {City: "Málaga", Lat: 36.7213, Lon: -4.4214},
	"granada":   {City: "Granada", Lat: 37.1773, Lon: -3.5986},
	"salamanca": {City: "Salamanca", Lat: 40.9701, Lon: -5.6635},
	"oviedo":    {City: "Oviedo", Lat: 43.3619, Lon: -5.8494},
	"coruna":    {City: "A Coruña", Lat: 43.3623, Lon: -8.4115},
	"vigo":      {City: "Vigo", Lat: 42.2406, Lon: -8.7207},
	"murcia":    {City: "Murcia", Lat: 37.9922, Lon: -1.1307},
	"alicante":  {City: "Alicante", Lat: 38.3452, Lon: -0.4810},
	"valladolid": {City: "Valladolid", Lat: 41.6523, Lon: -4.7245},
	"frankfurt": {City: "Frankfurt", Lat: 50.1109, Lon: 8.6821},
	"amsterdam": {City: "Amsterdam", Lat: 52.3676, Lon: 4.9041},
	"london":    {City: "London", Lat: 51.5074, Lon: -0.1278},
	"paris":     {City: "Paris", Lat: 48.8566, Lon: 2.3522},
	"zurich":    {City: "Zurich", Lat: 47.3769, Lon: 8.5417},
	"munich":    {City: "Munich", Lat: 48.1351, Lon: 11.5820},
	"milan":     {City: "Milan", Lat: 45.4642, Lon: 9.1900},
	"stockholm": {City: "Stockholm", Lat: 59.3293, Lon: 18.0686},
	"helsinki":  {City: "Helsinki", Lat: 60.1699, Lon: 24.9384},
	"ashburn":   {City: "Ashburn", Lat: 39.0180, Lon: -77.4590},
	"tokyo":     {City: "Tokyo", Lat: 35.6762, Lon: 139.6503},
	"singapore": {City: "Singapore", Lat: 1.3521, Lon: 103.8198},
	"sydney":    {City: "Sydney", Lat: -33.8688, Lon: 151.2093},
}

// Fixed IATA regex: allows separator or start before code, and digit/separator/end after code.
// Matches e.g. "fra02s21-in-f14.1e100.net", "mad01-core.rima-tde.net", "ae1.lhr25.net".
var iataTokenRegex = regexp.MustCompile(`(?i)(?:^|[-._/])(mad|bcn|vlc|svq|bio|agp|zaz|alc|pmi|lpa|tfn|tfs|scq|ovd|grx|lis|opo|fra|muc|ber|ham|dus|str|ams|lhr|lon|man|edi|dub|cdg|par|mrs|lys|bru|zrh|gva|vie|mil|mxp|lin|fco|arn|sto|hel|cph|osl|waw|prg|bud|otp|sof|ath|zag|iad|dca|jfk|lga|ewr|nyc|bos|ord|dfw|atl|mia|sfo|sjc|lax|sea|den|phx|yyz|yul|bhs|gru|gig|eze|scl|bog|mex|nrt|hnd|tyo|kix|icn|hkg|tpe|sin|sgp|syd|mel|bom|blr|dxb|jnb|cpt)(?:[0-9]|[-._/]|$)`)

// Cloud/DC site token regex
var dcSiteRegex = regexp.MustCompile(`(?i)(?:^|[-._/])(fsn1|nbg1|hel1|nyc1|nyc3|ams2|ams3|fra1|lon1|sfo2|sfo3|sgp1|eu-west-1|eu-west-2|eu-west-3|eu-central-1|eu-south-2|eu-north-1|us-east-1|us-east-2|us-west-1|us-west-2|ap-northeast-1|ap-southeast-1|rbx|gra|sbg|lim|fsn|nbg)(?:[0-9]|[-._/]|$)`)

// ParsePTRHints extracts airport/metro codes, datacenter site tokens, and city hints from a PTR hostname.
func ParsePTRHints(hostname string) PTRHint {
	var hint PTRHint
	h := strings.ToLower(strings.TrimSpace(strings.TrimSuffix(hostname, ".")))
	if h == "" {
		return hint
	}

	// 1. Check explicit datacenter/cloud site tokens first (highest specificity)
	if m := dcSiteRegex.FindStringSubmatch(h); len(m) > 1 {
		tok := strings.ToLower(m[1])
		if entry, ok := knownDatacenterSites[tok]; ok {
			hint.SiteCode = strings.ToUpper(tok)
			hint.CityHint = entry.City
			hint.Lat = entry.Lat
			hint.Lon = entry.Lon
			hint.HasCoords = true
			hint.Description = fmt.Sprintf("DC/Cloud Site Token in PTR: %s (%s)", hint.SiteCode, entry.City)
		}
	}

	// 2. Check IATA / metro airport code (avoid matching TLD like ".es" or ".de"; all codes are 3 letters)
	// Strip the final TLD label so ".com"/".net"/".org" aren't inspected, and skip short generic words
	hostNoTLD := h
	if lastDot := strings.LastIndex(h, "."); lastDot > 0 {
		hostNoTLD = h[:lastDot]
	}
	if m := iataTokenRegex.FindStringSubmatch(hostNoTLD); len(m) > 1 {
		code := strings.ToUpper(m[1])
		if entry, ok := KnownIATAHubs[code]; ok {
			hint.AirportCode = code
			if !hint.HasCoords {
				hint.CityHint = entry.City
				hint.Lat = entry.Lat
				hint.Lon = entry.Lon
				hint.HasCoords = true
				hint.Description = fmt.Sprintf("IATA Metro Code in PTR: %s (%s)", code, entry.City)
			}
		}
	}

	// 3. Check explicit city names in hostname labels (e.g., rima-bb-madrid.red.telefonica.es)
	if !hint.HasCoords {
		labels := strings.FieldsFunc(hostNoTLD, func(r rune) bool {
			return r == '.' || r == '-' || r == '_'
		})
		for _, lbl := range labels {
			if entry, ok := knownCityHints[lbl]; ok {
				hint.CityHint = entry.City
				hint.Lat = entry.Lat
				hint.Lon = entry.Lon
				hint.HasCoords = true
				hint.Description = fmt.Sprintf("City Hint in PTR: %s", entry.City)
				break
			}
		}
	}

	return hint
}
