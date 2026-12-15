package recon

import (
	"context"
	"math"
	"net"
	"testing"
)

func TestFacilityCoordinatesFixed(t *testing.T) {
	// ES-UPV must be in Valencia (~39.48, -0.34), NOT 49.48 (English Channel)
	upv := FindMatchingFacility(766, "Universitat Politecnica de Valencia", "RedIRIS", "www.upv.es", "Valencia", "46022", "Spain")
	if upv == nil || upv.ID != "ES-UPV" {
		t.Fatalf("expected ES-UPV match, got %+v", upv)
	}
	if d := haversineKm(upv.Lat, upv.Lon, 39.4811, -0.3429); d > 1.0 {
		t.Fatalf("ES-UPV coordinates wrong: got (%.4f, %.4f), %.1f km off", upv.Lat, upv.Lon, d)
	}

	// US-STANFORD must be in California (~37.43, -122.17), NOT 47.43 (Washington state)
	stanford := FindMatchingFacility(32, "Stanford University", "Stanford", "www.stanford.edu", "Stanford", "94305", "United States")
	if stanford == nil || stanford.ID != "US-STANFORD" {
		t.Fatalf("expected US-STANFORD match, got %+v", stanford)
	}
	if d := haversineKm(stanford.Lat, stanford.Lon, 37.4300, -122.1733); d > 1.0 {
		t.Fatalf("US-STANFORD coordinates wrong: got (%.4f, %.4f), %.1f km off", stanford.Lat, stanford.Lon, d)
	}
}

func TestFacilityNoFalsePositives(t *testing.T) {
	// "Smith Limited" must NEVER match US-MIT
	if fac := FindMatchingFacility(12345, "Smith Limited", "Summit Telecom", "mail.smith-limited.co.uk", "London", "", "United Kingdom"); fac != nil {
		t.Fatalf("expected nil for Smith Limited, got %s", fac.ID)
	}

	// Hetzner Helsinki (95.216.x.x) must match FI-HETZNER-HEL1, NOT Falkenstein
	if fac := FindMatchingFacility(24940, "Hetzner Online GmbH", "Hetzner Online GmbH", "static.1.1.216.95.clients.your-server.de", "Helsinki", "", "Finland"); fac == nil || fac.ID != "FI-HETZNER-HEL1" {
		t.Fatalf("expected FI-HETZNER-HEL1, got %+v", fac)
	}

	// Hetzner without any site info must NOT blindly pin to Falkenstein
	if fac := FindMatchingFacility(24940, "Hetzner Online GmbH", "Hetzner Online GmbH", "", "Ashburn", "", "United States"); fac != nil {
		t.Fatalf("expected nil for Hetzner Ashburn, got %s", fac.ID)
	}

	// OVH Gravelines must match FR-OVH-GRA, NOT Roubaix
	if fac := FindMatchingFacility(16276, "OVH SAS", "OVH SAS", "vps.gra1.ovh.net", "Gravelines", "", "France"); fac == nil || fac.ID != "FR-OVH-GRA" {
		t.Fatalf("expected FR-OVH-GRA, got %+v", fac)
	}

	// Interxion Frankfurt must NOT match Madrid Interxion
	if fac := FindMatchingFacility(8218, "Interxion Deutschland GmbH", "Interxion", "", "Frankfurt", "", "Germany"); fac != nil && fac.ID == "ES-INTERXION-MAD1" {
		t.Fatalf("Interxion Frankfurt wrongly matched Madrid: %s", fac.ID)
	}

	// LeaseWeb Frankfurt must NOT match Amsterdam LeaseWeb
	if fac := FindMatchingFacility(16265, "LeaseWeb Deutschland GmbH", "LeaseWeb", "", "Frankfurt", "", "Germany"); fac != nil {
		t.Fatalf("LeaseWeb Frankfurt wrongly matched %s", fac.ID)
	}

	// Generic RedIRIS Madrid IP without UCM org/PTR must NOT falsely pin to UCM
	if fac := FindMatchingFacility(766, "RedIRIS", "RedIRIS", "router.madrid.example.es", "Madrid", "", "Spain"); fac != nil && fac.ID == "ES-UCM" {
		t.Fatalf("generic RedIRIS Madrid IP wrongly matched ES-UCM")
	}
}

func TestParsePTRHints(t *testing.T) {
	cases := []struct {
		host     string
		wantCode string
		wantCity string
	}{
		{"fra02s21-in-f14.1e100.net", "FRA", "Frankfurt"},
		{"mad01-core.rima-tde.net", "MAD", "Madrid"},
		{"ae1.lhr25.bb.example.net", "LHR", "London"},
		{"node-hel1.hetzner.com", "HEL1", "Helsinki"},
		{"ec2-52-1-2-3.eu-west-1.compute.amazonaws.com", "EU-WEST-1", "Dublin"},
		{"rima-bb-madrid.red.telefonica.es", "", "Madrid"},
	}

	for _, tc := range cases {
		h := ParsePTRHints(tc.host)
		if !h.HasCoords {
			t.Errorf("ParsePTRHints(%q): expected HasCoords=true", tc.host)
			continue
		}
		gotCode := h.SiteCode
		if gotCode == "" {
			gotCode = h.AirportCode
		}
		if tc.wantCode != "" && gotCode != tc.wantCode {
			t.Errorf("ParsePTRHints(%q): got code %q, want %q", tc.host, gotCode, tc.wantCode)
		}
		if h.CityHint != tc.wantCity {
			t.Errorf("ParsePTRHints(%q): got city %q, want %q", tc.host, h.CityHint, tc.wantCity)
		}
	}
}

func TestFuseGeoSourcesOutlierRejection(t *testing.T) {
	// 3 sources agree in Madrid (~40.42, -3.70); 1 stale outlier in Barcelona (~41.39, 2.17)
	votes := []GeoSourceVote{
		{Source: "ip-api.com", Lat: 40.4168, Lon: -3.7038, City: "Madrid", CountryCode: "ES", Weight: 1.0},
		{Source: "ipwho.is", Lat: 40.4200, Lon: -3.7000, City: "Madrid", CountryCode: "ES", Weight: 1.0},
		{Source: "ipinfo.io", Lat: 40.4150, Lon: -3.7080, City: "Madrid", CountryCode: "ES", Weight: 1.1},
		{Source: "ripestat", Lat: 41.3851, Lon: 2.1734, City: "Barcelona", CountryCode: "ES", Weight: 0.9},
	}

	res := FuseGeoSources(votes, nil)
	if !res.HasCoords {
		t.Fatalf("expected HasCoords=true")
	}
	if res.SourcesAgreed != 3 {
		t.Fatalf("expected 3 agreed sources, got %d", res.SourcesAgreed)
	}
	if d := haversineKm(res.Lat, res.Lon, 40.4168, -3.7038); d > 2.0 {
		t.Fatalf("fused point drifted too far from Madrid: %.2f km", d)
	}
	if res.PrecisionKm < 5.0 || res.PrecisionKm > 15.0 {
		t.Fatalf("expected calibrated PrecisionKm in [5,15], got %.1f", res.PrecisionKm)
	}
	for _, v := range res.Votes {
		if v.Source == "ripestat" && v.Inlier {
			t.Fatalf("expected Barcelona outlier to have Inlier=false")
		}
	}
}

func TestFuseGeoSourcesDispersedHonestPrecision(t *testing.T) {
	// 2 sources 500km apart (Madrid vs Barcelona) -> must NOT claim ±1 km!
	votes := []GeoSourceVote{
		{Source: "ip-api.com", Lat: 40.4168, Lon: -3.7038, City: "Madrid", CountryCode: "ES", Weight: 1.0},
		{Source: "ipinfo.io", Lat: 41.3851, Lon: 2.1734, City: "Barcelona", CountryCode: "ES", Weight: 1.1},
	}

	res := FuseGeoSources(votes, nil)
	if res.SourcesAgreed != 1 {
		t.Fatalf("expected 1 agreed source when 500km apart, got %d", res.SourcesAgreed)
	}
	if res.PrecisionKm < 100.0 {
		t.Fatalf("expected honest large PrecisionKm (>=100) for 500km disagreement, got %.1f", res.PrecisionKm)
	}
}

func TestAnycastDetection(t *testing.T) {
	// 8.8.8.8 must be Anycast
	infoGoogleDNS := &IPInfo{IP: "8.8.8.8", ASN: 15169}
	detectAnycast(net.ParseIP("8.8.8.8"), infoGoogleDNS)
	if !infoGoogleDNS.IsAnycast {
		t.Fatalf("expected 8.8.8.8 to be detected as Anycast")
	}

	// Regular Google Cloud VM in AS15169 (not in 8.8.8.0/24 and not flagged anycast) must NOT be Anycast
	infoGCE := &IPInfo{IP: "34.175.10.10", ASN: 15169}
	detectAnycast(net.ParseIP("34.175.10.10"), infoGCE)
	if infoGCE.IsAnycast {
		t.Fatalf("expected regional GCE IP 34.175.10.10 NOT to be flagged Anycast")
	}

	// AWS EC2 regional IP in AS16509 must NOT be Anycast
	infoAWS := &IPInfo{IP: "52.31.10.10", ASN: 16509}
	detectAnycast(net.ParseIP("52.31.10.10"), infoAWS)
	if infoAWS.IsAnycast {
		t.Fatalf("expected regional AWS IP 52.31.10.10 NOT to be flagged Anycast")
	}

	// a.root-servers.net (198.41.0.4) must be Anycast
	infoRoot := &IPInfo{IP: "198.41.0.4", Hostname: "a.root-servers.net"}
	detectAnycast(net.ParseIP("198.41.0.4"), infoRoot)
	if !infoRoot.IsAnycast {
		t.Fatalf("expected a.root-servers.net to be Anycast")
	}
}

func TestQueryIPPrivateFastPath(t *testing.T) {
	info, err := QueryIP(context.Background(), "192.168.1.10")
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if info.ResolutionMethod != "local_network" || info.Confidence != "LOCAL_NETWORK" {
		t.Fatalf("expected local_network, got method=%q conf=%q", info.ResolutionMethod, info.Confidence)
	}
	if math.Abs(info.PrecisionKm) > 1e-9 {
		t.Fatalf("expected PrecisionKm 0 for local_network, got %f", info.PrecisionKm)
	}
}
