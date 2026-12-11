package com.webmotion.emabook

import android.content.Context
import android.os.Bundle
import android.util.Xml
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import kotlinx.coroutines.launch
import org.xmlpull.v1.XmlPullParser

data class BookItem(val kind: String, val text: String, val number: Int?)
data class BookSection(val title: String, val type: String, val items: List<BookItem>)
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
    val sections = remember { loadBook(context) }
    val prefs = remember { context.getSharedPreferences("ema_book", Context.MODE_PRIVATE) }
    var currentSection by remember {
        mutableIntStateOf(
            prefs.getInt("last_section", 0)
                .coerceIn(0, (sections.size - 1).coerceAtLeast(0))
        )
    }
    var screen by remember { mutableStateOf(Screen.READER) }
    var dark by remember { mutableStateOf(prefs.getBoolean("dark", false)) }
    var fontSize by remember { mutableFloatStateOf(prefs.getFloat("font_size", 18f)) }
    var searchOpen by remember { mutableStateOf(false) }
    var sectionListOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFF9FA8DA),
            background = Color(0xFF111111),
            surface = Color(0xFF111111)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF173A8F),
            background = Color.White,
            surface = Color.White
        )
    }

    MaterialTheme(colorScheme = scheme) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_ema_ministere),
                            contentDescription = "Logo Église Ministère des Anges",
                            modifier = Modifier.size(104.dp),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("Ema Bible", fontSize = 24.sp, fontWeight = FontWeight.Bold)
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
                                    Screen.READER -> sections.getOrNull(currentSection)?.title ?: "Ema Bible"
                                    Screen.ABOUT -> "À propos"
                                    Screen.DOWNLOAD -> "Téléchargement"
                                    Screen.VERSION -> "Version de l'application"
                                },
                                maxLines = 1
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, "Menu")
                            }
                        },
                        actions = {
                            if (screen == Screen.READER) {
                                IconButton(onClick = { sectionListOpen = true }) {
                                    Icon(Icons.Default.List, "Sections")
                                }
                                IconButton(onClick = { searchOpen = true }) {
                                    Icon(Icons.Default.Search, "Rechercher")
                                }
                                IconButton(onClick = {
                                    dark = !dark
                                    prefs.edit().putBoolean("dark", dark).apply()
                                }) {
                                    Icon(
                                        if (dark) Icons.Default.LightMode else Icons.Default.DarkMode,
                                        "Thème"
                                    )
                                }
                            } else {
                                IconButton(onClick = { screen = Screen.READER }) {
                                    Icon(Icons.Default.MenuBook, "Lecture")
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color(0xFF173A8F),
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
                            sections = sections,
                            currentSection = currentSection,
                            fontSize = fontSize,
                            onSectionChange = {
                                currentSection = it.coerceIn(0, sections.lastIndex)
                                prefs.edit().putInt("last_section", currentSection).apply()
                            },
                            onFontChange = {
                                fontSize = it.coerceIn(14f, 30f)
                                prefs.edit().putFloat("font_size", fontSize).apply()
                            }
                        )
                        Screen.ABOUT -> AboutScreen(sections, fontSize)
                        Screen.DOWNLOAD -> DownloadScreen()
                        Screen.VERSION -> VersionScreen()
                    }
                }
            }
        }

        if (searchOpen) {
            SearchDialog(
                sections = sections,
                query = query,
                onQuery = { query = it },
                onDismiss = { searchOpen = false },
                onSelect = {
                    currentSection = it
                    prefs.edit().putInt("last_section", currentSection).apply()
                    screen = Screen.READER
                    searchOpen = false
                }
            )
        }

        if (sectionListOpen) {
            SectionListDialog(
                sections = sections,
                onDismiss = { sectionListOpen = false },
                onSelect = {
                    currentSection = it
                    prefs.edit().putInt("last_section", currentSection).apply()
                    sectionListOpen = false
                }
            )
        }
    }
}

@Composable
private fun DrawerItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        label = { Text(label) },
        selected = false,
        onClick = onClick,
        icon = { Icon(icon, null) },
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
    )
}

@Composable
private fun ReaderScreen(
    sections: List<BookSection>,
    currentSection: Int,
    fontSize: Float,
    onSectionChange: (Int) -> Unit,
    onFontChange: (Float) -> Unit
) {
    val section = sections.getOrNull(currentSection)
    if (section == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Livre indisponible")
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onFontChange(fontSize - 1f) }) {
                Icon(Icons.Default.TextDecrease, "Réduire")
            }
            Text("${fontSize.toInt()} sp", modifier = Modifier.weight(1f))
            IconButton(onClick = { onFontChange(fontSize + 1f) }) {
                Icon(Icons.Default.TextIncrease, "Agrandir")
            }
        }
        HorizontalDivider()

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp)
        ) {
            item {
                Text(
                    section.title,
                    fontSize = (fontSize + 5f).sp,
                    lineHeight = (fontSize + 10f).sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp)
                )
            }

            itemsIndexed(section.items) { _, item ->
                when (item.kind) {
                    "subtitle" -> Text(
                        item.text,
                        fontSize = (fontSize + 2f).sp,
                        lineHeight = (fontSize + 7f).sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp)
                    )
                    else -> {
                        val shown =
                            if (item.number != null) "${item.number}. ${item.text}"
                            else item.text
                        Text(
                            shown,
                            fontSize = fontSize.sp,
                            lineHeight = (fontSize * 1.55f).sp,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)
                        )
                    }
                }
            }
        }

        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                enabled = currentSection > 0,
                onClick = { onSectionChange(currentSection - 1) }
            ) {
                Icon(Icons.Default.ChevronLeft, null)
                Text("Précédent")
            }
            Text("${currentSection + 1} / ${sections.size}")
            FilledTonalButton(
                enabled = currentSection < sections.lastIndex,
                onClick = { onSectionChange(currentSection + 1) }
            ) {
                Text("Suivant")
                Icon(Icons.Default.ChevronRight, null)
            }
        }
    }
}

@Composable
private fun AboutScreen(sections: List<BookSection>, fontSize: Float) {
    val intro = sections.firstOrNull { it.type == "introduction" }
    LazyColumn(contentPadding = PaddingValues(24.dp)) {
        item {
            Text("Introduction", fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
        }
        if (intro != null) {
            itemsIndexed(intro.items.filter { it.kind == "paragraph" }) { _, p ->
                Text(
                    p.text,
                    fontSize = fontSize.sp,
                    lineHeight = (fontSize * 1.55f).sp,
                    modifier = Modifier.padding(bottom = 14.dp)
                )
            }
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
            "Le Livre de Confessions EMA corrigé est intégré à l'application et disponible hors connexion.",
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
            modifier = Modifier.size(140.dp),
            contentScale = ContentScale.Fit
        )
        Spacer(Modifier.height(18.dp))
        Text("Ema Bible", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Version 1.0.3", fontSize = 18.sp)
    }
}

@Composable
private fun SearchDialog(
    sections: List<BookSection>,
    query: String,
    onQuery: (String) -> Unit,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val results = remember(query, sections) {
        val q = query.trim()
        if (q.length < 2) emptyList()
        else sections.mapIndexedNotNull { index, section ->
            val all = section.title + " " + section.items.joinToString(" ") { it.text }
            if (all.contains(q, ignoreCase = true)) index else null
        }.take(80)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rechercher dans le livre") },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fermer") }
        },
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
                    itemsIndexed(results) { _, index ->
                        Column(
                            Modifier.fillMaxWidth()
                                .clickable { onSelect(index) }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(sections[index].title, fontWeight = FontWeight.Bold)
                            Text(
                                sections[index].items.joinToString(" ") { it.text }.take(180),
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

@Composable
private fun SectionListDialog(
    sections: List<BookSection>,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sections du livre") },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fermer") }
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 500.dp)) {
                itemsIndexed(sections) { index, section ->
                    Text(
                        section.title,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth()
                            .clickable { onSelect(index) }
                            .padding(vertical = 10.dp)
                    )
                    HorizontalDivider()
                }
            }
        }
    )
}

private fun loadBook(context: Context): List<BookSection> {
    val sections = mutableListOf<BookSection>()

    context.assets.open("ema_book.xml").use { input ->
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")

        var event = parser.eventType
        var inSection = false
        var sectionType = "confession"
        var sectionTitle = ""
        var activeTextTag: String? = null
        var currentNumber: Int? = null
        var textBuffer = StringBuilder()
        var items = mutableListOf<BookItem>()

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "section" -> {
                            inSection = true
                            sectionType =
                                parser.getAttributeValue(null, "type") ?: "confession"
                            sectionTitle = ""
                            items = mutableListOf()
                        }
                        "titre", "sous_titre", "paragraphe" -> if (inSection) {
                            activeTextTag = parser.name
                            textBuffer = StringBuilder()
                            currentNumber =
                                parser.getAttributeValue(null, "numero")?.toIntOrNull()
                        }
                    }
                }

                XmlPullParser.TEXT -> {
                    if (inSection && activeTextTag != null) {
                        textBuffer.append(parser.text ?: "")
                    }
                }

                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "titre" -> {
                            if (inSection) sectionTitle = textBuffer.toString().trim()
                            activeTextTag = null
                        }
                        "sous_titre" -> {
                            if (inSection) {
                                val value = textBuffer.toString().trim()
                                if (value.isNotEmpty()) {
                                    items.add(BookItem("subtitle", value, null))
                                }
                            }
                            activeTextTag = null
                        }
                        "paragraphe" -> {
                            if (inSection) {
                                val value = textBuffer.toString().trim()
                                if (value.isNotEmpty()) {
                                    items.add(BookItem("paragraph", value, currentNumber))
                                }
                            }
                            activeTextTag = null
                        }
                        "section" -> {
                            if (sectionTitle.isNotBlank()) {
                                sections.add(
                                    BookSection(
                                        sectionTitle,
                                        sectionType,
                                        items.toList()
                                    )
                                )
                            }
                            inSection = false
                        }
                    }
                }
            }

            event = parser.next()
        }
    }

    return sections
}
