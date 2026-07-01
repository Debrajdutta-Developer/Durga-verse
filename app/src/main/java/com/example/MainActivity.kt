package com.example

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.*

// Language Enum
enum class AppLanguage {
    ENGLISH, BENGALI, HINDI
}

// Data Classes
data class WeaponInfo(
    val name: String,
    val bengaliName: String,
    val hindiName: String,
    val giver: String,
    val significance: String,
    val details: String,
    val emoji: String
)

data class FlowerPetal(
    val id: Int,
    val xOffset: Float,
    var yOffset: Float,
    val size: Float,
    val speed: Float,
    val rotation: Float,
    val color: Color
)

class MainActivity : ComponentActivity(), SensorEventListener {
    private var sensorManager: SensorManager? = null
    private var rotationSensor: Sensor? = null
    private var dhakSynthesizer: DhakSynthesizer? = null

    // Gyroscope/rotation state variables
    var tiltX = mutableStateOf(0f)
    var tiltY = mutableStateOf(0f)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Initialize Sensor Manager for immersive panning
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        // Initialize Dhak synthesizer
        dhakSynthesizer = DhakSynthesizer()

        setContent {
            MyApplicationTheme {
                MainScreen(
                    tiltX = tiltX.value,
                    tiltY = tiltY.value,
                    dhakSynthesizer = dhakSynthesizer!!
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        rotationSensor?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
        dhakSynthesizer?.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        dhakSynthesizer?.release()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            val rotationMatrix = FloatArray(9)
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            val orientation = FloatArray(3)
            SensorManager.getOrientation(rotationMatrix, orientation)
            
            // Map azimuth and pitch/roll to small panning offset
            tiltX.value = -orientation[0] * 100f // Azimuth (Yaw)
            tiltY.value = orientation[1] * 100f  // Pitch
        } else if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
            // Fallback gyroscope integration
            tiltX.value = (tiltX.value + event.values[1] * 2f).coerceIn(-150f, 150f)
            tiltY.value = (tiltY.value + event.values[0] * 2f).coerceIn(-150f, 150f)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

@Composable
fun MainScreen(
    tiltX: Float,
    tiltY: Float,
    dhakSynthesizer: DhakSynthesizer
) {
    var selectedTab by remember { mutableStateOf(0) }
    var language by remember { mutableStateOf(AppLanguage.ENGLISH) }
    var isVRMode by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    
    // Core Dhak State
    var isDhakPlaying by remember { mutableStateOf(false) }
    var dhakTempo by remember { mutableStateOf(132f) }
    var dhakPitch by remember { mutableStateOf(1.0f) }
    var dhakVolume by remember { mutableStateOf(1.0f) }
    
    // Floating interactive layers
    var isAartiMode by remember { mutableStateOf(false) }
    var showPushpanjaliInfo by remember { mutableStateOf(false) }
    var selectedWeapon by remember { mutableStateOf<WeaponInfo?>(null) }
    
    // Flower Rain particles
    var flowerList by remember { mutableStateOf<List<FlowerPetal>>(emptyList()) }
    var particleCounter by remember { mutableStateOf(0) }
    
    // Joystick camera panning
    var joystickOffset by remember { mutableStateOf(Offset.Zero) }
    
    // Live Clock simulation
    var currentTimeString by remember { mutableStateOf("04:20 PM") }

    // Translations Dictionary
    val translations = remember(language) {
        mapOf(
            "title" to when(language) {
                AppLanguage.ENGLISH -> "DurgaVerse"
                AppLanguage.BENGALI -> "দুর্গাবার্স"
                AppLanguage.HINDI -> "दुर्गावर्स"
            },
            "subtitle" to when(language) {
                AppLanguage.ENGLISH -> "Mahashtami Live"
                AppLanguage.BENGALI -> "মহাঅষ্টমী লাইভ"
                AppLanguage.HINDI -> "महाअष्टमी लाइव"
            },
            "vr_mode" to when(language) {
                AppLanguage.ENGLISH -> "VR MODE"
                AppLanguage.BENGALI -> "ভিআর মোড"
                AppLanguage.HINDI -> "वीआर मोड"
            },
            "immersion_level" to when(language) {
                AppLanguage.ENGLISH -> "Immersion Level: Ultra High"
                AppLanguage.BENGALI -> "নিমজ্জন স্তর: আল্ট্রা হাই"
                AppLanguage.HINDI -> "इमर्शन स्तर: अल्ट्रा हाई"
            },
            "authentic_dhak" to when(language) {
                AppLanguage.ENGLISH -> "Authentic Dhak Beats"
                AppLanguage.BENGALI -> "ঐতিহ্যবাহী ঢাকের বাদ্য"
                AppLanguage.HINDI -> "प्रामाणिक ढाक बीट्स"
            },
            "tab_explore" to when(language) {
                AppLanguage.ENGLISH -> "Explore"
                AppLanguage.BENGALI -> "দর্শন"
                AppLanguage.HINDI -> "दर्शन"
            },
            "tab_rituals" to when(language) {
                AppLanguage.ENGLISH -> "Rituals"
                AppLanguage.BENGALI -> "অঞ্জলি"
                AppLanguage.HINDI -> "मंत्र"
            },
            "tab_weapons" to when(language) {
                AppLanguage.ENGLISH -> "Weapons"
                AppLanguage.BENGALI -> "অস্ত্র শাস্ত্র"
                AppLanguage.HINDI -> "शस्त्र शास्त्र"
            },
            "tab_studio" to when(language) {
                AppLanguage.ENGLISH -> "Dhak Studio"
                AppLanguage.BENGALI -> "ঢাক স্টুডিও"
                AppLanguage.HINDI -> "ढाक स्टूडियो"
            }
        )
    }

    // Weapons List
    val weapons = remember {
        listOf(
            WeaponInfo(
                name = "Trishula (Trident)",
                bengaliName = "ত্রিশূল",
                hindiName = "त्रिशूल",
                giver = "Lord Shiva",
                significance = "Sattva, Rajas, and Tamas gunas balance",
                details = "The trishula is the most powerful weapon of the Goddess. Its three prongs represent the three cosmic functions: Creation, Preservation, and Destruction, as well as the balance of the physical, mental, and spiritual worlds.",
                emoji = "🔱"
            ),
            WeaponInfo(
                name = "Sudarshana Chakra (Discus)",
                bengaliName = "সুদর্শন চক্র",
                hindiName = "सुदर्शन चक्र",
                giver = "Lord Vishnu",
                significance = "Righteousness and Cosmic Order",
                details = "Gifted by Lord Vishnu, the spinning discus symbolizes that the universe is governed by cosmic law and order. It represents the destruction of evil thoughts and the triumph of pure consciousness.",
                emoji = "💿"
            ),
            WeaponInfo(
                name = "Khadga (Sword)",
                bengaliName = "খড়্গ",
                hindiName = "खड्ग",
                giver = "Lord Yama",
                significance = "Sharp Intellect and Wisdom",
                details = "The sword represents the sharp edge of wisdom that cuts through ignorance, ego, and attachment. Its shining blade symbolizes ultimate truth which dispels the darkness of delusion.",
                emoji = "🗡️"
            ),
            WeaponInfo(
                name = "Vajra (Thunderbolt)",
                bengaliName = "বজ্র",
                hindiName = "वज्र",
                giver = "Lord Indra",
                significance = "Indestructible Willpower",
                details = "Representing thunderous power and absolute determination, the Vajra was sculpted from the bones of sage Dadhichi. It signifies that the spirit is indestructible and will conquer any obstacle.",
                emoji = "⚡"
            ),
            WeaponInfo(
                name = "Dhanush & Teer (Bow & Arrow)",
                bengaliName = "ধনু ও তীর",
                hindiName = "धनुष और बाण",
                giver = "Vayu & Surya",
                significance = "Focus, Precision and Energy",
                details = "The bow represents potential energy (willpower), while the arrows represent kinetic energy (focused actions). Together, they remind the devotee to have singular focus and pure intention in all pursuits.",
                emoji = "🏹"
            ),
            WeaponInfo(
                name = "Gada (Mace)",
                bengaliName = "গদা",
                hindiName = "गदा",
                giver = "Lord Yama / Kubera",
                significance = "Authority, Devotion, and Self-Control",
                details = "The heavy mace represents absolute authority, cosmic law, and the steady taming of animalistic desires. It reminds us of self-discipline and surrender to divine righteousness.",
                emoji = "🔨"
            )
        )
    }

    // Sound loop tempo update
    LaunchedEffect(dhakTempo, dhakPitch) {
        dhakSynthesizer.setTempo(dhakTempo.toInt())
        dhakSynthesizer.setPitch(dhakPitch)
    }

    // Live clock update
    LaunchedEffect(Unit) {
        while (isActive) {
            val formatter = SimpleDateFormat("hh:mm a", Locale.getDefault())
            currentTimeString = formatter.format(Date())
            delay(1000)
        }
    }

    // Particle rain loop
    LaunchedEffect(flowerList) {
        if (flowerList.isNotEmpty()) {
            delay(16)
            flowerList = flowerList.mapNotNull { petal ->
                val nextY = petal.yOffset + petal.speed
                if (nextY > 1800f) null else petal.copy(yOffset = nextY)
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = DeepDarkViolet
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Background Ambient Atmospheres
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(DeepDarkViolet)
            ) {
                // Top Radial glow (Orange)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(450.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(WarmOrange.copy(alpha = 0.28f), Color.Transparent),
                                center = Offset(500f, 100f),
                                radius = 700f
                            )
                        )
                )

                // Bottom Left glow (Gold)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(GoldAccent.copy(alpha = 0.12f), Color.Transparent),
                                center = Offset(100f, 1500f),
                                radius = 600f
                            )
                        )
                )
            }

            // Main Content Area
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Custom Layout
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = translations["title"] ?: "DurgaVerse",
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                            modifier = Modifier.testTag("app_title")
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(GoldAccent)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = translations["subtitle"] ?: "Mahashtami Live",
                                color = GoldAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 2.sp
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Translation Trigger
                        IconButton(
                            onClick = {
                                language = when(language) {
                                    AppLanguage.ENGLISH -> AppLanguage.BENGALI
                                    AppLanguage.BENGALI -> AppLanguage.HINDI
                                    AppLanguage.HINDI -> AppLanguage.ENGLISH
                                }
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(GlassWhite)
                                .border(1.dp, GlassWhiteBorder, CircleShape)
                                .testTag("language_switch_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = "Switch Language",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Settings Trigger
                        IconButton(
                            onClick = { showSettings = true },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(GlassWhite)
                                .border(1.dp, GlassWhiteBorder, CircleShape)
                                .testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Main Views depending on Active Navigation Tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (selectedTab) {
                        0 -> {
                            // Immersive VR / Explore Screen
                            ExploreView(
                                tiltX = tiltX,
                                tiltY = tiltY,
                                joystickOffset = joystickOffset,
                                isVRMode = isVRMode,
                                isAartiMode = isAartiMode,
                                onJoystickChange = { joystickOffset = it },
                                onShowWeaponInfo = { selectedWeapon = weapons.first() },
                                onCelebrateTap = {
                                    val random = Random()
                                    val petals = (1..30).map { i ->
                                        FlowerPetal(
                                            id = particleCounter + i,
                                            xOffset = random.nextFloat() * 1000f,
                                            yOffset = -100f - random.nextFloat() * 200f,
                                            size = 12f + random.nextFloat() * 16f,
                                            speed = 8f + random.nextFloat() * 12f,
                                            rotation = random.nextFloat() * 360f,
                                            color = if (random.nextBoolean()) Color(0xFFFF6B35) else Color(0xFFFFD700)
                                        )
                                    }
                                    particleCounter += 30
                                    flowerList = flowerList + petals
                                },
                                flowerList = flowerList,
                                onVRModeToggle = { isVRMode = !isVRMode },
                                onAartiModeToggle = {
                                    isAartiMode = !isAartiMode
                                    if (isAartiMode) {
                                        // Speed up the beats for heightened devotion
                                        dhakTempo = 165f
                                    } else {
                                        dhakTempo = 132f
                                    }
                                }
                            )
                        }
                        1 -> {
                            // Rituals, Mantras, Pushpanjali and Sandhi Puja Timeline
                            RitualsAndMantrasView(
                                language = language,
                                onFlowerTrigger = {
                                    val random = Random()
                                    val petals = (1..40).map { i ->
                                        FlowerPetal(
                                            id = particleCounter + i,
                                            xOffset = random.nextFloat() * 1000f,
                                            yOffset = -100f - random.nextFloat() * 200f,
                                            size = 12f + random.nextFloat() * 20f,
                                            speed = 7f + random.nextFloat() * 10f,
                                            rotation = random.nextFloat() * 360f,
                                            color = if (random.nextBoolean()) Color(0xFFFF6B35) else Color(0xFFFFD700)
                                        )
                                    }
                                    particleCounter += 40
                                    flowerList = flowerList + petals
                                }
                            )
                        }
                        2 -> {
                            // Weapon Lore View
                            WeaponLoreView(
                                language = language,
                                weapons = weapons,
                                selectedWeapon = selectedWeapon,
                                onSelectWeapon = { selectedWeapon = it }
                            )
                        }
                        3 -> {
                            // Dhak Studio Step Sequencer
                            DhakStudioView(
                                dhakSynthesizer = dhakSynthesizer,
                                isDhakPlaying = isDhakPlaying,
                                onPlayChange = { isDhakPlaying = it },
                                tempo = dhakTempo,
                                onTempoChange = { dhakTempo = it },
                                pitch = dhakPitch,
                                onPitchChange = { dhakPitch = it },
                                language = language
                            )
                        }
                    }
                }

                // Bottom Status controller (Glassmorphic Audio card)
                BottomStatusCard(
                    isPlaying = isDhakPlaying,
                    currentTimeString = currentTimeString,
                    translations = translations,
                    onPlayToggle = {
                        isDhakPlaying = !isDhakPlaying
                        if (isDhakPlaying) {
                            dhakSynthesizer.start()
                        } else {
                            dhakSynthesizer.stop()
                        }
                    }
                )

                // Custom bottom persistent navigation tabs
                BottomNavigationTabs(
                    selectedIndex = selectedTab,
                    onIndexChange = { selectedTab = it },
                    translations = translations
                )
            }

            // Overlay Dialog for settings
            if (showSettings) {
                SettingsDialog(
                    tempo = dhakTempo,
                    pitch = dhakPitch,
                    volume = dhakVolume,
                    onTempoChange = { dhakTempo = it },
                    onPitchChange = { dhakPitch = it },
                    onVolumeChange = {
                        dhakVolume = it
                        dhakSynthesizer.setVolume(it)
                    },
                    language = language,
                    onDismiss = { showSettings = false }
                )
            }

            // Weapon detail dialog popup
            selectedWeapon?.let { weapon ->
                WeaponDetailDialog(
                    weapon = weapon,
                    language = language,
                    onDismiss = { selectedWeapon = null }
                )
            }
        }
    }
}

@Composable
fun ExploreView(
    tiltX: Float,
    tiltY: Float,
    joystickOffset: Offset,
    isVRMode: Boolean,
    isAartiMode: Boolean,
    onJoystickChange: (Offset) -> Unit,
    onShowWeaponInfo: () -> Unit,
    onCelebrateTap: () -> Unit,
    flowerList: List<FlowerPetal>,
    onVRModeToggle: () -> Unit,
    onAartiModeToggle: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
    ) {
        if (isVRMode) {
            // Stereoscopic VR split view
            Row(modifier = Modifier.fillMaxSize()) {
                // Left Eye Viewport
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .border(1.dp, Color.White.copy(alpha = 0.05f))
                ) {
                    VirtualMandapViewport(
                        tiltX = tiltX - 25f,
                        tiltY = tiltY,
                        joystickOffset = joystickOffset,
                        isAartiMode = isAartiMode,
                        flowerList = flowerList
                    )
                    Text(
                        text = "LEFT EYE",
                        color = GoldAccent.copy(alpha = 0.5f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(16.dp)
                    )
                }

                // Vertical Divider Line
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(2.dp)
                        .background(Color.White.copy(alpha = 0.15f))
                )

                // Right Eye Viewport
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .border(1.dp, Color.White.copy(alpha = 0.05f))
                ) {
                    VirtualMandapViewport(
                        tiltX = tiltX + 25f,
                        tiltY = tiltY,
                        joystickOffset = joystickOffset,
                        isAartiMode = isAartiMode,
                        flowerList = flowerList
                    )
                    Text(
                        text = "RIGHT EYE",
                        color = GoldAccent.copy(alpha = 0.5f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(16.dp)
                    )
                }
            }
        } else {
            // Standard Single Viewport
            VirtualMandapViewport(
                tiltX = tiltX,
                tiltY = tiltY,
                joystickOffset = joystickOffset,
                isAartiMode = isAartiMode,
                flowerList = flowerList
            )

            // Dynamic hotspots on the viewport
            // Info Hotspot
            Box(
                modifier = Modifier
                    .offset(x = 60.dp, y = 140.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(WarmOrange.copy(alpha = 0.3f))
                    .border(1.5.dp, WarmOrange, CircleShape)
                    .clickable { onShowWeaponInfo() }
                    .testTag("hotspot_info"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = "Weapon Hotspot Info",
                    tint = GoldAccent,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Celebration Hotspot (Pulsating)
            val infiniteTransition = rememberInfiniteTransition(label = "hotspot")
            val pulseScale by infiniteTransition.animateFloat(
                initialValue = 0.9f,
                targetValue = 1.25f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1200, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "pulse"
            )

            Box(
                modifier = Modifier
                    .offset(x = 280.dp, y = 200.dp)
                    .size((44 * pulseScale).dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.15f))
                    .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                    .clickable { onCelebrateTap() }
                    .testTag("hotspot_celebration"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Celebration,
                    contentDescription = "Celebration Flower Hotspot",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Virtual Interactive Joystick overlay (Bottom Left)
        if (!isVRMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 24.dp, bottom = 24.dp)
                    .size(100.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
                    .testTag("virtual_joystick")
            ) {
                var dragAmount by remember { mutableStateOf(Offset.Zero) }
                
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(
                            x = (dragAmount.x * 0.35f).dp,
                            y = (dragAmount.y * 0.35f).dp
                        )
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.25f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = {
                                    dragAmount = Offset.Zero
                                    onJoystickChange(Offset.Zero)
                                },
                                onDrag = { change, dragAmountDelta ->
                                    change.consume()
                                    val newX = (dragAmount.x + dragAmountDelta.x).coerceIn(-100f, 100f)
                                    val newY = (dragAmount.y + dragAmountDelta.y).coerceIn(-100f, 100f)
                                    dragAmount = Offset(newX, newY)
                                    onJoystickChange(dragAmount)
                                }
                            )
                        }
                )
            }
        }

        // Floating action buttons (Bottom Right)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Snapshot Button
            IconButton(
                onClick = { onCelebrateTap() },
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .testTag("camera_snap_button")
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoCamera,
                    contentDescription = "Capture Snap",
                    tint = DeepDarkViolet,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Aarti Mode Toggle Button
            Button(
                onClick = onAartiModeToggle,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isAartiMode) GoldAccent else WarmOrange,
                    contentColor = if (isAartiMode) DeepDarkViolet else Color.White
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .height(56.dp)
                    .testTag("aarti_toggle_button")
            ) {
                Icon(
                    imageVector = if (isAartiMode) Icons.Default.LocalFireDepartment else Icons.Default.Vrpano,
                    contentDescription = "Aarti Mode"
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isAartiMode) "AARTI ACTIVE" else "VR PANO",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
        }

        // VR Mode top toggle overlay
        IconButton(
            onClick = onVRModeToggle,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(GlassWhite)
                .border(1.dp, GlassWhiteBorder, CircleShape)
        ) {
            Icon(
                imageVector = if (isVRMode) Icons.Default.VisibilityOff else Icons.Default.Vrpano,
                contentDescription = "Toggle VR Stereoscopic Mode",
                tint = Color.White
            )
        }
    }
}

@Composable
fun VirtualMandapViewport(
    tiltX: Float,
    tiltY: Float,
    joystickOffset: Offset,
    isAartiMode: Boolean,
    flowerList: List<FlowerPetal>
) {
    // Dynamic offsets computed from joystick and gyroscope/tilt
    val cameraPanX = tiltX + joystickOffset.x * 0.7f
    val cameraPanY = tiltY + joystickOffset.y * 0.7f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    // Draggable support or pan response
                }
        ) {
            // Draw Virtual Mandap background columns & archway
            drawMandapArch(cameraPanX, cameraPanY)

            // Draw Durga Pratima (Idol)
            drawDurgaIdol(cameraPanX, cameraPanY)

            // Draw glowing lamps / Diya at the sides
            drawGlowLamps(cameraPanX, cameraPanY)
        }

        // Draggable Aarti Lamp in Aarti Mode
        if (isAartiMode) {
            Box(modifier = Modifier.fillMaxSize()) {
                var aartiPos by remember { mutableStateOf(Offset(500f, 1100f)) }
                
                // Pulsating loop for fire flame glow
                val infiniteTransition = rememberInfiniteTransition(label = "flame")
                val flameGlow by infiniteTransition.animateFloat(
                    initialValue = 15f,
                    targetValue = 40f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(600, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "flame_size"
                )

                // Draggable Fire Lamp (Diya)
                Box(
                    modifier = Modifier
                        .offset(
                            x = (aartiPos.x / 3f).dp,
                            y = (aartiPos.y / 3f).dp
                        )
                        .size(80.dp)
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                aartiPos = Offset(
                                    x = (aartiPos.x + dragAmount.x).coerceIn(0f, 1000f),
                                    y = (aartiPos.y + dragAmount.y).coerceIn(300f, 1500f)
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // Golden radial aura of the flame
                    Box(
                        modifier = Modifier
                            .size((flameGlow * 2).dp)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(GoldAccent.copy(alpha = 0.4f), Color.Transparent)
                                )
                            )
                    )

                    Canvas(modifier = Modifier.size(50.dp)) {
                        // Draw brass lamp (Diya)
                        val path = Path().apply {
                            moveTo(size.width * 0.1f, size.height * 0.5f)
                            quadraticTo(
                                size.width * 0.5f, size.height * 0.95f,
                                size.width * 0.9f, size.height * 0.5f
                            )
                            lineTo(size.width * 0.75f, size.height * 0.45f)
                            quadraticTo(
                                size.width * 0.5f, size.height * 0.3f,
                                size.width * 0.25f, size.height * 0.45f
                            )
                            close()
                        }
                        drawPath(path = path, color = Color(0xFFC5A059))
                        drawPath(path = path, color = Color(0xFF8C6239), style = Stroke(width = 3f))

                        // Draw golden handle/stands
                        drawCircle(color = Color(0xFF8C6239), radius = 6f, center = Offset(size.width * 0.5f, size.height * 0.8f))

                        // Draw vibrant yellow-orange flame
                        val flamePath = Path().apply {
                            moveTo(size.width * 0.5f, size.height * 0.1f)
                            quadraticTo(
                                size.width * 0.65f, size.height * 0.35f,
                                size.width * 0.55f, size.height * 0.45f
                            )
                            lineTo(size.width * 0.45f, size.height * 0.45f)
                            quadraticTo(
                                size.width * 0.35f, size.height * 0.35f,
                                size.width * 0.5f, size.height * 0.1f
                            )
                        }
                        drawPath(flamePath, color = Color(0xFFFFD700))
                        drawPath(flamePath, color = Color(0xFFFF6B35), style = Stroke(width = 2f))
                    }
                }
                
                Text(
                    text = "◀ DRAG DIYA TO PERFORM AARTI ▶",
                    color = GoldAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 120.dp)
                        .background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Flower Particles Rain rendering
        Canvas(modifier = Modifier.fillMaxSize()) {
            flowerList.forEach { petal ->
                // Draw marigold petal (circle with custom gradient/shape)
                drawCircle(
                    color = petal.color.copy(alpha = 0.85f),
                    radius = petal.size,
                    center = Offset(petal.xOffset, petal.yOffset)
                )
                
                // Inner highlight
                drawCircle(
                    color = Color.White.copy(alpha = 0.4f),
                    radius = petal.size * 0.4f,
                    center = Offset(petal.xOffset - petal.size * 0.2f, petal.yOffset - petal.size * 0.2f)
                )
            }
        }
    }
}

// Canvas extension functions for incredible Durga Idol drawing
fun DrawScope.drawMandapArch(panX: Float, panY: Float) {
    val centerX = size.width / 2f + panX * 0.15f
    val centerY = size.height / 2f + panY * 0.15f

    // Giant outer dark red dome
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x3D4A1521), Color.Transparent),
            center = Offset(centerX, centerY - 150f),
            radius = 650f
        ),
        radius = 700f,
        center = Offset(centerX, centerY - 150f)
    )

    // Semi-circular halo/arch framing the Mandap
    drawArc(
        color = Color(0x2EFFFFFF),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(centerX - 350f, centerY - 450f),
        size = Size(700f, 700f),
        style = Stroke(width = 8f)
    )

    drawArc(
        color = Color(0x1FDD9D34),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(centerX - 330f, centerY - 430f),
        size = Size(660f, 660f),
        style = Stroke(width = 3f)
    )
}

fun DrawScope.drawDurgaIdol(panX: Float, panY: Float) {
    val centerX = size.width / 2f + panX * 0.35f
    val centerY = size.height / 2f + panY * 0.35f - 100f

    // 1. CHALCHITRA (Traditional semi-circular backplate backdrop)
    val backplatePath = Path().apply {
        moveTo(centerX - 240f, centerY + 280f)
        cubicTo(
            centerX - 240f, centerY - 250f,
            centerX + 240f, centerY - 250f,
            centerX + 240f, centerY + 280f
        )
        close()
    }
    drawPath(
        path = backplatePath,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF231E3D), Color(0xFF141221))
        )
    )
    drawPath(
        path = backplatePath,
        color = Color(0x4DFFD700),
        style = Stroke(width = 6f)
    )

    // 2. GOLDEN HALO (Prabhavali)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFD700).copy(alpha = 0.35f), Color.Transparent),
            center = Offset(centerX, centerY - 50f),
            radius = 160f
        ),
        radius = 160f,
        center = Offset(centerX, centerY - 50f)
    )
    drawCircle(
        color = Color(0xFFFFD700).copy(alpha = 0.8f),
        radius = 90f,
        center = Offset(centerX, centerY - 50f),
        style = Stroke(width = 2.5f)
    )

    // 3. THE TEN DIVINE ARMS (Spanned radially)
    val armLength = 175f
    val angles = listOf(-150f, -130f, -110f, -90f, -70f, -50f, -30f, -10f, 10f, 30f)
    angles.forEachIndexed { idx, angleDeg ->
        val rad = Math.toRadians(angleDeg.toDouble())
        val endX = centerX + armLength * cos(rad).toFloat()
        val endY = centerY + 80f + armLength * sin(rad).toFloat()
        
        // Draw Golden Arm Line
        drawLine(
            color = Color(0xFFE5A93B),
            start = Offset(centerX, centerY + 80f),
            end = Offset(endX, endY),
            strokeWidth = 10f,
            cap = StrokeCap.Round
        )

        // Draw weapon glow/hotspot tip
        drawCircle(
            color = Color(0xFFFFD700),
            radius = 7f,
            center = Offset(endX, endY)
        )
        drawCircle(
            color = Color(0x33FF6B35),
            radius = 18f,
            center = Offset(endX, endY)
        )
    }

    // 4. MAIN BODY AND SAREE LAYERING
    val bodyPath = Path().apply {
        moveTo(centerX - 60f, centerY + 300f)
        lineTo(centerX - 35f, centerY + 80f)
        lineTo(centerX + 35f, centerY + 80f)
        lineTo(centerX + 60f, centerY + 300f)
        close()
    }
    drawPath(
        path = bodyPath,
        color = Color(0xFFC62828) // Deep Crimson Red
    )

    // Golden border trim of saree (Zari)
    val zariPath = Path().apply {
        moveTo(centerX - 42f, centerY + 120f)
        quadraticTo(centerX, centerY + 180f, centerX + 42f, centerY + 240f)
        lineTo(centerX + 48f, centerY + 260f)
        quadraticTo(centerX, centerY + 200f, centerX - 38f, centerY + 140f)
        close()
    }
    drawPath(path = zariPath, color = Color(0xFFFFD700))

    // 5. THE FACE OF THE GODDESS (Gauri yellow)
    drawCircle(
        color = Color(0xFFFFE082),
        radius = 42f,
        center = Offset(centerX, centerY - 50f)
    )

    // Crown (Mukut)
    val crownPath = Path().apply {
        moveTo(centerX - 35f, centerY - 90f)
        lineTo(centerX, centerY - 150f)
        lineTo(centerX + 35f, centerY - 90f)
        lineTo(centerX + 15f, centerY - 85f)
        lineTo(centerX, centerY - 110f)
        lineTo(centerX - 15f, centerY - 85f)
        close()
    }
    drawPath(path = crownPath, color = Color(0xFFFFD700))
    drawPath(path = crownPath, color = Color(0xFFFF6B35), style = Stroke(width = 2f))

    // Bold, elegant Eyes
    drawCircle(color = Color.Black, radius = 2.5f, center = Offset(centerX - 12f, centerY - 50f))
    drawCircle(color = Color.Black, radius = 2.5f, center = Offset(centerX + 12f, centerY - 50f))

    // The Sacred Third Eye (Trinetra) - Glowing Red
    drawCircle(color = Color(0xFFD32F2F), radius = 3.5f, center = Offset(centerX, centerY - 60f))
    drawCircle(color = Color(0x80FF8A80), radius = 8f, center = Offset(centerX, centerY - 60f))
}

fun DrawScope.drawGlowLamps(panX: Float, panY: Float) {
    val leftLampX = 120f + panX * 0.1f
    val rightLampX = size.width - 120f + panX * 0.1f
    val lampY = size.height * 0.72f + panY * 0.1f

    // Left Diya
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFD700).copy(alpha = 0.3f), Color.Transparent),
            center = Offset(leftLampX, lampY - 20f),
            radius = 80f
        ),
        radius = 80f,
        center = Offset(leftLampX, lampY - 20f)
    )
    drawRect(
        color = Color(0xFF795548),
        topLeft = Offset(leftLampX - 25f, lampY),
        size = Size(50f, 15f)
    )
    drawCircle(color = Color(0xFFFF6B35), radius = 10f, center = Offset(leftLampX, lampY - 12f))

    // Right Diya
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFD700).copy(alpha = 0.3f), Color.Transparent),
            center = Offset(rightLampX, lampY - 20f),
            radius = 80f
        ),
        radius = 80f,
        center = Offset(rightLampX, lampY - 20f)
    )
    drawRect(
        color = Color(0xFF795548),
        topLeft = Offset(rightLampX - 25f, lampY),
        size = Size(50f, 15f)
    )
    drawCircle(color = Color(0xFFFF6B35), radius = 10f, center = Offset(rightLampX, lampY - 12f))
}

@Composable
fun RitualsAndMantrasView(
    language: AppLanguage,
    onFlowerTrigger: () -> Unit
) {
    var activeMantraIndex by remember { mutableStateOf(0) }

    val mantras = remember(language) {
        listOf(
            mapOf(
                "title" to "Pranama Mantra (প্রনাম মন্ত্র)",
                "sanskrit" to "सर्वमङ्गलमङ्गल्ये शिवे सर्वार्थसाधिके ।\nशरण्ये त्र्यम्बके गौरि नारायणि नमोऽस्तु ते ॥",
                "phonetic" to "Sarva-Manggala-Manggallye Shive Sarvaartha-Saadhike |\nSharannye Tryambake Gauri Naaraayanni Namostu Te ||",
                "meaning" to when(language) {
                    AppLanguage.ENGLISH -> "O Gauri! Who is the auspiciousness of all auspiciousness, the consort of Shiva, the fulfiller of all desires, the refuge of all, the three-eyed one, Salutations to You, Narayani!"
                    AppLanguage.BENGALI -> "হে দেবী সর্বমঙ্গলা, মঙ্গলদায়ী, শিবের সহধর্মিণী, সর্বার্থসাধিকা, শরণদাত্রী, ত্রিনয়নী গৌরী, হে নারায়ণী, তোমাকে প্রণাম।"
                    AppLanguage.HINDI -> "हे नारायणी! आप सब मंगलों में मंगल रूप हैं, कल्याणदायिनी हैं, सब पुरुषार्थों को सिद्ध करने वाली, शरणागतवत्सला, तीन नेत्रों वाली गौरी हैं, आपको नमस्कार है।"
                }
            ),
            mapOf(
                "title" to "Pushpanjali Mantra (পুষ্পাঞ্জলি মন্ত্র)",
                "sanskrit" to "ॐ जयन्ती मङ्गला काली भद्रकाली कपालिनी ।\nदुर्गा क्षमा शिवा धात्री स्वाहा स्वधा नमोऽस्तु ते ॥",
                "phonetic" to "Om Jayanti Manggalaa Kaalii Bhadrakaalii Kapaalinii |\nDurgaa Kssamaa Shival Dhaatrii Svaahaa Svadhaa Namostu Te ||",
                "meaning" to when(language) {
                    AppLanguage.ENGLISH -> "Om. Jayanti (Victorious), Mangala (Auspicious), Kali, Bhadrakali, Kapalini. Durga, Kshama (Forgiving), Shiva, Dhatri, Swaha, Swadha, Salutations to You!"
                    AppLanguage.BENGALI -> "জয়ন্তী, মঙ্গলা, কালী, ভদ্রকালী, কপালিনী, দুর্গা, ক্ষমা, শিবা, ধাত্রী, স্বাহা ও স্বধা রূপী দেবী, আপনাকে শত কোটি প্রণাম।"
                    AppLanguage.HINDI -> "जयन्ती, मङ्गला, काली, भद्रकाली, कपालिनी, दुर्गा, क्षमा, शिवा, धात्री, स्वाहा और स्वधा- इन नामों से प्रसिद्ध जगदम्बिके! आपको नमस्कार हो।"
                }
            )
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = when(language) {
                    AppLanguage.ENGLISH -> "Mahashtami Rituals & Prayers"
                    AppLanguage.BENGALI -> "মহাঅষ্টমী অঞ্জলি ও মন্ত্র"
                    AppLanguage.HINDI -> "महाअष्टमी पूजा एवं मंत्र"
                },
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = when(language) {
                    AppLanguage.ENGLISH -> "Offer digital flowers and recite the sacred prayers of Mahashtami."
                    AppLanguage.BENGALI -> "পুষ্পাঞ্জলি প্রদান করুন এবং মহাঅষ্টমীর পবিত্র মন্ত্র পাঠ করুন।"
                    AppLanguage.HINDI -> "डिजिटल पुष्पांजलि अर्पित करें और महाअष्टमी के पवित्र मंत्रों का जाप करें।"
                },
                color = TextMuted,
                fontSize = 13.sp
            )
        }

        item {
            // Interactive Flower Offering Card
            Card(
                colors = CardDefaults.cardColors(containerColor = GlassWhite),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, GlassWhiteBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onFlowerTrigger() }
                    .testTag("pushpanjali_card")
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.linearGradient(listOf(WarmOrange, GoldAccent))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🌸", fontSize = 28.sp)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when(language) {
                                AppLanguage.ENGLISH -> "Offer Pushpanjali Flowers"
                                AppLanguage.BENGALI -> "পুষ্পাঞ্জলি অর্পণ করুন"
                                AppLanguage.HINDI -> "पुष्पांजलि अर्पित करें"
                            },
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when(language) {
                                AppLanguage.ENGLISH -> "Tap to shower fresh marigold petals"
                                AppLanguage.BENGALI -> "টাচ করে মায়ের চরণে ফুল দিন"
                                AppLanguage.HINDI -> "चरणों में पुष्प वर्षा करने हेतु दबाएं"
                            },
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        item {
            // Tab-like pill switches for active mantra
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                mantras.forEachIndexed { idx, mantra ->
                    Button(
                        onClick = { activeMantraIndex = idx },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (activeMantraIndex == idx) WarmOrange else GlassWhite,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (idx == 0) "Pranama" else "Pushpanjali",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        item {
            // Sacred Text Display Panel
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0x26FFFFFF)),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, GlassWhiteBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = mantras[activeMantraIndex]["title"] ?: "",
                        color = GoldAccent,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = mantras[activeMantraIndex]["sanskrit"] ?: "",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 28.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Phonetic:",
                        color = GoldAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = mantras[activeMantraIndex]["phonetic"] ?: "",
                        color = TextMuted,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Translation / অর্থ:",
                        color = GoldAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = mantras[activeMantraIndex]["meaning"] ?: "",
                        color = TextLight,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

@Composable
fun WeaponLoreView(
    language: AppLanguage,
    weapons: List<WeaponInfo>,
    selectedWeapon: WeaponInfo?,
    onSelectWeapon: (WeaponInfo) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = when(language) {
                    AppLanguage.ENGLISH -> "Lore of the 10 Divine Weapons"
                    AppLanguage.BENGALI -> "দশপ্রহরণ ধারিণী মায়ের দশন অস্ত্র"
                    AppLanguage.HINDI -> "माँ दुर्गा के १० दिव्य अस्त्र"
                },
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = when(language) {
                    AppLanguage.ENGLISH -> "Each weapon gifted by the gods has profound symbolic meaning."
                    AppLanguage.BENGALI -> "দেবতাদের দেওয়া দশটি অস্ত্রের গভীর আধ্যাত্মিক ব্যাখ্যা।"
                    AppLanguage.HINDI -> "देवताओं द्वारा दिए गए प्रत्येक शस्त्र का गहरा आध्यात्मिक अर्थ है।"
                },
                color = TextMuted,
                fontSize = 13.sp
            )
        }

        items(weapons.size) { index ->
            val weapon = weapons[index]
            Card(
                colors = CardDefaults.cardColors(containerColor = GlassWhite),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, GlassWhiteBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectWeapon(weapon) }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.05f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(weapon.emoji, fontSize = 24.sp)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when(language) {
                                AppLanguage.ENGLISH -> weapon.name
                                AppLanguage.BENGALI -> "${weapon.bengaliName} (${weapon.name.substringBefore(" ")})"
                                AppLanguage.HINDI -> weapon.hindiName
                            },
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Gifted by: ${weapon.giver}",
                            color = GoldAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = weapon.significance,
                            color = TextMuted,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ArrowForward,
                        contentDescription = "Details",
                        tint = GoldAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DhakStudioView(
    dhakSynthesizer: DhakSynthesizer?,
    isDhakPlaying: Boolean,
    onPlayChange: (Boolean) -> Unit,
    tempo: Float,
    onTempoChange: (Float) -> Unit,
    pitch: Float,
    onPitchChange: (Float) -> Unit,
    language: AppLanguage
) {
    // Sequencer grid: 4 drum tracks (Thump, Snare/Ta, Rim/Khein, Silent), 8 steps
    val trackNames = remember(language) {
        listOf(
            when(language) {
                AppLanguage.ENGLISH -> "Dha (Low Thump)"
                AppLanguage.BENGALI -> "ঢা (গম্ভীর ধ্বনি)"
                AppLanguage.HINDI -> "धा (गंभीर थाप)"
            },
            when(language) {
                AppLanguage.ENGLISH -> "Ta (Mid Slap)"
                AppLanguage.BENGALI -> "তা (মধ্যম বাদ্য)"
                AppLanguage.HINDI -> "ता (मध्यम थाप)"
            },
            when(language) {
                AppLanguage.ENGLISH -> "Khein (High Rim)"
                AppLanguage.BENGALI -> "খেই (তীক্ষ্ণ কাঠি)"
                AppLanguage.HINDI -> "खेई (तीक्ष्ण ध्वनि)"
            },
            when(language) {
                AppLanguage.ENGLISH -> "Accent Accent"
                AppLanguage.BENGALI -> "দ্রুত ডবল বাদ্য"
                AppLanguage.HINDI -> "त्वरित बीट्स"
            }
        )
    }

    var sequencerState by remember {
        mutableStateOf(
            listOf(
                // Row 1: Low Thump (Step 0, 2, 4)
                mutableStateListOf(true, false, true, false, true, false, false, false),
                // Row 2: Mid Slap (Step 1, 5)
                mutableStateListOf(false, true, false, false, false, true, false, false),
                // Row 3: High Rim/Click (Step 3, 6, 7)
                mutableStateListOf(false, false, false, true, false, false, true, true),
                // Row 4: Custom accents
                mutableStateListOf(false, false, false, false, false, false, false, false)
            )
        )
    }

    // Sequencer play loop synchronized visually
    var currentStep by remember { mutableStateOf(-1) }
    LaunchedEffect(isDhakPlaying, tempo) {
        if (isDhakPlaying) {
            currentStep = 0
            val stepTimeMs = (60000 / tempo) / 2
            while (isActive) {
                delay(stepTimeMs.toLong())
                currentStep = (currentStep + 1) % 8
            }
        } else {
            currentStep = -1
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = when(language) {
                    AppLanguage.ENGLISH -> "Interactive Dhak Studio"
                    AppLanguage.BENGALI -> "ইন্টারেক্টিভ ঢাকের বাদ্য তৈরিকারক"
                    AppLanguage.HINDI -> "इंटरैक्टिव ढाक संगीतकार"
                },
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = when(language) {
                    AppLanguage.ENGLISH -> "Build your own traditional puja loops. Tap grid elements to toggle beats."
                    AppLanguage.BENGALI -> "আপনার নিজস্ব ঢাকের তালের লুপ তৈরি করুন। গ্রিড বক্সে টাচ করে বিট পাল্টান।"
                    AppLanguage.HINDI -> "अपने स्वयं के पूजा संगीत लूप बनाएं। बीट्स को ऑन/ऑफ करने के लिए ग्रिड पर टैप करें।"
                },
                color = TextMuted,
                fontSize = 13.sp
            )
        }

        item {
            // Main interactive drum sequencer matrix
            Card(
                colors = CardDefaults.cardColors(containerColor = GlassWhite),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, GlassWhiteBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Moving cursor bar indicators
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 100.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        for (step in 0 until 8) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (currentStep == step) GoldAccent else Color.Transparent
                                    )
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(10.dp))

                    // Sequencer Tracks
                    sequencerState.forEachIndexed { rowIndex, row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Track label name
                            Text(
                                text = trackNames[rowIndex],
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(90.dp)
                            )

                            // Step pads
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                for (step in 0 until 8) {
                                    val isActiveStep = row[step]
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                when {
                                                    isActiveStep && currentStep == step -> GoldAccent
                                                    isActiveStep -> WarmOrange
                                                    currentStep == step -> Color.White.copy(alpha = 0.2f)
                                                    else -> Color.White.copy(alpha = 0.05f)
                                                }
                                            )
                                            .border(
                                                1.dp,
                                                if (currentStep == step) GoldAccent else Color.White.copy(alpha = 0.15f),
                                                RoundedCornerShape(6.dp)
                                            )
                                            .clickable {
                                                row[step] = !row[step]
                                                // Sync beat changes into synthesizer pattern immediately
                                                dhakSynthesizer?.updatePatternStep(rowIndex, step, row[step])
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            // Live interactive sound modifiers
            Card(
                colors = CardDefaults.cardColors(containerColor = GlassWhite),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, GlassWhiteBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Synthesizer Controls",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Tempo Slider
                    Text(text = "Tempo (BPM): ${tempo.toInt()}", color = TextMuted, fontSize = 12.sp)
                    Slider(
                        value = tempo,
                        onValueChange = onTempoChange,
                        valueRange = 80f..190f,
                        colors = SliderDefaults.colors(
                            thumbColor = WarmOrange,
                            activeTrackColor = WarmOrange,
                            inactiveTrackColor = Color.White.copy(alpha = 0.1f)
                        )
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Pitch Slider
                    Text(text = "Drum Pitch / Tension: ${String.format("%.2f", pitch)}x", color = TextMuted, fontSize = 12.sp)
                    Slider(
                        value = pitch,
                        onValueChange = onPitchChange,
                        valueRange = 0.6f..1.8f,
                        colors = SliderDefaults.colors(
                            thumbColor = GoldAccent,
                            activeTrackColor = GoldAccent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.1f)
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun BottomStatusCard(
    isPlaying: Boolean,
    currentTimeString: String,
    translations: Map<String, String>,
    onPlayToggle: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0x1FFFFFFF)),
        shape = RoundedCornerShape(32.dp),
        border = BorderStroke(1.dp, GlassWhiteBorder),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("audio_controller_card")
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Live music pulse animation container
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(WarmOrange, GoldAccent)))
                    .clickable { onPlayToggle() }
                    .testTag("dhak_play_pause_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Play Beats",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = translations["authentic_dhak"] ?: "Authentic Dhak Beats",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = translations["immersion_level"] ?: "Immersion Level: Ultra High",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }

            // Real-time blinking LED status
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isPlaying) {
                    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                    val ledAlpha by infiniteTransition.animateFloat(
                        initialValue = 0.3f,
                        targetValue = 1.0f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(500, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "pulse_alpha"
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(GoldAccent.copy(alpha = ledAlpha))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.3f))
                    )
                }

                Text(
                    text = currentTimeString,
                    color = TextLight,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
fun BottomNavigationTabs(
    selectedIndex: Int,
    onIndexChange: (Int) -> Unit,
    translations: Map<String, String>
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 12.dp, top = 4.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val navItems = listOf(
            Triple(Icons.Default.Explore, translations["tab_explore"] ?: "Explore", 0),
            Triple(Icons.Default.HistoryEdu, translations["tab_rituals"] ?: "Rituals", 1),
            Triple(Icons.Default.Map, translations["tab_weapons"] ?: "Weapons", 2),
            Triple(Icons.Default.Person, translations["tab_studio"] ?: "Studio", 3)
        )

        navItems.forEach { (icon, label, index) ->
            val isSelected = selectedIndex == index
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable { onIndexChange(index) }
                    .padding(8.dp)
                    .testTag("nav_tab_$index")
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isSelected) GoldAccent else TextMuted,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = label,
                    color = if (isSelected) GoldAccent else TextMuted,
                    fontSize = 9.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
fun SettingsDialog(
    tempo: Float,
    pitch: Float,
    volume: Float,
    onTempoChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161424),
        title = {
            Text(
                text = "DurgaVerse Settings",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Volume slider
                Column {
                    Text(text = "App Volume", color = TextMuted, fontSize = 12.sp)
                    Slider(
                        value = volume,
                        onValueChange = onVolumeChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(thumbColor = WarmOrange, activeTrackColor = WarmOrange)
                    )
                }

                // Gyroscope Calibration info
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "Gyroscope & Motion Control",
                        color = GoldAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tilt your device in VR Pano mode to naturally explore the Puja Mandap environment in 360 degrees.",
                        color = TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = GoldAccent)
            ) {
                Text("DONE", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun WeaponDetailDialog(
    weapon: WeaponInfo,
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1B2E),
        icon = {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.05f)),
                contentAlignment = Alignment.Center
            ) {
                Text(weapon.emoji, fontSize = 32.sp)
            }
        },
        title = {
            Text(
                text = when(language) {
                    AppLanguage.ENGLISH -> weapon.name
                    AppLanguage.BENGALI -> weapon.bengaliName
                    AppLanguage.HINDI -> weapon.hindiName
                },
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row {
                    Text(
                        text = "Giver of weapon: ",
                        color = GoldAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(text = weapon.giver, color = Color.White, fontSize = 12.sp)
                }
                
                Divider(color = Color.White.copy(alpha = 0.1f))

                Column {
                    Text(
                        text = "Cosmic Significance",
                        color = GoldAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = weapon.significance,
                        color = TextLight,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }

                Column {
                    Text(
                        text = "Detailed Weapon Lore",
                        color = GoldAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = weapon.details,
                        color = TextMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = WarmOrange)
            ) {
                Text("CLOSE", fontWeight = FontWeight.Bold)
            }
        }
    )
}

// Low-latency Sound synthesis helper engine for Traditional Dhak drum beats
class DhakSynthesizer {
    private var audioTrack: AudioTrack? = null
    private var synthJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default)
    private var isPlaying = false
    private var tempoBpm = 132
    private var pitchMultiplier = 1.0f
    private var currentVolume = 1.0f

    // Interactive step matrices mapping (RowIndex, StepIndex) -> State
    private val stepSequencerData = List(4) { java.util.concurrent.atomic.AtomicBooleanArray(8) }

    init {
        // Initialize default traditional loop pattern
        // Low: Steps 0, 2, 4
        stepSequencerData[0].set(0, true)
        stepSequencerData[0].set(2, true)
        stepSequencerData[0].set(4, true)
        // Mid: Steps 1, 5
        stepSequencerData[1].set(1, true)
        stepSequencerData[1].set(5, true)
        // High: Steps 3, 6, 7
        stepSequencerData[2].set(3, true)
        stepSequencerData[2].set(6, true)
        stepSequencerData[2].set(7, true)

        val sampleRate = 22050
        val bufferSize = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    fun start() {
        if (isPlaying) return
        isPlaying = true
        audioTrack?.play()
        synthJob = scope.launch {
            val sampleRate = 22050
            var stepIndex = 0

            while (isActive && isPlaying) {
                val stepDurationMs = (60000 / tempoBpm) / 2
                val stepSamplesCount = (sampleRate * (stepDurationMs / 1000.0)).toInt()
                val stepBuffer = ShortArray(stepSamplesCount)

                // Check active steps across sequencer channels
                val lowActive = stepSequencerData[0].get(stepIndex % 8)
                val midActive = stepSequencerData[1].get(stepIndex % 8)
                val highActive = stepSequencerData[2].get(stepIndex % 8)

                var hasActiveHit = false
                val activeHitsList = mutableListOf<ShortArray>()

                if (lowActive) {
                    activeHitsList.add(generateDrumHit(sampleRate, frequency = 95.0 * pitchMultiplier, durationMs = 170, isNoise = false, decay = 8.0))
                    hasActiveHit = true
                }
                if (midActive) {
                    activeHitsList.add(generateDrumHit(sampleRate, frequency = 230.0 * pitchMultiplier, durationMs = 110, isNoise = false, decay = 12.0))
                    hasActiveHit = true
                }
                if (highActive) {
                    activeHitsList.add(generateDrumHit(sampleRate, frequency = 950.0 * pitchMultiplier, durationMs = 85, isNoise = true, decay = 22.0))
                    hasActiveHit = true
                }

                if (hasActiveHit) {
                    // Mix the synthesized waves
                    for (i in 0 until stepSamplesCount) {
                        var sampleVal = 0
                        activeHitsList.forEach { hit ->
                            if (i < hit.size) {
                                sampleVal += hit[i]
                            }
                        }
                        stepBuffer[i] = sampleVal.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }
                }

                audioTrack?.write(stepBuffer, 0, stepBuffer.size)
                stepIndex++
                delay(stepDurationMs.toLong())
            }
        }
    }

    fun stop() {
        isPlaying = false
        synthJob?.cancel()
        synthJob = null
        audioTrack?.pause()
        audioTrack?.flush()
    }

    fun setTempo(bpm: Int) {
        tempoBpm = bpm.coerceIn(75, 200)
    }

    fun setPitch(multiplier: Float) {
        pitchMultiplier = multiplier.coerceIn(0.5f, 2.0f)
    }

    fun setVolume(vol: Float) {
        currentVolume = vol.coerceIn(0f, 1f)
        audioTrack?.setVolume(currentVolume)
    }

    fun updatePatternStep(row: Int, step: Int, isActive: Boolean) {
        if (row in 0..3 && step in 0..7) {
            stepSequencerData[row].set(step, isActive)
        }
    }

    fun release() {
        stop()
        audioTrack?.release()
        audioTrack = null
    }

    private fun generateDrumHit(
        sampleRate: Int,
        frequency: Double,
        durationMs: Int,
        isNoise: Boolean,
        decay: Double
    ): ShortArray {
        val numSamples = (sampleRate * (durationMs / 1000.0)).toInt()
        val samples = ShortArray(numSamples)
        val random = java.util.Random()
        
        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            val envelope = exp(-decay * t)
            
            val wave = if (isNoise) {
                val noiseVal = random.nextDouble() * 2.0 - 1.0
                val sineVal = sin(2.0 * Math.PI * frequency * t)
                (0.65 * noiseVal + 0.35 * sineVal) * envelope
            } else {
                sin(2.0 * Math.PI * frequency * t) * envelope
            }
            
            // Adjust volume scaling safely
            samples[i] = (wave * Short.MAX_VALUE * 0.70 * currentVolume).toInt().toShort()
        }
        return samples
    }
}

