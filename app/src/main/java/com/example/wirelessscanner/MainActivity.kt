package com.example.wirelessscanner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.wirelessscanner.network.DiscoveredDevice
import com.example.wirelessscanner.network.NetworkContextInfo
import com.example.wirelessscanner.network.WirelessDeviceScanner
import com.example.wirelessscanner.ui.theme.WirelessScannerTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WirelessScannerTheme {
                WirelessScannerScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WirelessScannerScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var netInfo by remember { mutableStateOf<NetworkContextInfo?>(null) }
    var isScanning by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val devices = remember { mutableStateListOf<DiscoveredDevice>() }

    fun reloadNetwork() {
        netInfo = WirelessDeviceScanner.getNetworkContext(context)
    }

    fun startScan() {
        val info = WirelessDeviceScanner.getNetworkContext(context)
        netInfo = info
        if (isScanning) return
        isScanning = true
        progress = 0f
        devices.clear()

        scope.launch {
            WirelessDeviceScanner.scanSubnet(
                subnetPrefix = info.subnetPrefix,
                phoneIp = info.phoneIpv4,
                gatewayIp = info.gatewayIp,
                onProgress = { progress = it },
                onDeviceFound = { found ->
                    if (devices.none { it.ipAddress == found.ipAddress }) {
                        devices.add(found)
                    }
                }
            )
            isScanning = false
        }
    }

    LaunchedEffect(Unit) {
        startScan()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(title = { Text("Wireless Devices Scanner") })
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val info = netInfo
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (info?.isWifiConnected == true) "Wi-Fi Connected" else "Wi-Fi Status Unknown",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text("Phone IP: ${info?.phoneIpv4 ?: "-"}")
                    Text("Router IP: ${info?.gatewayIp ?: "-"}")
                    Text("Scanning Subnet: ${info?.subnetPrefix ?: "192.168.1"}.1–254")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { startScan() },
                    enabled = !isScanning,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isScanning) "Scanning..." else "Scan Devices")
                }
                OutlinedButton(
                    onClick = { reloadNetwork() },
                    enabled = !isScanning,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Refresh IP")
                }
            }

            if (isScanning || progress > 0f) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text(
                text = "Devices Found (${devices.size})",
                style = MaterialTheme.typography.titleSmall
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(devices, key = { it.ipAddress }) { device ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = device.ipAddress,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = device.hostName,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }
}
