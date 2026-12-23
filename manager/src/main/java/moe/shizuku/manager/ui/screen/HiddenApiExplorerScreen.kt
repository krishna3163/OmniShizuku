@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package moe.shizuku.manager.ui.screen

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.lang.reflect.Executable
import java.lang.reflect.Method

private data class ReflectedApiMethod(
    val className: String,
    val methodName: String,
    val signature: String,
    val paramTypes: List<Class<*>>,
    val isStaticZeroArg: Boolean,
    val isStaticSingleString: Boolean
)

@Composable
fun HiddenApiExplorerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("hidden_api_explorer", Context.MODE_PRIVATE) }
    var classNameInput by remember { mutableStateOf("android.os.SystemProperties") }
    var filterQuery by remember { mutableStateOf("") }
    var bookmarks by remember { mutableStateOf(prefs.getStringSet("bookmarks", emptySet())?.toSet() ?: emptySet()) }
    var invokeOutput by remember { mutableStateOf<String?>(null) }
    var selectedStringMethod by remember { mutableStateOf<ReflectedApiMethod?>(null) }
    var testArgInput by remember { mutableStateOf("ro.build.version.release") }

    val curatedClasses = remember {
        listOf(
            "android.os.SystemProperties",
            "android.os.UserHandle",
            "android.app.ActivityManager",
            "android.provider.Settings\$Global",
            "android.content.pm.PackageManager",
            "android.os.ServiceManager"
        )
    }

    val methods = remember(classNameInput) {
        loadHiddenMethods(classNameInput.trim())
    }
    val filtered = remember(methods, filterQuery, bookmarks) {
        val q = filterQuery.trim().lowercase()
        methods.filter { m ->
            q.isEmpty() || m.methodName.lowercase().contains(q) || m.signature.lowercase().contains(q)
        }.sortedByDescending { "${it.className}#${it.signature}" in bookmarks }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Hidden API Explorer", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                curatedClasses.take(3).forEach { cls ->
                    FilterChip(
                        selected = classNameInput == cls,
                        onClick = { classNameInput = cls },
                        label = { Text(cls.substringAfterLast('.'), maxLines = 1) }
                    )
                }
            }

            OutlinedTextField(
                value = classNameInput,
                onValueChange = { classNameInput = it },
                label = { Text("Class name (via HiddenApiBypass)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                label = { Text("Filter methods (${filtered.size})") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            invokeOutput?.let { out ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = out,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                itemsIndexed(filtered, key = { idx, m -> "${m.className}#${m.signature}#$idx" }) { _, m ->
                    val bookmarkKey = "${m.className}#${m.signature}"
                    val isBookmarked = bookmarkKey in bookmarks
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.methodName, fontWeight = FontWeight.SemiBold)
                                Text(
                                    m.signature,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (m.isStaticZeroArg || m.isStaticSingleString) {
                                IconButton(
                                    onClick = {
                                        if (m.isStaticZeroArg) {
                                            invokeOutput = safeInvokeStatic(m, null)
                                        } else {
                                            selectedStringMethod = m
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Test Call")
                                }
                            }
                            IconButton(
                                onClick = {
                                    val updated = if (isBookmarked) bookmarks - bookmarkKey else bookmarks + bookmarkKey
                                    bookmarks = updated
                                    prefs.edit().putStringSet("bookmarks", updated).apply()
                                }
                            ) {
                                Icon(
                                    if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = "Bookmark"
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedStringMethod?.let { m ->
        AlertDialog(
            onDismissRequest = { selectedStringMethod = null },
            title = { Text("Invoke ${m.methodName}(String)") },
            text = {
                OutlinedTextField(
                    value = testArgInput,
                    onValueChange = { testArgInput = it },
                    label = { Text("String argument") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        invokeOutput = safeInvokeStatic(m, testArgInput)
                        selectedStringMethod = null
                    }
                ) {
                    Text("Run")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedStringMethod = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun loadHiddenMethods(className: String): List<ReflectedApiMethod> {
    if (className.isBlank()) return emptyList()
    return runCatching {
        val cls = Class.forName(className)
        val executables: List<Executable> = if (Build.VERSION.SDK_INT >= 28) {
            HiddenApiBypass.getDeclaredMethods(cls)
        } else {
            cls.declaredMethods.toList()
        }
        executables.filterIsInstance<Method>().map { m ->
            val params = m.parameterTypes.toList()
            val isStatic = java.lang.reflect.Modifier.isStatic(m.modifiers)
            ReflectedApiMethod(
                className = className,
                methodName = m.name,
                signature = "${m.returnType.simpleName} ${m.name}(${params.joinToString(", ") { it.simpleName }})",
                paramTypes = params,
                isStaticZeroArg = isStatic && params.isEmpty(),
                isStaticSingleString = isStatic && params.size == 1 && params[0] == String::class.java
            )
        }.sortedBy { it.methodName }
    }.getOrDefault(emptyList())
}

private fun safeInvokeStatic(method: ReflectedApiMethod, arg: String?): String {
    return runCatching {
        val cls = Class.forName(method.className)
        val result = if (Build.VERSION.SDK_INT >= 28) {
            if (arg == null) HiddenApiBypass.invoke(cls, null, method.methodName)
            else HiddenApiBypass.invoke(cls, null, method.methodName, arg)
        } else {
            val m = if (arg == null) cls.getDeclaredMethod(method.methodName)
            else cls.getDeclaredMethod(method.methodName, String::class.java)
            m.isAccessible = true
            if (arg == null) m.invoke(null) else m.invoke(null, arg)
        }
        "${method.methodName} => ${result ?: "null"}"
    }.getOrElse { err ->
        "Error: ${err.cause?.message ?: err.message ?: err.javaClass.simpleName}"
    }
}
