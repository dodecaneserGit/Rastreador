package main

import (
	"context"
	"encoding/json"
	"flag"
	"fmt"
	"math"
	"os"
	"sort"
	"strings"
	"sync"
	"time"

	"github.com/dodecaneser/rastreador/pkg/recon"
)

type GroundTruthTarget struct {
	ID        string  `json:"id"`
	Name      string  `json:"name"`
	IP        string  `json:"ip"`
	City      string  `json:"city"`
	Country   string  `json:"country"`
	Lat       float64 `json:"lat"`
	Lon       float64 `json:"lon"`
	Category  string  `json:"category"`
	IsAnycast bool    `json:"is_anycast"`
}

type BenchmarkResult struct {
	Target      GroundTruthTarget `json:"target"`
	Success     bool              `json:"success"`
	ErrMsg      string            `json:"error,omitempty"`
	GotLat      float64           `json:"got_lat"`
	GotLon      float64           `json:"got_lon"`
	GotCity     string            `json:"got_city"`
	GotCountry  string            `json:"got_country"`
	GotASN      int               `json:"got_asn"`
	GotASOrg    string            `json:"got_as_org"`
	GotFacility string            `json:"got_facility,omitempty"`
	GotPTR      string            `json:"got_ptr,omitempty"`
	GotAnycast  bool              `json:"got_anycast"`
	PrecisionKm float64           `json:"precision_km"`
	ErrorKm     float64           `json:"error_km"`
	DurationMs  int64             `json:"duration_ms"`
	Indicators  []string          `json:"indicators,omitempty"`
}

var groundTruthTargets = []GroundTruthTarget{
	{ID: "ES-UCM", Name: "Universidad Complutense de Madrid", IP: "147.96.2.159", City: "Madrid", Country: "ES", Lat: 40.4491, Lon: -3.7267, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UPM", Name: "Universidad Politecnica de Madrid", IP: "138.100.200.6", City: "Madrid", Country: "ES", Lat: 40.4468, Lon: -3.7278, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UAM", Name: "Universidad Autonoma de Madrid", IP: "150.244.214.237", City: "Madrid", Country: "ES", Lat: 40.5453, Lon: -3.6939, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-CSIC", Name: "CSIC Madrid", IP: "161.111.4.182", City: "Madrid", Country: "ES", Lat: 40.4414, Lon: -3.6881, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UB", Name: "Universitat de Barcelona", IP: "161.116.110.164", City: "Barcelona", Country: "ES", Lat: 41.3869, Lon: 2.1636, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UPC", Name: "Universitat Politecnica de Catalunya", IP: "147.83.0.1", City: "Barcelona", Country: "ES", Lat: 41.3894, Lon: 2.1133, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UAB", Name: "Universitat Autonoma de Barcelona", IP: "158.109.121.133", City: "Bellaterra", Country: "ES", Lat: 41.5008, Lon: 2.1078, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UPF", Name: "Universitat Pompeu Fabra", IP: "84.89.128.12", City: "Barcelona", Country: "ES", Lat: 41.3892, Lon: 2.1897, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UV", Name: "Universitat de Valencia", IP: "147.156.200.249", City: "Valencia", Country: "ES", Lat: 39.4789, Lon: -0.3422, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UPV", Name: "Universitat Politecnica de Valencia", IP: "158.42.248.88", City: "Valencia", Country: "ES", Lat: 39.4811, Lon: -0.3408, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-US", Name: "Universidad de Sevilla", IP: "193.147.175.38", City: "Sevilla", Country: "ES", Lat: 37.3826, Lon: -5.9912, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UGR", Name: "Universidad de Granada", IP: "150.214.204.10", City: "Granada", Country: "ES", Lat: 37.1856, Lon: -3.6008, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UMA", Name: "Universidad de Malaga", IP: "150.214.40.97", City: "Malaga", Country: "ES", Lat: 36.7158, Lon: -4.4767, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UNIZAR", Name: "Universidad de Zaragoza", IP: "155.210.12.9", City: "Zaragoza", Country: "ES", Lat: 41.6423, Lon: -0.8997, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-EHU", Name: "Universidad del Pais Vasco (EHU)", IP: "158.227.0.65", City: "Leioa", Country: "ES", Lat: 43.3312, Lon: -2.9686, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-USC", Name: "Universidade de Santiago de Compostela", IP: "193.144.75.9", City: "Santiago de Compostela", Country: "ES", Lat: 42.8758, Lon: -8.5542, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UNIOVI", Name: "Universidad de Oviedo", IP: "156.35.233.101", City: "Oviedo", Country: "ES", Lat: 43.3619, Lon: -5.8475, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-USAL", Name: "Universidad de Salamanca", IP: "212.128.131.17", City: "Salamanca", Country: "ES", Lat: 40.9616, Lon: -5.6672, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UVA", Name: "Universidad de Valladolid", IP: "157.88.18.190", City: "Valladolid", Country: "ES", Lat: 41.6528, Lon: -4.7214, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UM", Name: "Universidad de Murcia", IP: "155.54.1.10", City: "Murcia", Country: "ES", Lat: 38.0197, Lon: -1.1708, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UA", Name: "Universidad de Alicante", IP: "193.145.235.30", City: "Alicante", Country: "ES", Lat: 38.3847, Lon: -0.5131, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UIB", Name: "Universitat de les Illes Balears", IP: "130.206.33.1", City: "Palma", Country: "ES", Lat: 39.6378, Lon: 2.6461, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UNICAN", Name: "Universidad de Cantabria", IP: "193.144.180.5", City: "Santander", Country: "ES", Lat: 43.4719, Lon: -3.8006, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UNAV", Name: "Universidad de Navarra", IP: "159.237.3.20", City: "Pamplona", Country: "ES", Lat: 42.8014, Lon: -1.6606, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UCO", Name: "Universidad de Cordoba", IP: "150.214.110.212", City: "Cordoba", Country: "ES", Lat: 37.8844, Lon: -4.7794, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UNEX", Name: "Universidad de Extremadura", IP: "158.49.128.66", City: "Badajoz", Country: "ES", Lat: 38.8836, Lon: -7.0075, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UDC", Name: "Universidade da Coruna", IP: "193.144.53.84", City: "A Coruna", Country: "ES", Lat: 43.3328, Lon: -8.4106, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UVIGO", Name: "Universidade de Vigo", IP: "193.146.32.86", City: "Vigo", Country: "ES", Lat: 42.1697, Lon: -8.6878, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UAL", Name: "Universidad de Almeria", IP: "193.147.117.17", City: "Almeria", Country: "ES", Lat: 36.8294, Lon: -2.4044, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-ESPANIX", Name: "ESpanix Madrid IXP", IP: "195.95.153.42", City: "Madrid", Country: "ES", Lat: 40.4361, Lon: -3.6214, Category: "ES-Infra", IsAnycast: false},
	{ID: "ES-ROA", Name: "Real Instituto y Observatorio de la Armada", IP: "150.214.94.5", City: "San Fernando", Country: "ES", Lat: 36.4644, Lon: -6.2056, Category: "ES-Infra", IsAnycast: false},
	{ID: "ES-IAC", Name: "Instituto de Astrofisica de Canarias", IP: "161.72.1.80", City: "La Laguna", Country: "ES", Lat: 28.4744, Lon: -16.3081, Category: "ES-Infra", IsAnycast: false},
	{ID: "ES-BSC", Name: "Barcelona Supercomputing Center", IP: "84.88.52.35", City: "Barcelona", Country: "ES", Lat: 41.3894, Lon: 2.1161, Category: "ES-Infra", IsAnycast: false},
	{ID: "ES-CIEMAT", Name: "CIEMAT Madrid", IP: "130.206.12.35", City: "Madrid", Country: "ES", Lat: 40.4561, Lon: -3.7261, Category: "ES-Infra", IsAnycast: false},
	{ID: "CH-CERN", Name: "CERN Geneva", IP: "137.138.16.5", City: "Geneva", Country: "CH", Lat: 46.2330, Lon: 6.0557, Category: "EU-Edu", IsAnycast: false},
	{ID: "CH-ETHZ", Name: "ETH Zurich", IP: "129.132.98.8", City: "Zurich", Country: "CH", Lat: 47.3763, Lon: 8.5476, Category: "EU-Edu", IsAnycast: false},
	{ID: "NL-RIPE", Name: "RIPE NCC Amsterdam", IP: "193.0.11.24", City: "Amsterdam", Country: "NL", Lat: 52.3758, Lon: 4.9016, Category: "EU-Infra", IsAnycast: false},
	{ID: "NL-TUDELFT", Name: "TU Delft", IP: "130.161.180.1", City: "Delft", Country: "NL", Lat: 52.0020, Lon: 4.3736, Category: "EU-Edu", IsAnycast: false},
	{ID: "NL-UTWENTE", Name: "University of Twente", IP: "130.89.149.20", City: "Enschede", Country: "NL", Lat: 52.2392, Lon: 6.8564, Category: "EU-Edu", IsAnycast: false},
	{ID: "GB-OXFORD", Name: "University of Oxford", IP: "129.67.1.190", City: "Oxford", Country: "GB", Lat: 51.7548, Lon: -1.2544, Category: "EU-Edu", IsAnycast: false},
	{ID: "GB-IMPERIAL", Name: "Imperial College London", IP: "155.198.142.80", City: "London", Country: "GB", Lat: 51.4988, Lon: -0.1749, Category: "EU-Edu", IsAnycast: false},
	{ID: "GB-EDINBURGH", Name: "University of Edinburgh", IP: "129.215.166.13", City: "Edinburgh", Country: "GB", Lat: 55.9445, Lon: -3.1892, Category: "EU-Edu", IsAnycast: false},
	{ID: "GB-MANCHESTER", Name: "University of Manchester", IP: "130.88.1.1", City: "Manchester", Country: "GB", Lat: 53.4668, Lon: -2.2339, Category: "EU-Edu", IsAnycast: false},
	{ID: "DE-TUM", Name: "Technical University of Munich", IP: "129.187.19.183", City: "Munich", Country: "DE", Lat: 48.1497, Lon: 11.5679, Category: "EU-Edu", IsAnycast: false},
	{ID: "DE-RWTH", Name: "RWTH Aachen University", IP: "134.130.4.9", City: "Aachen", Country: "DE", Lat: 50.7783, Lon: 6.0604, Category: "EU-Edu", IsAnycast: false},
	{ID: "DE-FAU", Name: "FAU Erlangen-Nuremberg", IP: "131.188.12.211", City: "Erlangen", Country: "DE", Lat: 49.5983, Lon: 11.0044, Category: "EU-Edu", IsAnycast: false},
	{ID: "DE-TUBERLIN", Name: "Technical University of Berlin", IP: "141.23.73.70", City: "Berlin", Country: "DE", Lat: 52.5125, Lon: 13.3269, Category: "EU-Edu", IsAnycast: false},
	{ID: "FR-SORBONNE", Name: "Sorbonne Universite Paris", IP: "134.157.0.129", City: "Paris", Country: "FR", Lat: 48.8472, Lon: 2.3574, Category: "EU-Edu", IsAnycast: false},
	{ID: "FR-INRIA", Name: "INRIA Rocquencourt", IP: "128.93.162.123", City: "Le Chesnay", Country: "FR", Lat: 48.8364, Lon: 2.1047, Category: "EU-Edu", IsAnycast: false},
	{ID: "FR-IRCAM", Name: "IRCAM Paris", IP: "129.102.1.40", City: "Paris", Country: "FR", Lat: 48.8597, Lon: 2.3514, Category: "EU-Edu", IsAnycast: false},
	{ID: "IT-POLIMI", Name: "Politecnico di Milano", IP: "131.175.187.72", City: "Milan", Country: "IT", Lat: 45.4781, Lon: 9.2273, Category: "EU-Edu", IsAnycast: false},
	{ID: "IT-UNIBO", Name: "Universita di Bologna", IP: "137.204.24.208", City: "Bologna", Country: "IT", Lat: 44.4968, Lon: 11.3526, Category: "EU-Edu", IsAnycast: false},
	{ID: "BE-KULEUVEN", Name: "KU Leuven", IP: "134.58.64.12", City: "Leuven", Country: "BE", Lat: 50.8796, Lon: 4.7009, Category: "EU-Edu", IsAnycast: false},
	{ID: "SE-KTH", Name: "KTH Royal Institute of Technology", IP: "130.237.72.246", City: "Stockholm", Country: "SE", Lat: 59.3498, Lon: 18.0706, Category: "EU-Edu", IsAnycast: false},
	{ID: "SE-SUNET", Name: "SUNET / Lysator Linkoping", IP: "130.236.254.253", City: "Linkoping", Country: "SE", Lat: 58.3978, Lon: 15.5761, Category: "EU-Edu", IsAnycast: false},
	{ID: "FI-HELSINKI", Name: "University of Helsinki", IP: "128.214.248.132", City: "Helsinki", Country: "FI", Lat: 60.1695, Lon: 24.9499, Category: "EU-Edu", IsAnycast: false},
	{ID: "AT-UNIVIE", Name: "University of Vienna", IP: "78.104.144.2", City: "Vienna", Country: "AT", Lat: 48.2131, Lon: 16.3601, Category: "EU-Edu", IsAnycast: false},
	{ID: "CZ-MUNI", Name: "Masaryk University Brno", IP: "147.251.4.33", City: "Brno", Country: "CZ", Lat: 49.1991, Lon: 16.6054, Category: "EU-Edu", IsAnycast: false},
	{ID: "PL-UW", Name: "University of Warsaw", IP: "193.0.94.133", City: "Warsaw", Country: "PL", Lat: 52.2403, Lon: 21.0186, Category: "EU-Edu", IsAnycast: false},
	{ID: "PT-UPORTO", Name: "Universidade do Porto", IP: "193.137.55.30", City: "Porto", Country: "PT", Lat: 41.1469, Lon: -8.6158, Category: "EU-Edu", IsAnycast: false},
	{ID: "PT-IST", Name: "Instituto Superior Tecnico Lisboa", IP: "193.136.128.1", City: "Lisbon", Country: "PT", Lat: 38.7369, Lon: -9.1387, Category: "EU-Edu", IsAnycast: false},
	{ID: "GR-NTUA", Name: "National Technical University of Athens", IP: "147.102.226.148", City: "Athens", Country: "GR", Lat: 37.9781, Lon: 23.7836, Category: "EU-Edu", IsAnycast: false},
	{ID: "DK-KU", Name: "University of Copenhagen", IP: "192.38.110.174", City: "Copenhagen", Country: "DK", Lat: 55.6805, Lon: 12.5724, Category: "EU-Edu", IsAnycast: false},
	{ID: "US-MIT", Name: "MIT Cambridge", IP: "18.0.72.3", City: "Cambridge", Country: "US", Lat: 42.3601, Lon: -71.0942, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-HARVARD", Name: "Harvard University", IP: "128.103.200.35", City: "Cambridge", Country: "US", Lat: 42.3770, Lon: -71.1167, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-STANFORD", Name: "Stanford University", IP: "171.64.7.115", City: "Stanford", Country: "US", Lat: 37.4275, Lon: -122.1697, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-BERKELEY", Name: "UC Berkeley", IP: "128.32.136.3", City: "Berkeley", Country: "US", Lat: 37.8719, Lon: -122.2585, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-CMU", Name: "Carnegie Mellon University", IP: "128.2.42.52", City: "Pittsburgh", Country: "US", Lat: 40.4433, Lon: -79.9436, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-CORNELL", Name: "Cornell University", IP: "192.35.82.53", City: "Ithaca", Country: "US", Lat: 42.4534, Lon: -76.4735, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-UMICH", Name: "University of Michigan", IP: "192.12.80.214", City: "Ann Arbor", Country: "US", Lat: 42.2780, Lon: -83.7382, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-UIUC", Name: "University of Illinois Urbana-Champaign", IP: "130.126.2.100", City: "Urbana", Country: "US", Lat: 40.1020, Lon: -88.2272, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-UTEXAS", Name: "University of Texas at Austin", IP: "128.83.185.40", City: "Austin", Country: "US", Lat: 30.2849, Lon: -97.7341, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-GATECH", Name: "Georgia Tech", IP: "128.61.244.253", City: "Atlanta", Country: "US", Lat: 33.7756, Lon: -84.3963, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-COLUMBIA", Name: "Columbia University", IP: "128.59.1.1", City: "New York", Country: "US", Lat: 40.8075, Lon: -73.9626, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-UCLA", Name: "UCLA Los Angeles", IP: "192.35.225.7", City: "Los Angeles", Country: "US", Lat: 34.0689, Lon: -118.4452, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-OSUOSL", Name: "Oregon State University OSL", IP: "140.211.166.134", City: "Corvallis", Country: "US", Lat: 44.5646, Lon: -123.2620, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-UMD", Name: "University of Maryland", IP: "128.8.74.3", City: "College Park", Country: "US", Lat: 38.9869, Lon: -76.9426, Category: "AM-Edu", IsAnycast: false},
	{ID: "CA-UTORONTO", Name: "University of Toronto", IP: "128.100.100.129", City: "Toronto", Country: "CA", Lat: 43.6629, Lon: -79.3957, Category: "AM-Edu", IsAnycast: false},
	{ID: "CA-MCGILL", Name: "McGill University", IP: "132.206.44.69", City: "Montreal", Country: "CA", Lat: 45.5048, Lon: -73.5772, Category: "AM-Edu", IsAnycast: false},
	{ID: "CA-UBC", Name: "University of British Columbia", IP: "142.103.1.1", City: "Vancouver", Country: "CA", Lat: 49.2606, Lon: -123.2460, Category: "AM-Edu", IsAnycast: false},
	{ID: "MX-UNAM", Name: "UNAM Mexico City", IP: "132.248.108.221", City: "Mexico City", Country: "MX", Lat: 19.3322, Lon: -99.1870, Category: "AM-Edu", IsAnycast: false},
	{ID: "BR-USP", Name: "Universidade de Sao Paulo", IP: "200.144.235.134", City: "Sao Paulo", Country: "BR", Lat: -23.5614, Lon: -46.7308, Category: "AM-Edu", IsAnycast: false},
	{ID: "BR-UNICAMP", Name: "UNICAMP Campinas", IP: "143.106.2.2", City: "Campinas", Country: "BR", Lat: -22.8184, Lon: -47.0647, Category: "AM-Edu", IsAnycast: false},
	{ID: "CL-UCHILE", Name: "Universidad de Chile", IP: "200.89.70.3", City: "Santiago", Country: "CL", Lat: -33.4443, Lon: -70.6509, Category: "AM-Edu", IsAnycast: false},
	{ID: "JP-WIDE", Name: "WIDE Project Tokyo", IP: "203.178.139.57", City: "Tokyo", Country: "JP", Lat: 35.6581, Lon: 139.7414, Category: "AP-Infra", IsAnycast: false},
	{ID: "JP-JAIST", Name: "JAIST Ishikawa", IP: "150.65.7.130", City: "Nomi", Country: "JP", Lat: 36.4444, Lon: 136.5928, Category: "AP-Edu", IsAnycast: false},
	{ID: "KR-KAIST", Name: "KAIST Daejeon", IP: "210.117.237.2", City: "Daejeon", Country: "KR", Lat: 36.3721, Lon: 127.3604, Category: "AP-Edu", IsAnycast: false},
	{ID: "KR-SNU", Name: "Seoul National University", IP: "147.46.80.1", City: "Seoul", Country: "KR", Lat: 37.4599, Lon: 126.9519, Category: "AP-Edu", IsAnycast: false},
	{ID: "SG-NUS", Name: "National University of Singapore", IP: "137.132.123.4", City: "Singapore", Country: "SG", Lat: 1.2966, Lon: 103.7764, Category: "AP-Edu", IsAnycast: false},
	{ID: "HK-HKU", Name: "University of Hong Kong", IP: "147.8.2.3", City: "Hong Kong", Country: "HK", Lat: 22.2830, Lon: 114.1371, Category: "AP-Edu", IsAnycast: false},
	{ID: "TW-NTU", Name: "National Taiwan University", IP: "140.112.8.116", City: "Taipei", Country: "TW", Lat: 25.0173, Lon: 121.5398, Category: "AP-Edu", IsAnycast: false},
	{ID: "CN-TSINGHUA", Name: "Tsinghua University", IP: "166.111.8.30", City: "Beijing", Country: "CN", Lat: 40.0000, Lon: 116.3267, Category: "AP-Edu", IsAnycast: false},
	{ID: "CN-USTC", Name: "USTC Hefei", IP: "202.38.95.110", City: "Hefei", Country: "CN", Lat: 31.8381, Lon: 117.2692, Category: "AP-Edu", IsAnycast: false},
	{ID: "IN-IITB", Name: "IIT Bombay", IP: "103.21.125.129", City: "Mumbai", Country: "IN", Lat: 19.1334, Lon: 72.9133, Category: "AP-Edu", IsAnycast: false},
	{ID: "AU-UNIMELB", Name: "University of Melbourne", IP: "203.21.130.1", City: "Melbourne", Country: "AU", Lat: -37.7983, Lon: 144.9610, Category: "AP-Edu", IsAnycast: false},
	{ID: "AU-ANU", Name: "Australian National University", IP: "150.203.1.10", City: "Canberra", Country: "AU", Lat: -35.2777, Lon: 149.1185, Category: "AP-Edu", IsAnycast: false},
	{ID: "NZ-AUCKLAND", Name: "University of Auckland", IP: "130.216.190.29", City: "Auckland", Country: "NZ", Lat: -36.8523, Lon: 174.7691, Category: "AP-Edu", IsAnycast: false},
	{ID: "IL-TECHNION", Name: "Technion Haifa", IP: "132.68.1.9", City: "Haifa", Country: "IL", Lat: 32.7775, Lon: 35.0217, Category: "MEA-Edu", IsAnycast: false},
	{ID: "ZA-UCT", Name: "University of Cape Town", IP: "137.158.159.192", City: "Cape Town", Country: "ZA", Lat: -33.9577, Lon: 18.4612, Category: "MEA-Edu", IsAnycast: false},
	{ID: "ES-ULL", Name: "Universidad de La Laguna", IP: "193.145.100.5", City: "San Cristobal de La Laguna", Country: "ES", Lat: 28.4818, Lon: -16.3198, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-ULPGC", Name: "Universidad de Las Palmas de Gran Canaria", IP: "193.145.138.146", City: "Las Palmas de Gran Canaria", Country: "ES", Lat: 28.0725, Lon: -15.4519, Category: "ES-Edu", IsAnycast: false},
	{ID: "ES-UJI", Name: "Universitat Jaume I", IP: "150.128.98.233", City: "Castellon de la Plana", Country: "ES", Lat: 39.9942, Lon: -0.0689, Category: "ES-Edu", IsAnycast: false},
	{ID: "CH-EPFL", Name: "EPFL Lausanne", IP: "128.178.211.3", City: "Lausanne", Country: "CH", Lat: 46.5191, Lon: 6.5668, Category: "EU-Edu", IsAnycast: false},
	{ID: "GB-CAMBRIDGE", Name: "University of Cambridge", IP: "128.232.0.19", City: "Cambridge", Country: "GB", Lat: 52.2053, Lon: 0.1218, Category: "EU-Edu", IsAnycast: false},
	{ID: "DE-KIT", Name: "Karlsruhe Institute of Technology", IP: "129.13.186.65", City: "Karlsruhe", Country: "DE", Lat: 49.0119, Lon: 8.4170, Category: "EU-Edu", IsAnycast: false},
	{ID: "IT-GARR-BA", Name: "Consortium GARR Mirror Bari", IP: "90.147.160.70", City: "Bari", Country: "IT", Lat: 41.1171, Lon: 16.8719, Category: "EU-Infra", IsAnycast: false},
	{ID: "NO-UIO", Name: "University of Oslo", IP: "129.240.118.130", City: "Oslo", Country: "NO", Lat: 59.9399, Lon: 10.7219, Category: "EU-Edu", IsAnycast: false},
	{ID: "NL-UVA", Name: "University of Amsterdam", IP: "146.50.97.211", City: "Amsterdam", Country: "NL", Lat: 52.3558, Lon: 4.9553, Category: "EU-Edu", IsAnycast: false},
	{ID: "US-UWASH", Name: "University of Washington", IP: "128.208.1.193", City: "Seattle", Country: "US", Lat: 47.6553, Lon: -122.3035, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-PRINCETON", Name: "Princeton University", IP: "128.112.136.67", City: "Princeton", Country: "US", Lat: 40.3431, Lon: -74.6551, Category: "AM-Edu", IsAnycast: false},
	{ID: "US-CALTECH", Name: "Caltech Pasadena", IP: "131.215.242.9", City: "Pasadena", Country: "US", Lat: 34.1377, Lon: -118.1253, Category: "AM-Edu", IsAnycast: false},
	{ID: "AU-APNIC", Name: "APNIC Brisbane", IP: "203.119.102.40", City: "Brisbane", Country: "AU", Lat: -27.4792, Lon: 153.0156, Category: "AP-Infra", IsAnycast: false},
	{ID: "DE-HETZNER-FSN", Name: "Hetzner Online Falkenstein", IP: "78.46.170.2", City: "Falkenstein", Country: "DE", Lat: 50.4779, Lon: 12.3713, Category: "EU-DC", IsAnycast: false},
	{ID: "DE-HETZNER-NBG", Name: "Hetzner Online Nuremberg", IP: "78.47.119.196", City: "Nuremberg", Country: "DE", Lat: 49.4521, Lon: 11.0767, Category: "EU-DC", IsAnycast: false},
	{ID: "FI-HETZNER-HEL", Name: "Hetzner Online Helsinki", IP: "95.217.255.81", City: "Helsinki", Country: "FI", Lat: 60.1699, Lon: 24.9384, Category: "EU-DC", IsAnycast: false},
	{ID: "FR-OVH-RBX", Name: "OVHcloud Roubaix", IP: "141.95.207.211", City: "Roubaix", Country: "FR", Lat: 50.6927, Lon: 3.1778, Category: "EU-DC", IsAnycast: false},
	{ID: "DE-LEASEWEB-FRA", Name: "Leaseweb Frankfurt", IP: "37.58.58.140", City: "Frankfurt", Country: "DE", Lat: 50.1109, Lon: 8.6821, Category: "EU-DC", IsAnycast: false},
	{ID: "NL-LEASEWEB-AMS", Name: "Leaseweb Amsterdam", IP: "5.79.108.33", City: "Amsterdam", Country: "NL", Lat: 52.3676, Lon: 4.9041, Category: "EU-DC", IsAnycast: false},
	{ID: "ES-TELEFONICA-DNS", Name: "Telefonica Espana RIMA Madrid", IP: "80.58.61.250", City: "Madrid", Country: "ES", Lat: 40.4168, Lon: -3.7038, Category: "ES-ISP", IsAnycast: false},
	{ID: "ES-TELEFONICA-DNS2", Name: "Telefonica Espana RIMA", IP: "80.58.61.254", City: "Madrid", Country: "ES", Lat: 40.4168, Lon: -3.7038, Category: "ES-ISP", IsAnycast: false},
	{ID: "ES-REDIRIS", Name: "RedIRIS Madrid (FTP)", IP: "130.206.1.5", City: "Madrid", Country: "ES", Lat: 40.4401, Lon: -3.6889, Category: "ES-Edu", IsAnycast: false},
	{ID: "ANY-CLOUDFLARE-1", Name: "Cloudflare DNS 1.1.1.1", IP: "1.1.1.1", City: "Anycast", Country: "US", Lat: 0.0000, Lon: 0.0000, Category: "Anycast", IsAnycast: true},
	{ID: "ANY-GOOGLE-8", Name: "Google Public DNS 8.8.8.8", IP: "8.8.8.8", City: "Anycast", Country: "US", Lat: 0.0000, Lon: 0.0000, Category: "Anycast", IsAnycast: true},
	{ID: "ANY-QUAD9", Name: "Quad9 DNS 9.9.9.9", IP: "9.9.9.9", City: "Anycast", Country: "CH", Lat: 0.0000, Lon: 0.0000, Category: "Anycast", IsAnycast: true},
	{ID: "ANY-OPENDNS", Name: "Cisco OpenDNS 208.67.222.222", IP: "208.67.222.222", City: "Anycast", Country: "US", Lat: 0.0000, Lon: 0.0000, Category: "Anycast", IsAnycast: true},
	{ID: "ANY-ROOT-A", Name: "A-Root DNS Server", IP: "198.41.0.4", City: "Anycast", Country: "US", Lat: 0.0000, Lon: 0.0000, Category: "Anycast", IsAnycast: true},
	{ID: "ANY-ROOT-K", Name: "K-Root DNS Server (RIPE)", IP: "193.0.14.129", City: "Anycast", Country: "NL", Lat: 0.0000, Lon: 0.0000, Category: "Anycast", IsAnycast: true},
	{ID: "ANY-ROOT-L", Name: "L-Root DNS Server (ICANN)", IP: "199.7.83.42", City: "Anycast", Country: "US", Lat: 0.0000, Lon: 0.0000, Category: "Anycast", IsAnycast: true},
	{ID: "ANY-CLOUDFLARE-2", Name: "Cloudflare DNS 1.0.0.1", IP: "1.0.0.1", City: "Anycast", Country: "US", Lat: 0.0000, Lon: 0.0000, Category: "Anycast", IsAnycast: true},
}

func haversineKm(lat1, lon1, lat2, lon2 float64) float64 {
	const R = 6371.0
	p1 := lat1 * math.Pi / 180.0
	p2 := lat2 * math.Pi / 180.0
	dp := (lat2 - lat1) * math.Pi / 180.0
	dl := (lon2 - lon1) * math.Pi / 180.0
	a := math.Sin(dp/2)*math.Sin(dp/2) + math.Cos(p1)*math.Cos(p2)*math.Sin(dl/2)*math.Sin(dl/2)
	return 2 * R * math.Asin(math.Sqrt(a))
}

func percentile(sorted []float64, p float64) float64 {
	if len(sorted) == 0 {
		return 0
	}
	if len(sorted) == 1 {
		return sorted[0]
	}
	idx := (p / 100.0) * float64(len(sorted)-1)
	lo := int(math.Floor(idx))
	hi := int(math.Ceil(idx))
	if lo == hi {
		return sorted[lo]
	}
	frac := idx - float64(lo)
	return sorted[lo]*(1-frac) + sorted[hi]*frac
}

func main() {
	concurrency := flag.Int("concurrency", 4, "Number of concurrent IP queries")
	timeoutSec := flag.Int("timeout", 12, "Per-IP timeout in seconds")
	delayMs := flag.Int("delay-ms", 120, "Polite pacing delay between job launches (ms)")
	jsonOut := flag.String("json-out", "", "Optional path to save full JSON results for Go/Android parity")
	strict := flag.Bool("strict", false, "Exit non-zero if accuracy thresholds are not met")
	flag.Parse()

	total := len(groundTruthTargets)
	fmt.Printf("========================================================================\n")
	fmt.Printf("  RASTREADOR BENCHMARK 100+ GROUND-TRUTH IP VERIFICATION (Go CLI Engine)\n")
	fmt.Printf("  Targets: %d | Concurrency: %d | Timeout: %ds\n", total, *concurrency, *timeoutSec)
	fmt.Printf("========================================================================\n")

	results := make([]BenchmarkResult, total)
	sem := make(chan struct{}, *concurrency)
	var wg sync.WaitGroup
	var mu sync.Mutex
	completed := 0
	startAll := time.Now()

	for i, target := range groundTruthTargets {
		if *delayMs > 0 && i > 0 {
			time.Sleep(time.Duration(*delayMs) * time.Millisecond)
		}
		wg.Add(1)
		sem <- struct{}{}
		go func(idx int, t GroundTruthTarget) {
			defer wg.Done()
			defer func() { <-sem }()

			ctx, cancel := context.WithTimeout(context.Background(), time.Duration(*timeoutSec)*time.Second)
			defer cancel()

			t0 := time.Now()
			info, err := recon.QueryIP(ctx, t.IP)
			dur := time.Since(t0).Milliseconds()

			res := BenchmarkResult{
				Target:     t,
				DurationMs: dur,
			}
			if err != nil {
				res.ErrMsg = err.Error()
			} else if info == nil {
				res.ErrMsg = "nil IPInfo"
			} else {
				res.GotLat = info.Latitude
				res.GotLon = info.Longitude
				res.GotCity = info.City
				res.GotCountry = info.CountryCode
				res.GotASN = info.ASN
				res.GotASOrg = info.ASOrg
				res.GotFacility = info.Facility
				res.GotPTR = info.Hostname
				res.GotAnycast = info.IsAnycast
				res.PrecisionKm = info.PrecisionKm
				res.Indicators = info.Indicators

				if info.Latitude != 0 || info.Longitude != 0 {
					res.Success = true
					if !t.IsAnycast {
						res.ErrorKm = haversineKm(t.Lat, t.Lon, info.Latitude, info.Longitude)
					}
				} else {
					res.ErrMsg = "zero coordinates (0,0)"
				}
			}

			results[idx] = res
			mu.Lock()
			completed++
			if completed%20 == 0 || completed == total {
				fmt.Printf("  Progress: %d / %d (%.1fs elapsed)\n", completed, total, time.Since(startAll).Seconds())
			}
			mu.Unlock()
		}(i, target)
	}
	wg.Wait()

	// Aggregate metrics
	var unicastAll []BenchmarkResult
	var unicastOK []BenchmarkResult
	var anycastAll []BenchmarkResult
	anycastDetected := 0
	totalSuccess := 0

	for _, r := range results {
		if r.Success {
			totalSuccess++
		}
		if r.Target.IsAnycast {
			anycastAll = append(anycastAll, r)
			if r.GotAnycast {
				anycastDetected++
			}
		} else {
			unicastAll = append(unicastAll, r)
			if r.Success {
				unicastOK = append(unicastOK, r)
			}
		}
	}

	errs := make([]float64, len(unicastOK))
	sumErr := 0.0
	le5, le25, le50, le100 := 0, 0, 0, 0
	for i, r := range unicastOK {
		errs[i] = r.ErrorKm
		sumErr += r.ErrorKm
		if r.ErrorKm <= 5.0 {
			le5++
		}
		if r.ErrorKm <= 25.0 {
			le25++
		}
		if r.ErrorKm <= 50.0 {
			le50++
		}
		if r.ErrorKm <= 100.0 {
			le100++
		}
	}
	sort.Float64s(errs)

	meanErr := 0.0
	if len(errs) > 0 {
		meanErr = sumErr / float64(len(errs))
	}
	medErr := percentile(errs, 50)
	p75Err := percentile(errs, 75)
	p90Err := percentile(errs, 90)
	p95Err := percentile(errs, 95)
	succRate := 100.0 * float64(totalSuccess) / float64(total)
	uCount := float64(len(unicastOK))
	if uCount == 0 {
		uCount = 1
	}

	fmt.Printf("\n=========================== SUMMARY METRICS ============================\n")
	fmt.Printf("  Total Tested:      %d (%d Unicast + %d Anycast controls)\n", total, len(unicastAll), len(anycastAll))
	fmt.Printf("  Success Rate:      %d / %d (%.1f%%)\n", totalSuccess, total, succRate)
	fmt.Printf("  Unicast Valid:     %d / %d\n", len(unicastOK), len(unicastAll))
	fmt.Printf("  Median Error:      %.2f km\n", medErr)
	fmt.Printf("  Mean Error:        %.2f km\n", meanErr)
	fmt.Printf("  P75 Error:         %.2f km\n", p75Err)
	fmt.Printf("  P90 Error:         %.2f km\n", p90Err)
	fmt.Printf("  P95 Error:         %.2f km\n", p95Err)
	fmt.Printf("  <= 5 km:           %d / %d (%.1f%%)\n", le5, len(unicastOK), 100.0*float64(le5)/uCount)
	fmt.Printf("  <= 25 km:          %d / %d (%.1f%%)\n", le25, len(unicastOK), 100.0*float64(le25)/uCount)
	fmt.Printf("  <= 50 km:          %d / %d (%.1f%%)\n", le50, len(unicastOK), 100.0*float64(le50)/uCount)
	fmt.Printf("  <= 100 km:         %d / %d (%.1f%%)\n", le100, len(unicastOK), 100.0*float64(le100)/uCount)
	fmt.Printf("  Anycast Detected:  %d / %d (%.1f%%)\n", anycastDetected, len(anycastAll), 100.0*float64(anycastDetected)/math.Max(1, float64(len(anycastAll))))
	fmt.Printf("  Elapsed Time:      %.1fs\n", time.Since(startAll).Seconds())

	// Per-category breakdown
	catMap := make(map[string][]float64)
	for _, r := range unicastOK {
		catMap[r.Target.Category] = append(catMap[r.Target.Category], r.ErrorKm)
	}
	cats := make([]string, 0, len(catMap))
	for c := range catMap {
		cats = append(cats, c)
	}
	sort.Strings(cats)
	fmt.Printf("\n------------------------ PER-CATEGORY BREAKDOWN ------------------------\n")
	fmt.Printf("  %-12s | %5s | %10s | %10s | %8s\n", "Category", "Count", "Median km", "P90 km", "<=50km %")
	for _, c := range cats {
		vals := catMap[c]
		sort.Float64s(vals)
		c50 := 0
		for _, v := range vals {
			if v <= 50.0 {
				c50++
			}
		}
		fmt.Printf("  %-12s | %5d | %10.2f | %10.2f | %7.1f%%\n", c, len(vals), percentile(vals, 50), percentile(vals, 90), 100.0*float64(c50)/float64(len(vals)))
	}

	// Anycast details
	fmt.Printf("\n-------------------------- ANYCAST CONTROLS ----------------------------\n")
	for _, r := range anycastAll {
		fmt.Printf("  %-18s | %-15s | Anycast=%-5v | Got=(%.3f, %.3f) %-12s | Prec=±%.1fkm\n",
			r.Target.ID, r.Target.IP, r.GotAnycast, r.GotLat, r.GotLon, r.GotCity, r.PrecisionKm)
	}

	// Worst 10 Unicast outliers
	sortedOutliers := make([]BenchmarkResult, len(unicastOK))
	copy(sortedOutliers, unicastOK)
	sort.Slice(sortedOutliers, func(i, j int) bool {
		return sortedOutliers[i].ErrorKm > sortedOutliers[j].ErrorKm
	})
	fmt.Printf("\n------------------------ WORST 10 UNICAST OUTLIERS ---------------------\n")
	limit := 10
	if len(sortedOutliers) < limit {
		limit = len(sortedOutliers)
	}
	for i := 0; i < limit; i++ {
		r := sortedOutliers[i]
		ind := strings.Join(r.Indicators, "; ")
		if len(ind) > 100 {
			ind = ind[:100] + "..."
		}
		fmt.Printf("  %2d. %-16s | %-15s | GT=%-14s (%s) -> Got=%-14s (%s) | Err=%7.1f km | Prec=±%.1fkm | Fac=%s | PTR=%s\n",
			i+1, r.Target.ID, r.Target.IP, r.Target.City, r.Target.Country, r.GotCity, r.GotCountry,
			r.ErrorKm, r.PrecisionKm, r.GotFacility, r.GotPTR)
		if ind != "" {
			fmt.Printf("      Indicators: %s\n", ind)
		}
	}

	// Failed lookups if any
	var failed []BenchmarkResult
	for _, r := range results {
		if !r.Success {
			failed = append(failed, r)
		}
	}
	if len(failed) > 0 {
		fmt.Printf("\n--------------------------- FAILED LOOKUPS -----------------------------\n")
		for _, r := range failed {
			fmt.Printf("  %-16s | %-15s | Err=%s\n", r.Target.ID, r.Target.IP, r.ErrMsg)
		}
	}

	if *jsonOut != "" {
		raw, err := json.MarshalIndent(results, "", "  ")
		if err != nil {
			fmt.Fprintf(os.Stderr, "failed to marshal JSON: %v\n", err)
			os.Exit(1)
		}
		if err := os.WriteFile(*jsonOut, raw, 0644); err != nil {
			fmt.Fprintf(os.Stderr, "failed to write JSON to %s: %v\n", *jsonOut, err)
			os.Exit(1)
		}
		fmt.Printf("\nSaved detailed Go benchmark results to %s\n", *jsonOut)
	}

	if *strict {
		ok := true
		if total < 100 {
			fmt.Fprintf(os.Stderr, "FAIL: total targets %d < 100\n", total)
			ok = false
		}
		if succRate < 95.0 {
			fmt.Fprintf(os.Stderr, "FAIL: success rate %.1f%% < 95%%\n", succRate)
			ok = false
		}
		if medErr > 25.0 {
			fmt.Fprintf(os.Stderr, "FAIL: median error %.2f km > 25 km\n", medErr)
			ok = false
		}
		pct50 := 100.0 * float64(le50) / uCount
		if pct50 < 75.0 {
			fmt.Fprintf(os.Stderr, "FAIL: <=50km rate %.1f%% < 75%%\n", pct50)
			ok = false
		}
		if len(anycastAll) > 0 && float64(anycastDetected)/float64(len(anycastAll)) < 0.75 {
			fmt.Fprintf(os.Stderr, "FAIL: anycast detection %d/%d < 75%%\n", anycastDetected, len(anycastAll))
			ok = false
		}
		if !ok {
			os.Exit(1)
		}
	}
}
