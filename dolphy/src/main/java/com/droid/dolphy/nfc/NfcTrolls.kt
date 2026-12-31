package com.droid.dolphy.nfc

import androidx.annotation.StringRes
import com.droid.dolphy.DolphyStrings
import com.droid.dolphy.R

data class NfcTroll(
    val name: String,
    @StringRes val descriptionRes: Int,
    val url: String
) {
    val description: String
        get() = DolphyStrings.get(descriptionRes)
}

val NFC_TROLLS = listOf(
    NfcTroll("RickRoll", R.string.troll_rickroll, "https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
    NfcTroll("Fake Update (Win10)", R.string.troll_fake_win10, "https://fakeupdate.net/win10ue/"),
    NfcTroll("PC Fake Update", R.string.troll_fake_pc, "https://dushusir.com/fake/"),
    NfcTroll("z0r.de", R.string.troll_z0r, "https://z0r.de/1"),
    NfcTroll("Prank Owl", R.string.troll_prank_owl, "https://www.prankowl.com/"),
    NfcTroll("MonkeyType", R.string.troll_monkeytype, "https://monkeytype.com"),
    NfcTroll("Akinator (EN)", R.string.troll_akinator, "https://en.akinator.com"),
    NfcTroll("Pointer Troll", R.string.troll_pointer, "https://pointerpointer.com/"),
    NfcTroll("Google Gravity", R.string.troll_google_gravity, "https://mrdoob.com/projects/chromeexperiments/google-gravity/"),
    NfcTroll("Internet Map", R.string.troll_internet_map, "https://internet-map.net/"),
    NfcTroll("Crash Browser", R.string.troll_crash_browser, "https://crashsafari.com"),
    NfcTroll("The Annoying Site", R.string.troll_annoying_site, "https://theannoyingsite.com/"),
    NfcTroll("Shit In A Box", R.string.troll_shit_box, "https://www.shitexpress.com/"),
    NfcTroll("Unfair Mario", R.string.troll_unfair_mario, "https://www.unfair-mario.com/"),
    NfcTroll("Wayback Machine", R.string.troll_wayback, "https://archive.org/web/"),
    NfcTroll("10 Fast Fingers", R.string.troll_fast_fingers, "https://10fastfingers.com/"),
    NfcTroll("HackTyper", R.string.troll_hacktyper, "https://hacktyper.net/"),
    NfcTroll("Geoguesser", R.string.troll_geoguessr, "https://www.geoguessr.com/"),
    NfcTroll("ASCII Archive", R.string.troll_ascii, "https://www.asciiart.eu/"),
    NfcTroll("Floating QR", R.string.troll_floating_qr, "https://floating-qr.com/"),
    NfcTroll("MD5 Generator", R.string.troll_md5, "https://www.md5hashgenerator.com/"),
    NfcTroll("Random Person", R.string.troll_random_person, "https://thispersondoesnotexist.com/"),
    NfcTroll("101 Useful Sites", R.string.troll_101_sites, "https://101usefulsites.com/"),
    NfcTroll("Mobile Update", R.string.troll_mobile_update, "https://fakeupdate.net/mobile/"),
    NfcTroll("Water Google", R.string.troll_water_google, "https://elgoog.im/underwater/"),
    NfcTroll("Google Eastereggs", R.string.troll_google_eastereggs, "https://elgoog.im/"),
    NfcTroll("Random Useless Site", R.string.troll_useless_site, "https://theuselessweb.com/"),
    NfcTroll("Minesweeper", R.string.troll_minesweeper, "https://onesquareminesweeper.com/"),
    NfcTroll("The Red Button", R.string.troll_red_button, "https://www.i-am-bored.com/the-red-button/"),
    NfcTroll("Emkei's Mailer", R.string.troll_emkei, "https://emke.cz/"),
    NfcTroll("GTAV Geoguesser", R.string.troll_gtav_geoguessr, "https://gta-geoguessr.com/"),
    NfcTroll("Idiot Tribute", R.string.troll_idiot_tribute, "https://the-idiot-test.com/")
)
