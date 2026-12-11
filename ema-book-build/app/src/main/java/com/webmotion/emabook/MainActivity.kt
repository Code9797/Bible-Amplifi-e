package com.webmotion.emabook

import android.content.Context
import android.os.Bundle
import android.util.Xml
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.xmlpull.v1.XmlPullParser

private data class BookPage(val number: Int, val blocks: List<String>)
private data class RenderBlock(val text: String, val isTitle: Boolean)
private enum class Screen { READER, ABOUT, DOWNLOAD, VERSION }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent { EmaBookApp(this) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmaBookApp(context: Context) {
    val pages = remember { loadBook(context) }
    val prefs = remember { context.getSharedPreferences("ema_book", Context.MODE_PRIVATE) }
    var currentPage by remember {
        mutableIntStateOf(
            prefs.getInt("last_page", 0).coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        )
    }
    var screen by remember { mutableStateOf(Screen.READER) }
    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var fontSize by remember { mutableFloatStateOf(prefs.getFloat("font_size", 18f)) }
    var dark by remember { mutableStateOf(prefs.getBoolean("dark", false)) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val scheme = if (dark) {
        darkColorScheme(primary = Color(0xFF9FA8DA), background = Color(0xFF111111), surface = Color(0xFF111111))
    } else {
        lightColorScheme(primary = Color(0xFF3F51B5), background = Color.White, surface = Color.White)
    }

    MaterialTheme(colorScheme = scheme) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_ema_ministere),
                            contentDescription = "Logo Église Ministère des Anges",
                            modifier = Modifier.size(96.dp),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("Ema Book", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text("Confession de la Parole de Dieu", fontSize = 14.sp)
                    }
                    HorizontalDivider()
                    DrawerItem("À propos", Icons.Default.Info) {
                        screen = Screen.ABOUT
                        scope.launch { drawerState.close() }
                    }
                    DrawerItem("Téléchargement", Icons.Default.Download) {
                        screen = Screen.DOWNLOAD
                        scope.launch { drawerState.close() }
                    }
                    DrawerItem("Version de l'application", Icons.Default.SystemUpdateAlt) {
                        screen = Screen.VERSION
                        scope.launch { drawerState.close() }
                    }
                }
            }
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                when (screen) {
                                    Screen.READER -> if (pages.isEmpty()) "Ema Book" else "Page ${pages[currentPage].number}"
                                    Screen.ABOUT -> "À propos"
                                    Screen.DOWNLOAD -> "Téléchargement"
                                    Screen.VERSION -> "Version de l'application"
                                }
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, "Menu")
                            }
                        },
                        actions = {
                            if (screen == Screen.READER) {
                                IconButton(onClick = { searchOpen = true }) {
                                    Icon(Icons.Default.Search, "Rechercher")
                                }
                                IconButton(onClick = {
                                    dark = !dark
                                    prefs.edit().putBoolean("dark", dark).apply()
                                }) {
                                    Icon(if (dark) Icons.Default.LightMode else Icons.Default.DarkMode, "Thème")
                                }
                            } else {
                                IconButton(onClick = { screen = Screen.READER }) {
                                    Icon(Icons.Default.MenuBook, "Lecture")
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color(0xFF424242),
                            titleContentColor = Color.White,
                            navigationIconContentColor = Color.White,
                            actionIconContentColor = Color.White
                        )
                    )
                }
            ) { padding ->
                Box(Modifier.padding(padding).fillMaxSize()) {
                    when (screen) {
                        Screen.READER -> ReaderScreen(
                            pages = pages,
                            currentPage = currentPage,
                            fontSize = fontSize,
                            onPage = {
                                currentPage = it.coerceIn(0, pages.lastIndex)
                                prefs.edit().putInt("last_page", currentPage).apply()
                            },
                            onFont = {
                                fontSize = it.coerceIn(14f, 30f)
                                prefs.edit().putFloat("font_size", fontSize).apply()
                            }
                        )
                        Screen.ABOUT -> AboutScreen(pages)
                        Screen.DOWNLOAD -> DownloadScreen()
                        Screen.VERSION -> VersionScreen()
                    }
                }
            }
        }

        if (searchOpen) {
            SearchDialog(
                pages = pages,
                query = query,
                onQuery = { query = it },
                onDismiss = { searchOpen = false },
                onSelect = {
                    currentPage = it
                    prefs.edit().putInt("last_page", currentPage).apply()
                    screen = Screen.READER
                    searchOpen = false
                }
            )
        }
    }
}

@Composable
private fun DrawerItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(label) },
        selected = false,
        onClick = onClick,
        icon = { Icon(icon, null) },
        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
    )
}

@Composable
private fun ReaderScreen(
    pages: List<BookPage>,
    currentPage: Int,
    fontSize: Float,
    onPage: (Int) -> Unit,
    onFont: (Float) -> Unit
) {
    if (pages.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Livre indisponible") }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onFont(fontSize - 1f) }) { Icon(Icons.Default.TextDecrease, "Réduire") }
            Text("${fontSize.toInt()} sp", modifier = Modifier.weight(1f))
            IconButton(onClick = { onFont(fontSize + 1f) }) { Icon(Icons.Default.TextIncrease, "Agrandir") }
        }
        HorizontalDivider()
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)
        ) {
            items(numberedBlocksForPage(pages, currentPage)) { block ->
                Text(
                    text = block.text,
                    fontSize = fontSize.sp,
                    lineHeight = (fontSize * 1.55f).sp,
                    fontWeight = if (block.isTitle) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.fillMaxWidth().padding(vertical = if (block.isTitle) 10.dp else 7.dp)
                )
            }
        }
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                enabled = currentPage > 0,
                onClick = { onPage(currentPage - 1) }
            ) {
                Icon(Icons.Default.ChevronLeft, null)
                Text("Précédent")
            }
            Text("${currentPage + 1} / ${pages.size}")
            FilledTonalButton(
                enabled = currentPage < pages.lastIndex,
                onClick = { onPage(currentPage + 1) }
            ) {
                Text("Suivant")
                Icon(Icons.Default.ChevronRight, null)
            }
        }
    }
}

@Composable
private fun AboutScreen(pages: List<BookPage>) {
    val intro = remember(pages) {
        pages.drop(2).take(2).flatMap { it.blocks }
            .filter { it.isNotBlank() && !it.matches(Regex("^\\d{1,3}$")) }
    }
    LazyColumn(contentPadding = PaddingValues(24.dp)) {
        item {
            Text("Introduction", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
        }
        items(intro) { p ->
            Text(p, fontSize = 17.sp, lineHeight = 27.sp, modifier = Modifier.padding(bottom = 12.dp))
        }
    }
}

@Composable
private fun DownloadScreen() {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Download, null, modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(18.dp))
        Text("Téléchargement", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(
            "Le Livre de Confessions EMA est intégré à l'application et disponible hors connexion.",
            fontSize = 17.sp
        )
    }
}

@Composable
private fun VersionScreen() {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.logo_ema_ministere),
            contentDescription = "Logo Église Ministère des Anges",
            modifier = Modifier.size(120.dp),
            contentScale = ContentScale.Fit
        )
        Spacer(Modifier.height(18.dp))
        Text("Ema Book", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Version 1.0.2", fontSize = 18.sp)
    }
}

@Composable
private fun SearchDialog(
    pages: List<BookPage>,
    query: String,
    onQuery: (String) -> Unit,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val results = remember(query, pages) {
        val q = query.trim()
        if (q.length < 2) emptyList()
        else pages.mapIndexedNotNull { index, page ->
            if (page.blocks.joinToString(" ").contains(q, ignoreCase = true)) index else null
        }.take(80)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rechercher dans le livre") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    placeholder = { Text("Mot ou expression") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(results) { index ->
                        Column(
                            Modifier.fillMaxWidth()
                                .clickable { onSelect(index) }
                                .padding(vertical = 10.dp)
                        ) {
                            Text("Page ${pages[index].number}", fontWeight = FontWeight.Bold)
                            Text(
                                pages[index].blocks.joinToString(" ").take(180),
                                maxLines = 3,
                                fontSize = 13.sp
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    )
}

private fun loadBook(context: Context): List<BookPage> {
    val pages = mutableListOf<BookPage>()
    context.assets.open("ema_book.xml").use { input ->
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")
        var event = parser.eventType
        var pageNumber = 0
        var inPage = false
        var inLine = false
        var inBlock = false
        var currentBlocks = mutableListOf<String>()
        var blockLines = mutableListOf<String>()

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "page" -> {
                        pageNumber = parser.getAttributeValue(null, "numero")?.toIntOrNull() ?: (pages.size + 1)
                        currentBlocks = mutableListOf()
                        inPage = true
                    }
                    "bloc" -> if (inPage) {
                        inBlock = true
                        blockLines = mutableListOf()
                    }
                    "ligne" -> if (inPage) inLine = true
                }
                XmlPullParser.TEXT -> if (inPage && inLine && inBlock) {
                    blockLines.add(parser.text ?: "")
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "ligne" -> inLine = false
                    "bloc" -> {
                        val block = blockLines.joinToString(" ") { it.trim() }
                            .replace(Regex("\\s+"), " ")
                            .trim()
                        currentBlocks.add(block)
                        inBlock = false
                    }
                    "page" -> {
                        pages.add(BookPage(pageNumber, currentBlocks.toList()))
                        inPage = false
                    }
                }
            }
            event = parser.next()
        }
    }
    return pages
}

private fun numberedBlocksForPage(pages: List<BookPage>, pageIndex: Int): List<RenderBlock> {
    if (pageIndex !in pages.indices) return emptyList()

    var paragraphNumber = 0
    var activeConfession = false

    for (index in 0 until pageIndex) {
        pages[index].blocks.forEach { raw ->
            val block = raw.trim()
            if (block.isBlank() || isPageNumber(block)) return@forEach
            when {
                isConfessionTitle(block) -> {
                    paragraphNumber = 0
                    activeConfession = true
                }
                isMajorTitle(block) -> Unit
                activeConfession && isReadableParagraph(block) -> paragraphNumber++
            }
        }
    }

    val output = mutableListOf<RenderBlock>()
    pages[pageIndex].blocks.forEach { raw ->
        val block = raw.trim()
        if (block.isBlank() || isPageNumber(block)) return@forEach

        when {
            isConfessionTitle(block) -> {
                paragraphNumber = 0
                activeConfession = true
                output.add(RenderBlock(block, true))
            }
            isMajorTitle(block) -> output.add(RenderBlock(block, true))
            activeConfession && isReadableParagraph(block) -> {
                paragraphNumber++
                output.add(RenderBlock("$paragraphNumber. $block", false))
            }
            else -> output.add(RenderBlock(block, false))
        }
    }
    return output
}

private fun isPageNumber(text: String) = text.matches(Regex("^\\d{1,3}$"))

private fun isMajorTitle(text: String): Boolean {
    val t = text.trim()
    return t.length <= 120 && t.any { it.isLetter() } && t.uppercase() == t
}

private fun isConfessionTitle(text: String): Boolean {
    val t = text.uppercase()
    return isMajorTitle(text) && (
        t.contains("CONFESSION") ||
        t.contains("VISION DE L’EGLISE") ||
        t.contains("VISION DE L'EGLISE") ||
        t.contains("PRIERE") ||
        t.contains("PRIÈRE")
    )
}

private fun isReadableParagraph(text: String) = text.length >= 3 && text.any { it.isLetter() }
