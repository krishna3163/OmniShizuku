@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package moe.shizuku.manager.ui.compose

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Shortcut
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.wear.compose.material3.ColorScheme as WearColorScheme
import androidx.wear.compose.material3.Icon as WearIcon
import androidx.wear.compose.material3.LocalContentColor as WearLocalContentColor
import androidx.wear.compose.material3.MaterialTheme as WearMaterialTheme
import androidx.wear.compose.material3.ScreenScaffold as WearScaffold
import androidx.wear.compose.material3.Text as WearText
import androidx.wear.compose.material3.TimeText as WearTimeText
import androidx.wear.compose.material3.dynamicColorScheme as WearDynamicColorScheme
import androidx.tv.material3.ColorScheme as TvColorScheme
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.app.ThemeHelper
import moe.shizuku.manager.ui.theme.OmniTokens

val LocalFloatingNavBarVisible = compositionLocalOf<MutableState<Boolean>> {
    mutableStateOf(true)
}

data class NavItem(
    val title: String,
    val icon: ImageVector
)

@Composable
fun ExpressiveFloatingNavigationBar(
    items: List<NavItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
    onSearchClick: (() -> Unit)? = null,
    showSearchButton: Boolean = true
) {
    val navBarState = LocalFloatingNavBarVisible.current
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotionEnabled()
    val isKeyboardVisible = WindowInsets.ime.asPaddingValues().calculateBottomPadding() > 0.dp
    AnimatedVisibility(
        visible = !isKeyboardVisible && navBarState.value,
        modifier = modifier,
        enter = fadeIn(animationSpec = tween(if (reducedMotion) 0 else 180)),
        exit = fadeOut(animationSpec = tween(if (reducedMotion) 0 else 140))
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val compactLayout = maxWidth < 400.dp || items.size >= 5
            val pillState = rememberSlidingPillState()
            val validSelection = selectedIndex in items.indices
            val targetRect = if (validSelection) pillState.boundsFor(selectedIndex) else null

            val pillAnimatedX by animateFloatAsState(
                targetValue = targetRect?.left ?: 0f,
                animationSpec = SlidingPillMotion.floatSpec(reducedMotion),
                label = "navPillX"
            )
            val pillAnimatedWidth by animateFloatAsState(
                targetValue = targetRect?.width ?: 0f,
                animationSpec = SlidingPillMotion.floatSpec(reducedMotion),
                label = "navPillWidth"
            )
            val indicatorAlpha by animateFloatAsState(
                targetValue = if (validSelection && targetRect != null && targetRect.width > 0f) 1f else 0f,
                animationSpec = SlidingPillMotion.dotAlphaSpec(reducedMotion),
                label = "navPillAlpha"
            )

            // ColorOS-inspired translucent floating capsule styled dynamically with Material 3 colors
            val colorScheme = MaterialTheme.colorScheme
            val capsuleContainerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.90f)
            val capsuleBorderColor = colorScheme.outlineVariant.copy(alpha = 0.55f)
            val activePillColor = colorScheme.primaryContainer.copy(alpha = 0.85f)
            val activePillBorderColor = colorScheme.primary.copy(alpha = 0.35f)
            val activeContentColor = colorScheme.onPrimaryContainer
            val inactiveContentColor = colorScheme.onSurfaceVariant

            val rowScrollState = rememberScrollState()

            LaunchedEffect(selectedIndex, items.size) {
                pillState.boundsFor(selectedIndex)?.let { rect ->
                    val targetScroll = (rect.center.x - 160f).toInt().coerceAtLeast(0)
                    if (rowScrollState.maxValue > 0) {
                        rowScrollState.animateScrollTo(targetScroll.coerceIn(0, rowScrollState.maxValue))
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.navigationBars
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(bottom = 14.dp, start = 10.dp, end = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = capsuleContainerColor,
                    border = BorderStroke(1.dp, capsuleBorderColor),
                    shadowElevation = 14.dp,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(62.dp)
                        .then(
                            if (onLongPress != null) {
                                Modifier.pointerInput(onLongPress) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                                        val upOrCancel = withTimeoutOrNull(longPressTimeout) {
                                            waitForUpOrCancellation()
                                        }
                                        if (upOrCancel == null) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onLongPress()
                                            waitForUpOrCancellation()
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    CompositionLocalProvider(LocalRippleConfiguration provides null) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .horizontalScroll(rowScrollState)
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .drawWithContent {
                                    if (validSelection && pillAnimatedWidth > 0f && indicatorAlpha > 0f) {
                                        val pillHeight = size.height
                                        val corner = CornerRadius(pillHeight / 2f)
                                        drawRoundRect(
                                            color = activePillColor.copy(alpha = activePillColor.alpha * indicatorAlpha),
                                            topLeft = Offset(pillAnimatedX, 0f),
                                            size = Size(pillAnimatedWidth, pillHeight),
                                            cornerRadius = corner
                                        )
                                        drawRoundRect(
                                            color = activePillBorderColor.copy(alpha = activePillBorderColor.alpha * indicatorAlpha),
                                            topLeft = Offset(pillAnimatedX, 0f),
                                            size = Size(pillAnimatedWidth, pillHeight),
                                            cornerRadius = corner,
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                                        )
                                    }
                                    drawContent()
                                },
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items.forEachIndexed { index, item ->
                                val selected = index == selectedIndex
                                val compactNav = items.size > 4
                                val tabInteraction = remember { MutableInteractionSource() }
                                val tabContentColor = if (selected) activeContentColor else inactiveContentColor
                                ToggleButton(
                                    checked = selected,
                                    onCheckedChange = {
                                        if (!selected) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onItemSelected(index)
                                        }
                                    },
                                    contentPadding = if (compactNav || compactLayout) {
                                        PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                    } else {
                                        PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                                    },
                                    interactionSource = tabInteraction,
                                    modifier = Modifier
                                        .bounceScale(tabInteraction, pressedScale = BounceDefaults.PillPressedScale)
                                        .height(46.dp)
                                        .widthIn(min = 42.dp, max = if (compactLayout) 144.dp else 192.dp)
                                        .semantics { this.selected = selected; role = Role.Tab }
                                        .slidingPillItem(pillState, index),
                                    colors = ToggleButtonDefaults.colors(
                                        checkedContainerColor = Color.Transparent,
                                        checkedContentColor = tabContentColor,
                                        containerColor = Color.Transparent,
                                        contentColor = tabContentColor
                                    ),
                                    shapes = ToggleButtonShapes(
                                        shape = CircleShape,
                                        pressedShape = CircleShape,
                                        checkedShape = CircleShape
                                    )
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = item.title,
                                            tint = tabContentColor
                                        )
                                        AnimatedVisibility(
                                            visible = selected,
                                            enter = expandHorizontally(
                                                animationSpec = if (reducedMotion) androidx.compose.animation.core.snap()
                                                else tween(SlidingPillMotion.STANDARD_DURATION_MS, easing = FastOutSlowInEasing)
                                            ) + fadeIn(
                                                animationSpec = if (reducedMotion) androidx.compose.animation.core.snap()
                                                else tween(180)
                                            ),
                                            exit = shrinkHorizontally(
                                                animationSpec = if (reducedMotion) androidx.compose.animation.core.snap()
                                                else tween(SlidingPillMotion.STANDARD_DURATION_MS - 40, easing = FastOutSlowInEasing)
                                            ) + fadeOut(
                                                animationSpec = if (reducedMotion) androidx.compose.animation.core.snap()
                                                else tween(120)
                                            )
                                        ) {
                                            Text(
                                                text = item.title,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Clip,
                                                color = tabContentColor,
                                                modifier = Modifier.padding(start = ButtonDefaults.IconSpacing),
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (showSearchButton && onSearchClick != null) {
                    val searchInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = onSearchClick,
                        interactionSource = searchInteraction,
                        shape = CircleShape,
                        color = capsuleContainerColor,
                        border = BorderStroke(1.dp, capsuleBorderColor),
                        shadowElevation = 14.dp,
                        tonalElevation = 6.dp,
                        modifier = Modifier
                            .size(62.dp)
                            .bounceScale(searchInteraction, pressedScale = BounceDefaults.IconPressedScale)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search",
                                tint = inactiveContentColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WearScreenScaffold(
    content: @Composable (androidx.wear.compose.foundation.lazy.TransformingLazyColumnState) -> Unit
) {
    val state = androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState()
    WearScaffold(
        scrollState = state,
        timeText = { WearTimeText() }
    ) {
        content(state)
    }
}

@Composable
fun WearScreenTitle(
    icon: ImageVector,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 8.dp)
    ) {
        WearIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = WearMaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(8.dp))
        WearText(
            text = title,
            style = WearMaterialTheme.typography.titleMedium,
            color = WearMaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun WearScreenTitle(
    @androidx.annotation.DrawableRes icon: Int,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 8.dp)
    ) {
        WearIcon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = WearMaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(8.dp))
        WearText(
            text = title,
            style = WearMaterialTheme.typography.titleMedium,
            color = WearMaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun RefreshedNavigationBar(
    items: List<NavItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val navBarState = LocalFloatingNavBarVisible.current
    val isKeyboardVisible = WindowInsets.ime.asPaddingValues().calculateBottomPadding() > 0.dp
    AnimatedVisibility(
        visible = !isKeyboardVisible && navBarState.value,
        modifier = modifier,
        enter = fadeIn(
            animationSpec = tween(
                durationMillis = OmniTokens.motionStandardMs,
                easing = FastOutSlowInEasing
            )
        ),
        exit = fadeOut(
            animationSpec = tween(
                durationMillis = OmniTokens.motionStandardMs,
                easing = FastOutSlowInEasing
            )
        )
    ) {
        NavigationBar(
            modifier = Modifier
                .fillMaxWidth()
                .border(OmniTokens.hairlineWidth, OmniTokens.hairlineColor()),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            windowInsets = WindowInsets.navigationBars
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.15f else 1f,
                    animationSpec = tween(
                        durationMillis = OmniTokens.motionFastMs,
                        easing = FastOutSlowInEasing
                    ),
                    label = "navIconScale"
                )
                NavigationBarItem(
                    selected = selected,
                    onClick = { if (!selected) onItemSelected(index) },
                    icon = {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.title,
                            modifier = Modifier.scale(iconScale)
                        )
                    },
                    label = {
                        Text(
                            text = item.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}

@Composable
fun ShizukuExpressiveTheme(content: @Composable () -> Unit) {
    // React live whenever ThemeSettingsScreen saves new theme config.
    moe.shizuku.manager.ui.theme.ThemeState.version

    val context = LocalContext.current
    val config = moe.shizuku.manager.ui.theme.ThemeStore.load(context)
    // Same detector as the activity system bars (ThemeHelper.resolveAppDark):
    // one source of truth, so bars and content can never disagree after a switch.
    val dark = ThemeHelper.resolveAppDark(context)
    val amoled = dark && (config.amoled || ThemeHelper.isBlackNightTheme(context))
    val useDynamic = config.useSystemColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val useCustomPalette = config.seedColor != 0xFFEAB308.toInt() ||
        config.customPrimary != null ||
        config.paletteStyle != "TonalSpot" ||
        config.specVersion != "2021"

    val baseScheme = when {
        useDynamic && dark -> dynamicDarkColorScheme(context)
        useDynamic -> dynamicLightColorScheme(context)
        useCustomPalette -> {
            val seed = if (config.customPrimary != null) Color(config.customPrimary) else Color(config.seedColor)
            val style = when (config.paletteStyle) {
                "FruitSalad" -> com.materialkolor.PaletteStyle.FruitSalad
                "Content" -> com.materialkolor.PaletteStyle.Content
                "Rainbow" -> com.materialkolor.PaletteStyle.Rainbow
                "Fidelity" -> com.materialkolor.PaletteStyle.Fidelity
                "Monochrome" -> com.materialkolor.PaletteStyle.Monochrome
                "Neutral" -> com.materialkolor.PaletteStyle.Neutral
                "Vibrant" -> com.materialkolor.PaletteStyle.Vibrant
                "Expressive" -> com.materialkolor.PaletteStyle.Expressive
                else -> com.materialkolor.PaletteStyle.TonalSpot
            }
            val specVersion = when (config.specVersion) {
                "2024" -> com.materialkolor.dynamiccolor.ColorSpec.SpecVersion.SPEC_2025
                else -> com.materialkolor.dynamiccolor.ColorSpec.SpecVersion.SPEC_2021
            }
            com.materialkolor.rememberDynamicColorScheme(
                seedColor = seed,
                isDark = dark,
                isAmoled = amoled,
                style = style,
                specVersion = specVersion
            )
        }
        dark -> darkColorScheme(
            primary = Color(0xFFFACC15),
            onPrimary = Color(0xFF281E00),
            primaryContainer = Color(0xFF4D3B00),
            onPrimaryContainer = Color(0xFFFEF08A),
            secondary = Color(0xFFFBBF24),
            onSecondary = Color(0xFF2B1F00),
            secondaryContainer = Color(0xFF3C2F04),
            onSecondaryContainer = Color(0xFFFDE68A),
            tertiary = Color(0xFFF59E0B),
            onTertiary = Color(0xFF2A1800),
            tertiaryContainer = Color(0xFF4A2E00),
            onTertiaryContainer = Color(0xFFFED7AA),
            background = Color(0xFF101113),
            onBackground = Color(0xFFF3F4F6),
            surface = Color(0xFF141518),
            onSurface = Color(0xFFF3F4F6),
            surfaceVariant = Color(0xFF26272B),
            onSurfaceVariant = Color(0xFFC4C6CC),
            surfaceContainerLowest = Color(0xFF0C0D0F),
            surfaceContainerLow = Color(0xFF191B1F),
            surfaceContainer = Color(0xFF1F2126),
            surfaceContainerHigh = Color(0xFF282A30),
            surfaceContainerHighest = Color(0xFF32353C),
            outline = Color(0xFF4E5159),
            outlineVariant = Color(0xFF2F3238)
        )
        else -> lightColorScheme(
            primary = Color(0xFFC27803),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFEF08A),
            onPrimaryContainer = Color(0xFF3B2A00),
            secondary = Color(0xFFA16207),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFFEF3C7),
            onSecondaryContainer = Color(0xFF382400),
            tertiary = Color(0xFFD97706),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFFFEDD5),
            onTertiaryContainer = Color(0xFF3F1D00),
            background = Color(0xFFFFFFFF),
            onBackground = Color(0xFF18181B),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF18181B),
            surfaceVariant = Color(0xFFF4F3EF),
            onSurfaceVariant = Color(0xFF52525B),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF9F9F7),
            surfaceContainer = Color(0xFFF4F3EE),
            surfaceContainerHigh = Color(0xFFECEAE3),
            surfaceContainerHighest = Color(0xFFE4E2DA),
            outline = Color(0xFFD4D4D8),
            outlineVariant = Color(0xFFE4E4E7)
        )
    }
    val customPatched = if (config.customPrimary != null || config.customSecondary != null || config.customTertiary != null) {
        val primary = config.customPrimary?.let { Color(it) } ?: baseScheme.primary
        val secondary = config.customSecondary?.let { Color(it) } ?: baseScheme.secondary
        val tertiary = config.customTertiary?.let { Color(it) } ?: baseScheme.tertiary
        baseScheme.copy(
            primary = primary,
            secondary = secondary,
            tertiary = tertiary,
            onPrimary = if (primary.luminance() > 0.5f) Color.Black else Color.White,
            onSecondary = if (secondary.luminance() > 0.5f) Color.Black else Color.White,
            onTertiary = if (tertiary.luminance() > 0.5f) Color.Black else Color.White
        )
    } else baseScheme

    val colorScheme = if (amoled) {
        customPatched.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceBright = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF070707),
            surfaceContainer = Color(0xFF0E0E0F),
            surfaceContainerHigh = Color(0xFF151517),
            surfaceContainerHighest = Color(0xFF1C1C1F)
        )
    } else {
        customPatched
    }

    val typography = MaterialTheme.typography.let { base ->
        if (config.fontScale == 1.0f) base
        else base.copy(
            bodyLarge = base.bodyLarge.copy(fontSize = base.bodyLarge.fontSize * config.fontScale),
            bodyMedium = base.bodyMedium.copy(fontSize = base.bodyMedium.fontSize * config.fontScale),
            bodySmall = base.bodySmall.copy(fontSize = base.bodySmall.fontSize * config.fontScale)
        )
    }

    val shapes = MaterialTheme.shapes.copy(
        small = when (config.cornerRadius) {
            "Small" -> RoundedCornerShape(4.dp)
            "Medium" -> RoundedCornerShape(8.dp)
            "Large" -> RoundedCornerShape(16.dp)
            "ExtraLarge" -> RoundedCornerShape(28.dp)
            "Full" -> RoundedCornerShape(50.dp)
            else -> RoundedCornerShape(8.dp)
        },
        medium = when (config.cornerRadius) {
            "Small" -> RoundedCornerShape(8.dp)
            "Medium" -> RoundedCornerShape(12.dp)
            "Large" -> RoundedCornerShape(20.dp)
            "ExtraLarge" -> RoundedCornerShape(32.dp)
            "Full" -> RoundedCornerShape(50.dp)
            else -> RoundedCornerShape(12.dp)
        },
        large = when (config.cornerRadius) {
            "Small" -> RoundedCornerShape(12.dp)
            "Medium" -> RoundedCornerShape(16.dp)
            "Large" -> RoundedCornerShape(24.dp)
            "ExtraLarge" -> RoundedCornerShape(36.dp)
            "Full" -> RoundedCornerShape(50.dp)
            else -> RoundedCornerShape(16.dp)
        }
    )

    CompositionLocalProvider(
        moe.shizuku.manager.ui.theme.LocalAmoledTheme provides amoled
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            motionScheme = MotionScheme.expressive(),
            content = content
        )
    }
}

@Composable
fun WearShizukuTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()

    val fallbackColorScheme = WearColorScheme()

    val colorScheme = if (ThemeHelper.isUsingSystemColor() && Build.VERSION.SDK_INT >= 31) {
        WearDynamicColorScheme(context) ?: fallbackColorScheme
    } else {
        fallbackColorScheme
    }

    val finalColorScheme = if (dark && ThemeHelper.isBlackNightTheme(context)) {
        colorScheme.copy(
            background = Color.Black,
            onBackground = Color.White,
            surfaceContainerLow = Color.Black,
            surfaceContainer = Color(0xFF0B0B0B),
            surfaceContainerHigh = Color(0xFF141414),
            onSurface = Color.White,
            onSurfaceVariant = Color(0xFFE0E0E0),
            outline = Color(0xFF999999),
            onPrimary = Color.Black,
            onSecondary = Color.Black
        )
    } else {
        colorScheme
    }

    WearMaterialTheme(
        colorScheme = finalColorScheme
    ) {
        CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides finalColorScheme.onSurface,
            WearLocalContentColor provides finalColorScheme.onSurface,
            content = content
        )
    }
}

@OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)
@Composable
fun TvShizukuTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()

    val useDynamic = ThemeHelper.isUsingSystemColor() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val baseScheme = when {
        useDynamic && dark -> dynamicDarkColorScheme(context)
        useDynamic -> dynamicLightColorScheme(context)
        dark -> darkColorScheme(
            primary = Color(0xFFB1B8DF),
            secondary = Color(0xFFB9C7E8),
            tertiary = Color(0xFFE2B8C8)
        )
        else -> lightColorScheme(
            primary = Color(0xFF3F51B5),
            secondary = Color(0xFF52669B),
            tertiary = Color(0xFF8C4A62)
        )
    }

    var colorScheme = TvColorScheme(
        primary = baseScheme.primary,
        onPrimary = baseScheme.onPrimary,
        primaryContainer = baseScheme.primaryContainer,
        onPrimaryContainer = baseScheme.onPrimaryContainer,
        secondary = baseScheme.secondary,
        onSecondary = baseScheme.onSecondary,
        secondaryContainer = baseScheme.secondaryContainer,
        onSecondaryContainer = baseScheme.onSecondaryContainer,
        tertiary = baseScheme.tertiary,
        onTertiary = baseScheme.onTertiary,
        tertiaryContainer = baseScheme.tertiaryContainer,
        onTertiaryContainer = baseScheme.onTertiaryContainer,
        background = baseScheme.background,
        onBackground = baseScheme.onBackground,
        surface = baseScheme.surface,
        onSurface = baseScheme.onSurface,
        surfaceVariant = baseScheme.surfaceVariant,
        onSurfaceVariant = baseScheme.onSurfaceVariant,
        error = baseScheme.error,
        onError = baseScheme.onError,
        errorContainer = baseScheme.errorContainer,
        onErrorContainer = baseScheme.onErrorContainer,
        border = baseScheme.outline,
        borderVariant = baseScheme.outlineVariant,
        scrim = baseScheme.scrim,
        inverseSurface = baseScheme.inverseSurface,
        inverseOnSurface = baseScheme.inverseOnSurface,
        inversePrimary = baseScheme.inversePrimary,
        surfaceTint = baseScheme.surfaceTint
    )

    var phoneColorScheme = baseScheme
    if (dark && ThemeHelper.isBlackNightTheme(context)) {
        colorScheme = colorScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceVariant = Color.Black
        )
        phoneColorScheme = baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceVariant = Color.Black,
            surfaceContainer = Color.Black,
            surfaceContainerLow = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerHigh = Color.Black,
            surfaceContainerHighest = Color.Black
        )
    }

    TvMaterialTheme(
        colorScheme = colorScheme
    ) {
        androidx.compose.material3.MaterialTheme(
            colorScheme = phoneColorScheme
        ) {
            androidx.tv.material3.Surface(
                modifier = Modifier.fillMaxSize(),
                colors = androidx.tv.material3.SurfaceDefaults.colors(
                    containerColor = colorScheme.background,
                    contentColor = colorScheme.onSurface
                )
            ) {
                CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides colorScheme.onSurface,
                    androidx.tv.material3.LocalContentColor provides colorScheme.onSurface,
                    content = content
                )
            }
        }
    }
}

@Composable
fun ShizukuScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onNavigateUp: (() -> Unit)? = null,
    navigationIcon: Int = R.drawable.ic_arrow_back_24,
    @StringRes navigationContentDescription: Int = R.string.accessibility_navigate_up,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    if (onNavigateUp != null) {
        val navBarState = LocalFloatingNavBarVisible.current
        DisposableEffect(Unit) {
            navBarState.value = false
            onDispose {
                navBarState.value = true
            }
        }
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = bottomBar,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (onNavigateUp != null) {
                        IconButton(onClick = onNavigateUp) {
                            ShizukuIcon(
                                navigationIcon,
                                contentDescription = stringResource(navigationContentDescription)
                            )
                        }
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        content = content
    )
}

@Composable
fun ShizukuLazyScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onNavigateUp: (() -> Unit)? = null,
    navigationIcon: Int = R.drawable.ic_arrow_back_24,
    @StringRes navigationContentDescription: Int = R.string.accessibility_navigate_up,
    actions: @Composable RowScope.() -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 16.dp),
    bottomInset: Dp = 0.dp,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    motionBlurEnabled: Boolean = ShizukuSettings.isMotionBlurEnabled(),
    motionBlurIntensity: Int = ShizukuSettings.getMotionBlurIntensity(),
    motionBlurStrength: Int = ShizukuSettings.getMotionBlurStrength(),
    content: LazyListScope.() -> Unit
) {
    ShizukuScaffold(
        title = title,
        modifier = modifier,
        onNavigateUp = onNavigateUp,
        navigationIcon = navigationIcon,
        navigationContentDescription = navigationContentDescription,
        actions = actions
    ) { innerPadding ->
        val navigationBarPadding = WindowInsets.navigationBars.asPaddingValues()
        val list = @Composable {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .scrollMotionBlur(
                        listState = listState,
                        enabled = motionBlurEnabled,
                        intensity = motionBlurIntensity,
                        strength = motionBlurStrength
                    ),
                contentPadding = PaddingValues(
                    start = contentPadding.calculateStartPadding(LayoutDirection.Ltr),
                    top = contentPadding.calculateTopPadding(),
                    end = contentPadding.calculateEndPadding(LayoutDirection.Ltr),
                    bottom = contentPadding.calculateBottomPadding() +
                        navigationBarPadding.calculateBottomPadding() + bottomInset
                ),
                verticalArrangement = verticalArrangement,
                content = content
            )
        }
        if (onRefresh != null) {
            val pullToRefreshState = rememberPullToRefreshState()
            Box(modifier = Modifier.fillMaxSize()) {
                PullToRefreshBox(
                    modifier = Modifier.fillMaxSize(),
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    state = pullToRefreshState,
                    indicator = {}
                ) {
                    list()
                }
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullToRefreshState,
                    isRefreshing = isRefreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        // The expressive Scaffold lays content out edge-to-edge from the window
                        // top, so without the top bar padding the indicator used to hover over
                        // the toolbar/status bar. Keep it centered below the app bar (tab line).
                        .padding(top = innerPadding.calculateTopPadding() + 12.dp)
                )
            }
        } else {
            list()
        }
    }
}

@Composable
fun ExpressiveCard(
    @DrawableRes icon: Int,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit = {}
) {
    val clickableModifier = if (onClick != null) {
        Modifier.clickable(enabled = enabled, onClick = onClick)
    } else {
        Modifier
    }
    val container = if (danger) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer
    val onContainer = if (danger) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
    val iconContainer = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primaryContainer
    val onIconContainer = if (danger) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimaryContainer

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(clickableModifier)
            .alpha(if (enabled) 1f else 0.56f),
        shape = MaterialTheme.shapes.extraLarge,
        color = container,
        border = BorderStroke(OmniTokens.hairlineWidth, OmniTokens.hairlineColor())
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(14.dp),
                color = iconContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    ShizukuIcon(
                        icon = icon,
                        contentDescription = null,
                        tint = onIconContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = onContainer
                )
                if (body.isNotBlank()) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (danger) onContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                content()
            }
        }
    }
}

@Composable
fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title.isNotBlank()) {
            Text(
                text = title,
                modifier = Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column {
                content()
            }
        }
    }
}

@Composable
fun SectionHeader(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
fun SettingsRow(
    @DrawableRes icon: Int?,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    stateDescription: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val clickableModifier = if (onClick != null) {
        Modifier.clickable(enabled = enabled, onClick = onClick)
    } else {
        Modifier
    }
    Row(
            modifier = modifier
                .fillMaxWidth()
                .then(clickableModifier)
                .semantics(mergeDescendants = true) { stateDescription?.let { this.stateDescription = it } } // AFTER clickable, so the merged node wraps the click action too
                .alpha(if (enabled) 1f else  0.56f)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        MaterialTheme.colorScheme.primaryContainer,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                ShizukuIcon(
                    icon = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun SwitchSettingsRow(
    @DrawableRes icon: Int?,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true
) {
    SettingsRow(
        icon = icon,
        title = title,
        modifier = modifier,
        summary = summary,
        stateDescription = if (checked) "On" else "Off",
        enabled = enabled,
        onClick = { if (enabled) onCheckedChange(!checked) },
        trailing = {
            Box(modifier = Modifier.clearAndSetSemantics {}) {
                ExpressiveSwitch(
                    checked = checked,
                    enabled = enabled,
                    onCheckedChange = null // Row's clickable handles the toggle; hide the switch's own node so it doesn't fight the merged row
                )
            }
        }
    )
}

@Composable
fun GroupDivider() {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(MaterialTheme.colorScheme.surface)
    )
}

@Composable
fun StepRow(
    number: Int,
    title: String,
    body: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            modifier = Modifier.size(34.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number.toString(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!body.isNullOrBlank()) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            action?.invoke()
        }
    }
}

@Composable
fun MonospaceLog(text: String, modifier: Modifier = Modifier) {
    val displayText = remember(text) {
        if (text.length > 32_768) "...\n" + text.takeLast(32_768) else text
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Text(
            text = displayText,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun HtmlText(@StringRes id: Int, vararg formatArgs: Any): String {
    val raw = stringResource(id, *formatArgs)
    return remember(raw) { htmlToPlainText(raw) }
}

fun htmlToPlainText(value: String): String {
    return HtmlCompat.fromHtml(value, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()
}

@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize)
                )
            }
        } else {
            null
        }
    )
}

@Composable
fun ShizukuIcon(
    imageVector: ImageVector,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint
    )
}

@Composable
fun ShizukuIcon(
    @DrawableRes icon: Int,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    val imageVector = roundedIconFor(icon)
    if (imageVector != null) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint
        )
    } else {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint
        )
    }
}

private fun roundedIconFor(@DrawableRes icon: Int): ImageVector? {
    return when (icon) {
        R.drawable.ic_arrow_back_24 -> Icons.AutoMirrored.Rounded.ArrowBack
        R.drawable.ic_outline_arrow_upward_24 -> Icons.Rounded.ArrowUpward
        R.drawable.ic_action_settings_24dp,
        R.drawable.ic_settings_outline_24dp -> Icons.Rounded.Settings
        R.drawable.ic_server_restart -> Icons.Rounded.Refresh
        R.drawable.ic_more_vert_24 -> Icons.Rounded.MoreVert
        R.drawable.ic_close_24 -> Icons.Rounded.Close
        R.drawable.ic_outline_info_24,
        R.drawable.ic_action_about_24dp -> Icons.Rounded.Info
        R.drawable.ic_system_icon -> Icons.Rounded.Apps
        R.drawable.ic_warning_24 -> Icons.Rounded.Warning
        R.drawable.ic_help_outline_24dp -> Icons.AutoMirrored.Rounded.HelpOutline
        R.drawable.ic_outline_translate_24 -> Icons.Rounded.Translate
        R.drawable.ic_baseline_link_24 -> Icons.Rounded.Link
        R.drawable.ic_outline_dark_mode_24 -> Icons.Rounded.DarkMode
        R.drawable.ic_security_24dp -> Icons.Rounded.AdminPanelSettings
        R.drawable.ic_device_owner_24dp -> Icons.Rounded.AdminPanelSettings
        R.drawable.ic_outline_light_mode_24 -> Icons.Rounded.LightMode
        R.drawable.ic_outline_notifications_active_24 -> Icons.Rounded.NotificationsActive
        R.drawable.ic_outline_open_in_new_24 -> Icons.AutoMirrored.Rounded.OpenInNew
        R.drawable.ic_shortcut_24dp -> Icons.AutoMirrored.Rounded.Shortcut
        R.drawable.ic_outline_play_arrow_24,
        R.drawable.ic_server_start_24dp -> Icons.Rounded.PlayArrow
        R.drawable.ic_content_copy_24 -> Icons.Rounded.ContentCopy
        R.drawable.ic_terminal_24 -> Icons.Rounded.Terminal
        R.drawable.ic_code_24dp -> Icons.Rounded.Code
        R.drawable.ic_server_ok_24dp -> Icons.Rounded.CheckCircle
        R.drawable.ic_server_error_24dp -> Icons.Rounded.Cancel
        R.drawable.ic_wadb_24 -> Icons.Rounded.Wifi
        R.drawable.ic_numeric_1_circle_outline_24 -> Icons.Rounded.LooksOne
        R.drawable.ic_adb_24dp -> Icons.Rounded.DeveloperMode
        R.drawable.ic_learn_more_24dp -> Icons.Rounded.School
        R.drawable.ic_root_24dp -> Icons.Rounded.AdminPanelSettings
        R.drawable.ic_system_update_24 -> Icons.Rounded.SystemUpdate
        R.drawable.ic_settings_backup_restore_24dp -> Icons.Rounded.SettingsBackupRestore
        R.drawable.ic_backup_24dp -> Icons.Rounded.Backup
        else -> null
    }
}
