package io.github.orioneee.presentation.selectdevice

import io.github.orioneee.models.release.isNewerVersion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.orioneee.data.RemoteRepositoryImpl
import io.github.orioneee.internal.domain.other.DeviceData
import io.github.orioneee.models.AdbDevice
import io.github.orioneee.models.ConnectionInfo
import io.github.orioneee.models.CreatedPortForwardingRules
import io.github.orioneee.models.Device
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.serialization.kotlinx.json.json
import io.orioneee.axer.debugger.BuildKonfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds

/** Watches adb devices until the returned job is cancelled (one monitor connection). */
internal expect fun DeviceScanViewModel.lookForAdbConnectAxer(): Job

/** Removes the adb port forwards this screen created. */
internal expect fun DeviceScanViewModel.removeCreatedPortForwards()
internal expect suspend fun DeviceScanViewModel.checkIsAxerOnAdb(
    device: AdbDevice,
    port: Int,
    localClient: HttpClient
): Result<Device>

class DeviceScanViewModel : ViewModel() {
    private val updateDeviceStateMutex = Mutex()
    private val allConnections = generateConnections()
    private val _isShowingNewVersionDialog = MutableStateFlow(false)
    private val _manuallyAddedConnections = MutableStateFlow<List<ConnectionInfo>>(emptyList())
    private val _isShowAddDeviceDialog = MutableStateFlow(false)
    private val _foundedDevices = MutableStateFlow<List<Device>>(emptyList())
    private val _scanningProgress = MutableStateFlow(0)
    private val _manuallyAddedConnectionsScanProgress = MutableStateFlow(0)
    private val _manuallyAddedFoundedDevices = MutableStateFlow<List<Device>>(emptyList())
    val _adbDevices = MutableStateFlow<List<AdbDevice>>(emptyList())
    val _createPortForwaringRules = MutableStateFlow<List<CreatedPortForwardingRules>>(emptyList())

    val adbDevices = _adbDevices.asStateFlow().sample(1.seconds)
    val isShowingNewVersionDialog = _isShowingNewVersionDialog.asStateFlow()
    val isShowAddDeviceDialog = _isShowAddDeviceDialog.asStateFlow()
    val scanningProgress = combine(
        _scanningProgress,
        _manuallyAddedConnectionsScanProgress
    ) { scanning, manuallyAdded ->
        (scanning.toFloat() + manuallyAdded.toFloat()) / (allConnections.size + _manuallyAddedConnections.value.size)
    }
    val foundedDevices = combine(
        _manuallyAddedFoundedDevices,
        _foundedDevices
    ) { manuallyAdded, founded ->
        (manuallyAdded + founded).distinctBy { it.connection.ip }
    }
    val manuallyAddedButNotAxer = combine(
        _manuallyAddedConnections,
        _manuallyAddedFoundedDevices
    ) { manuallyAdded, founded ->
        manuallyAdded.filter { conn ->
            founded.none { it.connection.ip == conn.ip }
        }
    }

    fun onDismissNewVersion() {
        _isShowingNewVersionDialog.value = false
    }

    fun onClickAddDevice() {
        _isShowAddDeviceDialog.value = true
    }

    fun onAddedConnection(device: ConnectionInfo) {
        _manuallyAddedConnections.update { it + device }
        _isShowAddDeviceDialog.value = false
    }

    fun onDismissAddDevice() {
        _isShowAddDeviceDialog.value = false
    }

    fun onDeleteConnection(device: ConnectionInfo) {
        _manuallyAddedConnections.update { it.filter { it.toAddress() != device.toAddress() } }
        _manuallyAddedFoundedDevices.update { it.filter { it.connection.toAddress() != device.toAddress() } }
    }

    private val localClient = HttpClient {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 1.5.seconds.inWholeMilliseconds
            requestTimeoutMillis = 1.5.seconds.inWholeMilliseconds
            socketTimeoutMillis = 1.5.seconds.inWholeMilliseconds
        }
    }

    private val remoteClient = HttpClient {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }

    private val remoteRepository: RemoteRepositoryImpl by lazy {
        RemoteRepositoryImpl(remoteClient)
    }

    init {

        _manuallyAddedConnections
            .onEach {
                restartScanning()
            }
            .launchIn(viewModelScope)

        viewModelScope.launch {
            try {
                val latestTag = remoteRepository.getLatestGitTag()
                val currentVersion = BuildKonfig.VERSION_NAME
                if (latestTag.isSuccess) {
                    val latestVersion = latestTag.getOrThrow()
                    println("Current version: $currentVersion, Latest version: $latestVersion")
                    if (isNewerVersion(latest = latestVersion, current = currentVersion)) {
                        _isShowingNewVersionDialog.value = true
                    }
                } else {
                    println(
                        "Failed to fetch latest version: ${
                            latestTag.exceptionOrNull()?.stackTraceToString()
                        }"
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    var scanningJob: Job? = null
    var manuallyAddedScanningJob: Job? = null
    private var adbMonitorJob: Job? = null

    private suspend fun searchAxerServer() {
        scanForAxerManuallyAddedConnections()
        scanForAxerDevices()
    }

    override fun onCleared() {
        removeCreatedPortForwards()
        localClient.close()
        remoteClient.close()
        super.onCleared()
    }

    fun startScanning() {
        scanningJob?.cancel()
        // The adb device monitor is a long-lived stream: start it once, not on every scan.
        if (adbMonitorJob?.isActive != true) {
            adbMonitorJob = lookForAdbConnectAxer()
        }
        scanningJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                println("Scanning for devices...")
                val startTime = System.currentTimeMillis()
                searchAxerServer()
                val elapsedTime = System.currentTimeMillis() - startTime
                println("Scanning completed in $elapsedTime ms")
                delay(3.seconds)
            }
        }
    }

    fun stopScanning() {
        scanningJob?.cancel()
        scanningJob = null
        adbMonitorJob?.cancel()
        adbMonitorJob = null
    }

    fun restartScanning() {
        stopScanning()
        startScanning()
    }


    fun checkAdbDevice(device: AdbDevice, port: Int, channel: SendChannel<Result<Device>>) {
        viewModelScope.launch(Dispatchers.IO) {
            checkIsAxerOnAdb(device, port, localClient).let { result ->
                channel.trySend(result)
            }
        }
    }

    fun getSubNetMask(): List<String> = NetworkInterface.getNetworkInterfaces().asSequence()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { nif ->
            nif.inetAddresses.asSequence()
                .filterIsInstance<Inet4Address>()
                .filter { it.isSiteLocalAddress }
                .map { it.hostAddress.substringBeforeLast('.') }
        }
        .distinct()
        .toList()
        .sortedBy {
            it.substringAfterLast(".")
                .toIntOrNull()
        }

    fun generateConnections(): List<ConnectionInfo> {
        val subnets = getSubNetMask()


        val totalJobsPerSubnet = 254


        return subnets.flatMap { subnet ->
            (1..totalJobsPerSubnet).map { i ->
                ConnectionInfo("$subnet.$i")
            }
        }
    }


    private suspend fun scanForAxerManuallyAddedConnections() = withContext(Dispatchers.IO) {
        val completedJobs = AtomicInteger(0)
        _manuallyAddedConnections.value.map { conn ->
            async {
                ensureActive()
                checkConnection(conn).let { result ->
                    _manuallyAddedConnectionsScanProgress.value =
                        completedJobs.incrementAndGet()
                    updateDeviceStateMutex.withLock {
                        if (result != null) {
                            _manuallyAddedFoundedDevices.update { devices ->
                                devices.filterNot { it.connection.toAddress() == conn.toAddress() } + Device(
                                    connection = conn,
                                    data = result,
                                )
                            }
                        } else if (_manuallyAddedFoundedDevices.value.any { it.connection.toAddress() == conn.toAddress() }) {
                            _manuallyAddedFoundedDevices.update { devices ->
                                devices.filterNot { it.connection.toAddress() == conn.toAddress() }
                            }
                        }
                    }
                }
            }
        }.awaitAll()
    }

    private suspend fun scanForAxerDevices() = withContext(Dispatchers.IO) {
        val currentDevices = _foundedDevices.value

        val devices = allConnections.sortedBy { conn ->
            if (currentDevices.any { it.connection.toAddress() == conn.toAddress() }) {
                currentDevices.indexOfFirst { it.connection.toAddress() == conn.toAddress() }
            } else {
                Int.MAX_VALUE
            }
        }

        val completedJobs = AtomicInteger(0)


        println("Checking ${devices.size} devices for Axer server...")
        devices.chunked(20).forEach { chunk ->
            chunk.map { conn ->
                async {
                    val result = checkConnection(conn)
                    _scanningProgress.value = completedJobs.incrementAndGet()
                    updateDeviceStateMutex.withLock {
                        if (result != null) {
                            // Replace, not append: the scan repeats every few seconds.
                            _foundedDevices.update { devices ->
                                devices.filterNot { it.connection.toAddress() == conn.toAddress() } +
                                        Device(connection = conn, data = result)
                            }
                        } else {
                            val isDeviceInList =
                                _foundedDevices.value.any { it.connection.toAddress() == conn.toAddress() }
                            if (isDeviceInList) {
                                _foundedDevices.update { devices ->
                                    devices.filterNot { it.connection.toAddress() == conn.toAddress() }
                                }
                            }
                        }
                    }
                }
            }.awaitAll()
        }
    }


    private suspend fun checkConnection(
        data: ConnectionInfo,
    ): DeviceData? {
        val isReachable = try {
            withContext(Dispatchers.IO) {
                Socket().use { socket ->
                    val socketAddress = InetSocketAddress(data.ip, data.port)
                    socket.connect(socketAddress, 200)
                    true
                }
            }
        } catch (_: Exception) {
            false
        }

        if (!isReachable) return null

        return try {
            val response = localClient.get("${data.toAddress()}/isAxerServer")
            if (response.status.value == HttpURLConnection.HTTP_OK) {
                response.body<DeviceData>()
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }

}