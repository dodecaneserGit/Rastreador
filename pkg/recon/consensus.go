package recon

import (
	"context"
	"encoding/json"
	"fmt"
	"math"
	"net/http"
	"sort"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

// GeoSourceVote records a single live geolocation provider's estimate and whether it survived outlier rejection.
type GeoSourceVote struct {
	Source      string  `json:"source"`
	Lat         float64 `json:"lat"`
	Lon         float64 `json:"lon"`
	City        string  `json:"city,omitempty"`
	CountryCode string  `json:"country_code,omitempty"`
	Weight      float64 `json:"weight"`
	Inlier      bool    `json:"inlier"`

	// Internal enrichment fields (not serialized in geo_sources to keep wire schema compact and identical to Android)
	Region  string `json:"-"`
	Country string `json:"-"`
	Zip     string `json:"-"`
	ISP     string `json:"-"`
	Org     string `json:"-"`
	ASN     int    `json:"-"`
	Hosting bool   `json:"-"`
	Proxy   bool   `json:"-"`
	Anycast bool   `json:"-"`
}

// ConsensusResult holds the fused geographic coordinates, calibrated uncertainty, and consensus metadata.
type ConsensusResult struct {
	Lat           float64
	Lon           float64
	PrecisionKm   float64
	SourcesAgreed int
	SpreadKm      float64
	Votes         []GeoSourceVote

	Country     string
	CountryCode string
	Region      string
	City        string
	Zip         string
	ISP         string
	ASOrg       string
	ASN         int
	Hosting     bool
	Proxy       bool
	Anycast     bool
	HasCoords   bool
}

var sharedGeoHTTPClient = &http.Client{
	Timeout: 4 * time.Second,
	Transport: &http.Transport{
		MaxIdleConns:        64,
		MaxIdleConnsPerHost: 16,
		IdleConnTimeout:     30 * time.Second,
	},
}

// Cooldown unix-seconds timestamp when ip-api.com returns HTTP 429 so batch benchmarks don't stall.
var ipAPICooldownUntil atomic.Int64

// fetchAllGeoSources queries ip-api.com, ipwho.is, ipinfo.io, and RIPEstat concurrently,
// with geojs.io fallback if fewer than 3 primary sources return valid coordinates.
func fetchAllGeoSources(ctx context.Context, ipStr string) []GeoSourceVote {
	type fetcher func(context.Context, string) (GeoSourceVote, bool)
	primaries := []fetcher{
		fetchIPAPI,
		fetchIPWhois,
		fetchIPInfo,
		fetchRIPEstatGeo,
	}

	var mu sync.Mutex
	var wg sync.WaitGroup
	votes := make([]GeoSourceVote, 0, 5)

	for _, fn := range primaries {
		wg.Add(1)
		go func(f fetcher) {
			defer wg.Done()
			reqCtx, cancel := context.WithTimeout(ctx, 3500*time.Millisecond)
			defer cancel()
			if v, ok := f(reqCtx, ipStr); ok {
				mu.Lock()
				votes = append(votes, v)
				mu.Unlock()
			}
		}(fn)
	}
	wg.Wait()

	validCoords := 0
	for _, v := range votes {
		if isValidCoord(v.Lat, v.Lon) {
			validCoords++
		}
	}

	// If < 3 sources succeeded (e.g. ip-api.com 429 rate-limit during bulk tests), query geojs.io fallback.
	if validCoords < 3 && ctx.Err() == nil {
		reqCtx, cancel := context.WithTimeout(ctx, 3500*time.Millisecond)
		defer cancel()
		if v, ok := fetchGeoJS(reqCtx, ipStr); ok {
			votes = append(votes, v)
		}
	}

	// Deterministic source ordering for reproducible tie-breaking & parity
	sort.Slice(votes, func(i, j int) bool {
		return votes[i].Source < votes[j].Source
	})

	return votes
}

func fetchIPAPI(ctx context.Context, ipStr string) (GeoSourceVote, bool) {
	if time.Now().Unix() < ipAPICooldownUntil.Load() {
		return GeoSourceVote{}, false
	}

	url := fmt.Sprintf("http://ip-api.com/json/%s?fields=status,country,countryCode,regionName,city,zip,lat,lon,isp,org,as,hosting,proxy", ipStr)
	req, err := http.NewRequestWithContext(ctx, "GET", url, nil)
	if err != nil {
		return GeoSourceVote{}, false
	}
	req.Header.Set("User-Agent", "Rastreador/2.0")

	resp, err := sharedGeoHTTPClient.Do(req)
	if err != nil {
		return GeoSourceVote{}, false
	}
	defer resp.Body.Close()

	if resp.StatusCode == http.StatusTooManyRequests {
		ipAPICooldownUntil.Store(time.Now().Add(45 * time.Second).Unix())
		return GeoSourceVote{}, false
	}
	if resp.StatusCode != http.StatusOK {
		return GeoSourceVote{}, false
	}

	var data struct {
		Status      string  `json:"status"`
		Country     string  `json:"country"`
		CountryCode string  `json:"countryCode"`
		RegionName  string  `json:"regionName"`
		City        string  `json:"city"`
		Zip         string  `json:"zip"`
		Lat         float64 `json:"lat"`
		Lon         float64 `json:"lon"`
		ISP         string  `json:"isp"`
		Org         string  `json:"org"`
		AS          string  `json:"as"`
		Hosting     bool    `json:"hosting"`
		Proxy       bool    `json:"proxy"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&data); err != nil || data.Status != "success" {
		return GeoSourceVote{}, false
	}

	asn, asOrg := parseASString(data.AS)
	org := data.Org
	if org == "" {
		org = asOrg
	}

	return GeoSourceVote{
		Source:      "ip-api.com",
		Lat:         data.Lat,
		Lon:         data.Lon,
		City:        strings.TrimSpace(data.City),
		Region:      strings.TrimSpace(data.RegionName),
		Country:     strings.TrimSpace(data.Country),
		CountryCode: strings.ToUpper(strings.TrimSpace(data.CountryCode)),
		Zip:         strings.TrimSpace(data.Zip),
		ISP:         strings.TrimSpace(data.ISP),
		Org:         strings.TrimSpace(org),
		ASN:         asn,
		Hosting:     data.Hosting,
		Proxy:       data.Proxy,
		Weight:      1.0,
	}, true
}

func fetchIPWhois(ctx context.Context, ipStr string) (GeoSourceVote, bool) {
	req, err := http.NewRequestWithContext(ctx, "GET", fmt.Sprintf("https://ipwho.is/%s", ipStr), nil)
	if err != nil {
		return GeoSourceVote{}, false
	}
	req.Header.Set("User-Agent", "Rastreador/2.0")

	resp, err := sharedGeoHTTPClient.Do(req)
	if err != nil || resp.StatusCode != http.StatusOK {
		if resp != nil {
			resp.Body.Close()
		}
		return GeoSourceVote{}, false
	}
	defer resp.Body.Close()

	var data struct {
		Success     bool    `json:"success"`
		Country     string  `json:"country"`
		CountryCode string  `json:"country_code"`
		Region      string  `json:"region"`
		City        string  `json:"city"`
		Postal      string  `json:"postal"`
		Lat         float64 `json:"latitude"`
		Lon         float64 `json:"longitude"`
		Connection  struct {
			ASN int    `json:"asn"`
			Org string `json:"org"`
			ISP string `json:"isp"`
		} `json:"connection"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&data); err != nil || !data.Success {
		return GeoSourceVote{}, false
	}

	return GeoSourceVote{
		Source:      "ipwho.is",
		Lat:         data.Lat,
		Lon:         data.Lon,
		City:        strings.TrimSpace(data.City),
		Region:      strings.TrimSpace(data.Region),
		Country:     strings.TrimSpace(data.Country),
		CountryCode: strings.ToUpper(strings.TrimSpace(data.CountryCode)),
		Zip:         strings.TrimSpace(data.Postal),
		ISP:         strings.TrimSpace(data.Connection.ISP),
		Org:         strings.TrimSpace(data.Connection.Org),
		ASN:         data.Connection.ASN,
		Weight:      1.0,
	}, true
}

func fetchIPInfo(ctx context.Context, ipStr string) (GeoSourceVote, bool) {
	req, err := http.NewRequestWithContext(ctx, "GET", fmt.Sprintf("https://ipinfo.io/%s/json", ipStr), nil)
	if err != nil {
		return GeoSourceVote{}, false
	}
	req.Header.Set("User-Agent", "Rastreador/2.0")
	req.Header.Set("Accept", "application/json")

	resp, err := sharedGeoHTTPClient.Do(req)
	if err != nil || resp.StatusCode != http.StatusOK {
		if resp != nil {
			resp.Body.Close()
		}
		return GeoSourceVote{}, false
	}
	defer resp.Body.Close()

	var data struct {
		City    string `json:"city"`
		Region  string `json:"region"`
		Country string `json:"country"` // ISO-2 code
		Loc     string `json:"loc"`     // "lat,lon"
		Org     string `json:"org"`     // "AS15169 Google LLC"
		Postal  string `json:"postal"`
		Anycast bool   `json:"anycast"`
		Bogon   bool   `json:"bogon"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&data); err != nil || data.Bogon {
		return GeoSourceVote{}, false
	}

	var lat, lon float64
	if parts := strings.Split(data.Loc, ","); len(parts) == 2 {
		lat, _ = strconv.ParseFloat(strings.TrimSpace(parts[0]), 64)
		lon, _ = strconv.ParseFloat(strings.TrimSpace(parts[1]), 64)
	}
	if !isValidCoord(lat, lon) && data.Country == "" {
		return GeoSourceVote{}, false
	}

	asn, asOrg := parseASString(data.Org)

	return GeoSourceVote{
		Source:      "ipinfo.io",
		Lat:         lat,
		Lon:         lon,
		City:        strings.TrimSpace(data.City),
		Region:      strings.TrimSpace(data.Region),
		CountryCode: strings.ToUpper(strings.TrimSpace(data.Country)),
		Zip:         strings.TrimSpace(data.Postal),
		Org:         strings.TrimSpace(asOrg),
		ASN:         asn,
		Anycast:     data.Anycast,
		Weight:      1.1,
	}, true
}

func fetchRIPEstatGeo(ctx context.Context, ipStr string) (GeoSourceVote, bool) {
	url := fmt.Sprintf("https://stat.ripe.net/data/maxmind-geo-lite/data.json?resource=%s", ipStr)
	req, err := http.NewRequestWithContext(ctx, "GET", url, nil)
	if err != nil {
		return GeoSourceVote{}, false
	}
	req.Header.Set("User-Agent", "Rastreador/2.0")

	resp, err := sharedGeoHTTPClient.Do(req)
	if err != nil || resp.StatusCode != http.StatusOK {
		if resp != nil {
			resp.Body.Close()
		}
		return GeoSourceVote{}, false
	}
	defer resp.Body.Close()

	var payload struct {
		Status string `json:"status"`
		Data   struct {
			LocatedResources []struct {
				Locations []struct {
					Country   string  `json:"country"`
					City      string  `json:"city"`
					Latitude  float64 `json:"latitude"`
					Longitude float64 `json:"longitude"`
				} `json:"locations"`
			} `json:"located_resources"`
		} `json:"data"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&payload); err != nil || payload.Status != "ok" {
		return GeoSourceVote{}, false
	}

	for _, res := range payload.Data.LocatedResources {
		for _, loc := range res.Locations {
			if isValidCoord(loc.Latitude, loc.Longitude) {
				cc := strings.ToUpper(strings.TrimSpace(loc.Country))
				// RIPEstat sometimes formats country as "ES" or "US-CA"
				if idx := strings.Index(cc, "-"); idx > 0 {
					cc = cc[:idx]
				}
				return GeoSourceVote{
					Source:      "ripestat",
					Lat:         loc.Latitude,
					Lon:         loc.Longitude,
					City:        strings.TrimSpace(loc.City),
					CountryCode: cc,
					Weight:      0.9,
				}, true
			}
		}
	}
	return GeoSourceVote{}, false
}

func fetchGeoJS(ctx context.Context, ipStr string) (GeoSourceVote, bool) {
	url := fmt.Sprintf("https://get.geojs.io/v1/ip/geo/%s.json", ipStr)
	req, err := http.NewRequestWithContext(ctx, "GET", url, nil)
	if err != nil {
		return GeoSourceVote{}, false
	}
	req.Header.Set("User-Agent", "Rastreador/2.0")

	resp, err := sharedGeoHTTPClient.Do(req)
	if err != nil || resp.StatusCode != http.StatusOK {
		if resp != nil {
			resp.Body.Close()
		}
		return GeoSourceVote{}, false
	}
	defer resp.Body.Close()

	var data struct {
		Country     string `json:"country"`
		CountryCode string `json:"country_code"`
		Region      string `json:"region"`
		City        string `json:"city"`
		Latitude    string `json:"latitude"`
		Longitude   string `json:"longitude"`
		ASN         int    `json:"asn"`
		OrgName     string `json:"organization_name"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&data); err != nil {
		return GeoSourceVote{}, false
	}

	lat, err1 := strconv.ParseFloat(strings.TrimSpace(data.Latitude), 64)
	lon, err2 := strconv.ParseFloat(strings.TrimSpace(data.Longitude), 64)
	if err1 != nil || err2 != nil || !isValidCoord(lat, lon) {
		return GeoSourceVote{}, false
	}

	return GeoSourceVote{
		Source:      "geojs.io",
		Lat:         lat,
		Lon:         lon,
		City:        strings.TrimSpace(data.City),
		Region:      strings.TrimSpace(data.Region),
		Country:     strings.TrimSpace(data.Country),
		CountryCode: strings.ToUpper(strings.TrimSpace(data.CountryCode)),
		Org:         strings.TrimSpace(data.OrgName),
		ASN:         data.ASN,
		Weight:      0.85,
	}, true
}

// FuseGeoSources performs outlier-resistant spatial cluster/medoid consensus across multiple GeoIP votes.
func FuseGeoSources(rawVotes []GeoSourceVote, ptrHint *PTRHint) ConsensusResult {
	var res ConsensusResult
	votes := make([]GeoSourceVote, len(rawVotes))
	copy(votes, rawVotes)

	// Identify votes with valid coordinates
	validIdx := make([]int, 0, len(votes))
	hasCityVote := false
	for i := range votes {
		if isValidCoord(votes[i].Lat, votes[i].Lon) {
			validIdx = append(validIdx, i)
			if votes[i].City != "" {
				hasCityVote = true
			}
		}
	}

	// Effective weight: down-weight country-only centroids when city-level votes exist
	effWeight := func(i int) float64 {
		w := votes[i].Weight
		if w <= 0 {
			w = 1.0
		}
		if hasCityVote && votes[i].City == "" {
			return w * 0.35
		}
		return w
	}

	if len(validIdx) > 0 {
		const clusterRadiusKm = 50.0

		bestScore := -1.0
		bestCityCount := -1
		bestMeanDist := math.MaxFloat64
		var bestCluster []int

		for _, ci := range validIdx {
			cluster := make([]int, 0, len(validIdx))
			totalW := 0.0
			cityCount := 0
			weightedDistSum := 0.0

			for _, cj := range validIdx {
				d := haversineKm(votes[ci].Lat, votes[ci].Lon, votes[cj].Lat, votes[cj].Lon)
				if d <= clusterRadiusKm {
					w := effWeight(cj)
					cluster = append(cluster, cj)
					totalW += w
					if votes[cj].City != "" {
						cityCount++
					}
					weightedDistSum += d * w
				}
			}

			score := totalW
			if ptrHint != nil && ptrHint.HasCoords {
				if haversineKm(votes[ci].Lat, votes[ci].Lon, ptrHint.Lat, ptrHint.Lon) <= 100.0 {
					score += 0.8
				}
			}

			meanDist := 0.0
			if totalW > 0 {
				meanDist = weightedDistSum / totalW
			}

			better := false
			if score > bestScore+1e-6 {
				better = true
			} else if math.Abs(score-bestScore) <= 1e-6 {
				if cityCount > bestCityCount {
					better = true
				} else if cityCount == bestCityCount && meanDist < bestMeanDist-1e-6 {
					better = true
				}
			}

			if better {
				bestScore = score
				bestCityCount = cityCount
				bestMeanDist = meanDist
				bestCluster = cluster
			}
		}

		// Mark inliers
		inlierSet := make(map[int]bool, len(bestCluster))
		clusterHasCity := false
		for _, idx := range bestCluster {
			votes[idx].Inlier = true
			inlierSet[idx] = true
			if votes[idx].City != "" {
				clusterHasCity = true
			}
		}

		// Weighted mean of inliers (prefer city-level inliers when present)
		var sumLat, sumLon, sumW float64
		for _, idx := range bestCluster {
			if clusterHasCity && votes[idx].City == "" {
				continue
			}
			w := effWeight(idx)
			sumLat += votes[idx].Lat * w
			sumLon += votes[idx].Lon * w
			sumW += w
		}
		if sumW > 0 {
			res.Lat = sumLat / sumW
			res.Lon = sumLon / sumW
			res.HasCoords = true
		}

		// Compute max spread among inliers
		maxSpread := 0.0
		for _, idx := range bestCluster {
			d := haversineKm(res.Lat, res.Lon, votes[idx].Lat, votes[idx].Lon)
			if d > maxSpread {
				maxSpread = d
			}
		}
		res.SourcesAgreed = len(bestCluster)
		res.SpreadKm = math.Round(maxSpread*100) / 100

		// Calibrated PrecisionKm
		if res.SourcesAgreed >= 3 && maxSpread <= 10.0 {
			res.PrecisionKm = math.Max(5.0, maxSpread*1.2)
		} else if res.SourcesAgreed >= 2 && maxSpread <= 25.0 {
			res.PrecisionKm = math.Max(12.0, maxSpread*1.5)
		} else if res.SourcesAgreed >= 2 {
			res.PrecisionKm = math.Max(20.0, maxSpread*1.2)
		} else if len(validIdx) >= 2 {
			// Sources disagreed (> 50 km): honest dispersion radius from median pairwise distance
			pairDists := make([]float64, 0, len(validIdx)*(len(validIdx)-1)/2)
			for a := 0; a < len(validIdx); a++ {
				for b := a + 1; b < len(validIdx); b++ {
					ia, ib := validIdx[a], validIdx[b]
					pairDists = append(pairDists, haversineKm(votes[ia].Lat, votes[ia].Lon, votes[ib].Lat, votes[ib].Lon))
				}
			}
			sort.Float64s(pairDists)
			med := pairDists[len(pairDists)/2]
			res.PrecisionKm = math.Min(250.0, math.Max(35.0, med))
		} else {
			// Single source only
			if votes[bestCluster[0]].City != "" {
				res.PrecisionKm = 25.0
			} else {
				res.PrecisionKm = 100.0
			}
		}
		res.PrecisionKm = math.Round(res.PrecisionKm*10) / 10
	}

	res.Votes = votes

	// Aggregate metadata prioritizing inlier votes
	res.CountryCode = pickWeightedString(votes, func(v GeoSourceVote) string { return v.CountryCode }, true)
	res.Country = pickWeightedString(votes, func(v GeoSourceVote) string { return v.Country }, true)
	res.Region = pickWeightedString(votes, func(v GeoSourceVote) string { return v.Region }, true)
	res.City = pickWeightedString(votes, func(v GeoSourceVote) string { return v.City }, true)
	res.Zip = pickWeightedString(votes, func(v GeoSourceVote) string { return v.Zip }, true)
	res.ISP = pickWeightedString(votes, func(v GeoSourceVote) string { return v.ISP }, false)
	res.ASOrg = pickWeightedString(votes, func(v GeoSourceVote) string { return v.Org }, false)

	// Pick ASN (prefer highest-weight vote with non-zero ASN)
	bestASNW := -1.0
	for _, v := range votes {
		if v.ASN > 0 && v.Weight > bestASNW {
			res.ASN = v.ASN
			bestASNW = v.Weight
		}
		if v.Hosting {
			res.Hosting = true
		}
		if v.Proxy {
			res.Proxy = true
		}
		if v.Anycast {
			res.Anycast = true
		}
	}

	return res
}

func pickWeightedString(votes []GeoSourceVote, getter func(GeoSourceVote) string, preferInliers bool) string {
	scores := make(map[string]float64)
	canonical := make(map[string]string)

	run := func(inliersOnly bool) string {
		for k := range scores {
			delete(scores, k)
		}
		for k := range canonical {
			delete(canonical, k)
		}
		for _, v := range votes {
			if inliersOnly && !v.Inlier {
				continue
			}
			val := strings.TrimSpace(getter(v))
			if val == "" {
				continue
			}
			key := strings.ToLower(val)
			w := v.Weight
			if w <= 0 {
				w = 1.0
			}
			scores[key] += w
			if _, exists := canonical[key]; !exists {
				canonical[key] = val
			}
		}
		bestKey := ""
		bestW := -1.0
		for k, w := range scores {
			if w > bestW || (math.Abs(w-bestW) <= 1e-6 && k < bestKey) {
				bestW = w
				bestKey = k
			}
		}
		return canonical[bestKey]
	}

	if preferInliers {
		if val := run(true); val != "" {
			return val
		}
	}
	return run(false)
}

func parseASString(asStr string) (int, string) {
	asStr = strings.TrimSpace(asStr)
	if !strings.HasPrefix(strings.ToUpper(asStr), "AS") {
		return 0, asStr
	}
	parts := strings.Fields(asStr)
	if len(parts) == 0 {
		return 0, ""
	}
	asnNum, err := strconv.Atoi(strings.TrimPrefix(strings.ToUpper(parts[0]), "AS"))
	if err != nil {
		return 0, asStr
	}
	org := ""
	if len(parts) > 1 {
		org = strings.Join(parts[1:], " ")
	}
	return asnNum, org
}

func isValidCoord(lat, lon float64) bool {
	if math.IsNaN(lat) || math.IsNaN(lon) || math.IsInf(lat, 0) || math.IsInf(lon, 0) {
		return false
	}
	if lat == 0 && lon == 0 {
		return false
	}
	return lat >= -90.0 && lat <= 90.0 && lon >= -180.0 && lon <= 180.0
}

func haversineKm(lat1, lon1, lat2, lon2 float64) float64 {
	const earthR = 6371.0
	dLat := (lat2 - lat1) * math.Pi / 180.0
	dLon := (lon2 - lon1) * math.Pi / 180.0
	rLat1 := lat1 * math.Pi / 180.0
	rLat2 := lat2 * math.Pi / 180.0

	a := math.Sin(dLat/2)*math.Sin(dLat/2) +
		math.Sin(dLon/2)*math.Sin(dLon/2)*math.Cos(rLat1)*math.Cos(rLat2)
	c := 2 * math.Atan2(math.Sqrt(a), math.Sqrt(1-a))
	return earthR * c
}
