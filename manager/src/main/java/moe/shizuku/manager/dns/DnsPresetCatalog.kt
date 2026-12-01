package moe.shizuku.manager.dns

/** Public DNS-over-TLS profiles; hostnames and filtering categories are adapted from ADNS. */
internal data class DnsPreset(
    val name: String,
    val hostname: String,
    val description: String,
    val blocksAds: Boolean? = null,
    val blocksMalware: Boolean? = null,
    val familyFiltering: Boolean? = null,
)

internal object DnsPresetCatalog {
    val presets = listOf(
        DnsPreset("Cloudflare Standard", "one.one.one.one", "Standard Cloudflare DNS-over-TLS", false, false, false),
        DnsPreset("Cloudflare Security", "security.cloudflare-dns.com", "Cloudflare profile with malware blocking", false, true, false),
        DnsPreset("Cloudflare Family", "family.cloudflare-dns.com", "Cloudflare profile with malware and adult content filtering", false, true, true),
        DnsPreset("AdGuard Default", "dns.adguard-dns.com", "AdGuard profile with ad and tracker filtering", true, true, false),
        DnsPreset("AdGuard Family", "family.adguard-dns.com", "AdGuard profile with family filtering and Safe Search", true, true, true),
        DnsPreset("AdGuard Non-Filtering", "unfiltered.adguard-dns.com", "Unfiltered AdGuard DNS servers"),
        DnsPreset("Quad9 Secured", "dns.quad9.net", "Quad9 profile with malware blocking", false, true, false),
        DnsPreset("Quad9 Secured with ECS", "dns11.quad9.net", "Quad9 malware blocking with EDNS Client Subnet"),
        DnsPreset("Quad9 Unsecured", "dns10.quad9.net", "Quad9 without threat blocking"),
        DnsPreset("OpenDNS Standard", "dns.opendns.com", "Standard OpenDNS resolver"),
        DnsPreset("OpenDNS FamilyShield", "dns.familyshield.opendns.com", "OpenDNS profile with adult content filtering"),
        DnsPreset("DNSforge Normal", "dnsforge.de", "DNSforge profile with ad, tracker, and malware filtering"),
        DnsPreset("DNSforge Clean", "clean.dnsforge.de", "DNSforge profile with family filtering and Safe Search"),
        DnsPreset("DNSforge Hard", "hard.dnsforge.de", "DNSforge stricter profile with ad, tracker, and malware filtering"),
        DnsPreset("DNSforge Blank", "blank.dnsforge.de", "DNSforge resolver without filtering"),
        DnsPreset("HaGeZi Root", "root.hagezi.org", "HaGeZi profile with ad, tracker, and malware filtering"),
        DnsPreset("HaGeZi Wurzn", "wurzn.hagezi.org", "HaGeZi profile with ad, tracker, and malware filtering"),
        DnsPreset("HaGeZi Juuri", "juuri.hagezi.org", "HaGeZi profile with ad, tracker, and malware filtering"),
        DnsPreset("HaGeZi CTIF", "ctif.hagezi.org", "HaGeZi profile focused on malware blocking"),
        DnsPreset("Google DNS", "dns.google", "Standard Google DNS-over-TLS", false, false, false),
        DnsPreset("CleanBrowsing Family", "family-filter-dns.cleanbrowsing.org", "Safe Search and family filtering", false, false, true),
        DnsPreset("Mullvad DNS", "dns.mullvad.net", "Mullvad standard encrypted DNS", false, false, false),
        DnsPreset("Mullvad Adblock", "adblock.dns.mullvad.net", "Mullvad profile with ad and tracker blocking", true, null, false),
        DnsPreset("Mullvad Family", "family.dns.mullvad.net", "Mullvad family filtering profile", null, null, true),
        DnsPreset("Control D Free", "p0.freedns.controld.com", "Control D free unfiltered DNS", false, false, false),
        DnsPreset("DNS.SB", "dot.sb", "DNS.SB DNS-over-TLS resolver"),
        DnsPreset("LibreDNS", "dot.libredns.gr", "LibreDNS resolver with ad blocking", true, null, false),
    )
}
