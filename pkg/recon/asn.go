package recon

import (
	"context"
	"fmt"
	"math"
	"net"
	"strconv"
	"strings"
	"sync"
	"time"
)

// IPInfo holds complete classification, multi-source geolocation consensus, and infrastructure details.
type IPInfo struct {
	IP               string          `json:"ip"`
	Hostname         string          `json:"hostname,omitempty"`
	ASN              int             `json:"asn"`
	ASOrg            string          `json:"as_org"`
	Country          string          `json:"country"`
	CountryCode      string          `json:"country_code"`
	Region           string          `json:"region,omitempty"`
	City             string          `json:"city,omitempty"`
	Zip              string          `json:"zip,omitempty"`
	Facility         string          `json:"facility,omitempty"`
	Latitude         float64         `json:"latitude"`
	Longitude        float64         `json:"longitude"`
	ISP              string          `json:"isp"`
	IsCloud          bool            `json:"is_cloud"`
	IsVPN            bool            `json:"is_vpn"`
	IsProxy          bool            `json:"is_proxy"`
	IsTorExit        bool            `json:"is_tor_exit"`
	IsAnycast        bool            `json:"is_anycast"`
	Confidence       string          `json:"confidence"`
	PrecisionKm      float64         `json:"precision_km"`
	AirportCode      string          `json:"detected_airport_code,omitempty"`
	ResolutionMethod string          `json:"resolution_method,omitempty"`
	SourcesAgreed    int             `json:"sources_agreed,omitempty"`
	SourceSpreadKm   float64         `json:"source_spread_km,omitempty"`
	GeoSources       []GeoSourceVote `json:"geo_sources,omitempty"`
	Indicators       []string        `json:"indicators"`
}

// Known Datacenter/Hosting/VPN keywords
var knownCloudKeywords = []string{
	"amazon", "aws", "google cloud", "digitalocean", "hetzner", "ovh", "linode", "vultr",
	"leaseweb", "oracle", "microsoft", "azure", "cloudflare", "fastly", "m247",
	"datacamp", "choopa", "akamai", "contabo", "scaleway", "packet", "equinix",
	"sakura", "your-server", "hosting", "cloud", "datacenter",
}

var knownVPNKeywords = []string{
	"mullvad", "nordvpn", "expressvpn", "surfshark", "protonvpn", "cyberghost",
	"ipvanish", "privateinternetaccess", "windscribe", "torguard", "hidemyass",
	"vpn", "tor-exit", "exit-node", "datacamp", "m247",
}

// Pure Anycast CDN / DNS ASNs (intentionally excludes AS15169 Google & AS16509 AWS which host regional unicast VMs).
var knownPureAnycastASNs = map[int]string{
	13335: "Cloudflare Anycast DNS / CDN",
	19281: "Quad9 Anycast DNS",
	20940: "Akamai Anycast CDN",
	54113: "Fastly Anycast CDN",
	36692: "Cisco OpenDNS Anycast",
}

// Well-known Anycast prefixes (Public DNS resolvers & DNS Root Servers).
var knownAnycastCIDRs = parseCIDRs([]string{
	"1.1.1.0/24",       // Cloudflare DNS
	"1.0.0.0/24",       // Cloudflare DNS
	"8.8.8.0/24",       // Google Public DNS
	"8.8.4.0/24",       // Google Public DNS
	"9.9.9.0/24",       // Quad9 DNS
	"149.112.112.0/24", // Quad9 DNS
	"208.67.222.0/24",  // OpenDNS
	"208.67.220.0/24",  // OpenDNS
	"198.41.0.4/32",    // a.root-servers.net
	"170.247.170.2/32", // b.root-servers.net
	"192.33.4.12/32",   // c.root-servers.net
	"199.7.91.13/32",   // d.root-servers.net
	"192.203.230.10/32", // e.root-servers.net
	"192.5.5.241/32",   // f.root-servers.net
	"192.112.36.4/32",  // g.root-servers.net
	"198.97.190.53/32", // h.root-servers.net
	"192.36.148.17/32", // i.root-servers.net
	"192.58.128.30/32", // j.root-servers.net
	"193.0.14.129/32",  // k.root-servers.net
	"199.7.83.42/32",   // l.root-servers.net
	"202.12.27.33/32",  // m.root-servers.net
})

func parseCIDRs(cidrs []string) []*net.IPNet {
	out := make([]*net.IPNet, 0, len(cidrs))
	for _, s := range cidrs {
		_, n, err := net.ParseCIDR(s)
		if err == nil {
			out = append(out, n)
		}
	}
	return out
}

func isKnownAnycastPrefix(ip net.IP) bool {
	for _, n := range knownAnycastCIDRs {
		if n.Contains(ip) {
			return true
		}
	}
	return false
}

func isPrivateOrSpecialIP(ip net.IP) bool {
	return ip.IsLoopback() || ip.IsPrivate() || ip.IsLinkLocalUnicast() || ip.IsLinkLocalMulticast() || ip.IsUnspecified()
}

// QueryIP performs concurrent multi-source reconnaissance, outlier-resistant geolocation fusion,
// PTR/IATA parsing, and plausibility-gated ground-truth facility/central refinement.
func QueryIP(ctx context.Context, ipStr string) (*IPInfo, error) {
	ip := net.ParseIP(strings.TrimSpace(ipStr))
	if ip == nil {
		return nil, fmt.Errorf("invalid IP address: %s", ipStr)
	}

	info := &IPInfo{
		IP:          ip.String(),
		PrecisionKm: 25.0, // honest default until refined
		Indicators:  make([]string, 0),
	}

	// Fast path for private / loopback / link-local addresses
	if isPrivateOrSpecialIP(ip) {
		info.Confidence = "LOCAL_NETWORK"
		info.ResolutionMethod = "local_network"
		info.PrecisionKm = 0.0
		info.Indicators = append(info.Indicators, "Private / loopback address (no public GeoIP)")
		return info, nil
	}

	// 1. Run PTR lookup, Cymru BGP ASN DNS, and Multi-Source Live GeoIP concurrently
	var (
		wg          sync.WaitGroup
		hostname    string
		ptrHint     PTRHint
		cymruASN    int
		cymruCC     string
		cymruOrg    string
		rawVotes    []GeoSourceVote
	)

	wg.Add(3)
	go func() {
		defer wg.Done()
		ptrCtx, cancel := context.WithTimeout(ctx, 2500*time.Millisecond)
		defer cancel()
		r := &net.Resolver{}
		ptrs, err := r.LookupAddr(ptrCtx, info.IP)
		if err == nil && len(ptrs) > 0 {
			hostname = strings.TrimSuffix(ptrs[0], ".")
			ptrHint = ParsePTRHints(hostname)
		}
	}()

	go func() {
		defer wg.Done()
		cymruCtx, cancel := context.WithTimeout(ctx, 2500*time.Millisecond)
		defer cancel()
		cymruASN, cymruCC, cymruOrg = queryCymruASN(cymruCtx, ip)
	}()

	go func() {
		defer wg.Done()
		rawVotes = fetchAllGeoSources(ctx, info.IP)
	}()

	wg.Wait()

	// Apply PTR metadata
	if hostname != "" {
		info.Hostname = hostname
		info.Indicators = append(info.Indicators, fmt.Sprintf("PTR: %s", hostname))
		if ptrHint.AirportCode != "" {
			info.AirportCode = ptrHint.AirportCode
		} else if ptrHint.SiteCode != "" {
			info.AirportCode = ptrHint.SiteCode
		}
		if ptrHint.Description != "" {
			info.Indicators = append(info.Indicators, ptrHint.Description)
		}
	}

	// 2. Multi-Source Outlier-Resistant Spatial Consensus
	var ptrHintPtr *PTRHint
	if ptrHint.HasCoords {
		ptrHintPtr = &ptrHint
	}
	consensus := FuseGeoSources(rawVotes, ptrHintPtr)

	info.GeoSources = consensus.Votes
	info.SourcesAgreed = consensus.SourcesAgreed
	info.SourceSpreadKm = consensus.SpreadKm
	info.Country = consensus.Country
	info.CountryCode = consensus.CountryCode
	info.Region = consensus.Region
	info.City = consensus.City
	info.Zip = consensus.Zip
	info.ISP = consensus.ISP
	info.ASOrg = consensus.ASOrg
	info.ASN = consensus.ASN
	info.IsCloud = consensus.Hosting
	info.IsProxy = consensus.Proxy
	info.IsAnycast = consensus.Anycast

	// Backfill ASN / Org / CountryCode from Team Cymru DNS if missing
	if info.ASN == 0 && cymruASN != 0 {
		info.ASN = cymruASN
	}
	if info.ASOrg == "" && cymruOrg != "" {
		info.ASOrg = cymruOrg
	}
	if info.CountryCode == "" && cymruCC != "" {
		info.CountryCode = cymruCC
	}
	if info.Country == "" && info.CountryCode != "" {
		info.Country = info.CountryCode
	}

	if consensus.HasCoords {
		info.Latitude = consensus.Lat
		info.Longitude = consensus.Lon
		info.PrecisionKm = consensus.PrecisionKm
		if consensus.SourcesAgreed >= 2 {
			info.ResolutionMethod = "multi_source_consensus"
			info.Indicators = append(info.Indicators, fmt.Sprintf("GeoIP Consensus: %d/%d sources agreed (spread %.1f km, ±%.1f km)",
				consensus.SourcesAgreed, len(consensus.Votes), consensus.SpreadKm, consensus.PrecisionKm))
		} else {
			info.ResolutionMethod = "single_source_geoip"
			info.Indicators = append(info.Indicators, fmt.Sprintf("GeoIP Single/Dispersed: %d source(s) (±%.1f km)",
				len(consensus.Votes), consensus.PrecisionKm))
		}
	} else if ptrHint.HasCoords {
		info.Latitude = ptrHint.Lat
		info.Longitude = ptrHint.Lon
		info.PrecisionKm = 25.0
		if info.City == "" {
			info.City = ptrHint.CityHint
		}
		info.ResolutionMethod = "ptr_metro_hint"
	}

	// 3. Detect Anycast BEFORE applying unicast facility/central/postal overrides
	detectAnycast(ip, info)

	// 4. Plausibility-Gated Ground-Truth Refinements (Unicast only)
	if !info.IsAnycast {
		if fac, domainVerified := FindMatchingFacilityStrict(info.ASN, info.ASOrg, info.ISP, info.Hostname, info.City, info.Zip, info.Country); fac != nil {
			allowOverride := true
			if consensus.HasCoords && consensus.SourcesAgreed >= 2 && !domainVerified {
				dist := haversineKm(consensus.Lat, consensus.Lon, fac.Lat, fac.Lon)
				if dist > 300.0 {
					allowOverride = false
					info.Indicators = append(info.Indicators, fmt.Sprintf("Facility candidate '%s' rejected (%.0f km from GeoIP consensus)", fac.Name, dist))
				}
			}
			if allowOverride {
				info.Facility = fac.Name
				info.Latitude = fac.Lat
				info.Longitude = fac.Lon
				info.PrecisionKm = fac.PrecisionKm
				if info.City == "" {
					info.City = fac.City
				}
				if info.CountryCode == "" {
					info.CountryCode = fac.CountryCode
				}
				if info.Country == "" {
					info.Country = fac.Country
				}
				info.ResolutionMethod = "ground_truth_facility"
				info.Indicators = append(info.Indicators, fmt.Sprintf("Ground-Truth Facility: %s (±%.2f km)", fac.Name, fac.PrecisionKm))
			}
		} else if central := LookupCentralTelefonica(info.IP); central != nil {
			// Only apply Central Telefónica if country is ES and consensus agrees within 40 km (or no consensus)
			allowCentral := true
			if info.CountryCode != "" && !strings.EqualFold(info.CountryCode, "ES") {
				allowCentral = false
			}
			if allowCentral && consensus.HasCoords {
				dist := haversineKm(consensus.Lat, consensus.Lon, central.Lat, central.Lon)
				if dist > 40.0 {
					allowCentral = false
				}
			}
			if allowCentral {
				info.Facility = fmt.Sprintf("%s (%s)", central.Name, central.District)
				info.Latitude = central.Lat
				info.Longitude = central.Lon
				info.PrecisionKm = math.Max(2.0, central.PrecisionKm)
				if info.City == "" {
					info.City = central.City
				}
				if info.Region == "" {
					info.Region = central.Province
				}
				if info.CountryCode == "" {
					info.CountryCode = central.CountryCode
				}
				info.ResolutionMethod = "telecom_central"
				info.Indicators = append(info.Indicators, fmt.Sprintf("Central Telefónica Local: %s [%s] (±%.1f km)", central.Name, central.District, info.PrecisionKm))
			}
		} else if info.Zip != "" {
			if lat, lon, prec, ok := PostalCentroid(info.CountryCode, info.Zip); ok {
				allowPostal := true
				if consensus.HasCoords && haversineKm(consensus.Lat, consensus.Lon, lat, lon) > 30.0 {
					allowPostal = false
				}
				if allowPostal {
					info.Latitude = lat
					info.Longitude = lon
					info.PrecisionKm = math.Max(1.5, prec)
					info.ResolutionMethod = "postal_centroid"
					info.Indicators = append(info.Indicators, fmt.Sprintf("Postal Centroid [%s]: ±%.2f km", info.Zip, info.PrecisionKm))
				}
			}
		}
	} else {
		// Anycast: keep honest edge uncertainty
		info.ResolutionMethod = "anycast_edge"
		if ptrHint.HasCoords {
			info.PrecisionKm = 25.0
		} else {
			info.PrecisionKm = math.Max(50.0, info.PrecisionKm)
		}
	}

	// 5. Heuristic Cloud / VPN / Confidence Classification
	classifyIP(info)

	return info, nil
}

func detectAnycast(ip net.IP, info *IPInfo) {
	if info.IsAnycast {
		info.Indicators = append(info.Indicators, "BGP Anycast detected via ipinfo.io")
		return
	}
	if isKnownAnycastPrefix(ip) {
		info.IsAnycast = true
		info.Indicators = append(info.Indicators, "BGP Anycast detected: known public DNS / Root Anycast prefix")
		return
	}
	if desc, ok := knownPureAnycastASNs[info.ASN]; ok {
		info.IsAnycast = true
		info.Indicators = append(info.Indicators, fmt.Sprintf("BGP Anycast detected: %s", desc))
		return
	}
	if strings.Contains(strings.ToLower(info.Hostname), "root-servers.net") {
		info.IsAnycast = true
		info.Indicators = append(info.Indicators, "BGP Anycast detected: DNS Root Server")
	}
}

func queryCymruASN(ctx context.Context, ip net.IP) (int, string, string) {
	ip4 := ip.To4()
	if ip4 == nil {
		return 0, "", ""
	}
	reverseQuery := fmt.Sprintf("%d.%d.%d.%d.origin.asn.cymru.com", ip4[3], ip4[2], ip4[1], ip4[0])

	r := &net.Resolver{
		PreferGo: true,
		Dial: func(ctx context.Context, network, address string) (net.Conn, error) {
			d := net.Dialer{Timeout: 2 * time.Second}
			return d.DialContext(ctx, "udp", "8.8.8.8:53")
		},
	}

	txts, err := r.LookupTXT(ctx, reverseQuery)
	if err != nil || len(txts) == 0 {
		return 0, "", ""
	}

	var asn int
	var cc, org string

	// Format: "13335 | 1.1.1.0/24 | US | arin | 2014-04-03"
	parts := strings.Split(txts[0], "|")
	if len(parts) >= 3 {
		asnFields := strings.Fields(strings.TrimSpace(parts[0]))
		if len(asnFields) > 0 {
			if num, err := strconv.Atoi(asnFields[0]); err == nil {
				asn = num
			}
		}
		cc = strings.ToUpper(strings.TrimSpace(parts[2]))
	}

	if asn != 0 {
		asQuery := fmt.Sprintf("AS%d.asn.cymru.com", asn)
		asTxts, err := r.LookupTXT(ctx, asQuery)
		if err == nil && len(asTxts) > 0 {
			asParts := strings.Split(asTxts[0], "|")
			if len(asParts) >= 5 {
				org = strings.TrimSpace(asParts[4])
			}
		}
	}

	return asn, cc, org
}

func classifyIP(info *IPInfo) {
	combined := strings.ToLower(fmt.Sprintf("%s %s %s", info.Hostname, info.ASOrg, info.ISP))

	for _, kw := range knownCloudKeywords {
		if strings.Contains(combined, kw) {
			info.IsCloud = true
			info.Indicators = append(info.Indicators, fmt.Sprintf("Cloud/Datacenter provider match: '%s'", kw))
			break
		}
	}

	for _, kw := range knownVPNKeywords {
		if strings.Contains(combined, kw) {
			info.IsVPN = true
			info.Indicators = append(info.Indicators, fmt.Sprintf("Commercial VPN/Proxy signature match: '%s'", kw))
			break
		}
	}

	if info.IsAnycast {
		info.Confidence = "BGP_ANYCAST_EDGE"
	} else if info.IsVPN || info.IsProxy {
		info.Confidence = "MASKED_VPN_PROXY"
	} else if info.IsCloud {
		info.Confidence = "DATACENTER_EXIT"
	} else {
		info.Confidence = "RESIDENTIAL_OR_DIRECT"
	}
}
