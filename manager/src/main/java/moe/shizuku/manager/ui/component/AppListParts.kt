package moe.shizuku.manager.ui.component

import android.Manifest
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material3.Icon
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.ui.compose.BounceDefaults
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.bounceScale
import moe.shizuku.manager.utils.UserHandleCompat

/**
 * The pictures the two app screens share: a filter chip that carries its own count, the
 * count badge inside it, app icons, the state chip and the centred block the empty states
 * are built from. They live here rather than in either screen because Apps and Manage are
 * the same list about different questions, and they should not drift apart.
 */

/**
 * In-memory cache for app labels and icons to eliminate scrolling jank/lag.
 *
 * Icons are keyed by the package *and* the size they were decoded at. A package name on its own
 * is not enough: the same app is drawn at 40dp in a list row, larger on a detail header and small
 * in a dense grid, and one bitmap shared between them is either upscaled to fuzz or downscaled to
 * wasted memory, depending on which caller touched it first. The size in the key means each
 * surface gets a bitmap at the resolution it asked for.
 *
 * The cache is bounded by bytes rather than by entries, because an entry is not one size any
 * more: at three-times density a 40dp icon is about 57 KB, so a fixed count of 150 could quietly
 * hold several screens' worth of large icons.
 */
object AppIconCache {
    /** The size an icon is decoded at when a caller does not say, matching the default row icon. */
    const val DEFAULT_ICON_SIZE_PX = 96

    private const val ICON_CACHE_BYTES = 16 * 1024 * 1024

    private val iconCache = object : android.util.LruCache<String, ImageBitmap>(ICON_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            value.width * value.height * 4
    }
    private val labelCache = android.util.LruCache<String, String>(2000)

    private fun iconKey(packageName: String, sizePx: Int): String = "$packageName@$sizePx"

    fun getLabel(pm: PackageManager, pi: PackageInfo): String {
        val cached = labelCache.get(pi.packageName)
        if (cached != null) return cached
        val label = runCatching { pi.applicationInfo?.loadLabel(pm)?.toString() }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: pi.packageName
        labelCache.put(pi.packageName, label)
        return label
    }

    fun preloadLabels(pm: PackageManager, packages: Collection<PackageInfo>) {
        packages.forEach { pi ->
            if (labelCache.get(pi.packageName) == null) {
                getLabel(pm, pi)
            }
        }
    }

    fun getIcon(packageName: String, sizePx: Int = DEFAULT_ICON_SIZE_PX): ImageBitmap? =
        iconCache.get(iconKey(packageName, sizePx))

    fun putIcon(packageName: String, sizePx: Int, bitmap: ImageBitmap) {
        iconCache.put(iconKey(packageName, sizePx), bitmap)
    }
}

/** The label, or the package name when there is no application record to read one from. */
fun appLabel(pm: PackageManager, pi: PackageInfo): String =
    AppIconCache.getLabel(pm, pi)

/**
 * One filter, sized to its share of the row rather than to its label, with its label and how
 * many apps it holds centred together. A stock chip sizes to its text, which left the four
 * ragged on the left and hid the counts somewhere else entirely.
 */
@Composable
fun AppFilterChip(
    label: String,
    count: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    // A row of chips that shares the width evenly wants each chip to fill its slot; a row
    // that scrolls, because there are more filters than fit, wants them to hug their text.
    fill: Boolean = true,
    // False while the list behind these is not being applied: a filter is a way into a list, and a
    // list that cannot be changed is one to look at rather than to work through.
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .height(36.dp)
            .bounceScale(
                interactionSource = interactionSource,
                enabled = enabled,
                pressedScale = BounceDefaults.PillPressedScale
            )
            .clip(CircleShape)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.Tab,
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick
            ),
        shape = CircleShape,
        color = if (selected) {
            GlassPillDefaults.activePillColor(useSecondary = true)
        } else {
            GlassPillDefaults.containerColor(alpha = 0.72f)
        },
        border = BorderStroke(
            1.dp,
            if (selected) {
                GlassPillDefaults.activePillBorderColor(useSecondary = true)
            } else {
                GlassPillDefaults.containerBorderColor(alpha = 0.50f)
            }
        )
    ) {
        Row(
            modifier = if (fill) {
                Modifier.fillMaxSize().padding(horizontal = 6.dp)
            } else {
                Modifier.padding(horizontal = 12.dp)
            },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            // Only the filter in force carries its number: the four labels together read
            // as one row of names, and the count for the one you picked is the count you
            // were asking about. It also leaves the label the room it needs to stay whole.
            if (selected) {
                Spacer(modifier = Modifier.width(6.dp))
                CountBadge(count, selected)
            }
        }
    }
}

/**
 * Just the number, in a small rounded chip the same shape family as the filter it sits
 * in, rather than a circle, so a selected filter reads as one object. Enough to read at a
 * glance, not enough to shout.
 */
@Composable
fun CountBadge(count: Int, selected: Boolean) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
            .clip(MaterialTheme.shapes.small)
            // Background before padding, so the tint covers the whole chip and not just
            // the space the digits take up inside it.
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                }
            )
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            count.toString(),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

/**
 * A short label in a small rounded chip, the same shape family as the filter chips and the
 * count inside them.
 *
 * A row's state belongs here rather than at the end of the line under the name: that line is
 * the package name, which is long, and a suffix bolted onto it is the first thing a narrow
 * screen cuts off leaving a stray separator and no state at all.
 */
/** How much a chip wants to be noticed. */
enum class ChipEmphasis {
    /** A line that says something else entirely, in the theme's neutral. */
    NONE,

    /** A state worth seeing disabled, suspended without shouting it. */
    SOFT,

    /** Something is wrong: the app is not installed any more. */
    WARN,

    /** Came with the system. */
    SYSTEM,

    /** Installed by somebody. */
    USER,

    /** No launcher entry, so nothing on the home screen opens it. */
    HIDDEN
}

/*
 * Three colours the scheme does not have. It has an error red, which means "something is wrong"
 * rather than "this came with the device", and no green or brown at all - and these three chips
 * are facts about an app, not the app being unhappy, so borrowing the error role for one of them
 * would say the wrong thing.
 *
 * Alpha in the literal rather than a colour faded at the call site, so the tint sits over whatever
 * is behind the chip - a card, a sheet, a pressed row - instead of over its own layer. Five
 * parts in ten of the colour and a near-white label, because the first attempt used a low alpha
 * with the same hue as the text: brown at a quarter over a dark card came out as rgb(75,73,75),
 * which is grey, and the label on it could not be read either.
 */
/** The room a chip leaves around its label, on each side. */
private val ChipPadding = 8.dp

/**
 * The labels an app row's chip can carry - everything [appStatusChips] and the app detail screen
 * put in one.
 *
 * "Removed, data kept" is deliberately not here. It is a sentence rather than a label, and
 * measuring it would stretch every chip in the list to fit the row of an app that is already
 * gone; left out, that one chip is simply the wider one.
 */
val AppStatusLabels = listOf(
    R.string.manage_status_system,
    R.string.manage_status_user,
    R.string.manage_status_suspended,
    R.string.manage_status_disabled,
    R.string.manage_status_hidden
)

/** The labels an activity row's chip can carry, which is a different set and a different width. */
val ActivityStatusLabels = listOf(
    R.string.activities_launcher,
    R.string.activities_exported,
    R.string.activities_not_exported
)

/**
 * The width a group of status chips is given, measured from the longest label in it.
 *
 * A chip that sizes to its own word makes a column of them ragged: "User" above "Disabled" in
 * the same list are two widths, and the row under them starts somewhere else again. Measuring the
 * group they belong to lines them up without anybody having to know which label is the longest -
 * and the group rather than the whole app, because the activity rows' longest is "Not exported"
 * and sizing the app rows' chips for a word they can never show would cost the app name that
 * space on every row.
 *
 * Measured, rather than a number of dp worked out from the English: the labels are translated,
 * and the longest of them is a different word in every language.
 */
@Composable
fun statusChipMinWidth(labels: List<Int>): Dp {
    val context = LocalContext.current
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall
    val density = LocalDensity.current

    return remember(measurer, style, density) {
        val widest = labels.maxOf { id ->
            measurer.measure(AnnotatedString(context.getString(id)), style).size.width
        }

        with(density) { widest.toDp() } + ChipPadding * 2
    }
}

private val ChipRedSurface = Color(0x4DFF5252)
private val ChipRedLabel = Color(0xFFFFDAD6)
private val ChipGreenSurface = Color(0x4D2E7D32)
private val ChipGreenLabel = Color(0xFFD7F5D9)
private val ChipBrownSurface = Color(0x4DD7A87E)
private val ChipBrownLabel = Color(0xFFF2DCC8)

@Composable
fun StatusChip(
    text: String,
    modifier: Modifier = Modifier,
    emphasis: ChipEmphasis = ChipEmphasis.NONE,
    /**
     * The width to make this chip at least, from [statusChipMinWidth] for the group it is in.
     *
     * Left null by the chips that are not part of such a group - a count on its own, say - which
     * then size to what they hold.
     */
    minWidth: Dp? = null
) {
    val container = when (emphasis) {
        ChipEmphasis.NONE -> MaterialTheme.colorScheme.surfaceContainerHighest
        ChipEmphasis.SOFT -> MaterialTheme.colorScheme.secondaryContainer
        ChipEmphasis.WARN -> MaterialTheme.colorScheme.errorContainer
        ChipEmphasis.SYSTEM -> ChipRedSurface
        ChipEmphasis.USER -> ChipGreenSurface
        ChipEmphasis.HIDDEN -> ChipBrownSurface
    }
    val content = when (emphasis) {
        ChipEmphasis.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
        ChipEmphasis.SOFT -> MaterialTheme.colorScheme.onSecondaryContainer
        ChipEmphasis.WARN -> MaterialTheme.colorScheme.onErrorContainer
        ChipEmphasis.SYSTEM -> ChipRedLabel
        ChipEmphasis.USER -> ChipGreenLabel
        ChipEmphasis.HIDDEN -> ChipBrownLabel
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        // Centred in the width the chip was given rather than left where its own text ends, which
        // is the other half of making a column of them line up.
        textAlign = TextAlign.Center,
        color = content,
        modifier = modifier
            .then(if (minWidth != null) Modifier.widthIn(min = minWidth) else Modifier)
            .clip(MaterialTheme.shapes.small)
            .background(container)
            .padding(horizontal = ChipPadding, vertical = 3.dp)
    )
}

/**
 * The key a row in an app list is identified by.
 *
 * The package name on its own is not one. Every list here is built from the packages of *all*
 * users - a work profile, a Secure Folder, an app like Island - so the same name can arrive
 * twice, and a LazyColumn handed two equal keys throws before it draws a single row. That is
 * what a phone with a work profile did to the Apps tab, with the crash naming one of its own
 * packages.
 *
 * The uid is the platform's own answer to "which app, for which user": one application id under
 * one user id, and different for every copy of an app on the device.
 */
fun appRowKey(packageName: String, uid: Int): String = "$packageName#$uid"

/** The key for a row, taken from the package record itself. */
fun PackageInfo.rowKey(): String = appRowKey(packageName, applicationInfo?.uid ?: 0)

/**
 * The user a row belongs to, when it is not the one holding the phone, and null when it is.
 *
 * Two rows of the same app are two different grants - one for the app in the work profile and
 * one for the app outside it - so a list that spans users has to say which is which, or it is
 * two identical rows with switches that mean different things.
 */
fun otherUserId(uid: Int, myUserId: Int): Int? =
    UserHandleCompat.getUserId(uid).takeIf { it != myUserId }

/** The package name, with the user it belongs to when that is not the reader's own. */
@Composable
fun PackageInfo.packageLine(): String {
    val other = otherUserId(applicationInfo?.uid ?: 0, UserHandleCompat.myUserId())
    return if (other == null) packageName else "$packageName  \u00b7  " +
        stringResource(R.string.app_row_user, other)
}

/**
 * What a row says about the app beside its name.
 *
 * Two at most: what kind of app it is - system or user, which is a fact about the app that
 * nothing else in the list shows - and one thing worth knowing about its state, most actionable
 * first: gone from this user, suspended, disabled, or with no launcher entry. Always at least
 * the kind, so a row that says nothing else still says what it is.
 */
fun appStatusChips(
    pi: PackageInfo,
    hidden: Boolean,
    removed: Boolean = false
): List<Pair<Int, ChipEmphasis>> {
    val ai = pi.applicationInfo
    if (removed || ai == null) {
        return listOf(R.string.manage_status_removed to ChipEmphasis.WARN)
    }

    val system = ai.flags and ApplicationInfo.FLAG_SYSTEM != 0
    val chips = mutableListOf(
        (if (system) R.string.manage_status_system else R.string.manage_status_user) to
            if (system) ChipEmphasis.SYSTEM else ChipEmphasis.USER
    )
    val flags = ai.flags
    when {
        flags and ApplicationInfo.FLAG_SUSPENDED != 0 ->
            chips += R.string.manage_status_suspended to ChipEmphasis.SOFT

        !ai.enabled -> chips += R.string.manage_status_disabled to ChipEmphasis.SOFT

        hidden -> chips += R.string.manage_status_hidden to ChipEmphasis.HIDDEN
    }
    return chips
}

/**
 * The chips of [appStatusChips], on one line, for the line under an app's name.
 *
 * Side by side. They used to be stacked in a row's trailing slot, where two of them took the width
 * the name needed; they share the line under the name now, and the package name is what gives way.
 * Sized to their own words rather than one width for the group, because there is no column of them
 * down the list left to line up - and a stack of them here is what made every row three chips tall.
 */
@Composable
fun AppStatusChips(
    pi: PackageInfo,
    hidden: Boolean,
    removed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val pm = context.packageManager
    val chips = appStatusChips(pi, hidden, removed)
    val privacyFlags = remember(pi.packageName) {
        val cam = runCatching { pm.checkPermission(Manifest.permission.CAMERA, pi.packageName) == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        val mic = runCatching { pm.checkPermission(Manifest.permission.RECORD_AUDIO, pi.packageName) == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        val sensor = runCatching { pm.checkPermission(Manifest.permission.BODY_SENSORS, pi.packageName) == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        Triple(cam, mic, sensor)
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ChipGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (privacyFlags.first) {
            Icon(
                imageVector = Icons.Outlined.PhotoCamera,
                contentDescription = "Camera access granted",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.tertiary
            )
        }
        if (privacyFlags.second) {
            Icon(
                imageVector = Icons.Outlined.Mic,
                contentDescription = "Microphone access granted",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.tertiary
            )
        }
        if (privacyFlags.third) {
            Icon(
                imageVector = Icons.Outlined.Sensors,
                contentDescription = "Body sensors access granted",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.tertiary
            )
        }
        chips.forEach { (label, emphasis) ->
            StatusChip(stringResource(label), emphasis = emphasis)
        }
    }
}

/** The gap between two chips on the line under an app's name. */
private val ChipGap = 4.dp

/**
 * The line under an app's name: the package it is, the chips that say what kind of app it is, and
 * whatever the list does with the row.
 *
 * The name used to share its line with those, and a long one wrapped onto a second line to make
 * room for them - "Root My Galaxy Next" beside a chip and a switch did exactly that. The name is
 * what somebody is looking for, so the whole first line is its own now, and this is what moved
 * down: the package, the chips and the control on one line, the package giving way with an
 * ellipsis.
 */
@Composable
fun AppRowLine(
    text: String,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        actions()
    }
}

/** Centred content for the states that aren't a list. */
@Composable
fun CenteredMessage(content: @Composable ColumnScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

/** The size a list row draws an app icon at. */
val DefaultAppIconSize = 40.dp

@Composable
fun AppIcon(pi: PackageInfo, size: Dp = DefaultAppIconSize) {
    val context = LocalContext.current
    val pkg = pi.packageName
    // Decoded at the pixels this icon will actually be drawn at, not at a fixed 96, so the
    // bitmap is sharp on a three-times-density screen instead of being stretched to fit.
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val cached = remember(pkg, sizePx) { AppIconCache.getIcon(pkg, sizePx) }
    if (cached != null) {
        Image(bitmap = cached, contentDescription = null, modifier = Modifier.size(size))
        return
    }

    val bitmap by produceState<ImageBitmap?>(null, pkg, sizePx) {
        value = withContext(Dispatchers.IO) {
            val loaded = runCatching {
                val drawable = pi.applicationInfo?.loadIcon(context.packageManager)
                drawable?.toBitmap(sizePx, sizePx)?.asImageBitmap()
            }.getOrNull()
            if (loaded != null) {
                AppIconCache.putIcon(pkg, sizePx, loaded)
            }
            loaded
        }
    }
    val current = bitmap
    if (current != null) {
        Image(bitmap = current, contentDescription = null, modifier = Modifier.size(size))
    } else {
        Spacer(modifier = Modifier.size(size))
    }
}

/**
 * The icon for a package that has no [PackageInfo] to hand an app that is only listed by
 * name, or one whose application record is gone because it is no longer installed.
 */
@Composable
fun AppIcon(packageName: String, size: Dp = DefaultAppIconSize) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val cached = remember(packageName, sizePx) { AppIconCache.getIcon(packageName, sizePx) }
    if (cached != null) {
        Image(bitmap = cached, contentDescription = null, modifier = Modifier.size(size))
        return
    }

    val bitmap by produceState<ImageBitmap?>(null, packageName, sizePx) {
        value = withContext(Dispatchers.IO) {
            val loaded = runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                drawable.toBitmap(sizePx, sizePx).asImageBitmap()
            }.getOrNull()
            if (loaded != null) {
                AppIconCache.putIcon(packageName, sizePx, loaded)
            }
            loaded
        }
    }
    val current = bitmap
    if (current != null) {
        Image(bitmap = current, contentDescription = null, modifier = Modifier.size(size))
    } else {
        Spacer(modifier = Modifier.size(size))
    }
}
