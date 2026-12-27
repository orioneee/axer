package sample.app

import io.ktor.client.plugins.websocket.WebSockets
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.compose.setSingletonImageLoaderFactory
import coil3.ImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.ImageRequest
import coil3.request.crossfade
import io.github.orioneee.Axer
import io.github.orioneee.ContentWithAxerFab
import io.ktor.client.HttpClient
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import sample.app.room.SampleDatabase
import sample.app.room.entity.Director
import sample.app.room.entity.Movie
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

val url = "https://pastebin.com/raw/Q315ARJ8?apiKey=test_api_key"

fun sendGetRequest(client: HttpClient) {
    CoroutineScope(Dispatchers.IO).launch {
        try {
            client.get(url).bodyAsBytes()
        } catch (e: Exception) {
        }
    }
}

fun sendPost(client: HttpClient) {
    val body =
        "{\"userPoints\":2450,\"nextLevel\":{\"name\":\"Data Pioneer\",\"pointsToLevelUp\":550}}"
    CoroutineScope(Dispatchers.IO).launch {
        try {
            client.post(url) {
                contentType(ContentType.Application.Json)
                setBody(body)
            }.bodyAsBytes()
        } catch (e: Exception) {
        }
    }
}

private fun sampleJwt(issuedAt: Long, expiresAt: Long): String {
    fun encode(json: String) = Base64.UrlSafe.encode(json.encodeToByteArray()).trimEnd('=')
    val header = """{"alg":"HS256","typ":"JWT"}"""
    val payload =
        """{"sub":"42","name":"Sample User","roles":["admin","tester"],"iat":$issuedAt,"exp":$expiresAt}"""
    return "${encode(header)}.${encode(payload)}.c2FtcGxlLXNpZ25hdHVyZQ"
}

@OptIn(ExperimentalTime::class)
fun sendJwtRequest(client: HttpClient) {
    val now = Clock.System.now().epochSeconds
    CoroutineScope(Dispatchers.IO).launch {
        try {
            client.get("https://postman-echo.com/get") {
                headers["Authorization"] = "Bearer ${sampleJwt(now, now + 3600)}"
                parameter("old_token", sampleJwt(now - 7200, now - 3600))
            }.bodyAsBytes()
        } catch (e: Exception) {
        }
    }
}

fun sedRequestForImage(client: HttpClient) {
    val url = "https://www.super-hobby.ru/zdjecia/7/0/4/114_rd.jpg"
    CoroutineScope(Dispatchers.IO).launch {
        try {
            client.get(url).bodyAsBytes()
        } catch (e: Exception) {
        }
    }
}


fun sendLargeRequest(size: Int, client: HttpClient) {
    val url = "https://postman-echo.com/bytes/$size/mb?type=json"
    CoroutineScope(Dispatchers.IO).launch {
        try {
            client.get(url).bodyAsBytes()
        } catch (e: Exception) {
        }
    }
}

@OptIn(ExperimentalTime::class)
internal fun populateDatabase(database: SampleDatabase) {
    CoroutineScope(Dispatchers.IO).launch {
        val nameList = listOf(
            "John", "Jane", "Alice", "Bob", "Charlie", "Diana", "Ethan", "Fiona",
            "George", "Hannah", "Ian", "Julia", "Kevin", "Laura", "Mike", "Nina",
            "Oscar", "Paula", "Quentin", "Rachel"
        )
        val surnameList = listOf(
            "Smith", "Johnson", "Williams", "Jones", "Brown", "Davis", "Miller",
            "Wilson", "Moore", "Taylor", "Anderson", "Thomas", "Jackson", "White",
            "Harris", "Martin", "Thompson", "Garcia", "Martinez"
        )

        // --- Create 100k random directors ---
        val directors = List(100_000) {
            Director(
                firstName = nameList.random(),
                lastName = surnameList.random()
            )
        }

        val directorsDao = database.getDirectorDao()
        val startTime = Clock.System.now().toEpochMilliseconds()

        // Insert in chunks to avoid transaction overload
        directors.chunked(50_000).forEachIndexed { index, chunk ->
            directorsDao.upsertDirectors(chunk)
            Axer.d("Sample", "Inserted page ${index + 1} of directors")
        }

        val endTime = Clock.System.now().toEpochMilliseconds()
        Axer.d("Sample", "Directors inserted in ${(endTime - startTime) / 1000.0} seconds")

        // --- Retrieve directors from DB once ---
        val directorsFromDB = directorsDao.getAllDirectors()

        val genres = listOf("Action", "Comedy", "Drama", "Horror", "Sci-Fi", "Fantasy", "Thriller")
        val ageRatings = listOf("G", "PG", "PG-13", "R", "NC-17")

        // --- Create 25 movies with all fields populated ---
        val movies = List(25) { index ->
            val name = "Movie ${index + 1}"
            val director = directorsFromDB.random()

            Movie(
                title = name,
                description = "Description for $name",
                releaseYear = (1980..2023).random(),
                rating = (10..50).random() / 10f,
                genre = genres.random(),
                directorId = director.id,

                durationMinutes = (80..180).random(),
                budget = (1_000_000L..300_000_000L step 500_000L).toList().random(),
                boxOffice = (500_000L..1_500_000_000L step 1_000_000L).toList().random(),
                language = listOf("English", "French", "Spanish", "German", "Japanese").random(),
                country = listOf("USA", "UK", "France", "Japan", "Canada", "Australia").random(),
                imdbId = "tt${(1000000..9999999).random()}",
                posterUrl = "https://example.com/posters/${index + 1}.jpg",
                trailerUrl = "https://example.com/trailers/${index + 1}.mp4",
                ageRating = ageRatings.random(),
                isAwardWinner = listOf(true, false).random(),
                awardsCount = (0..10).random(),
                nominationsCount = (0..15).random(),
                filmingLocations = listOf("New York", "London", "Tokyo", "Paris").shuffled().take(2)
                    .joinToString(", "),
                soundtrackComposer = listOf(
                    "Hans Zimmer",
                    "John Williams",
                    "Ennio Morricone",
                    "Ramin Djawadi"
                ).random(),
                productionCompany = listOf(
                    "Warner Bros",
                    "Universal Pictures",
                    "Paramount",
                    "20th Century Studios"
                ).random()
            )
        }

        // --- Insert movies ---
        val moviesDao = database.getMovieDao()
        moviesDao.upsertMovies(movies)

        Axer.d(
            "App",
            "Database populated with ${directors.size} directors and ${movies.size} movies."
        )
    }
}


@Composable
fun SwitchItem(
    text: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    var checked by remember { mutableStateOf(true) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(text = text, modifier = Modifier.align(Alignment.CenterVertically))
        Switch(
            checked = checked,
            onCheckedChange = {
                checked = it
                onCheckedChange(it)
            },
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

@Composable
fun App() {
    handlePermissions()
    val client = HttpClient {
        install(WebSockets)
        install(DefaultRequest) {
            if (!headers.contains("Authorization")) {
                header("Authorization", "Bearer your_token_here")
            }
        }
        install(Axer.ktorPlugin) {
            maxBodySize = Long.MAX_VALUE
            requestImportantSelector = {
                listOfNotNull(it.headers["Authorization"])
            }
        }
    }
    setSingletonImageLoaderFactory { context ->
        ImageLoader.Builder(context)
            .components {
                add(KtorNetworkFetcherFactory(httpClient = { client }))
            }
            .crossfade(true)
            .build()
    }
    val database: SampleDatabase = koinInject()
    Axer.configure {
        isSendNotification = true
        // Keychain (iOS) and Keystore (Android) are off unless asked for: the sample wants them.
        enableSecureStorageMonitor = true
    }
    remember { SampleStores.register() }
    App(
        client = client,
        database = database,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3Api::class)
@Composable
internal fun App(
    client: HttpClient,
    database: SampleDatabase,
    onOpenAxerUi: () -> Unit = { Axer.openAxerUI() }
) {
    val scope = rememberCoroutineScope()
    val liveSocket = remember { LiveWebSocket() }
    var isLiveSocketRunning by remember { mutableStateOf(false) }
    var isMapOpen by rememberSaveable { mutableStateOf(false) }

    if (isMapOpen) {
        MapScreen(onBack = { isMapOpen = false }, onOpenAxerUi = onOpenAxerUi)
        return
    }
    ContentWithAxerFab {

        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = { Text("Axer Sample") },
                    actions = {
                        IconButton(onClick = onOpenAxerUi) {
                            Icon(Icons.Default.BugReport, contentDescription = "Open Axer UI")
                        }
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    ActionCard("Axer remote") {
                        SelectionContainer {
                            Text("Server runned at: ${getAxerServerIp()}")
                        }
                    }
                }
                if (isMapSupported) {
                    item {
                        ActionCard("Mapbox") {
                            FilledTonalButton(onClick = { isMapOpen = true }) { Text("Open map") }
                        }
                    }
                }
                item {
                    ActionCard("Network") {
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { sendGetRequest(client) }) {
                            Text("GET")
                        }
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { sendPost(client) }) {
                            Text("POST")
                        }
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { sedRequestForImage(client) }) {
                            Text("Image")
                        }
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { sendJwtRequest(client) }) {
                            Text("JWT")
                        }
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { sendLargeRequest(4, client) }) {
                            Text("Request 4mb json")
                        }
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { sendLargeRequest(10, client) }) {
                            Text("Request 10mb json")
                        }
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { sendLargeRequest(30, client) }) {
                            Text("Request 30mb json")
                        }
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                sendGetRequest(client)
                                sendPost(client)
                                sedRequestForImage(client)
                            }) {
                            Text("All")
                        }
                    }
                }

                item {
                    ActionCard("Coil Image") {
                        val context = LocalPlatformContext.current
                        var imageUrl by remember {
                            mutableStateOf("https://picsum.photos/400/300")
                        }
                        Column {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(imageUrl)
                                    .crossfade(true)
                                    .listener(
                                        onStart = {
                                            Axer.d("Coil", "Loading image: $imageUrl")
                                        },
                                        onSuccess = { _, result ->
                                            Axer.i("Coil", "Image loaded successfully")
                                        },
                                        onError = { _, result ->
                                            Axer.e(
                                                "Coil",
                                                "Failed to load image: ${result.throwable.message}",
                                                result.throwable
                                            )
                                        }
                                    )
                                    .build(),
                                contentDescription = "Sample image",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop,
                            )
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                @OptIn(ExperimentalTime::class)
                                FilledTonalButton(onClick = {
                                    imageUrl =
                                        "https://picsum.photos/400/300?random=${
                                            Clock.System.now().toEpochMilliseconds()
                                        }"
                                }) { Text("Reload") }
                                FilledTonalButton(onClick = {
                                    imageUrl = "https://invalid.url/broken-image.jpg"
                                }) { Text("Load Error") }
                            }
                        }
                    }
                }

                item {
                    ActionCard("Spam Ktor") {
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                scope.launch { spamKtorMethods(client) }
                            }
                        ) { Text("Spam Methods") }

                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                scope.launch { spamKtorMedia(client) }
                            }
                        ) { Text("Spam Media") }

                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                scope.launch { spamKtorFormatsAndErrors(client) }
                            }
                        ) { Text("Spam Formats") }

                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                scope.launch { spamKtor(client) }
                            }
                        ) { Text("Spam All") }
                    }
                }

                item {
                    if (isSupportOkhttp()) {
                        ActionCard("Spam OkHttp") {
                            FilledTonalButton(
                                modifier = Modifier.padding(horizontal = 2.dp),
                                onClick = {
                                    scope.launch { spamOkHttpMethods() }
                                }
                            ) { Text("Spam Methods") }

                            FilledTonalButton(
                                modifier = Modifier.padding(horizontal = 2.dp),
                                onClick = {
                                    scope.launch { spamOkHttpMedia() }
                                }
                            ) { Text("Spam Media") }

                            FilledTonalButton(
                                modifier = Modifier.padding(horizontal = 2.dp),
                                onClick = {
                                    scope.launch { spamOkHttpFormatsAndErrors() }
                                }
                            ) { Text("Spam Formats") }

                            FilledTonalButton(
                                modifier = Modifier.padding(horizontal = 2.dp),
                                onClick = {
                                    scope.launch { spamOkHttp(client) }
                                }
                            ) { Text("Spam All") }
                        }
                    }
                }



                item {
                    ActionCard("WebSockets (Ktor)") {
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { scope.launch { ktorWebSocketEcho(client) } }
                        ) { Text("Echo") }

                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                if (isLiveSocketRunning) {
                                    liveSocket.stop()
                                } else {
                                    isLiveSocketRunning = true
                                    scope.launch {
                                        liveSocket.run(client)
                                        isLiveSocketRunning = false
                                    }
                                }
                            }
                        ) { Text(if (isLiveSocketRunning) "Stop live" else "Live 60 s") }

                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { scope.launch { ktorWebSocketBurst(client) } }
                        ) { Text("Burst 300") }

                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { scope.launch { ktorWebSocketRefused(client) } }
                        ) { Text("Refused") }
                    }
                }

                item {
                    if (isSupportOkhttp()) {
                        ActionCard("WebSockets (OkHttp)") {
                            FilledTonalButton(
                                modifier = Modifier.padding(horizontal = 2.dp),
                                onClick = { scope.launch { okHttpWebSocketEcho() } }
                            ) { Text("Echo") }

                            FilledTonalButton(
                                modifier = Modifier.padding(horizontal = 2.dp),
                                onClick = { scope.launch { okHttpWebSocketRefused() } }
                            ) { Text("Refused") }
                        }
                    }
                }

                item {
                    ActionCard("Exceptions") {
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { Axer.recordException(Exception("Test non‑fatal")) }
                        ) { Text("Record Non‑Fatal") }

                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { throw Exception("Test fatal") }) {
                            Text("Throw Fatal")
                        }
                    }
                }

                /** ─── Database ─────────────────────────────────────────────── **/
                item {
                    ActionCard("Database") {
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { populateDatabase(database) }) {
                            Text("Populate")
                        }
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    database.getMovieDao().deleteAll()
                                    database.getDirectorDao().deleteAll()
                                }
                            }) { Text("Clear") }
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    val movies = database.getMovieDao().getAllMovies().size
                                    val directors = database.getDirectorDao().getAllDirectors().size
                                    Axer.d("Sample", "movies=$movies directors=$directors")
                                }
                            }) { Text("Counts") }
                    }
                }
                /** ─── Key-value storage ───────────────────────────────────────── **/
                item {
                    ActionCard("Storage: $platformStorageTitle") {
                        platformStorageActions().forEach { action ->
                            FilledTonalButton(
                                modifier = Modifier.padding(horizontal = 2.dp),
                                onClick = { scope.launch { runStorageAction(action) } }
                            ) { Text(action.title) }
                        }
                    }
                }
                item {
                    ActionCard("Storage: DataStore") {
                        SampleDataStore.actions.forEach { action ->
                            FilledTonalButton(
                                modifier = Modifier.padding(horizontal = 2.dp),
                                onClick = { scope.launch { runStorageAction(action) } }
                            ) { Text(action.title) }
                        }
                    }
                }
                item {
                    ActionCard("Storage: custom store") {
                        SessionCache.actions.forEach { action ->
                            FilledTonalButton(
                                modifier = Modifier.padding(horizontal = 2.dp),
                                onClick = { scope.launch { runStorageAction(action) } }
                            ) { Text(action.title) }
                        }
                    }
                }
                item {
                    ActionCard("Server") {
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { runServerIfCan() }) {
                            Text("Run")
                        }
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                stopServerIfCan()
                            }) { Text("Stop") }
                    }
                }
                item {
                    ActionCard("MCP server") {
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { runMcpIfCan() }) { Text("Run") }
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = { stopMcpIfCan() }) { Text("Stop") }
                    }
                }

                /** ─── Logs ─────────────────────────────────────────────── **/
                item {
                    ActionCard("Logs") {
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                Axer.d("App", "Debug")
                            }) { Text("Debug") }

                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                Axer.i("App", "Info")
                            }) { Text("Info") }

                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                Axer.w("App", "Warn")
                            }) { Text("Warn") }

                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                Axer.e("App", "Error")
                            }) { Text("Error") }

                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                Axer.v("App", "Verbose")
                            }) { Text("Verbose") }

                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                Axer.wtf("App", "Assert", Exception("Assert"))
                            }) { Text("Assert") }
                        FilledTonalButton(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            onClick = {
                                CoroutineScope(Dispatchers.IO).launch {
                                    val messages = List(1500) {
                                        "Log message number $it"
                                    }
                                    messages.forEach {
                                        Axer.d("App", it)
                                        Axer.i("App", it)
                                        Axer.w("App", it)
                                        Axer.e("App", it)
                                        Axer.v("App", it)
                                        Axer.wtf("App", it)
                                        Axer.d("App", "--------------------------")
                                    }
                                }
                            }) { Text("Spam logs") }
                    }
                }

                item { MonitorToggles() }
            }
        }
    }
}

@Composable
private fun ActionCard(
    title: String,
    content: @Composable () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) { content() }
        }
    }
}

@Composable
private fun MonitorToggles() {
    val config = remember { Axer.getConfig() }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Monitors",
                style = MaterialTheme.typography.titleMedium
            )

            SettingSwitch(
                label = "Requests",
                initialChecked = config.enableRequestMonitor
            ) { Axer.configure { enableRequestMonitor = it } }

            SettingSwitch(
                label = "Exceptions",
                initialChecked = config.enableExceptionMonitor
            ) { Axer.configure { enableExceptionMonitor = it } }

            SettingSwitch(
                label = "Logs",
                initialChecked = config.enableLogMonitor
            ) { Axer.configure { enableLogMonitor = it } }

            SettingSwitch(
                label = "Database",
                initialChecked = config.enableDatabaseMonitor
            ) { Axer.configure { enableDatabaseMonitor = it } }

            SettingSwitch(
                label = "Storage",
                initialChecked = config.enableStorageMonitor
            ) { Axer.configure { enableStorageMonitor = it } }

            SettingSwitch(
                label = "Keychain / Keystore",
                initialChecked = config.enableSecureStorageMonitor
            ) { Axer.configure { enableSecureStorageMonitor = it } }

            SettingSwitch(
                label = "Record Logs",
                initialChecked = config.isRecordingLogs
            ) { Axer.configure { isRecordingLogs = it } }
        }
    }
}

@Composable
private fun SettingSwitch(
    label: String,
    initialChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    var checked by remember { mutableStateOf(initialChecked) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            //‑‑ makes the whole row behave like a Switch
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = { isChecked ->
                    checked = isChecked
                    onCheckedChange(isChecked)
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f)
        )

        Switch(
            checked = checked,
            onCheckedChange = null
        )
    }
}

private suspend fun runStorageAction(action: StorageAction) {
    try {
        action.run()
    } catch (e: Exception) {
        Axer.e("Storage", "${action.title} failed", e)
    }
}
