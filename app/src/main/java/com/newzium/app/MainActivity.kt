package com.newzium.app

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.text.Html
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.google.android.gms.ads.*
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import android.content.Intent
import android.net.Uri

// ===== AdMob config v1.1 TEST build: Google TEST units (real NEWZIUM units limited serving hain,
// ads visible verify karne ke liye). Play release par real units wapas lagao:
// BANNER ca-app-pub-7211548122441212/6567842845, SQUARE .../6376271154, INTERSTITIAL .../6599632437 =====
object AdConfig {
    const val BANNER = "ca-app-pub-3940256099942544/6300978111"       // TEST banner
    const val SQUARE = "ca-app-pub-3940256099942544/6300978111"       // TEST square
    const val INTERSTITIAL = "ca-app-pub-3940256099942544/1033173712" // TEST interstitial
}

val Navy = Color(0xFF111827); val Red = Color(0xFFD92323); val White = Color.White

data class Post(val title: String, val contentHtml: String, val labels: List<String>, val image: String?, val date: String)
data class Channel(val name: String, val id: String)

val LiveChannels = listOf(
    Channel("DW News (English)", "UCknLrEdhRCp1aegoMqRaCZg"),
    Channel("beIN SPORTS Haber (Sports TV)", "UCPe9vNjHF1kEExT5kHwc7aw"),
    Channel("ARY News (Urdu)", "UCMmpLL2ucRHAXbNHiCPyIyg"),
    Channel("France 24 (English)", "UCQfwfsi5VrQ8yKrd-UWmAEFg"),
    Channel("Arirang TV (Korean)", "UCzznO4xSV8BKnUBPysobHkw"),
    Channel("NHK World (Japanese)", "UCSPEjw8F2nQDtmUKPFNF7_A"),
    Channel("CNA (Asian)", "UC83jt4dlz1Gjl58fzQrrKZg"),
    Channel("TRT World (English)", "UC7fWeaHhqgM4Ry-RMpM2YYw"),
    Channel("ABC News (English)", "UCBi2mrWuNuyYy4gbM6fU18Q"),
    Channel("Bloomberg TV (Business)", "UCIALMKvObZNtJ6AmdCLP7Lg"),
)
val MainCategories = listOf("Breaking", "Sports", "Politics", "Business", "Technology")

suspend fun fetchPosts(): List<Post> = withContext(Dispatchers.IO) {
    // Blog par jo post dalegi woh directly app mein: Blogger JSON feed, har refresh par fresh.
    val url = "https://newziumnews.blogspot.com/feeds/posts/default?alt=json&max-results=50&orderby=published"
    val json = JSONObject(URL(url).readText())
    val entries = json.getJSONObject("feed").optJSONArray("entry") ?: return@withContext emptyList()
    (0 until entries.length()).map { i ->
        val e = entries.getJSONObject(i)
        val title = e.getJSONObject("title").optString("\$t")
        val content = e.optJSONObject("content")?.optString("\$t") ?: e.optJSONObject("summary")?.optString("\$t") ?: ""
        val labels = e.optJSONArray("category")?.let { c -> (0 until c.length()).map { c.getJSONObject(it).optString("term") } } ?: emptyList()
        val thumb = e.optJSONObject("media\$thumbnail")?.optString("url")?.replace("s72-c", "s800")
        val img = thumb ?: Regex("""<img[^>]+src=["']([^"']+)""").find(content)?.groupValues?.get(1)
        Post(title, content, labels, img, e.optJSONObject("published")?.optString("\$t")?.take(10) ?: "")
    }
}

fun stripHtml(html: String): List<String> {
    var clean = html
        .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
        .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
        .replace(Regex("(?is)<!--.*?-->"), " ")
    // Blogger feed mein kabhi raw CSS text aa jata hai (.post-body>p{...}) — CSS blocks hatao
    clean = clean.replace(Regex("""[.#@][^{<>]{0,120}\{[^{}]*\}"""), " ")
    return Html.fromHtml(clean.replace(Regex("(?i)</p>|<br[^>]*>|</h[1-6]>|</li>"), "\n\n"), Html.FROM_HTML_MODE_LEGACY)
        .toString().split(Regex("\n{2,}")).map { it.trim() }
        .filter { it.length > 2 && !it.contains("{") && !it.contains("text-align") && !it.startsWith(".") }
}

data class Block(val text: String, val kind: Int) // 0 paragraph, 1 heading, 2 table row

fun decodeText(html: String): String =
    Html.fromHtml(html.replace(Regex("(?i)<br[^>]*>"), " "), Html.FROM_HTML_MODE_LEGACY).toString()
        .replace(Regex("\\s+"), " ").trim()

fun parseBlocks(html: String): List<Block> {
    var clean = html
        .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
        .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
        .replace(Regex("(?is)<!--.*?-->"), " ")
    clean = clean.replace(Regex("""[.#@][^{<>]{0,120}\{[^{}]*\}"""), " ")
    // div/section wrappers hatao taake andar ke p/h/tr blocks milen
    clean = clean.replace(Regex("(?i)</?(div|section|article|span)[^>]*>"), "\n\n")
    val blocks = mutableListOf<Block>()
    val re = Regex("(?is)<(h[1-6]|p|tr|li)[^>]*>(.*?)</\\1>")
    for (m in re.findAll(clean)) {
        val tag = m.groupValues[1].lowercase(); val inner = m.groupValues[2]
        if (tag == "tr") {
            val cells = Regex("(?is)<t[dh][^>]*>(.*?)</t[dh]>").findAll(inner)
                .map { decodeText(it.groupValues[1]) }.filter { it.isNotEmpty() }.toList()
            if (cells.isNotEmpty()) blocks.add(Block(
                if (cells.size == 2) "${cells[0]}: ${cells[1]}" else cells.joinToString(" | "), 2))
        } else {
            val text = decodeText(inner)
            if (text.length > 2 && !text.contains("{") && !text.contains("text-align"))
                blocks.add(Block(text, if (tag.startsWith("h")) 1 else 0))
        }
    }
    return if (blocks.size >= 3) blocks else stripHtml(html).map { Block(it, 0) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MobileAds.initialize(this)
        setContent {
            MaterialTheme {
                var showSplash by remember { mutableStateOf(true) }
                LaunchedEffect(Unit) { delay(2000); showSplash = false }
                if (showSplash) {
                    // Full-screen splash: Fayyaz ka icon poori screen background, chota icon nahi
                    Box(Modifier.fillMaxSize().background(White)) {
                        Image(
                            painter = painterResource(R.drawable.splash),
                            contentDescription = "NEWZIUM",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                } else App()
            }
        }
    }
}

@Composable
fun BannerAd(square: Boolean = false) {
    AndroidView(factory = { ctx ->
        AdView(ctx).apply {
            setAdSize(if (square) AdSize.MEDIUM_RECTANGLE else AdSize.BANNER)
            adUnitId = if (square) AdConfig.SQUARE else AdConfig.BANNER
            loadAd(AdRequest.Builder().build())
        }
    }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
}

@SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
@Composable
fun YouTubeEmbed(url: String, modifier: Modifier = Modifier, onError: () -> Unit = {}) {
    val currentOnError by rememberUpdatedState(onError)
    fun page(u: String): String {
        val sep = if (u.contains("?")) "&" else "?"
        val embedUrl = u + sep + "origin=https://newziumnews.blogspot.com&enablejsapi=1"
        return "<html><head><meta name=viewport content='width=device-width,initial-scale=1'>" +
            "<style>html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden}" +
            "iframe{position:absolute;top:0;left:0;width:100%;height:100%;border:0}</style></head>" +
            "<body><iframe src='" + embedUrl + "' allow='autoplay; encrypted-media; picture-in-picture' allowfullscreen></iframe>" +
            "<script>window.addEventListener('message',function(e){try{var d=JSON.parse(e.data);" +
            "if(d.event==='onError'||(d.info&&d.info.errorCode))Android.onPlayerError(String(d.info&&d.info.errorCode||''));}catch(x){}});</script>" +
            "</body></html>"
    }
    AndroidView(factory = { ctx ->
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (request?.isForMainFrame == true) currentOnError()
                }
            }
            addJavascriptInterface(object {
                @JavascriptInterface fun onPlayerError(code: String) { post { currentOnError() } }
            }, "Android")
            loadDataWithBaseURL("https://newziumnews.blogspot.com/", page(url), "text/html", "UTF-8", null)
            tag = url
        }
    }, update = { if (it.tag != url) { it.tag = url
        it.loadDataWithBaseURL("https://newziumnews.blogspot.com/", page(url), "text/html", "UTF-8", null) } },
        modifier = modifier.fillMaxWidth().aspectRatio(16f / 9f))
}

@Composable
fun Header(onRefresh: () -> Unit, onSearch: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Navy).padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Fayyaz ka wordmark (white/red, dark background par visible)
            Image(painter = painterResource(R.drawable.wordmark), contentDescription = "NEWZIUM — News Without Borders",
                modifier = Modifier.width(150.dp), contentScale = ContentScale.FillWidth)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, "Search", tint = White) }
            IconButton(onClick = onRefresh) { Icon(Icons.Filled.Refresh, "Refresh", tint = White) }
        }
    }
}

@Composable
fun BreakingTicker(posts: List<Post>) {
    if (posts.isEmpty()) return
    var idx by remember { mutableIntStateOf(0) }
    LaunchedEffect(posts) { while (true) { delay(4000); idx = (idx + 1) % posts.size } }
    Row(Modifier.fillMaxWidth().background(Color.Black).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(" BREAKING ", color = White, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1,
            modifier = Modifier.background(Red, RoundedCornerShape(4.dp)).padding(4.dp))
        Spacer(Modifier.width(8.dp))
        Text(posts[idx].title, color = White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

@Composable
fun CategoriesMarquee(onCategory: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().background(White).horizontalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        (MainCategories + listOf("Entertainment", "Live TV")).forEach { c ->
            Text(c.uppercase(), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Navy,
                modifier = Modifier.clickable { onCategory(c) }.padding(horizontal = 14.dp))
        }
    }
    HorizontalDivider(color = Red, thickness = 2.dp)
}

@Composable
fun LiveCard() {
    var idx by remember { mutableIntStateOf(0) }
    var sound by remember { mutableStateOf(false) }
    var failures by remember { mutableIntStateOf(0) }
    val ch = LiveChannels[idx]
    Column(Modifier.fillMaxWidth().padding(10.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black).padding(12.dp)) {
        Text("🔴 NEWZIUM LIVE PLAYER", color = White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text("LIVE: ${ch.name} (${idx + 1}/${LiveChannels.size})", color = Color(0xFFFFD54F), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        YouTubeEmbed("https://www.youtube.com/embed/live_stream?channel=${ch.id}&autoplay=1&mute=${if (sound) 0 else 1}&playsinline=1",
            onError = { if (failures < LiveChannels.size) { failures++; idx = (idx + 1) % LiveChannels.size } })
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Button(onClick = { sound = !sound }, colors = ButtonDefaults.buttonColors(containerColor = White, contentColor = Color.Black),
                modifier = Modifier.weight(1f)) { Text(if (sound) "🔇 Mute" else "🔊 Sound On") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { failures = 0; idx = (idx + 1) % LiveChannels.size }, colors = ButtonDefaults.buttonColors(containerColor = Red),
                modifier = Modifier.weight(1f)) { Text("Next Channel ▶") }
        }
    }
}

@Composable
fun PostCard(post: Post, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clickable { onClick() }) {
        post.image?.let { AsyncImage(it, post.title, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop) }
        Text(post.title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Navy, modifier = Modifier.padding(top = 6.dp))
        Text("${post.labels.firstOrNull() ?: "News"} • ${post.date}", color = Color.Gray, fontSize = 12.sp)
    }
}

@Composable
fun AppFooter(onCategory: (String) -> Unit) {
    val ctx = LocalContext.current
    fun open(path: String) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://newziumnews.blogspot.com" + path))) }
    Column(Modifier.fillMaxWidth().background(Navy).padding(16.dp)) {
        Image(painter = painterResource(R.drawable.wordmark), contentDescription = "NEWZIUM — News Without Borders",
            modifier = Modifier.width(180.dp), contentScale = ContentScale.FillWidth)
        Spacer(Modifier.height(10.dp))
        MainCategories.forEach { c -> Text(c, color = White, fontSize = 12.sp,
            modifier = Modifier.clickable { onCategory(c) }.padding(vertical = 4.dp)) }
        Spacer(Modifier.height(8.dp))
        listOf("About Us" to "/p/about-us.html", "Contact Us" to "/p/contact-us.html",
            "Privacy Policy" to "/p/privacy-policy.html", "Disclaimer" to "/p/disclaimer.html",
            "Terms & Conditions" to "/p/terms-conditions.html", "Live TV" to "/p/live-tv.html").forEach { (label, path) ->
            Text(label, color = Color.LightGray, fontSize = 12.sp,
                modifier = Modifier.clickable { open(path) }.padding(vertical = 4.dp)) }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = Color.DarkGray)
        Text("© 2027 NEWZIUM — Mister Fayyaz", color = White, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        Text("Design by Mr. Fayyaz", color = Color.LightGray, fontSize = 12.sp)
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var posts by remember { mutableStateOf<List<Post>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var openPost by remember { mutableStateOf<Post?>(null) }
    var categoryFilter by remember { mutableStateOf<String?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val pagerState = rememberPagerState(pageCount = { 3 })
    LaunchedEffect(pagerState.currentPage) { tab = pagerState.currentPage }
    val scope = rememberCoroutineScope()
    fun goTab(t: Int) { openPost = null; scope.launch { pagerState.animateScrollToPage(t) } }
    BackHandler(enabled = searchOpen || openPost != null || pagerState.currentPage != 0) {
        when { searchOpen -> { searchOpen = false; searchQuery = "" }
            openPost != null -> openPost = null
            else -> goTab(0) } }
    var interstitial by remember { mutableStateOf<InterstitialAd?>(null) }
    var postOpens by remember { mutableIntStateOf(0) }

    fun loadInterstitial() {
        InterstitialAd.load(ctx, AdConfig.INTERSTITIAL, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad }
            override fun onAdFailedToLoad(e: LoadAdError) { interstitial = null }
        })
    }
    fun refresh() {
        scope.launch {
            loading = true
            try { posts = fetchPosts(); error = null } catch (e: Exception) { error = "Posts load nahi hue. Internet check karke refresh karo." }
            loading = false
        }
    }
    LaunchedEffect(Unit) { refresh(); loadInterstitial() }

    fun openWithAd(post: Post) {
        // Post click par pehle popup interstitial ad, phir post.
        postOpens++; val ad = if (postOpens % 3 == 1) interstitial else null
        if (ad != null) {
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() { interstitial = null; loadInterstitial(); openPost = post }
                override fun onAdFailedToShowFullScreenContent(e: AdError) { openPost = post }
            }
            ad.show(ctx as Activity)
        } else { openPost = post; loadInterstitial() }
    }

    Scaffold(
        topBar = { Header({ refresh() }) { searchOpen = true } },
        bottomBar = {
            NavigationBar(containerColor = Navy, modifier = Modifier.height(52.dp)) {
                NavigationBarItem(tab == 0, { goTab(0) }, { Icon(Icons.Filled.Home, "Home") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Red, unselectedIconColor = White, indicatorColor = Color.DarkGray))
                NavigationBarItem(tab == 1, { goTab(1) }, { Icon(Icons.Filled.LiveTv, "Live") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Red, unselectedIconColor = White, indicatorColor = Color.DarkGray))
                NavigationBarItem(tab == 2, { goTab(2) }, { Icon(Icons.Filled.SportsSoccer, "Sports") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Red, unselectedIconColor = White, indicatorColor = Color.DarkGray))
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().background(White)) {
            if (searchOpen) {
                // Google jaisi search bar
                OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it },
                    placeholder = { Text("Search NEWZIUM news...") },
                    leadingIcon = { Icon(Icons.Filled.Search, "Search") },
                    trailingIcon = { IconButton(onClick = { searchOpen = false; searchQuery = "" }) { Icon(Icons.Filled.Close, "Close") } },
                    singleLine = true, shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Red, unfocusedBorderColor = Color.LightGray),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp))
                val results = if (searchQuery.isBlank()) posts else posts.filter {
                    it.title.contains(searchQuery, true) || it.labels.any { l -> l.contains(searchQuery, true) } }
                if (results.isEmpty()) Text("No results for \"${searchQuery}\"", Modifier.padding(16.dp), color = Color.Gray)
                LazyColumn(Modifier.fillMaxSize()) { items(results) { post -> PostCard(post) { openWithAd(post) } } }
            } else {
            val current = openPost
            if (current != null) {
                // ===== Post screen: justified paragraphs, banner+square ads between paragraphs =====
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        TextButton(onClick = { openPost = null }) { Text("← Back", color = Red) }
                        Text(current.title, fontWeight = FontWeight.Black, fontSize = 16.sp, color = Navy, modifier = Modifier.padding(horizontal = 14.dp))
                        Text("${current.labels.joinToString(", ")} • ${current.date}", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.padding(14.dp, 4.dp))
                        current.image?.let { AsyncImage(it, current.title, Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentScale = ContentScale.Crop) }
                        BannerAd()
                    }
                    val paras = parseBlocks(current.contentHtml)
                    itemsIndexed(paras) { i, b ->
                        when (b.kind) {
                            1 -> Text(b.text, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black,
                                color = Navy, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                            2 -> Text(b.text, fontSize = 12.sp, lineHeight = 18.sp, color = Navy,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp)
                                    .background(Color(0xFFF3F4F6), RoundedCornerShape(6.dp)).padding(10.dp))
                            else -> Text(b.text, fontSize = 12.sp, lineHeight = 20.sp, textAlign = TextAlign.Justify,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                        }
                        if (i % 3 == 2) BannerAd()
                        if (i == 4) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { BannerAd(square = true) }
                    }
                    item { BannerAd(); Spacer(Modifier.height(20.dp)) }
                }
            } else HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page -> when (page) {
                0 -> {
                    if (loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Red) }
                    else if (error != null) Column(Modifier.padding(20.dp)) { Text(error!!); Button(onClick = { refresh() }) { Text("Retry") } }
                    else LazyColumn(Modifier.fillMaxSize()) {
                        // Breaking + categories scroll ke saath upar jayen, fixed nahi
                        item { BreakingTicker(posts)
                            CategoriesMarquee { c -> categoryFilter = if (c == "Live TV") null else c; if (c == "Live TV") goTab(1) } }
                        item { LiveCard(); BannerAd() }
                        val shown = categoryFilter?.let { c -> posts.filter { p -> p.labels.any { it.contains(c, true) } } } ?: posts
                        item { Text(categoryFilter ?: "Read more", fontWeight = FontWeight.Black, fontSize = 16.sp, color = White,
                            modifier = Modifier.fillMaxWidth().background(Navy).padding(10.dp)) }
                        itemsIndexed(shown) { i, post ->
                            PostCard(post) { openWithAd(post) }
                            if (i % 4 == 3) BannerAd()
                        }
                        // Main 5 categories: titles only, 4 each
                        MainCategories.forEach { cat ->
                            val catPosts = posts.filter { p -> p.labels.any { it.contains(cat, true) } }.take(4)
                            if (catPosts.isNotEmpty()) {
                                item { BannerAd(); Text(cat.uppercase(), fontWeight = FontWeight.Black, color = White,
                                    modifier = Modifier.fillMaxWidth().background(Navy).padding(10.dp)) }
                                items(catPosts) { post ->
                                    Text("• ${post.title}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Navy,
                                        modifier = Modifier.fillMaxWidth().clickable { openWithAd(post) }.padding(horizontal = 14.dp, vertical = 8.dp))
                                    HorizontalDivider(Modifier.padding(horizontal = 14.dp))
                                }
                            }
                        }
                        item { BannerAd(square = true); AppFooter { c -> categoryFilter = c } }
                    }
                }
                1 -> LazyColumn(Modifier.fillMaxSize()) {
                    item { BreakingTicker(posts); CategoriesMarquee { goTab(0) }; BannerAd(); LiveCard(); BannerAd() }
                    items(LiveChannels) { ch ->
                        Text("🔴 ${ch.name}", fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.padding(14.dp, 8.dp))
                    }
                    item { BannerAd(square = true); AppFooter { goTab(0) } }
                }
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    item { BreakingTicker(posts); BannerAd()
                        Text("SPORTS VIDEOS", fontWeight = FontWeight.Black, color = White,
                            modifier = Modifier.fillMaxWidth().background(Navy).padding(10.dp)) }
                    // Sports channels ki uploads playlists (UU + channel suffix)
                    val sports = listOf(
                        "beIN SPORTS" to "UUPe9vNjHF1kEExT5kHwc7aw",
                        "DW Sports" to "UUknLrEdhRCp1aegoMqRaCZg",
                        "TRT World Sports" to "UU7fWeaHhqgM4Ry-RMpM2YYw",
                        "ABC News Sports" to "UUBi2mrWuNuyYy4gbM6fU18Q",
                    )
                    itemsIndexed(sports) { i, (name, playlist) ->
                        Text(name, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.padding(14.dp, 8.dp))
                        YouTubeEmbed("https://www.youtube.com/embed/videoseries?list=$playlist&playsinline=1",
                            Modifier.padding(horizontal = 10.dp).clip(RoundedCornerShape(10.dp)))
                        BannerAd()
                        if (i == 1) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { BannerAd(square = true) }
                    }
                }
            } }
            }
        }
    }
}
