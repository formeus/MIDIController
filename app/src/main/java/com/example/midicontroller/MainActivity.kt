package com.example.midicontroller

import android.content.Context
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil

class MainActivity : ComponentActivity() {
    private lateinit var midiManager: MidiManager
    private var midiInputPort: MidiInputPort? = null
    private var deviceName = mutableStateOf("No device connected")
    private val PREFS_NAME = "MidiControllerPrefs"
    private val KEY_BUTTON_COUNT = "button_count"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        midiManager = getSystemService(Context.MIDI_SERVICE) as MidiManager
        
        midiManager.registerDeviceCallback(object : MidiManager.DeviceCallback() {
            override fun onDeviceAdded(device: MidiDeviceInfo?) {
                openFirstAvailableDevice()
            }

            override fun onDeviceRemoved(device: MidiDeviceInfo?) {
                openFirstAvailableDevice()
            }
        }, Handler(Looper.getMainLooper()))

        openFirstAvailableDevice()

        val sharedPrefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val initialButtonCount = sharedPrefs.getInt(KEY_BUTTON_COUNT, 16)

        setContent {
            val darkColorScheme = darkColorScheme(
                primary = Color(0xFFBB86FC),
                secondary = Color(0xFF03DAC6),
                background = Color(0xFF121212),
                surface = Color(0xFF1E1E1E),
                onPrimary = Color.Black,
                onSecondary = Color.Black,
                onBackground = Color.White,
                onSurface = Color.White
            )

            var buttonCount by remember { mutableIntStateOf(initialButtonCount) }

            MaterialTheme(colorScheme = darkColorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MidiControlScreen(
                        status = deviceName.value,
                        buttonCount = buttonCount,
                        onButtonCountChanged = { newCount ->
                            buttonCount = newCount
                            sharedPrefs.edit().putInt(KEY_BUTTON_COUNT, newCount).apply()
                        },
                        onProgramChange = { program ->
                            sendProgramChange(program)
                        }
                    )
                }
            }
        }
    }

    private fun openFirstAvailableDevice() {
        val infos = midiManager.devices
        if (infos.isEmpty()) {
            deviceName.value = "No MIDI devices found"
            midiInputPort?.close()
            midiInputPort = null
            return
        }

        val info = infos.firstOrNull { it.inputPortCount > 0 }
        if (info == null) {
            deviceName.value = "Searching for input ports..."
            return
        }

        midiManager.openDevice(info, { device ->
            if (device == null) return@openDevice
            val portInfo = device.info.ports.find { it.type == MidiDeviceInfo.PortInfo.TYPE_INPUT }
            portInfo?.let { pi ->
                midiInputPort?.close()
                midiInputPort = device.openInputPort(pi.portNumber)
                val name = info.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "Unknown Device"
                deviceName.value = "Connected: $name"
            }
        }, Handler(Looper.getMainLooper()))
    }

    private fun sendProgramChange(program: Int) {
        val port = midiInputPort
        if (port == null) {
            Toast.makeText(this, "Connect a MIDI device first", Toast.LENGTH_SHORT).show()
            return
        }

        val buffer = ByteArray(2)
        buffer[0] = 0xC0.toByte() 
        buffer[1] = program.toByte()
        port.send(buffer, 0, buffer.size)
    }

    override fun onDestroy() {
        super.onDestroy()
        midiInputPort?.close()
    }
}

@Composable
fun MidiControlScreen(
    status: String,
    buttonCount: Int,
    onButtonCountChanged: (Int) -> Unit,
    onProgramChange: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Pads area - dynamic and symmetric
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            val totalWidth = maxWidth.value
            val totalHeight = maxHeight.value
            
            if (totalWidth > 0 && totalHeight > 0) {
                // To keep it symmetric and even, we calculate how many rows we need 
                // based on max 6 columns, then distribute pads as evenly as possible.
                val maxCols = 6
                val rowsCount = ceil(buttonCount.toDouble() / maxCols).toInt().coerceAtLeast(1)
                
                // Calculate distribution
                val baseItemsPerRow = buttonCount / rowsCount
                val extraItems = buttonCount % rowsCount

                Column(modifier = Modifier.fillMaxSize()) {
                    var currentPadIndex = 0
                    for (r in 0 until rowsCount) {
                        // Rows with an "extra" item come first to maintain symmetry
                        val colsInThisRow = if (r < extraItems) baseItemsPerRow + 1 else baseItemsPerRow
                        
                        if (colsInThisRow > 0) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (c in 0 until colsInThisRow) {
                                    val index = currentPadIndex++
                                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                        MidiPad(
                                            number = index,
                                            onClick = { onProgramChange(index) }
                                        )
                                    }
                                }
                            }
                        }
                        if (r < rowsCount - 1) {
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                }
            }
        }

        // Extremely compact bottom bar for live performance
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Compact Status indicator
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(
                                if (status.contains("Connected")) Color(0xFF03DAC6) else Color.Red,
                                shape = CircleShape
                            )
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = status.replace("Connected: ", "").uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }

                // Compact Controls
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { if (buttonCount > 1) onButtonCountChanged(buttonCount - 1) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Decrease", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = "$buttonCount PADS",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    IconButton(
                        onClick = { if (buttonCount < 128) onButtonCountChanged(buttonCount + 1) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Increase", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun MidiPad(
    number: Int,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(8.dp),
        interactionSource = interactionSource,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isPressed) Color.Red else Color(0xFF2C2C2C),
            contentColor = Color.White
        ),
        contentPadding = PaddingValues(0.dp),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 0.dp)
    ) {
        Text(
            text = String.format("%02d", number),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Black
        )
    }
}
