package moe.shizuku.manager.ui.screen

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Star
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import moe.shizuku.manager.module.StoreMetadataPill
import moe.shizuku.manager.module.rememberStorePillPalette
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import coil.compose.AsyncImage
import moe.shizuku.manager.module.ui.FullScreenImageViewer
import moe.shizuku.manager.module.ui.ImageViewerState
import moe.shizuku.manager.module.ui.ScreenshotGallery
import moe.shizuku.manager.module.sanitizeStoreDescription
import moe.shizuku.manager.R
import moe.shizuku.manager.files.PrivilegedFiles
import moe.shizuku.manager.install.AppInstall
import moe.shizuku.manager.module.ModuleCatalog
import moe.shizuku.manager.module.ModuleCatalogException
import moe.shizuku.manager.module.ModuleRepo
import moe.shizuku.manager.ui.component.televisionTextInput
import moe.shizuku.manager.ui.component.PillButton
import moe.shizuku.manager.ui.component.CollapsingScrollHeader
import moe.shizuku.manager.ui.component.ScrollToTopButton
import moe.shizuku.manager.ui.component.rememberScrollHeaderExpanded
import moe.shizuku.manager.ui.component.PillButtonQuiet
import moe.shizuku.manager.ui.component.cardOutline
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.utils.CustomTabsHelper
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.components.actions.OmniTonalButton
import moe.shizuku.manager.ui.components.communication.OmniLinearProgress
import moe.shizuku.manager.ui.compose.BouncyFilterChip
import moe.shizuku.manager.ui.compose.GlassPillSurface

/** What a catalog lists. */
enum class CatalogKind {
    /** Modules, found by the topic their authors put on them. */
    MODULES,

    /** Everything in the community's index of repositories. */
    APPS,
}

/** Their order options, in their order, each with the comparison it means. */
private enum class CatalogSort(val label: Int, val order: Comparator<ModuleRepo>) {
    UPDATED(R.string.catalog_sort_updated, latestFirst { it.updatedAt }),
    STARS(R.string.catalog_sort_stars, compareByDescending { it.stars }),
    NAME(R.string.catalog_sort_name, compareBy { it.name.lowercase() }),
    RELEASED(R.string.catalog_sort_released, latestFirst { it.releasedAt }),
    ADDED(R.string.catalog_sort_added, latestFirst { it.addedAt }),
}

/**
 * How recently an app must have changed, which is their own "Updated" menu: three windows and any
 * time at all, the last spelled as a day count of none.
 */
private enum class UpdatedWithin(val label: Int, val days: Int) {
    ANY(R.string.catalog_updated_any, 0),
    LAST_7(R.string.catalog_updated_last_7, 7),
    LAST_30(R.string.catalog_updated_last_30, 30),
    LAST_90(R.string.catalog_updated_last_90, 90),
}

/** Newest first, with an app that has no such date at all last rather than first. */
private fun latestFirst(date: (ModuleRepo) -> String): Comparator<ModuleRepo> =
    compareBy<ModuleRepo> { date(it).isEmpty() }.thenByDescending { date(it) }

private val CATALOG_TOKEN_SPLIT_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("[^\\p{L}\\p{N}]+")
}

internal fun fuzzyCatalogMatch(text: String, query: String): Boolean {
    val terms = query.trim().lowercase(Locale.ROOT)
        .split(CATALOG_TOKEN_SPLIT_REGEX)
        .filter { it.isNotBlank() }
    if (terms.isEmpty()) return true

    val words = text.lowercase(Locale.ROOT)
        .split(CATALOG_TOKEN_SPLIT_REGEX)
        .filter { it.isNotBlank() }

    return terms.all { term ->
        words.any { word ->
            word.contains(term) || (term.length >= 4 && withinOneEdit(word, term))
        }
    }
}

private fun withinOneEdit(first: String, second: String): Boolean {
    if (kotlin.math.abs(first.length - second.length) > 1) return false

    var left = 0
    var right = 0
    var edits = 0
    while (left < first.length && right < second.length) {
        if (first[left] == second[right]) {
            left++
            right++
        } else {
            if (++edits > 1) return false
            when {
                first.length > second.length -> left++
                second.length > first.length -> right++
                else -> {
                    left++
                    right++
                }
            }
        }
    }

    if (left < first.length || right < second.length) edits++
    return edits <= 1
}

/**
 * Whether a stamp from the directory is within the last [days] days, where none means any time.
 *
 * The stamp is parsed by hand: the app runs on Android 7, where java.time is not available without
 * desugaring, and SimpleDateFormat is what the rest of this app reads dates with anyway.
 */
private fun withinDays(timestamp: String, days: Int, now: Long): Boolean {
    if (days <= 0) return true

    val at = isoMillis(timestamp) ?: return false

    return now - at <= days * 24L * 60L * 60L * 1000L
}

/** An ISO 8601 UTC stamp in milliseconds, or null when it is empty or not one. */
private fun isoMillis(timestamp: String): Long? {
    if (timestamp.isBlank()) return null

    // GitHub's stamps carry whole seconds and the directory's added_at carries milliseconds, so
    // the fraction is trimmed and the one pattern reads both.
    val whole = timestamp.substringBefore('.').substringBefore('Z') + "Z"

    return runCatching {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .parse(whole)
            ?.time
    }.getOrNull()
}

/** A compact filter button that always shows its name and current value. */
@Composable
private fun <T> CatalogFilter(
    label: String,
    text: @Composable (T) -> String,
    options: List<T>,
    selected: T,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        OmniTonalButton(
            onClick = { open = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = text(selected),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(text(option)) },
                    trailingIcon = { Checkbox(checked = option == selected, onCheckedChange = null) },
                    onClick = {
                        onSelect(option)
                        open = false
                    }
                )
            }
        }
    }
}

/**
 * Repositories as a list of cards, for modules and for apps alike.
 *
 * One screen for both because they are the same list of the same kind of thing - a repository with
 * an avatar, a paragraph and a release - and the only differences are where the list comes from and
 * what a card offers: a module's card installs, an app's card opens on GitHub. The search, the sort
 * and the language filter are the app's own, since a list of over a thousand repositories is not
 * something to read in order.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    kind: CatalogKind,
    installedKeys: Set<String>,
    onBack: () -> Unit,
    onInstalled: () -> Unit,
    embedded: Boolean = false,
) {
    if (kind == CatalogKind.MODULES) {
        val context = androidx.compose.ui.platform.LocalContext.current
        moe.shizuku.manager.utils.CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/topics/shizuku-modules")
        onBack()
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    var repos by remember { mutableStateOf<List<ModuleRepo>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(CatalogSort.UPDATED) }
    var category by remember { mutableStateOf<String?>(null) }
    var updatedWithin by remember { mutableStateOf(UpdatedWithin.ANY) }
    var onlyWithApk by remember { mutableStateOf(false) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var favoriteIds by remember(context) {
        mutableStateOf(
            context.getSharedPreferences(CATALOG_PREFERENCES, Context.MODE_PRIVATE)
                .getStringSet(CATALOG_FAVORITES, emptySet())
                .orEmpty()
                .toSet()
        )
    }
    var detailRepos by remember { mutableStateOf<List<ModuleRepo>>(emptyList()) }
    var detailInitialPage by remember { mutableIntStateOf(0) }
    var installing by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf<String?>(null) }
    var transferProgress by remember { mutableStateOf<Float?>(null) }
    var installedPackages by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var downloadPrompt by remember { mutableStateOf<ModuleRepo?>(null) }
    var installOutcome by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(kind) {
        try {
            ModuleCatalog.index()
                .also { repos = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: context.getString(R.string.modules_repo_error)
        }
    }

    val all = repos ?: emptyList()

    val categories = remember(all) {
        all.map { it.category }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val shown by androidx.compose.runtime.produceState(
        initialValue = emptyList<ModuleRepo>(),
        all, query, sort, category, updatedWithin, onlyWithApk, favoritesOnly, favoriteIds
    ) {
        value = withContext(Dispatchers.Default) {
            val now = System.currentTimeMillis()
            val hasQuery = query.isNotBlank()
            all.filter { repo ->
                if (category != null && repo.category != category) return@filter false
                if (onlyWithApk && repo.release?.apkUrl.isNullOrBlank()) return@filter false
                if (favoritesOnly && repo.fullName.lowercase(Locale.ROOT) !in favoriteIds) return@filter false
                if (!withinDays(repo.updatedAt, updatedWithin.days, now)) return@filter false
                if (!hasQuery) return@filter true

                val searchText = buildString {
                    append(repo.fullName).append(' ')
                    append(repo.description).append(' ')
                    append(repo.language.orEmpty()).append(' ')
                    append(repo.owner?.login.orEmpty()).append(' ')
                    append(repo.category).append(' ')
                    append(repo.topics.joinToString(" ")).append(' ')
                    append(repo.release?.tag.orEmpty()).append(' ')
                    append(repo.release?.name.orEmpty())
                }
                fuzzyCatalogMatch(searchText, query)
            }.sortedWith(sort.order)
        }
    }

    fun refreshCatalog() {
        scope.launch {
            refreshing = true
            error = null
            try {
                repos = ModuleCatalog.index()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: context.getString(R.string.modules_repo_error)
            } finally {
                refreshing = false
            }
        }
    }

    fun toggleFavorite(repo: ModuleRepo) {
        val id = repo.fullName.lowercase(Locale.ROOT)
        val next = favoriteIds.toMutableSet().apply {
            if (!add(id)) remove(id)
        }
        context.getSharedPreferences(CATALOG_PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(CATALOG_FAVORITES, next)
            .apply()
        favoriteIds = next
    }

    fun installApk(repo: ModuleRepo, url: String) {
        if (installing != null) return
        installing = repo.fullName
        transferProgress = null

        scope.launch {
            var staged: String? = null
            var outcome: AppInstall.Outcome? = null
            var failure: String? = null
            var cleanupFailure: String? = null
            try {
                val path = ModuleCatalog.streamWithProgress(
                    url = url,
                    onProgress = { read, total ->
                        transferProgress = if (total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else null
                    }
                ) { body, _ ->
                    AppInstall.stage(body, apkFileName(repo))
                }
                    ?: throw ModuleCatalogException(context.getString(R.string.catalog_install_failed))
                staged = path
                val stagedPkgName = runCatching {
                    @Suppress("DEPRECATION")
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        context.packageManager.getPackageArchiveInfo(
                            path,
                            android.content.pm.PackageManager.PackageInfoFlags.of(0)
                        )?.packageName
                    } else {
                        context.packageManager.getPackageArchiveInfo(path, 0)?.packageName
                    }
                }.getOrNull()
                outcome = AppInstall.install(path, AppInstall.Options())
                if (outcome is AppInstall.Outcome.Done && !stagedPkgName.isNullOrBlank()) {
                    installedPackages = installedPackages + (repo.fullName to stagedPkgName)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message ?: context.getString(R.string.catalog_install_failed)
            } finally {
                staged?.let { path ->
                    try {
                        PrivilegedFiles.delete(path)
                    } catch (e: Exception) {
                        cleanupFailure = e.message ?: context.getString(R.string.catalog_apk_cleanup_failed)
                    }
                }
                installing = null
                transferProgress = null
            }

            val result = outcome
            installOutcome = when {
                failure != null -> failure.orEmpty() + cleanupFailure?.let {
                    "\n\n${context.getString(R.string.catalog_apk_cleanup_failed)}"
                }.orEmpty()
                result is AppInstall.Outcome.Done -> {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    context.getString(R.string.catalog_apk_installed, repo.name) +
                        cleanupFailure?.let {
                            "\n\n${context.getString(R.string.catalog_apk_cleanup_failed)}"
                        }.orEmpty()
                }
                result is AppInstall.Outcome.Failed -> result.message +
                    cleanupFailure?.let {
                        "\n\n${context.getString(R.string.catalog_apk_cleanup_failed)}"
                    }.orEmpty()
                else -> context.getString(R.string.catalog_install_failed)
            }
        }
    }

    fun downloadApk(repo: ModuleRepo, url: String) {
        if (downloading != null) return
        downloading = repo.fullName
        transferProgress = null

        scope.launch {
            try {
                val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                    ?: throw IllegalStateException(context.getString(R.string.catalog_download_failed, "unavailable"))
                val request = DownloadManager.Request(Uri.parse(url))
                    .setTitle(apkFileName(repo))
                    .setDescription(repo.fullName)
                    .setMimeType("application/vnd.android.package-archive")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                val downloadId = withContext(Dispatchers.IO) { manager.enqueue(request) }
                awaitDownload(context, manager, downloadId) { prog ->
                    transferProgress = prog
                }
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                installOutcome = context.getString(R.string.catalog_apk_saved, repo.name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                installOutcome = e.message ?: context.getString(R.string.catalog_download_failed, "unknown")
            } finally {
                downloading = null
                transferProgress = null
            }
        }
    }

    if (detailRepos.isNotEmpty()) {
        var uninstallingRepoKey by remember { mutableStateOf<String?>(null) }
        CatalogDetailsPager(
            repos = detailRepos,
            initialPage = detailInitialPage,
            installing = installing,
            downloading = downloading,
            uninstalling = uninstallingRepoKey,
            transferProgress = transferProgress,
            onBack = { detailRepos = emptyList() },
            onInstall = { repo -> repo.release?.apkUrl?.takeIf { it.isNotBlank() }?.let { installApk(repo, it) } },
            onDownload = { repo -> downloadPrompt = repo },
            isFavorite = { repo -> repo.fullName.lowercase(Locale.ROOT) in favoriteIds },
            onToggleFavorite = ::toggleFavorite,
            onOpenGitHub = { repo -> CustomTabsHelper.launchUrlOrCopy(context, repo.htmlUrl) },
            installedPackageName = { repo -> installedPackages[repo.fullName] },
            onOpenInstalled = { pkgName ->
                when (val state = moe.shizuku.manager.module.postinstall.InstalledPackageDetector.resolveApkState(context, pkgName)) {
                    is moe.shizuku.manager.module.postinstall.StoreInstallationState.InstalledLaunchable -> {
                        if (!moe.shizuku.manager.module.postinstall.AppLaunchManager.launchApp(context, state.packageName)) {
                            installOutcome = "Unable to launch $pkgName"
                        }
                    }
                    is moe.shizuku.manager.module.postinstall.StoreInstallationState.InstalledNonLaunchable -> {
                        moe.shizuku.manager.module.postinstall.AppLaunchManager.openAppInfo(context, state.packageName)
                        installOutcome = "Opened App Info (no launcher activity) for $pkgName"
                    }
                    else -> {
                        installOutcome = "Package $pkgName is not currently installed"
                    }
                }
            },
            onUninstallInstalled = { repo, pkgName ->
                if (uninstallingRepoKey == null) {
                    uninstallingRepoKey = repo.fullName
                    scope.launch {
                        try {
                            val res = withContext(Dispatchers.IO) {
                                moe.shizuku.manager.debloater.CantaPackageOperations.uninstall(context, pkgName)
                            }
                            if (res.success) {
                                installedPackages = installedPackages - repo.fullName
                                installOutcome = "Uninstalled ${repo.name}"
                            } else {
                                installOutcome = res.message.ifBlank { "Uninstall failed for $pkgName" }
                            }
                        } finally {
                            uninstallingRepoKey = null
                        }
                    }
                }
            }
        )
    } else {
        val listState = rememberLazyListState()
        val headerExpanded = rememberScrollHeaderExpanded(
            listState = listState,
            forceExpanded = query.isNotBlank()
        )
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text(stringResource(R.string.catalog_apps_title)) },
                windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
                navigationIcon = {
                    if (!embedded) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = ::refreshCatalog, enabled = !refreshing) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.catalog_refresh))
                    }
                    IconButton(onClick = {
                        CustomTabsHelper.launchUrlOrCopy(context, "https://rushiranpise.github.io/shizuku-modules/")
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = stringResource(R.string.catalog_open_directory)
                        )
                    }
                }
            )

            CollapsingScrollHeader(visible = headerExpanded) {
                Column {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .televisionTextInput(MaterialTheme.shapes.large),
                placeholder = { Text(stringResource(R.string.catalog_search)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.catalog_clear_search))
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.large
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CatalogFilter(
                    label = stringResource(R.string.catalog_filter_sort),
                    text = { stringResource(it.label) },
                    options = CatalogSort.entries,
                    selected = sort,
                    modifier = Modifier.weight(1f),
                    onSelect = { sort = it }
                )
                CatalogFilter(
                    label = stringResource(R.string.catalog_filter_category),
                    text = { it ?: stringResource(R.string.catalog_filter_all_categories) },
                    options = listOf<String?>(null) + categories,
                    selected = category,
                    modifier = Modifier.weight(1f),
                    onSelect = { category = it }
                )
                CatalogFilter(
                    label = stringResource(R.string.catalog_filter_updated),
                    text = { stringResource(it.label) },
                    options = UpdatedWithin.entries,
                    selected = updatedWithin,
                    modifier = Modifier.weight(1f),
                    onSelect = { updatedWithin = it }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BouncyFilterChip(
                    selected = onlyWithApk,
                    onClick = { onlyWithApk = !onlyWithApk },
                    label = { Text(stringResource(R.string.catalog_only_apk)) }
                )
                BouncyFilterChip(
                    selected = favoritesOnly,
                    onClick = { favoritesOnly = !favoritesOnly },
                    label = { Text(stringResource(R.string.catalog_favorites)) },
                    leadingIcon = if (favoritesOnly) {
                        { Icon(Icons.Filled.Favorite, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else {
                        null
                    }
                )
            }

                }
            }

            if ((repos == null && error == null) || refreshing) {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = 12.dp,
                        end = 16.dp,
                        bottom = 120.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    error?.let { message ->
                        item(key = "catalog_error") {
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (repos == null && error == null) {
                        item(key = "catalog_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Loading Shizuku Store catalog…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else if (shown.isEmpty()) {
                        item(key = "catalog_empty") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = stringResource(
                                        if (favoritesOnly && favoriteIds.isEmpty()) {
                                            R.string.catalog_no_favorites
                                        } else {
                                            R.string.catalog_no_results
                                        }
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                                if (repos == null && error != null) {
                                    OmniTonalButton(onClick = ::refreshCatalog) {
                                        Text(stringResource(R.string.modules_repo_retry))
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(shown, key = { _, repo -> repo.fullName }) { index, repo ->
                        val apkUrl = repo.release?.apkUrl?.takeIf { it.isNotBlank() }
                        val isFavorite = repo.fullName.lowercase(Locale.ROOT) in favoriteIds

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .cardOutline(),
                            onClick = {
                                detailRepos = shown
                                detailInitialPage = index
                            }
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Avatar(url = repo.avatarUrl)
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 12.dp)
                                    ) {
                                        Text(
                                            text = repo.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = repo.owner?.login.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { toggleFavorite(repo) }) {
                                        Icon(
                                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                            contentDescription = stringResource(
                                                if (isFavorite) R.string.catalog_remove_favorite else R.string.catalog_add_favorite
                                            ),
                                            tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (repo.description.isNotBlank()) {
                                    Text(
                                        text = repo.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                val pillPalette = rememberStorePillPalette()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StoreMetadataPill(
                                        text = repo.category.ifBlank { stringResource(R.string.catalog_uncategorized) },
                                        icon = Icons.Rounded.Category,
                                        containerColor = pillPalette.categoryBg,
                                        contentColor = pillPalette.categoryFg,
                                        modifier = Modifier.weight(1f)
                                    )
                                    repo.language?.takeIf { it.isNotBlank() }?.let {
                                        StoreMetadataPill(
                                            text = it,
                                            icon = Icons.Rounded.Code,
                                            containerColor = pillPalette.langBg,
                                            contentColor = pillPalette.langFg,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StoreMetadataPill(
                                        text = stringResource(R.string.catalog_stars, repo.stars),
                                        icon = Icons.Rounded.Star,
                                        containerColor = pillPalette.starBg,
                                        contentColor = pillPalette.starFg,
                                        modifier = Modifier.weight(1f)
                                    )
                                    repo.updatedAt.take(10).takeIf { it.isNotEmpty() }?.let {
                                        StoreMetadataPill(
                                            text = stringResource(R.string.catalog_updated_date, it),
                                            icon = Icons.Rounded.DateRange,
                                            containerColor = pillPalette.dateBg,
                                            contentColor = pillPalette.dateFg,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                val release = repo.release
                                Text(
                                    text = stringResource(
                                        R.string.catalog_release_summary,
                                        release?.let { it.tag.ifBlank { it.name } }
                                            ?.ifBlank { stringResource(R.string.catalog_no_release) }
                                            ?: stringResource(R.string.catalog_no_release),
                                        apkUrl?.substringAfterLast('/')
                                            ?: stringResource(R.string.catalog_no_apk)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OmniPrimaryButton(
                                        onClick = { apkUrl?.let { installApk(repo, it) } },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp),
                                        enabled = apkUrl != null && installing != repo.fullName && downloading != repo.fullName,
                                    ) {
                                        Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = stringResource(
                                                if (installing == repo.fullName) R.string.catalog_installing else R.string.catalog_install
                                            ),
                                            modifier = Modifier.padding(start = 6.dp),
                                            maxLines = 1,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                    OmniTonalButton(
                                        onClick = { downloadPrompt = repo },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp),
                                        enabled = apkUrl != null && installing != repo.fullName && downloading != repo.fullName,
                                    ) {
                                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = stringResource(
                                                if (downloading == repo.fullName) R.string.catalog_saving else R.string.catalog_download_apk
                                            ),
                                            modifier = Modifier.padding(start = 6.dp),
                                            maxLines = 1,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ScrollToTopButton(
                    listState = listState,
                    bottomPadding = 16.dp,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }
    }

    downloadPrompt?.let { repo ->
        val apkUrl = repo.release?.apkUrl.orEmpty()
        AlertDialog(
            onDismissRequest = { downloadPrompt = null },
            title = { Text(stringResource(R.string.catalog_download_choice_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.catalog_download_choice_message, repo.name))
                    OmniPrimaryButton(
                        onClick = {
                            downloadPrompt = null
                            installApk(repo, apkUrl)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = installing == null
                    ) {
                        Icon(Icons.Filled.SystemUpdate, contentDescription = null)
                        Text(stringResource(R.string.catalog_install_now), modifier = Modifier.padding(start = 8.dp))
                    }
                    OmniTonalButton(
                        onClick = {
                            downloadPrompt = null
                            downloadApk(repo, apkUrl)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = downloading == null
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null)
                        Text(stringResource(R.string.catalog_save_apk_only), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            },
            confirmButton = {
                PillButtonQuiet(onClick = { downloadPrompt = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    installOutcome?.let { message ->
        AlertDialog(
            onDismissRequest = { installOutcome = null },
            title = { Text(stringResource(R.string.catalog_apps_title)) },
            text = { Text(message) },
            confirmButton = {
                PillButton(onClick = { installOutcome = null }) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        )
    }
}

/** A repository's avatar, fetched once and kept for as long as the row is. */
@Composable
private fun Avatar(url: String?) {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect

        bitmap = runCatching {
            val bytes = ModuleCatalog.stream(url) { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    require(total <= MAX_REPOSITORY_AVATAR_BYTES) { "Repository avatar is too large." }
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
            withContext(Dispatchers.Default) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    null
                } else {
                    var sampleSize = 1
                    while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > MAX_REPOSITORY_AVATAR_DIMENSION) {
                        sampleSize *= 2
                    }
                    BitmapFactory.decodeByteArray(
                        bytes,
                        0,
                        bytes.size,
                        BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    )?.asImageBitmap()
                }
            }
        }.getOrNull()
    }

    val image = bitmap

    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop
        )
    } else {
        // A placeholder of the same size, so the row does not move when the image lands.
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    }
}

private const val MAX_REPOSITORY_AVATAR_BYTES = 4 * 1024 * 1024
private const val MAX_REPOSITORY_AVATAR_DIMENSION = 512

@Composable
private fun CatalogMetadataPill(text: String, modifier: Modifier = Modifier) {
    GlassPillSurface(modifier = modifier) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun CatalogDetailsPager(
    repos: List<ModuleRepo>,
    initialPage: Int,
    installing: String?,
    downloading: String?,
    uninstalling: String? = null,
    transferProgress: Float? = null,
    onBack: () -> Unit,
    onInstall: (ModuleRepo) -> Unit,
    onDownload: (ModuleRepo) -> Unit,
    isFavorite: (ModuleRepo) -> Boolean,
    onToggleFavorite: (ModuleRepo) -> Unit,
    onOpenGitHub: (ModuleRepo) -> Unit,
    installedPackageName: (ModuleRepo) -> String? = { null },
    onOpenInstalled: (String) -> Unit = {},
    onUninstallInstalled: (ModuleRepo, String) -> Unit = { _, _ -> },
) {
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { repos.size })
    val view = LocalView.current
    val context = LocalContext.current
    var previousPage by remember { mutableIntStateOf(initialPage) }
    BackHandler(onBack = onBack)
    LaunchedEffect(pagerState.currentPage) {
        if (previousPage != pagerState.currentPage) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            previousPage = pagerState.currentPage
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        TopAppBar(
            title = { Text(repos.getOrNull(pagerState.currentPage)?.name.orEmpty(), maxLines = 1) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                repos.getOrNull(pagerState.currentPage)?.let { current ->
                    IconButton(onClick = {
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, current.name)
                            putExtra(Intent.EXTRA_TEXT, current.name + "\n" + current.htmlUrl)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(share, current.name))
                        }
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "Share app")
                    }
                    IconButton(onClick = { onToggleFavorite(current) }) {
                        Icon(
                            if (isFavorite(current)) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (isFavorite(current)) "Remove from favorites" else "Add to favorites"
                        )
                    }
                }
                Text(
                    stringResource(R.string.catalog_readme_page, pagerState.currentPage + 1, repos.size),
                    modifier = Modifier.padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.labelLarge
                )
            },
            windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp)
        )

        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { page ->
            val repo = repos.getOrNull(page) ?: return@HorizontalPager
            var readme by remember(repo.fullName) { mutableStateOf<String?>(null) }
            var readmeError by remember(repo.fullName) { mutableStateOf<String?>(null) }
            var readmeLoading by remember(repo.fullName) { mutableStateOf(true) }
            var expandedReadme by remember(repo.fullName) { mutableStateOf(false) }
            val isInstalling = installing == repo.fullName
            val isDownloading = downloading == repo.fullName
            val isUninstalling = uninstalling == repo.fullName
            val release = repo.release
            val owner = repo.owner?.login?.takeIf { it.isNotBlank() } ?: repo.fullName.substringBefore('/')

            LaunchedEffect(repo.fullName) {
                val branches = (listOf(repo.defaultBranch, "main", "master")).filter { it.isNotBlank() }.distinct()
                val urls = branches.flatMap { branch ->
                    listOf("README.md", "readme.md").map { file ->
                        "https://raw.githubusercontent.com/" + repo.fullName + "/" + branch + "/" + file
                    }
                }
                var lastError: String? = null
                for (url in urls) {
                    try {
                        val content = ModuleCatalog.download(url).toString(Charsets.UTF_8).take(20000)
                        if (content.isNotBlank()) {
                            readme = content
                            break
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastError = e.message
                    }
                }
                if (readme == null) readmeError = lastError?.takeIf { it.isNotBlank() }
                    ?: context.getString(R.string.catalog_readme_unavailable)
                readmeLoading = false
            }

            val cleanSummary = remember(readme, repo.description) {
                readme?.let { sanitizeStoreDescription(it) }?.takeIf { it.isNotBlank() }
                    ?: repo.description.ifBlank { "No short description is provided by this repository." }
            }
            val screenshots = remember(readme, repo.fullName, repo.defaultBranch) {
                extractReadmeScreenshots(readme.orEmpty(), repo.fullName, repo.defaultBranch)
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header: Avatar (with active progress ring when installing/downloading) + Title + Owner
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(68.dp)) {
                            if (isInstalling || isDownloading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(66.dp),
                                    strokeWidth = 3.dp
                                )
                            }
                            Avatar(repo.avatarUrl)
                        }
                        Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(repo.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("@$owner", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val pct = if ((isInstalling || isDownloading) && transferProgress != null) {
                                " ${(transferProgress * 100).toInt().coerceIn(0, 100)}%"
                            } else ""
                            Text(
                                when {
                                    isInstalling -> "Installing via authorized backend…$pct"
                                    isDownloading -> "Downloading APK…$pct"
                                    else -> listOfNotNull(release?.tag?.takeIf { it.isNotBlank() }, "GitHub").joinToString(" · ")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (isInstalling || isDownloading) {
                        val animatedProg by animateFloatAsState(
                            targetValue = (transferProgress ?: 0f).coerceIn(0f, 1f),
                            animationSpec = tween(durationMillis = 150),
                            label = "catalogDetailDownloadProgress"
                        )
                        Spacer(Modifier.height(10.dp))
                        if (transferProgress != null) {
                            OmniLinearProgress(progress = animatedProg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        } else {
                            OmniLinearProgress(
                                progress = null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                }

                // Full-width pill Install / Open / Uninstall & Download actions
                item {
                    val installedPkg = installedPackageName(repo)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!installedPkg.isNullOrBlank() && !isInstalling && !isDownloading) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OmniPrimaryButton(
                                    onClick = { onOpenInstalled(installedPkg) },
                                    modifier = Modifier.weight(1f),
                                    enabled = !isUninstalling
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null)
                                    Text("Open", Modifier.padding(start = 6.dp))
                                }
                                OmniTonalButton(
                                    onClick = { onUninstallInstalled(repo, installedPkg) },
                                    modifier = Modifier.weight(1f),
                                    enabled = !isUninstalling
                                ) {
                                    Text(if (isUninstalling) "Uninstalling…" else "Uninstall")
                                }
                            }
                            if (isUninstalling) {
                                OmniLinearProgress(progress = null, modifier = Modifier.fillMaxWidth())
                            }
                        } else {
                            OmniPrimaryButton(
                                onClick = { onInstall(repo) },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !release?.apkUrl.isNullOrBlank() && !isInstalling && !isDownloading
                            ) {
                                Icon(Icons.Filled.SystemUpdate, contentDescription = null)
                                Text(if (isInstalling) "Installing…" else "Install", Modifier.padding(start = 8.dp))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OmniTonalButton(
                                onClick = { onDownload(repo) },
                                modifier = Modifier.weight(1f),
                                enabled = !release?.apkUrl.isNullOrBlank() && !isInstalling && !isDownloading
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null)
                                Text("Download APK", Modifier.padding(start = 6.dp))
                            }
                            OmniTonalButton(
                                onClick = { onOpenGitHub(repo) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null)
                                Text("Source code", Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                    if (!isInstalling && !isDownloading && release?.apkUrl.isNullOrBlank()) {
                        Text(
                            "No APK release asset is listed. You can still inspect the source repository.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }

                // Horizontally scrollable metadata pills
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CatalogMetadataPill(repo.category.ifBlank { "Shizuku app" })
                        if (release?.tag?.isNotBlank() == true) CatalogMetadataPill(release.tag)
                        repo.language?.takeIf { it.isNotBlank() }?.let { CatalogMetadataPill(it) }
                        if (repo.updatedAt.isNotBlank()) CatalogMetadataPill(repo.updatedAt.take(10))
                    }
                }

                // Clean Stats card strip
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CatalogMetric(repo.stars.toString(), "GitHub stars", Modifier.weight(1f))
                        CatalogMetric(release?.tag?.ifBlank { "—" } ?: "—", "Latest release", Modifier.weight(1f))
                        CatalogMetric(repo.updatedAt.take(10).ifBlank { "—" }, "Last updated", Modifier.weight(1f))
                    }
                }

                // Clean About / Description card (HTML & markdown badges stripped)
                item {
                    Surface(
                        onClick = { expandedReadme = !expandedReadme },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("More about this app", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            when {
                                readmeLoading -> {
                                    LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                                    Text("Loading README details…", style = MaterialTheme.typography.bodySmall)
                                }
                                readme != null -> {
                                    Text(
                                        text = if (expandedReadme) cleanSummary else cleanSummary.take(420),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = if (expandedReadme) Int.MAX_VALUE else 6,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (cleanSummary.length > 420) {
                                        Text(
                                            text = if (expandedReadme) "Show less" else "Read full description",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                else -> Text(
                                    repo.description.ifBlank { readmeError ?: context.getString(R.string.catalog_readme_unavailable) },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Skip screenshots carousel completely when no screenshots exist in README
                if (screenshots.isNotEmpty()) {
                    item {
                        var viewerState by remember { mutableStateOf<ImageViewerState?>(null) }
                        ScreenshotGallery(
                            images = screenshots,
                            itemWidth = 156.dp,
                            itemHeight = 276.dp,
                            onImageClick = { idx ->
                                viewerState = ImageViewerState(images = screenshots, initialIndex = idx)
                            }
                        )
                        viewerState?.let { active ->
                            FullScreenImageViewer(
                                state = active,
                                onDismiss = { viewerState = null }
                            )
                        }
                    }
                }

                // Source code & release card
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Repository details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("Repository: ${repo.fullName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (repo.topics.isNotEmpty()) {
                                Text("Topics: ${repo.topics.take(8).joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (release != null) {
                                val title = release.name.ifBlank { release.tag }
                                if (title.isNotBlank()) {
                                    Text("Release: $title", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogMetric(value: String, label: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

private fun apkFileName(repo: ModuleRepo): String {
    val app = repo.name.replace(CATALOG_SAFE_FILE_REGEX, "_")
    val version = repo.release?.tag.orEmpty().replace(CATALOG_SAFE_FILE_REGEX, "_")
    return listOf(app, version).filter { it.isNotBlank() }.joinToString("-") + ".apk"
}

private suspend fun awaitDownload(
    context: Context,
    manager: DownloadManager,
    downloadId: Long,
    onProgress: (Float?) -> Unit = {}
) = withContext(Dispatchers.IO) {
    while (true) {
        val query = DownloadManager.Query().setFilterById(downloadId)
        manager.query(query).use { cursor ->
            if (!cursor.moveToFirst()) {
                throw IllegalStateException(context.getString(R.string.catalog_download_failed, "not found"))
            }
            val downloadedIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            if (downloadedIdx >= 0 && totalIdx >= 0) {
                val downloaded = cursor.getLong(downloadedIdx)
                val total = cursor.getLong(totalIdx)
                if (total > 0L) {
                    onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                } else {
                    onProgress(null)
                }
            }
            when (cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    onProgress(1f)
                    return@withContext
                }
                DownloadManager.STATUS_FAILED -> {
                    val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    throw IllegalStateException(context.getString(R.string.catalog_download_failed, reason))
                }
            }
        }
        delay(200)
    }
}

private fun extractReadmeScreenshots(readme: String, fullName: String, branch: String): List<String> {
    if (readme.isBlank()) return emptyList()
    val rawUrls = buildList {
        CATALOG_README_IMG_TAG_REGEX.findAll(readme).forEach {
            add(it.groupValues[1].trim())
        }
        CATALOG_README_MD_IMG_REGEX.findAll(readme).forEach {
            add(it.groupValues[1].trim())
        }
    }
    val safeBranch = branch.ifBlank { "main" }
    return rawUrls.mapNotNull { url ->
        val resolved = when {
            url.startsWith("http://", true) || url.startsWith("https://", true) -> url
            url.startsWith("//") -> "https:$url"
            else -> "https://raw.githubusercontent.com/$fullName/$safeBranch/${url.trimStart('.', '/')}"
        }
        val lower = resolved.lowercase(Locale.ROOT)
        if ("shields.io" in lower || "badge" in lower || lower.endsWith(".svg") ||
            "star-history" in lower || "komarev" in lower || "hits.seeyoufarm" in lower ||
            "logo" in lower || "icon" in lower
        ) {
            null
        } else resolved
    }.distinct().take(8)
}

private const val CATALOG_PREFERENCES = "shizuku_store"
private const val CATALOG_FAVORITES = "favorite_repositories"
private val CATALOG_SAFE_FILE_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("[^A-Za-z0-9._-]") }
private val CATALOG_README_IMG_TAG_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""<img[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
}
private val CATALOG_README_MD_IMG_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""!\[[^\]]*]\(([^)\s]+)(?:\s+"[^"]*")?\)""")
}
