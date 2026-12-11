package com.webmotion.emabible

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

data class CItem(val kind:String,val text:String,val number:Int?)
data class CSection(val title:String,val type:String,val items:List<CItem>)
data class Verse(val number:Int,val text:String)
data class Chapter(val number:Int,val verses:List<Verse>)
data class Book(val id:String,val name:String,val chapters:List<Chapter>)
enum class Mode{BIBLE,CONFESSIONS}
enum class Page{READER,ABOUT,DOWNLOAD,VERSION}

class MainActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent{ App(this) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun App(context:Context){
    val conf=remember{loadConfessions(context)}
    val bible=remember{loadBible(context)}
    val prefs=remember{context.getSharedPreferences("ema_bible",Context.MODE_PRIVATE)}
    var mode by remember{mutableStateOf(if(prefs.getString("mode","bible")=="confessions")Mode.CONFESSIONS else Mode.BIBLE)}
    var page by remember{mutableStateOf(Page.READER)}
    var book by remember{mutableIntStateOf(prefs.getInt("book",0).coerceIn(0,(bible.size-1).coerceAtLeast(0)))}
    var chapter by remember{mutableIntStateOf(prefs.getInt("chapter",0))}
    var section by remember{mutableIntStateOf(prefs.getInt("section",0).coerceIn(0,(conf.size-1).coerceAtLeast(0)))}
    var font by remember{mutableFloatStateOf(prefs.getFloat("font",18f))}
    var dark by remember{mutableStateOf(prefs.getBoolean("dark",false))}
    var nav by remember{mutableStateOf(false)}
    val drawer=rememberDrawerState(DrawerValue.Closed)
    val scope=rememberCoroutineScope()
    val scheme=if(dark) darkColorScheme(primary=Color(0xFFFFC107),background=Color(0xFF101010),surface=Color(0xFF151515))
        else lightColorScheme(primary=Color(0xFF173A8F),background=Color.White,surface=Color.White)

    MaterialTheme(colorScheme=scheme){
        ModalNavigationDrawer(drawerState=drawer,drawerContent={
            ModalDrawerSheet(modifier=Modifier.width(300.dp)){
                Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Image(painterResource(R.drawable.logo_ema_ministere),"Logo EMA",Modifier.size(110.dp),contentScale=ContentScale.Fit)
                    Spacer(Modifier.height(10.dp))
                    Text("Ema Bible",fontSize=25.sp,fontWeight=FontWeight.Bold)
                    Text("Bible & Confessions EMA",fontSize=14.sp)
                }
                HorizontalDivider()
                drawerItem("À propos",Icons.Default.Info){page=Page.ABOUT;scope.launch{drawer.close()}}
                drawerItem("Téléchargement",Icons.Default.Download){page=Page.DOWNLOAD;scope.launch{drawer.close()}}
                drawerItem("Version de l'application",Icons.Default.SystemUpdateAlt){page=Page.VERSION;scope.launch{drawer.close()}}
            }
        }){
            Scaffold(topBar={
                TopAppBar(
                    title={Text(if(page==Page.READER)"Ema Bible" else when(page){Page.ABOUT->"À propos";Page.DOWNLOAD->"Téléchargement";Page.VERSION->"Version de l'application";else->"Ema Bible"})},
                    navigationIcon={IconButton(onClick={scope.launch{drawer.open()}}){Icon(Icons.Default.Menu,"Menu")}},
                    actions={
                        if(page==Page.READER){
                            IconButton(onClick={nav=true}){Icon(Icons.Default.List,"Navigation")}
                            IconButton(onClick={dark=!dark;prefs.edit().putBoolean("dark",dark).apply()}){Icon(if(dark)Icons.Default.LightMode else Icons.Default.DarkMode,"Thème")}
                        }else IconButton(onClick={page=Page.READER}){Icon(Icons.Default.MenuBook,"Lecture")}
                    },
                    colors=TopAppBarDefaults.topAppBarColors(containerColor=Color(0xFF173A8F),titleContentColor=Color.White,navigationIconContentColor=Color.White,actionIconContentColor=Color.White)
                )
            }){pad->
                Column(Modifier.padding(pad).fillMaxSize()){
                    if(page==Page.READER) Row(Modifier.fillMaxWidth().padding(10.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        FilterChip(mode==Mode.BIBLE,{mode=Mode.BIBLE;prefs.edit().putString("mode","bible").apply()},{Text("Bible Louis Segond")},modifier=Modifier.weight(1f))
                        FilterChip(mode==Mode.CONFESSIONS,{mode=Mode.CONFESSIONS;prefs.edit().putString("mode","confessions").apply()},{Text("Confessions EMA")},modifier=Modifier.weight(1f))
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()){
                        when(page){
                            Page.READER->if(mode==Mode.BIBLE) BibleView(bible,book,chapter,font,
                                onBook={book=it;chapter=0;prefs.edit().putInt("book",book).putInt("chapter",0).apply()},
                                onChapter={chapter=it;prefs.edit().putInt("chapter",chapter).apply()},
                                onFont={font=it.coerceIn(14f,30f);prefs.edit().putFloat("font",font).apply()})
                            else ConfView(conf,section,font,
                                onSection={section=it;prefs.edit().putInt("section",section).apply()},
                                onFont={font=it.coerceIn(14f,30f);prefs.edit().putFloat("font",font).apply()})
                            Page.ABOUT->About(conf,font)
                            Page.DOWNLOAD->Download()
                            Page.VERSION->Version()
                        }
                    }
                }
            }
        }
        if(nav){
            if(mode==Mode.BIBLE) BibleNav(bible,book,{b,c->book=b;chapter=c;prefs.edit().putInt("book",b).putInt("chapter",c).apply();nav=false},{nav=false})
            else ConfNav(conf,{section=it;prefs.edit().putInt("section",it).apply();nav=false},{nav=false})
        }
    }
}

@Composable fun drawerItem(label:String,icon:androidx.compose.ui.graphics.vector.ImageVector,onClick:()->Unit){
    NavigationDrawerItem({Text(label)},false,onClick,icon={Icon(icon,null)},modifier=Modifier.padding(horizontal=12.dp,vertical=4.dp))
}

@Composable fun FontBar(font:Float,onFont:(Float)->Unit){
    Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
        IconButton({onFont(font-1)}){Icon(Icons.Default.TextDecrease,"Réduire")}
        Text("${font.toInt()} sp",Modifier.weight(1f))
        IconButton({onFont(font+1)}){Icon(Icons.Default.TextIncrease,"Agrandir")}
    }
}

@Composable fun BibleView(bible:List<Book>,bookIndex:Int,chapterIndex:Int,font:Float,onBook:(Int)->Unit,onChapter:(Int)->Unit,onFont:(Float)->Unit){
    val b=bible.getOrNull(bookIndex)
    val c=b?.chapters?.getOrNull(chapterIndex.coerceIn(0,(b.chapters.size-1).coerceAtLeast(0)))
    if(b==null||c==null){Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Text("Bible indisponible")};return}
    Column(Modifier.fillMaxSize()){
        FontBar(font,onFont);HorizontalDivider()
        Text("${b.name} ${c.number}",fontSize=(font+6).sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(20.dp,16.dp,20.dp,8.dp))
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(20.dp,8.dp)){
            itemsIndexed(c.verses){_,v->
                Row(Modifier.fillMaxWidth().padding(bottom=10.dp)){
                    Text("${v.number}",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary,modifier=Modifier.width(34.dp))
                    Text(v.text,fontSize=font.sp,lineHeight=(font*1.5f).sp,modifier=Modifier.weight(1f))
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(8.dp),horizontalArrangement=Arrangement.SpaceBetween){
            FilledTonalButton(enabled=chapterIndex>0||bookIndex>0,onClick={
                if(chapterIndex>0)onChapter(chapterIndex-1) else if(bookIndex>0){val pb=bookIndex-1;onBook(pb);onChapter((bible[pb].chapters.size-1).coerceAtLeast(0))}
            }){Text("Précédent")}
            TextButton({}){Text("${b.name} ${c.number}")}
            FilledTonalButton(enabled=chapterIndex<b.chapters.lastIndex||bookIndex<bible.lastIndex,onClick={
                if(chapterIndex<b.chapters.lastIndex)onChapter(chapterIndex+1) else if(bookIndex<bible.lastIndex){onBook(bookIndex+1);onChapter(0)}
            }){Text("Suivant")}
        }
    }
}

@Composable fun ConfView(conf:List<CSection>,index:Int,font:Float,onSection:(Int)->Unit,onFont:(Float)->Unit){
    val s=conf.getOrNull(index)?:return
    Column(Modifier.fillMaxSize()){
        FontBar(font,onFont);HorizontalDivider()
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(20.dp,16.dp)){
            item{Text(s.title,fontSize=(font+5).sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(bottom=18.dp))}
            itemsIndexed(s.items){_,it->
                if(it.kind=="subtitle")Text(it.text,fontSize=(font+2).sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=10.dp,bottom=8.dp))
                else Text(if(it.number!=null)"${it.number}. ${it.text}" else it.text,fontSize=font.sp,lineHeight=(font*1.55f).sp,modifier=Modifier.padding(bottom=14.dp))
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(8.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            FilledTonalButton(enabled=index>0,onClick={onSection(index-1)}){Text("Précédent")}
            Text("${index+1} / ${conf.size}")
            FilledTonalButton(enabled=index<conf.lastIndex,onClick={onSection(index+1)}){Text("Suivant")}
        }
    }
}

@Composable fun About(conf:List<CSection>,font:Float){
    val intro=conf.firstOrNull{it.type=="introduction"}
    LazyColumn(contentPadding=PaddingValues(24.dp)){
        item{Text("Introduction",fontSize=27.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(16.dp))}
        if(intro!=null)itemsIndexed(intro.items.filter{it.kind=="paragraph"}){_,p->Text(p.text,fontSize=font.sp,lineHeight=(font*1.55f).sp,modifier=Modifier.padding(bottom=14.dp))}
    }
}

@Composable fun Download(){
    Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
        Icon(Icons.Default.DownloadDone,null,Modifier.size(72.dp));Spacer(Modifier.height(18.dp))
        Text("Contenus hors ligne",fontSize=25.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(14.dp))
        Text("Bible Louis Segond 1910");Text("Livre des Confessions EMA")
    }
}

@Composable fun Version(){
    Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
        Image(painterResource(R.drawable.logo_ema_ministere),"Logo EMA",Modifier.size(150.dp),contentScale=ContentScale.Fit)
        Spacer(Modifier.height(18.dp));Text("Ema Bible",fontSize=29.sp,fontWeight=FontWeight.Bold);Text("Version 1.1.0",fontSize=18.sp)
    }
}

@Composable fun BibleNav(bible:List<Book>,current:Int,onSelect:(Int,Int)->Unit,onDismiss:()->Unit){
    var b by remember{mutableIntStateOf(current)}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Navigation biblique")},confirmButton={TextButton(onDismiss){Text("Fermer")}},text={
        Column{
            Text("Livres",fontWeight=FontWeight.Bold)
            LazyColumn(Modifier.height(190.dp)){itemsIndexed(bible){i,book->Text(book.name,fontWeight=if(i==b)FontWeight.Bold else FontWeight.Normal,modifier=Modifier.fillMaxWidth().clickable{b=i}.padding(7.dp))}}
            HorizontalDivider();Text("Chapitres",fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=8.dp))
            LazyColumn(Modifier.height(190.dp)){itemsIndexed(bible.getOrNull(b)?.chapters.orEmpty()){i,ch->Text("Chapitre ${ch.number}",modifier=Modifier.fillMaxWidth().clickable{onSelect(b,i)}.padding(7.dp))}}
        }
    })
}

@Composable fun ConfNav(conf:List<CSection>,onSelect:(Int)->Unit,onDismiss:()->Unit){
    AlertDialog(onDismissRequest=onDismiss,title={Text("Confessions")},confirmButton={TextButton(onDismiss){Text("Fermer")}},text={
        LazyColumn(Modifier.heightIn(max=520.dp)){itemsIndexed(conf){i,s->Text(s.title,fontWeight=FontWeight.SemiBold,modifier=Modifier.fillMaxWidth().clickable{onSelect(i)}.padding(9.dp));HorizontalDivider()}}
    })
}

fun loadConfessions(context:Context):List<CSection>{
    val out=mutableListOf<CSection>()
    context.assets.open("ema_confessions.xml").use{input->
        val p=Xml.newPullParser();p.setInput(input,"UTF-8")
        var event=p.eventType;var type:String?=null;var title="";var active:String?=null;var num:Int?=null;var buf=StringBuilder();var items=mutableListOf<CItem>()
        fun finish(){if(type!=null&&title.isNotBlank())out.add(CSection(title,type!!,items.toList()));title="";items=mutableListOf()}
        while(event!=XmlPullParser.END_DOCUMENT){
            when(event){
                XmlPullParser.START_TAG->when(p.name){
                    "introduction"->{finish();type="introduction"}
                    "confession"->{finish();type="confession"}
                    "titre","sous-titre","paragraphe"->if(type!=null){active=p.name;buf=StringBuilder();num=if(p.name=="paragraphe")p.getAttributeValue(null,"numero")?.toIntOrNull() else null}
                }
                XmlPullParser.TEXT->if(active!=null)buf.append(p.text?:"")
                XmlPullParser.END_TAG->when(p.name){
                    "titre"->if(active=="titre"){val v=buf.toString().trim();if(v.isNotBlank())title=v;active=null}
                    "sous-titre"->if(active=="sous-titre"){val v=buf.toString().trim();if(v.isNotBlank())items.add(CItem("subtitle",v,null));active=null}
                    "paragraphe"->if(active=="paragraphe"){val v=buf.toString().trim();if(v.isNotBlank())items.add(CItem("paragraph",v,num));active=null}
                    "introduction","confession"->{finish();type=null}
                }
            };event=p.next()
        };finish()
    };return out
}

fun loadBible(context:Context):List<Book>{
    val out=mutableListOf<Book>()
    context.assets.open("bible_lsg.xml").use{input->
        val p=Xml.newPullParser();p.setInput(input,"UTF-8")
        var event=p.eventType;var bid:String?=null;var chapters=mutableListOf<Chapter>();var cnum:Int?=null;var verses=mutableListOf<Verse>();var inVerse=false;var vnum=0;var buf=StringBuilder()
        fun finishChapter(){cnum?.let{chapters.add(Chapter(it,verses.toList()))};cnum=null;verses=mutableListOf()}
        fun finishBook(){bid?.let{out.add(Book(it,bookName(it),chapters.toList()))};bid=null;chapters=mutableListOf()}
        while(event!=XmlPullParser.END_DOCUMENT){
            when(event){
                XmlPullParser.START_TAG->when{
                    p.name=="div"&&p.getAttributeValue(null,"type")=="book"->{finishBook();bid=p.getAttributeValue(null,"osisID")?:""}
                    p.name=="chapter"&&bid!=null->{finishChapter();cnum=(p.getAttributeValue(null,"osisID")?:"").substringAfterLast(".").toIntOrNull()?:chapters.size+1}
                    p.name=="verse"&&cnum!=null->{inVerse=true;vnum=(p.getAttributeValue(null,"osisID")?:"").substringAfterLast(".").toIntOrNull()?:verses.size+1;buf=StringBuilder()}
                }
                XmlPullParser.TEXT->if(inVerse)buf.append(p.text?:"")
                XmlPullParser.END_TAG->when(p.name){
                    "verse"->if(inVerse){verses.add(Verse(vnum,buf.toString().replace(Regex("\\s+")," ").trim()));inVerse=false}
                    "chapter"->finishChapter()
                    "div"->if(bid!=null)finishBook()
                }
            };event=p.next()
        };finishChapter();finishBook()
    };return out
}

fun bookName(id:String)=mapOf(
"Gen" to "Genèse","Exod" to "Exode","Lev" to "Lévitique","Num" to "Nombres","Deut" to "Deutéronome","Josh" to "Josué","Judg" to "Juges","Ruth" to "Ruth",
"1Sam" to "1 Samuel","2Sam" to "2 Samuel","1Kgs" to "1 Rois","2Kgs" to "2 Rois","1Chr" to "1 Chroniques","2Chr" to "2 Chroniques","Ezra" to "Esdras","Neh" to "Néhémie","Esth" to "Esther",
"Job" to "Job","Ps" to "Psaumes","Prov" to "Proverbes","Eccl" to "Ecclésiaste","Song" to "Cantique des cantiques","Isa" to "Ésaïe","Jer" to "Jérémie","Lam" to "Lamentations","Ezek" to "Ézéchiel","Dan" to "Daniel",
"Hos" to "Osée","Joel" to "Joël","Amos" to "Amos","Obad" to "Abdias","Jonah" to "Jonas","Mic" to "Michée","Nah" to "Nahum","Hab" to "Habacuc","Zeph" to "Sophonie","Hag" to "Aggée","Zech" to "Zacharie","Mal" to "Malachie",
"Matt" to "Matthieu","Mark" to "Marc","Luke" to "Luc","John" to "Jean","Acts" to "Actes","Rom" to "Romains","1Cor" to "1 Corinthiens","2Cor" to "2 Corinthiens","Gal" to "Galates","Eph" to "Éphésiens","Phil" to "Philippiens","Col" to "Colossiens",
"1Thess" to "1 Thessaloniciens","2Thess" to "2 Thessaloniciens","1Tim" to "1 Timothée","2Tim" to "2 Timothée","Titus" to "Tite","Phlm" to "Philémon","Heb" to "Hébreux","Jas" to "Jacques","1Pet" to "1 Pierre","2Pet" to "2 Pierre",
"1John" to "1 Jean","2John" to "2 Jean","3John" to "3 Jean","Jude" to "Jude","Rev" to "Apocalypse"
)[id]?:id
