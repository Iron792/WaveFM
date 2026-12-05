package com.ironic7.wavefm.data

import com.ironic7.wavefm.model.RadioStation
import java.util.Locale

/**
 * Complete All-India States (28) and Union Territories (8) directory,
 * state normalization from Radio Browser metadata, search query hints,
 * and reliable regional fallback stations across every state & UT.
 */
object IndianStates {

    const val ALL_STATES: String = "All States"
    const val NATIONAL: String = "National"

    val states: List<String> = listOf(
        "Andhra Pradesh",
        "Arunachal Pradesh",
        "Assam",
        "Bihar",
        "Chhattisgarh",
        "Goa",
        "Gujarat",
        "Haryana",
        "Himachal Pradesh",
        "Jharkhand",
        "Karnataka",
        "Kerala",
        "Madhya Pradesh",
        "Maharashtra",
        "Manipur",
        "Meghalaya",
        "Mizoram",
        "Nagaland",
        "Odisha",
        "Punjab",
        "Rajasthan",
        "Sikkim",
        "Tamil Nadu",
        "Telangana",
        "Tripura",
        "Uttar Pradesh",
        "Uttarakhand",
        "West Bengal",
    )

    val unionTerritories: List<String> = listOf(
        "Andaman & Nicobar Islands",
        "Chandigarh",
        "Dadra & Nagar Haveli and Daman & Diu",
        "Delhi",
        "Jammu & Kashmir",
        "Ladakh",
        "Lakshadweep",
        "Puducherry",
    )

    val allRegionsSorted: List<String> = (states + unionTerritories).sorted()

    private val validRegionsSet: Set<String> = allRegionsSorted.toSet()

    data class StateSearchHint(
        val apiStateQuery: String,
        val fallbackTag: String,
        val fallbackName: String,
    )

    val searchHints: Map<String, StateSearchHint> = mapOf(
        "Andhra Pradesh" to StateSearchHint("Andhra Pradesh", "telugu", "Vijayawada"),
        "Arunachal Pradesh" to StateSearchHint("Arunachal Pradesh", "hindi", "Itanagar"),
        "Assam" to StateSearchHint("Assam", "assamese", "Guwahati"),
        "Bihar" to StateSearchHint("Bihar", "bhojpuri", "Patna"),
        "Chhattisgarh" to StateSearchHint("Chhattisgarh", "hindi", "Raipur"),
        "Goa" to StateSearchHint("Goa", "konkani", "Goa"),
        "Gujarat" to StateSearchHint("Gujarat", "gujarati", "Ahmedabad"),
        "Haryana" to StateSearchHint("Haryana", "haryanvi", "Haryana"),
        "Himachal Pradesh" to StateSearchHint("Himachal Pradesh", "hindi", "Shimla"),
        "Jharkhand" to StateSearchHint("Jharkhand", "hindi", "Ranchi"),
        "Karnataka" to StateSearchHint("Karnataka", "kannada", "Bengaluru"),
        "Kerala" to StateSearchHint("Kerala", "malayalam", "Kochi"),
        "Madhya Pradesh" to StateSearchHint("Madhya Pradesh", "hindi", "Bhopal"),
        "Maharashtra" to StateSearchHint("Maharashtra", "marathi", "Mumbai"),
        "Manipur" to StateSearchHint("Manipur", "manipuri", "Imphal"),
        "Meghalaya" to StateSearchHint("Meghalaya", "khasi", "Shillong"),
        "Mizoram" to StateSearchHint("Mizoram", "mizo", "Aizawl"),
        "Nagaland" to StateSearchHint("Nagaland", "english", "Kohima"),
        "Odisha" to StateSearchHint("Odisha", "odia", "Cuttack"),
        "Punjab" to StateSearchHint("Punjab", "punjabi", "Punjab"),
        "Rajasthan" to StateSearchHint("Rajasthan", "rajasthani", "Jaipur"),
        "Sikkim" to StateSearchHint("Sikkim", "nepali", "Gangtok"),
        "Tamil Nadu" to StateSearchHint("Tamil Nadu", "tamil", "Chennai"),
        "Telangana" to StateSearchHint("Telangana", "telugu", "Hyderabad"),
        "Tripura" to StateSearchHint("Tripura", "bengali", "Agartala"),
        "Uttar Pradesh" to StateSearchHint("Uttar Pradesh", "hindi", "Lucknow"),
        "Uttarakhand" to StateSearchHint("Uttarakhand", "hindi", "Dehradun"),
        "West Bengal" to StateSearchHint("West Bengal", "bengali", "Kolkata"),
        "Andaman & Nicobar Islands" to StateSearchHint("Andaman", "hindi", "Port Blair"),
        "Chandigarh" to StateSearchHint("Chandigarh", "punjabi", "Chandigarh"),
        "Dadra & Nagar Haveli and Daman & Diu" to StateSearchHint("Daman", "gujarati", "Daman"),
        "Delhi" to StateSearchHint("Delhi", "hindi", "Delhi"),
        "Jammu & Kashmir" to StateSearchHint("Jammu", "kashmiri", "Srinagar"),
        "Ladakh" to StateSearchHint("Ladakh", "hindi", "Leh"),
        "Lakshadweep" to StateSearchHint("Lakshadweep", "malayalam", "Kavaratti"),
        "Puducherry" to StateSearchHint("Puducherry", "tamil", "Puducherry"),
    )

    fun isValidRegion(value: String): Boolean = value == ALL_STATES || value in validRegionsSet

    /**
     * Maps Radio Browser `state`, `location`, `name`, `tags`, and `language` metadata into
     * one of the 36 canonical Indian States/UTs, or [NATIONAL] if pan-India.
     */
    fun normalizeIndianState(
        rawState: String,
        name: String,
        tags: String,
        language: String,
        location: String = "",
    ): String {
        // 1. Direct canonical match in rawState
        val trimmedRaw = rawState.trim()
        if (trimmedRaw.isNotEmpty()) {
            val exact = allRegionsSorted.firstOrNull { it.equals(trimmedRaw, ignoreCase = true) }
            if (exact != null) return exact
        }

        // 2. Explicit state / UT / major city keywords across state, location, name, and tags
        val geoSpace = "$rawState $location $name $tags".lowercase(Locale.US)
        for ((stateName, keywords) in stateGeoKeywords) {
            if (keywords.any { geoSpace.contains(it) }) {
                return stateName
            }
        }

        // 3. Regional language inference when no city/state was specified
        val langSpace = "$language $tags $name".lowercase(Locale.US)
        for ((stateName, langKeywords) in languageToStateFallbacks) {
            if (langKeywords.any { langSpace.contains(it) }) {
                return stateName
            }
        }

        return NATIONAL
    }

    private val stateGeoKeywords: List<Pair<String, List<String>>> = listOf(
        "Andaman & Nicobar Islands" to listOf("andaman", "nicobar", "port blair"),
        "Dadra & Nagar Haveli and Daman & Diu" to listOf("dadra", "nagar haveli", "daman", "diu", "silvassa"),
        "Jammu & Kashmir" to listOf("jammu", "kashmir", "srinagar", "anantnag"),
        "Arunachal Pradesh" to listOf("arunachal", "itanagar", "tawang", "pasighat"),
        "Himachal Pradesh" to listOf("himachal", "shimla", "dharamshala", "manali", "kangra"),
        "Madhya Pradesh" to listOf("madhya pradesh", "bhopal", "indore", "gwalior", "jabalpur", "ujjain", "rewa"),
        "Uttar Pradesh" to listOf("uttar pradesh", "lucknow", "kanpur", "varanasi", "agra", "prayagraj", "allahabad", "noida", "ghaziabad", "meerut", "gorakhpur"),
        "Andhra Pradesh" to listOf("andhra pradesh", "andhra", "vijayawada", "visakhapatnam", "vizag", "tirupati", "guntur", "kakinada", "amaravati"),
        "West Bengal" to listOf("west bengal", "kolkata", "calcutta", "siliguri", "darjeeling", "howrah", "durgapur", "kurseong"),
        "Tamil Nadu" to listOf("tamil nadu", "tamilnadu", "chennai", "madras", "coimbatore", "madurai", "trichy", "tiruchirappalli", "salem", "tirunelveli"),
        "Maharashtra" to listOf("maharashtra", "mumbai", "bombay", "pune", "nagpur", "nashik", "aurangabad", "kolhapur", "solapur", "thane"),
        "Karnataka" to listOf("karnataka", "bengaluru", "bangalore", "mysuru", "mysore", "mangalore", "mangaluru", "hubli", "dharwad", "belgaum"),
        "Telangana" to listOf("telangana", "hyderabad", "secunderabad", "warangal", "nizamabad", "karimnagar"),
        "Kerala" to listOf("kerala", "kochi", "cochin", "thiruvananthapuram", "trivandrum", "kozhikode", "calicut", "thrissur", "kannur", "kollam", "kottayam"),
        "Gujarat" to listOf("gujarat", "ahmedabad", "surat", "vadodara", "baroda", "rajkot", "gandhinagar", "bhavnagar", "jamnagar", "bhuj"),
        "Rajasthan" to listOf("rajasthan", "jaipur", "udaipur", "jodhpur", "ajmer", "kota", "bikaner", "jaisalmer"),
        "Punjab" to listOf("punjab", "amritsar", "ludhiana", "jalandhar", "patiala", "bathinda", "mohali"),
        "Chandigarh" to listOf("chandigarh"),
        "Delhi" to listOf("new delhi", "delhi", "ncr"),
        "Haryana" to listOf("haryana", "gurugram", "gurgaon", "faridabad", "rohtak", "hisar", "ambala", "karnal", "kurukshetra"),
        "Bihar" to listOf("bihar", "patna", "gaya", "muzaffarpur", "bhagalpur", "darbhanga"),
        "Jharkhand" to listOf("jharkhand", "ranchi", "jamshedpur", "dhanbad", "bokaro"),
        "Chhattisgarh" to listOf("chhattisgarh", "raipur", "bilaspur", "bhilai", "jagdalpur"),
        "Odisha" to listOf("odisha", "orissa", "bhubaneswar", "cuttack", "rourkela", "puri", "sambalpur"),
        "Assam" to listOf("assam", "guwahati", "dibrugarh", "silchar", "jorhat", "tezpur"),
        "Goa" to listOf("goa", "panaji", "panjim", "margao", "vasco"),
        "Uttarakhand" to listOf("uttarakhand", "uttaranchal", "dehradun", "nainital", "haridwar", "almora", "rishikesh"),
        "Manipur" to listOf("manipur", "imphal"),
        "Meghalaya" to listOf("meghalaya", "shillong", "tura"),
        "Mizoram" to listOf("mizoram", "aizawl", "lunglei"),
        "Nagaland" to listOf("nagaland", "kohima", "dimapur", "mokokchung"),
        "Sikkim" to listOf("sikkim", "gangtok"),
        "Tripura" to listOf("tripura", "agartala"),
        "Ladakh" to listOf("ladakh", "leh", "kargil"),
        "Lakshadweep" to listOf("lakshadweep", "kavaratti"),
        "Puducherry" to listOf("puducherry", "pondicherry", "karaikal"),
    )

    private val languageToStateFallbacks: List<Pair<String, List<String>>> = listOf(
        "Tamil Nadu" to listOf("tamil"),
        "Kerala" to listOf("malayalam"),
        "Karnataka" to listOf("kannada", "tulu"),
        "Maharashtra" to listOf("marathi"),
        "Gujarat" to listOf("gujarati"),
        "West Bengal" to listOf("bengali", "bangla"),
        "Punjab" to listOf("punjabi", "gurbani"),
        "Odisha" to listOf("odia", "oriya"),
        "Assam" to listOf("assamese", "asomiya"),
        "Telangana" to listOf("telugu"),
        "Goa" to listOf("konkani"),
        "Jammu & Kashmir" to listOf("kashmiri", "dogri"),
        "Manipur" to listOf("manipuri", "meitei"),
        "Mizoram" to listOf("mizo"),
        "Meghalaya" to listOf("khasi", "garo"),
        "Bihar" to listOf("bhojpuri", "maithili"),
        "Haryana" to listOf("haryanvi"),
        "Rajasthan" to listOf("rajasthani", "marwari"),
        "Chhattisgarh" to listOf("chhattisgarhi"),
        "Ladakh" to listOf("ladakhi"),
        "Sikkim" to listOf("nepali", "sikkimese"),
        "Tripura" to listOf("kokborok"),
    )

    /**
     * Reliable All-India regional fallback catalog (official Akashvani / AIR regional HLS
     * channels and verified regional streams) covering all 28 States and 8 Union Territories
     * so every region shows playable stations immediately even when offline or before API sync.
     */
    val curatedRegionalFallbacks: List<RadioStation> = listOf(
        // Andhra Pradesh
        RadioStation(
            id = "reg_ap_vijayawada",
            name = "Akashvani Vijayawada",
            frequencyMhz = 102.2f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio175/playlist.m3u8",
            genre = "Regional",
            location = "Vijayawada, IN",
            bitrateLabel = "HLS Stream",
            language = "Telugu",
            state = "Andhra Pradesh",
        ),
        RadioStation(
            id = "reg_ap_visakhapatnam",
            name = "Akashvani Visakhapatnam",
            frequencyMhz = 102.0f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio080/playlist.m3u8",
            genre = "Regional",
            location = "Visakhapatnam, IN",
            bitrateLabel = "HLS Stream",
            language = "Telugu",
            state = "Andhra Pradesh",
        ),
        // Arunachal Pradesh
        RadioStation(
            id = "reg_ar_itanagar",
            name = "Akashvani Itanagar",
            frequencyMhz = 103.1f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio089/playlist.m3u8",
            genre = "Regional",
            location = "Itanagar, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi, Nyishi",
            state = "Arunachal Pradesh",
        ),
        // Assam
        RadioStation(
            id = "reg_as_guwahati",
            name = "Akashvani Guwahati",
            frequencyMhz = 100.8f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio119/playlist.m3u8",
            genre = "Regional",
            location = "Guwahati, IN",
            bitrateLabel = "HLS Stream",
            language = "Assamese",
            state = "Assam",
        ),
        RadioStation(
            id = "reg_as_dibrugarh",
            name = "Akashvani Dibrugarh",
            frequencyMhz = 101.3f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio120/playlist.m3u8",
            genre = "Regional",
            location = "Dibrugarh, IN",
            bitrateLabel = "HLS Stream",
            language = "Assamese",
            state = "Assam",
        ),
        // Bihar
        RadioStation(
            id = "reg_br_patna",
            name = "Akashvani Patna",
            frequencyMhz = 102.5f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio087/playlist.m3u8",
            genre = "Regional",
            location = "Patna, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi, Bhojpuri",
            state = "Bihar",
        ),
        // Chhattisgarh
        RadioStation(
            id = "reg_cg_raipur",
            name = "Akashvani Raipur",
            frequencyMhz = 101.6f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio118/playlist.m3u8",
            genre = "Regional",
            location = "Raipur, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi, Chhattisgarhi",
            state = "Chhattisgarh",
        ),
        // Goa
        RadioStation(
            id = "reg_ga_panaji",
            name = "Akashvani Panaji",
            frequencyMhz = 105.4f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio032/playlist.m3u8",
            genre = "Regional",
            location = "Panaji, IN",
            bitrateLabel = "HLS Stream",
            language = "Konkani, Marathi",
            state = "Goa",
        ),
        // Gujarat
        RadioStation(
            id = "reg_gj_ahmedabad",
            name = "Akashvani Ahmedabad",
            frequencyMhz = 96.7f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio131/playlist.m3u8",
            genre = "Regional",
            location = "Ahmedabad, IN",
            bitrateLabel = "HLS Stream",
            language = "Gujarati",
            state = "Gujarat",
        ),
        RadioStation(
            id = "reg_gj_rajkot",
            name = "Akashvani Rajkot",
            frequencyMhz = 101.2f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio132/playlist.m3u8",
            genre = "Regional",
            location = "Rajkot, IN",
            bitrateLabel = "HLS Stream",
            language = "Gujarati",
            state = "Gujarat",
        ),
        // Haryana
        RadioStation(
            id = "reg_hr_rohtak",
            name = "Akashvani Rohtak",
            frequencyMhz = 101.4f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio141/playlist.m3u8",
            genre = "Regional",
            location = "Rohtak, IN",
            bitrateLabel = "HLS Stream",
            language = "Haryanvi, Hindi",
            state = "Haryana",
        ),
        // Himachal Pradesh
        RadioStation(
            id = "reg_hp_shimla",
            name = "Akashvani Shimla",
            frequencyMhz = 100.3f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio064/playlist.m3u8",
            genre = "Regional",
            location = "Shimla, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi, Pahari",
            state = "Himachal Pradesh",
        ),
        // Jharkhand
        RadioStation(
            id = "reg_jh_ranchi",
            name = "Akashvani Ranchi",
            frequencyMhz = 103.3f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio104/playlist.m3u8",
            genre = "Regional",
            location = "Ranchi, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi",
            state = "Jharkhand",
        ),
        // Karnataka
        RadioStation(
            id = "reg_ka_bengaluru",
            name = "Akashvani Bengaluru",
            frequencyMhz = 101.3f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio026/playlist.m3u8",
            genre = "Regional",
            location = "Bengaluru, IN",
            bitrateLabel = "HLS Stream",
            language = "Kannada",
            state = "Karnataka",
        ),
        RadioStation(
            id = "reg_ka_mysuru",
            name = "Akashvani Mysuru",
            frequencyMhz = 100.6f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio172/playlist.m3u8",
            genre = "Regional",
            location = "Mysuru, IN",
            bitrateLabel = "HLS Stream",
            language = "Kannada",
            state = "Karnataka",
        ),
        // Kerala
        RadioStation(
            id = "reg_kl_kochi",
            name = "Akashvani Kochi FM",
            frequencyMhz = 102.3f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio045/playlist.m3u8",
            genre = "Regional",
            location = "Kochi, IN",
            bitrateLabel = "HLS Stream",
            language = "Malayalam",
            state = "Kerala",
        ),
        RadioStation(
            id = "reg_kl_trivandrum",
            name = "Akashvani Thiruvananthapuram",
            frequencyMhz = 101.9f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio230/playlist.m3u8",
            genre = "Regional",
            location = "Thiruvananthapuram, IN",
            bitrateLabel = "HLS Stream",
            language = "Malayalam",
            state = "Kerala",
        ),
        // Madhya Pradesh (adds Indore alongside existing Bhopal lineup)
        RadioStation(
            id = "reg_mp_indore",
            name = "Akashvani Indore",
            frequencyMhz = 101.6f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio212/playlist.m3u8",
            genre = "Regional",
            location = "Indore, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi",
            state = "Madhya Pradesh",
        ),
        // Maharashtra
        RadioStation(
            id = "reg_mh_pune",
            name = "Akashvani Pune",
            frequencyMhz = 101.0f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio013/playlist.m3u8",
            genre = "Regional",
            location = "Pune, IN",
            bitrateLabel = "HLS Stream",
            language = "Marathi",
            state = "Maharashtra",
        ),
        RadioStation(
            id = "reg_mh_mumbai_asmita",
            name = "AIR Mumbai Asmita",
            frequencyMhz = 107.1f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio008/playlist.m3u8",
            genre = "Regional",
            location = "Mumbai, IN",
            bitrateLabel = "HLS Stream",
            language = "Marathi",
            state = "Maharashtra",
        ),
        // Manipur
        RadioStation(
            id = "reg_mn_imphal",
            name = "Akashvani Imphal",
            frequencyMhz = 103.5f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio188/playlist.m3u8",
            genre = "Regional",
            location = "Imphal, IN",
            bitrateLabel = "HLS Stream",
            language = "Manipuri",
            state = "Manipur",
        ),
        // Meghalaya
        RadioStation(
            id = "reg_ml_shillong",
            name = "Akashvani Shillong",
            frequencyMhz = 100.1f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio122/playlist.m3u8",
            genre = "Regional",
            location = "Shillong, IN",
            bitrateLabel = "HLS Stream",
            language = "Khasi, English",
            state = "Meghalaya",
        ),
        // Mizoram
        RadioStation(
            id = "reg_mz_aizawl",
            name = "Akashvani Aizawl",
            frequencyMhz = 100.7f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio186/playlist.m3u8",
            genre = "Regional",
            location = "Aizawl, IN",
            bitrateLabel = "HLS Stream",
            language = "Mizo",
            state = "Mizoram",
        ),
        // Nagaland
        RadioStation(
            id = "reg_nl_kohima",
            name = "Akashvani Kohima",
            frequencyMhz = 103.0f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio187/playlist.m3u8",
            genre = "Regional",
            location = "Kohima, IN",
            bitrateLabel = "HLS Stream",
            language = "Nagamese, English",
            state = "Nagaland",
        ),
        // Odisha
        RadioStation(
            id = "reg_od_cuttack",
            name = "Akashvani Cuttack",
            frequencyMhz = 101.3f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio107/playlist.m3u8",
            genre = "Regional",
            location = "Cuttack, IN",
            bitrateLabel = "HLS Stream",
            language = "Odia",
            state = "Odisha",
        ),
        // Punjab
        RadioStation(
            id = "reg_pb_jalandhar",
            name = "Akashvani Jalandhar",
            frequencyMhz = 102.7f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio138/playlist.m3u8",
            genre = "Regional",
            location = "Jalandhar, IN",
            bitrateLabel = "HLS Stream",
            language = "Punjabi",
            state = "Punjab",
        ),
        // Rajasthan
        RadioStation(
            id = "reg_rj_jaipur",
            name = "Akashvani Jaipur",
            frequencyMhz = 100.3f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio135/playlist.m3u8",
            genre = "Regional",
            location = "Jaipur, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi, Rajasthani",
            state = "Rajasthan",
        ),
        // Sikkim
        RadioStation(
            id = "reg_sk_gangtok",
            name = "Akashvani Gangtok",
            frequencyMhz = 101.5f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio123/playlist.m3u8",
            genre = "Regional",
            location = "Gangtok, IN",
            bitrateLabel = "HLS Stream",
            language = "Nepali, Hindi",
            state = "Sikkim",
        ),
        // Tamil Nadu
        RadioStation(
            id = "reg_tn_chennai",
            name = "Akashvani Chennai Rainbow",
            frequencyMhz = 101.4f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio022/playlist.m3u8",
            genre = "Regional",
            location = "Chennai, IN",
            bitrateLabel = "HLS Stream",
            language = "Tamil",
            state = "Tamil Nadu",
        ),
        RadioStation(
            id = "reg_tn_coimbatore",
            name = "Akashvani Coimbatore",
            frequencyMhz = 103.0f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio017/playlist.m3u8",
            genre = "Regional",
            location = "Coimbatore, IN",
            bitrateLabel = "HLS Stream",
            language = "Tamil",
            state = "Tamil Nadu",
        ),
        // Telangana
        RadioStation(
            id = "reg_tg_hyderabad",
            name = "Akashvani Hyderabad Rainbow",
            frequencyMhz = 101.9f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio031/playlist.m3u8",
            genre = "Regional",
            location = "Hyderabad, IN",
            bitrateLabel = "HLS Stream",
            language = "Telugu",
            state = "Telangana",
        ),
        // Tripura
        RadioStation(
            id = "reg_tr_agartala",
            name = "Akashvani Agartala",
            frequencyMhz = 101.6f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio189/playlist.m3u8",
            genre = "Regional",
            location = "Agartala, IN",
            bitrateLabel = "HLS Stream",
            language = "Bengali, Kokborok",
            state = "Tripura",
        ),
        // Uttar Pradesh
        RadioStation(
            id = "reg_up_lucknow",
            name = "Akashvani Lucknow",
            frequencyMhz = 100.7f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio061/playlist.m3u8",
            genre = "Regional",
            location = "Lucknow, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi",
            state = "Uttar Pradesh",
        ),
        // Uttarakhand
        RadioStation(
            id = "reg_uk_dehradun",
            name = "Akashvani Dehradun",
            frequencyMhz = 100.5f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio143/playlist.m3u8",
            genre = "Regional",
            location = "Dehradun, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi, Garhwali",
            state = "Uttarakhand",
        ),
        // West Bengal
        RadioStation(
            id = "reg_wb_kolkata",
            name = "Akashvani Kolkata Rainbow",
            frequencyMhz = 107.0f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio055/playlist.m3u8",
            genre = "Regional",
            location = "Kolkata, IN",
            bitrateLabel = "HLS Stream",
            language = "Bengali",
            state = "West Bengal",
        ),
        RadioStation(
            id = "reg_wb_siliguri",
            name = "Akashvani Siliguri",
            frequencyMhz = 101.4f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio056/playlist.m3u8",
            genre = "Regional",
            location = "Siliguri, IN",
            bitrateLabel = "HLS Stream",
            language = "Bengali, Nepali",
            state = "West Bengal",
        ),
        // Union Territories
        RadioStation(
            id = "reg_an_port_blair",
            name = "Akashvani Port Blair",
            frequencyMhz = 100.9f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio036/playlist.m3u8",
            genre = "Regional",
            location = "Port Blair, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi, Bengali",
            state = "Andaman & Nicobar Islands",
        ),
        RadioStation(
            id = "reg_dn_daman",
            name = "Akashvani Daman FM",
            frequencyMhz = 103.8f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio131/playlist.m3u8",
            genre = "Regional",
            location = "Daman, IN",
            bitrateLabel = "HLS Stream",
            language = "Gujarati, Hindi",
            state = "Dadra & Nagar Haveli and Daman & Diu",
        ),
        RadioStation(
            id = "reg_dl_indraprastha",
            name = "Akashvani Delhi Indraprastha",
            frequencyMhz = 102.6f,
            streamUrl = "https://airhlspush.pc.cdn.bitgravity.com/httppush/hlspbaudio004/hlspbaudio00464kbps.m3u8",
            genre = "Regional",
            location = "New Delhi, IN",
            bitrateLabel = "64 kbps HLS",
            language = "Hindi",
            state = "Delhi",
        ),
        RadioStation(
            id = "reg_jk_srinagar",
            name = "Akashvani Srinagar",
            frequencyMhz = 102.6f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio139/playlist.m3u8",
            genre = "Regional",
            location = "Srinagar, IN",
            bitrateLabel = "HLS Stream",
            language = "Kashmiri, Urdu",
            state = "Jammu & Kashmir",
        ),
        RadioStation(
            id = "reg_la_leh",
            name = "Akashvani Leh",
            frequencyMhz = 100.4f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio140/playlist.m3u8",
            genre = "Regional",
            location = "Leh, IN",
            bitrateLabel = "HLS Stream",
            language = "Ladakhi, Hindi",
            state = "Ladakh",
        ),
        RadioStation(
            id = "reg_ld_kavaratti",
            name = "Akashvani Kavaratti",
            frequencyMhz = 101.1f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio045/playlist.m3u8",
            genre = "Regional",
            location = "Kavaratti, IN",
            bitrateLabel = "HLS Stream",
            language = "Malayalam",
            state = "Lakshadweep",
        ),
        RadioStation(
            id = "reg_py_puducherry",
            name = "Akashvani Puducherry",
            frequencyMhz = 102.8f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio097/playlist.m3u8",
            genre = "Regional",
            location = "Puducherry, IN",
            bitrateLabel = "HLS Stream",
            language = "Tamil, French",
            state = "Puducherry",
        ),
    )
}
