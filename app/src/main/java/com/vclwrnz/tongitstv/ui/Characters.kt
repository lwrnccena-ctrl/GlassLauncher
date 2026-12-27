package com.vclwrnz.tongitstv.ui

import android.graphics.BitmapFactory
import com.vclwrnz.tongitstv.game.Profile
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke

/** A player's look. Profile pictures are anime faces in assets/avatars (named after the player, lowercase); the drawn face is only a fallback. */
class Persona(
    val name: String,
    val bg: Long, val skin: Long, val hair: Long, val shirt: Long,
    val style: Int,                  // 0 = short, 1 = long, 2 = bun, 3 = cap, 4 = bald, 5 = afro
    val beard: Boolean = false,
    val glasses: Boolean = false,
    val family: Boolean = true,      // family members chat warmly; everyone else trash-talks like a casino regular
    val photo: ImageBitmap? = null,  // an online player's own picture
)

val YOU = Persona("You", 0xFF3A2F6B, 0xFFE0AC69, 0xFF2B1B10, 0xFFF2C14E, 0)

/** The opponents: the family first, then the casino regulars. Two sit with you each time the game opens (never the same two as last time). */
val ROSTER = listOf(
    Persona("Merly", 0xFF5E2A4A, 0xFFE0AC69, 0xFF3A2A22, 0xFFE8639A, 2, glasses = true),            // mother
    Persona("Carlos", 0xFF1F3A6B, 0xFFC68642, 0xFF2B2B2B, 0xFF3B82F6, 0, beard = true),            // father
    Persona("Lwrnz", 0xFF1E4D3A, 0xFFF1C27D, 0xFF111111, 0xFFEF8A2E, 3),                           // 22-year-old guy
    Persona("Magda", 0xFF3B2A5E, 0xFFFFDBAC, 0xFF4A2C17, 0xFF8E5CD6, 1),                           // girl
    Persona("Mizche", 0xFF5E3A2A, 0xFF8D5524, 0xFF111111, 0xFFF2C14E, 5),                          // girl
    Persona("Kaylot", 0xFF1F5E5E, 0xFFE0AC69, 0xFF7A3E1D, 0xFF2E9B5F, 2),                          // girl
    Persona("Bogsie", 0xFF4B3A5C, 0xFFE0AC69, 0xFFBDBDBD, 0xFFD98BB0, 2, glasses = true),   // grandmother (lola)

    // Not family: casino regulars with their own (cheekier, trash-talking) way of speaking.
    Persona("Dante", 0xFF3A3A1F, 0xFFC68642, 0xFF9AA5B1, 0xFFB8860B, 4, beard = true, glasses = true, family = false),   // old casino hand
    Persona("Jolo", 0xFF1F2A5E, 0xFF8D5524, 0xFF111111, 0xFF9AA5B1, 3, beard = true, family = false),                    // street-smart
    Persona("Vic", 0xFF2A2A3A, 0xFFFFDBAC, 0xFF2B1B10, 0xFF5E6B8A, 0, glasses = true, family = false),                   // lawyer
    Persona("Tonyo", 0xFF1F5E3A, 0xFFE0AC69, 0xFF111111, 0xFFEF8A2E, 4, family = false),                                 // coach
    Persona("Lea", 0xFF2A5E5E, 0xFFE0AC69, 0xFF3A1F10, 0xFF1AA6A6, 2, glasses = true, family = false),                   // nurse
)

/** The VIPs: they sit ONLY at the super hardcore (1,000,000 bet) table. Optional photo: assets/avatars/<name lowercase>.jpg (192x192). */
val VIP_NAMES = listOf("Dominic", "Cassius", "Maximus", "Celeste", "Seraphina", "Isadora")
val VIPS = listOf(
    Persona("Dominic", 0xFF1A2A1A, 0xFFFFDBAC, 0xFF111111, 0xFF14532D, 3, beard = false, glasses = false, family = false),
    Persona("Cassius", 0xFF10222B, 0xFFFFDBAC, 0xFF2B1B10, 0xFF1E293B, 0, beard = false, glasses = true, family = false),
    Persona("Maximus", 0xFF2A1A0A, 0xFF8D5524, 0xFF111111, 0xFFB8860B, 4, beard = true, glasses = false, family = false),
    Persona("Celeste", 0xFF1E2B4B, 0xFFFFDBAC, 0xFF9AA5B1, 0xFF60A5FA, 2, beard = false, glasses = false, family = false),
    Persona("Seraphina", 0xFF3A1F4B, 0xFFFFDBAC, 0xFF2B1B10, 0xFF7C3AED, 1, beard = false, glasses = false, family = false),
    Persona("Isadora", 0xFF1F3B3B, 0xFFF1C27D, 0xFF7A3E1D, 0xFF0D9488, 1, beard = false, glasses = false, family = false),
)

/** VIP table talk (Taglish, calm and expensive). */
private val vipFlavor: Map<Say, List<String>> = mapOf(
    Say.WIN to listOf("Walang kupas, ala eh. 💎", "Klase ang panalo. 🥂", "Ganyan ang VIP. 😎"),
    Say.LOSE to listOf("Barya lang 'yan. 💰", "Nagpapalamig lang ako. 😎", "Sa susunod, doble. 🥂"),
    Say.QUIP to listOf("Taasan pa natin ang taya? 🥂", "Kalmado lang. Kalkulado ko na. 🧠", "Bilang ko lahat ng baraha. 🧐"),
    Say.FIGHT to listOf("Labanan ng matatalino. 🧠", "Tara, ipakita mo ang kamay mo. 😎"),
    Say.SAPAWED to listOf("Matalino ka rin pala. 🧐", "Hmm, interesante. 🧐"),
)

/** What an opponent says out loud (shown in a speech bubble next to them). */
enum class Say { TAKE, TAKE_YOURS, MELD, SAPAW, SAPAWED, FIGHT, WIN, LOSE, QUIP }

private val baseLines = mapOf(
    Say.TAKE to listOf("Akin na 'to! 😏", "Salamat sa dump, ha! 😋", "Kuha ko 'to, ala eh! 😎"),
    Say.MELD to listOf("Ayan, nailatag ko na! 🔥", "Tingnan mo 'to! ✨", "Ayos 'to, ala eh! 😎"),
    Say.SAPAW to listOf("Sapaw! Dagdag ko 'to! 😈", "Dagdag lang, ha! 😜", "Sakto, sapaw 'yan! 👌"),
    Say.SAPAWED to listOf("Hala, nasapaw ako! 😅", "Aray ko, ala eh! 🙈", "Sapaw ka rin, ha! 😤"),
    Say.FIGHT to listOf("LABAN! 💪", "Laban tayo! 😤", "Kaya mo 'to, eh? 😏"),
    Say.WIN to listOf("Panalo ako, ala eh! 🎉", "Ako na naman! 😎", "Ang dali lang 'to! 🏆"),
    Say.LOSE to listOf("Aray! Talo na naman! 😭", "Sayang, eh! 😩", "Bawi ako sa susunod! 😤"),
    Say.QUIP to listOf("Hmm... ano kaya 'to? 🤔", "Ang hirap nito, eh! 😅", "Sana swertihin ako! 🍀"),
)

/** Non-family opponents use these instead: cheeky casino trash talk, not warm family chat. */
private val rivalLines = mapOf(
    Say.TAKE to listOf("Akin na 'to, ala eh! 😏", "Salamat sa regalo! 🎁", "Dinump mo? Akin 'yan! 🤑"),
    Say.MELD to listOf("Cha-ching! 💰", "Ayan, nailatag na! 🃏", "Iyak ka na! 😎"),
    Say.SAPAW to listOf("Libre lang 'to! 🏠", "Dagdag ko lang, ha! 😈", "Sapaw ka, ala eh! 😜"),
    Say.SAPAWED to listOf("Ang tapang mo, ha... 🧐", "Hindi 'yan maganda, eh! 😒", "Tatandaan ko 'yan. 😠"),
    Say.FIGHT to listOf("Ipakita mo ang kaya mo! 🥊", "Fold ka na o harapin mo ako! 😤", "Taya na lahat! 🔥"),
    Say.WIN to listOf("Bayad na! 💸", "Ang dali lang, eh! 🥱", "Ako ang may bahay, ako ang panalo! 🏆"),
    Say.LOSE to listOf("Dinaya 'to, ala eh! 🙄", "Swerte lang 'yan! 😒", "Sa susunod, akin ka na! 😤"),
    Say.QUIP to listOf("Poker face muna. 😐", "Interesante... 🧐", "Swerte ka ba ngayon? 🍀"),
)

/** Each character adds a few lines in their own voice. */
private val flavor: Map<String, Map<Say, List<String>>> = mapOf(
    "Merly" to mapOf(
        Say.TAKE to listOf("Anak, akin na 'yan! 😘"), Say.WIN to listOf("Nanay ang panalo, ala eh! 👩‍👧"),
        Say.LOSE to listOf("Naku, anak! 😅"), Say.QUIP to listOf("Kumain ka na ba, anak? 🍚"),
    ),
    "Carlos" to mapOf(
        Say.FIGHT to listOf("Laban, anak! 💪"), Say.WIN to listOf("Tatay mo 'to, ala eh! 😎"),
        Say.QUIP to listOf("Diskarte lang 'yan, eh! 🤓"), Say.LOSE to listOf("Hay, bawi ako! 😤"),
    ),
    "Lwrnz" to mapOf(
        Say.WIN to listOf("Easy lang, ala eh! 😎🔥"), Say.FIGHT to listOf("Tara na! 🚀"),
        Say.LOSE to listOf("Rematch tayo, eh! 😤"), Say.QUIP to listOf("Pre... 😅"),
    ),
    "Magda" to mapOf(
        Say.WIN to listOf("Yehey, panalo ako! 💃✨"), Say.LOSE to listOf("Hmp! Talo na naman! 😤💔"),
        Say.QUIP to listOf("Kinakabahan ako! 🙈"),
    ),
    "Mizche" to mapOf(
        Say.WIN to listOf("Panalo, ala eh! 💅🎉"), Say.LOSE to listOf("Charot, next na! 🤪"),
        Say.QUIP to listOf("Wait, nag-iisip pa ako! 🧠"),
    ),
    "Kaylot" to mapOf(
        Say.WIN to listOf("Yehey, panalo! 🥳"), Say.LOSE to listOf("Hala, ayoko na! 😭"),
        Say.QUIP to listOf("Hala, kaba ko! 😬"),
    ),
    "Dante" to mapOf(
        Say.WIN to listOf("Apatnapung taon na ako sa mesa. 🎰"), Say.LOSE to listOf("Swerte lang ng baguhan, iho. 😏"),
        Say.QUIP to listOf("Naamoy ko ang bluff mo, eh. 👃"), Say.FIGHT to listOf("Tara, bata. 😎"),
    ),
    "Jolo" to mapOf(
        Say.WIN to listOf("Pre, ang bilis ko, ala eh! ⚡"), Say.LOSE to listOf("Pasensya na, pre. 🤝😤"),
        Say.QUIP to listOf("Diskarte ng kalye. 😏"), Say.FIGHT to listOf("Sige, pustahan! 💵"),
    ),
    "Vic" to mapOf(
        Say.WIN to listOf("Ang hatol ng korte: panalo ako. ⚖️"), Say.LOSE to listOf("Mag-aapela ako. 📜"),
        Say.SAPAWED to listOf("Tutol ako, ala eh! 🧑‍⚖️"), Say.QUIP to listOf("Pinag-aaralan ko pa... 🧐"),
    ),
    "Tonyo" to mapOf(
        Say.WIN to listOf("Ganyan ang laro! 📣🏆"), Say.LOSE to listOf("Balik sa training! 🏋️"),
        Say.QUIP to listOf("Tutok lang, tutok lang! 📣"), Say.MELD to listOf("Laro ng taon 'yan, ala eh! 🙌"),
    ),
    "Lea" to mapOf(
        Say.WIN to listOf("Utos ng doktor: panalo ako. 🩺"), Say.LOSE to listOf("Huminga ka nang malalim... 😮‍💨"),
        Say.QUIP to listOf("Tingnan natin ang pulso mo, eh. 💓"), Say.SAPAWED to listOf("Ang sakit niyon! 🩹"),
    ),
)

/** Bogsie, the grandmother, speaks only Tagalog in her own gentle voice. Her lines never mix with the shared ones. */
private val bogsieLines = mapOf(
    Say.TAKE to listOf("Akin na 'yan, apo! 😊", "Salamat sa ibinigay mo, apo! 🥰"),
    Say.MELD to listOf("Ayan, nailatag ko na, apo! 😊", "Tingnan mo 'to, apo! 🥰"),
    Say.SAPAW to listOf("Dagdag ko dito, apo! 😊", "Sakto dito, apo! 🥰"),
    Say.SAPAWED to listOf("Ay naku, nasapawan ako! 😅", "Naku, nakakahiya naman! 😅"),
    Say.FIGHT to listOf("Sige, subukan natin, apo! 😊", "Sige, laban tayo, apo! 💪"),
    Say.WIN to listOf("Nanalo ako! Salamat sa Diyos! 🙏", "Ay, panalo ako, ala eh! Ang saya! 🥰", "Panalo ako, apo! 🎉"),
    Say.LOSE to listOf("Ay, natalo ako. Sayang, eh! 😅", "Ayos lang, bawi na lang sa susunod! 🥰"),
    Say.QUIP to listOf("Hmm, ano kaya 'to? 🤔", "Kumain ka na ba, apo? 🍚", "Ingat ka sa laro, apo! 🙏"),
)

/** When an opponent takes the card YOU dumped. */
private val takeYoursLines = listOf("Kaulaga mo! 😂", "Kaulaga mo, hahaha! 🤣", "Kaulaga mo, ha! 😆")
private val bogsieTakeYours = listOf("Kaulaga mo, apo! 🥰", "Kaulaga mo, apo, hahaha! 😆")

fun Persona.line(k: Say): String =
    if (k == Say.TAKE_YOURS) (if (name == "Bogsie") bogsieTakeYours else takeYoursLines).random()
    else if (name == "Bogsie") (bogsieLines[k] ?: emptyList()).random()
    else (((if (family) baseLines else rivalLines)[k] ?: emptyList()) + ((flavor[name]?.get(k) ?: (if (name in VIP_NAMES) vipFlavor[k] else null)) ?: emptyList())).random()

/** Anime profile pictures in assets/avatars/<name>.jpg (192x192). Each is decoded once and kept, so drawing is cheap on a TV. */
private val avatarCache = HashMap<String, ImageBitmap?>()

@Composable
private fun rememberAvatar(name: String): ImageBitmap? {
    val ctx = LocalContext.current
    return remember(name) {
        avatarCache.getOrPut(name.lowercase()) {
            try {
                ctx.assets.open("avatars/${name.lowercase()}.jpg").use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            } catch (_: Exception) { null }
        }
    }
}

/** Decodes one avatar file (e.g. "lea.jpg") into the cache ahead of time, so the first table has no hitch. */
internal fun preloadAvatar(ctx: android.content.Context, file: String) {
    avatarCache.getOrPut(file.substringBeforeLast('.')) {
        try { ctx.assets.open("avatars/$file").use { BitmapFactory.decodeStream(it)?.asImageBitmap() } } catch (_: Exception) { null }
    }
}

@Composable
fun Portrait(c: Persona, modifier: Modifier = Modifier) {
    val photo = c.photo
    if (photo != null) {
        Image(photo, c.name, modifier.clipToBounds(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low)
        return
    }
    if (c.name == YOU.name) {   // your own picture, if you chose one in the profile
        val mine = Profile.picture
        if (mine != null) {
            Image(mine, c.name, modifier.clipToBounds(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low)
            return
        }
    }
    val avatar = rememberAvatar(c.name)
    if (avatar != null) {
        Image(avatar, c.name, modifier.clipToBounds(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low)
        return
    }
    // No picture file for this name: fall back to the drawn face.
    Canvas(modifier.clipToBounds()) {
        val w = size.width
        val h = size.height
        val skin = Color(c.skin)
        val shade = skin.copy(red = skin.red * 0.85f, green = skin.green * 0.85f, blue = skin.blue * 0.85f)
        val hair = Color(c.hair)
        val dark = Color(0xFF1A1210)
        drawRect(Color(c.bg))
        if (c.style == 5) drawCircle(hair, w * .30f, Offset(w * .5f, h * .36f))
        if (c.style == 1) drawRoundRect(hair, Offset(w * .22f, h * .22f), Size(w * .56f, h * .62f), CornerRadius(w * .2f))
        drawRoundRect(Color(c.shirt), Offset(w * .12f, h * .70f), Size(w * .76f, h * .6f), CornerRadius(w * .3f))
        drawRect(shade, Offset(w * .42f, h * .56f), Size(w * .16f, h * .18f))
        drawOval(skin, Offset(w * .29f, h * .20f), Size(w * .42f, h * .46f))
        if (c.style != 4) drawArc(hair, 180f, 180f, true, Offset(w * .27f, h * .16f), Size(w * .46f, h * .34f))
        if (c.style == 3) {
            drawArc(Color(c.shirt), 180f, 180f, true, Offset(w * .26f, h * .14f), Size(w * .48f, h * .30f))
            drawRoundRect(Color(c.shirt), Offset(w * .26f, h * .29f), Size(w * .60f, h * .05f), CornerRadius(w * .02f))
        }
        if (c.style == 2) drawCircle(hair, w * .10f, Offset(w * .5f, h * .14f))
        if (c.beard) drawArc(hair, 0f, 180f, true, Offset(w * .31f, h * .36f), Size(w * .38f, h * .30f))
        drawCircle(dark, w * .028f, Offset(w * .41f, h * .42f))
        drawCircle(dark, w * .028f, Offset(w * .59f, h * .42f))
        if (c.glasses) {
            drawCircle(dark, w * .065f, Offset(w * .41f, h * .42f), style = Stroke(w * .012f))
            drawCircle(dark, w * .065f, Offset(w * .59f, h * .42f), style = Stroke(w * .012f))
            drawLine(dark, Offset(w * .475f, h * .42f), Offset(w * .525f, h * .42f), w * .012f)
        }
        drawArc(Color(0xFF8A2F2F), 20f, 140f, false, Offset(w * .42f, h * .50f), Size(w * .16f, h * .09f), style = Stroke(w * .018f))
    }
}
