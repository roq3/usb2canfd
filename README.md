# USB2CANFD Android Library

[![Kotlin](https://img.shields.io/badge/Kotlin-1.9.10-blue.svg)](https://kotlinlang.org/)
[![Android](https://img.shields.io/badge/Android-API%2024+-green.svg)](https://developer.android.com/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)

Biblioteka Kotlin dla Androida do komunikacji z adapterami USB-CAN poprzez protokół SLCAN (Serial Line CAN). Umożliwia wysyłanie i odbieranie ramek CAN w aplikacjach Android z wykorzystaniem standardowych adapterów USB-CAN.

## 🎯 Przeznaczenie

Biblioteka została stworzona do:
- Komunikacji z urządzeniami CAN w aplikacjach Android
- Diagnostyki pojazdów (OBD-II, UDS)
- Monitorowania magistral CAN w czasie rzeczywistym
- Prototypowania systemów wbudowanych

## 🔧 Obsługiwane urządzenia

- **WeAct USB2CANFD V1** - Głównie wspierane urządzenie
- **CANable** - Kompatybilny z protokołem SLCAN
- **USBtin** - Starsze adaptery USB-CAN
- **LAWICEL CANUSB** - Klasyczne adaptery
- **Inne adaptery SLCAN** - Wszystkie urządzenia wspierające protokół SLCAN

## 📋 Wymagania

- **Android API**: 24+ (Android 7.0)
- **Kotlin**: 1.9.10+
- **Uprawnienia**: `android.permission.USB_PERMISSION`
- **USB Host**: Urządzenie musi wspierać USB Host mode

## 🚀 Instalacja

### Dodanie do projektu Gradle

```kotlin
dependencies {
    implementation("pl.roque:usb2canfd:1.0.0")
}
```

### Publikacja lokalna (development)

```bash
# W katalogu biblioteki
./gradlew publishToMavenLocal

# W aplikacji
dependencies {
    implementation("pl.roque:usb2canfd:1.0.0")
}
```

## 📖 Użycie podstawowe

### 1. Inicjalizacja

```kotlin
import pl.roque.usb2canfd.USB2CANFDManager
import android.hardware.usb.UsbManager
import android.content.Context

class MainActivity : AppCompatActivity() {
    private lateinit var canManager: USB2CANFDManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Pobierz USB Manager
        val usbManager = getSystemService(Context.USB_SERVICE) as UsbManager

        // Utwórz CAN Manager
        canManager = USB2CANFDManager(usbManager, this)
    }
}
```

### 2. Połączenie z urządzeniem

```kotlin
// Znajdź urządzenie USB-CAN
val device = usbManager.deviceList.values.find { device ->
    device.vendorId == 0x1D50 && device.productId == 0x606F // CANable
    // lub inne identyfikatory urządzeń
}

// Poproś o uprawnienia jeśli potrzebne
if (usbManager.hasPermission(device)) {
    if (canManager.open(device)) {
        Log.d("CAN", "Połączono z urządzeniem CAN")
    }
} else {
    // Poproś o uprawnienia
    val permissionIntent = PendingIntent.getBroadcast(this, 0, Intent(ACTION_USB_PERMISSION), 0)
    usbManager.requestPermission(device, permissionIntent)
}
```

### 3. Odczyt ramek CAN

```kotlin
// W osobnym wątku lub coroutine
lifecycleScope.launch(Dispatchers.IO) {
    while (canManager.isConnected()) {
        val frame = canManager.readCANFrame()
        frame?.let { canFrame ->
            withContext(Dispatchers.Main) {
                // Przetwórz ramkę na głównym wątku
                processCANFrame(canFrame)
            }
        }
    }
}

private fun processCANFrame(frame: CANFrame) {
    val id = "0x${frame.id.toString(16).uppercase()}"
    val data = frame.getDataHex()
    Log.d("CAN", "Otrzymano: ID=$id, Data=$data")
}
```

### 4. Wysyłanie ramek CAN

```kotlin
// Przykład: Zapytanie OBD-II o prędkość silnika
val obdRequest = CANFrame(
    id = 0x7DF,  // Standardowy ID zapytania OBD
    data = byteArrayOf(0x02, 0x01, 0x0C, 0x00, 0x00, 0x00, 0x00, 0x00),
    dataLength = 8,
    timestamp = System.currentTimeMillis()
)

canManager.sendCANFrame(obdRequest)
```

## 🔧 Konfiguracja

### Ustawienie prędkości CAN

```kotlin
import pl.roque.usb2canfd.SLCANProtocol.CANBitrate

// Dostępne prędkości
canManager.setCANBitrate(CANBitrate.CAN_500K)  // 500 kbps (domyślne)
canManager.setCANBitrate(CANBitrate.CAN_250K)  // 250 kbps
canManager.setCANBitrate(CANBitrate.CAN_125K)  // 125 kbps
```

### Debugowanie

```kotlin
// Włącz logowanie
canManager.setDebugCallback { message ->
    Log.d("USB2CANFD", message)
}

// Lub własne logowanie
canManager.setDebugCallback { message ->
    // Zapisz do pliku, wyślij do serwera, etc.
    customLogger.log(message)
}
```

## 📊 Statystyki i monitorowanie

```kotlin
val stats = canManager.getStatistics()

Log.d("CAN", """
    Statystyki CAN:
    - Odebrane ramki: ${stats.parsedFrames}
    - Błędy parsowania: ${stats.parseErrors}
    - Prędkość danych: ${stats.getDataRate()} B/s
    - Czas działania: ${stats.getUptime()}s
""".trimIndent())

// Szczegółowy raport
Log.d("CAN", stats.toFormattedString())
```

## 🔄 Parsowanie SLCAN

Biblioteka zawiera kompletny parser protokołu SLCAN:

```kotlin
import pl.roque.usb2canfd.SLCANProtocol

// Parsowanie linii SLCAN
val slcanLine = "t1208AABBCCDD11223344\r"
val frame = SLCANProtocol.parseFrame(slcanLine)

frame?.let {
    Log.d("SLCAN", "ID: 0x${it.id.toString(16)}, Data: ${it.getDataHex()}")
}

// Tworzenie komendy SLCAN
val frame = CANFrame(
    id = 0x120,
    data = byteArrayOf(0xAA, 0xBB, 0xCC, 0xDD, 0x11, 0x22, 0x33, 0x44),
    dataLength = 8,
    timestamp = System.currentTimeMillis()
)

val slcanCommand = SLCANProtocol.encodeFrame(frame)
// Wynik: "t1208AABBCCDD11223344\r"
```

## 📋 Format protokołu SLCAN

### Ramki danych

| Typ ramki | Format | Przykład | Opis |
|-----------|--------|----------|------|
| Standard (11-bit) | `tiiildd..dd\r` | `t1208AABBCCDD11223344\r` | Standardowa ramka CAN |
| Extended (29-bit) | `Tiiiiiiiildd..dd\r` | `T123456781AABBCCDD\r` | Rozszerzona ramka CAN |
| RTR Standard | `riiil\r` | `r1208\r` | Remote Request |
| RTR Extended | `Riiiiiiiil\r` | `R123456781\r` | Remote Request Extended |

**Legenda:**
- `t/T`: Typ ramki (t=standard, T=extended)
- `iii/iiiiiiii`: CAN ID (3/8 cyfr hex)
- `l`: Długość danych (0-8)
- `dd..dd`: Bajty danych (2 cyfry hex każdy)
- `\r`: Terminator (CR = 0x0D)

### Komendy kontrolne

| Komenda | Opis | Odpowiedź |
|---------|------|-----------|
| `C\r` | Zamknij kanał CAN | `\r` |
| `O\r` | Otwórz kanał CAN | `\r` |
| `L\r` | Tryb nasłuchiwania | `\r` |
| `S0-S8\r` | Ustaw bitrate | `\r` |
| `V\r` | Wersja firmware | `VHHSS\r` |
| `N\r` | Numer seryjny | `NXXXXXXXX\r` |
| `F\r` | Status błędów | `FXX\r` |

**Prędkości CAN (komenda Sx):**
- `S0`: 10 kbps
- `S1`: 20 kbps
- `S2`: 50 kbps
- `S3`: 100 kbps
- `S4`: 125 kbps
- `S5`: 250 kbps
- `S6`: 500 kbps (domyślne)
- `S7`: 800 kbps
- `S8`: 1 Mbps

## 🏗️ Architektura

```
usb2canfd/
├── CANFrame.kt              # Model ramki CAN
├── CANBusStatistics.kt      # Statystyki transmisji
├── SLCANProtocol.kt         # Parser/enkoder SLCAN
├── USB2CANFDManager.kt      # Główny manager USB-CAN
└── USB2CANFDManager.kt      # Implementacja managera
```

### Główne klasy

#### CANFrame
Reprezentuje pojedynczą ramkę CAN:

```kotlin
data class CANFrame(
    val id: Int,                    // CAN ID (11/29-bit)
    val data: ByteArray,           // Dane (do 8 bajtów)
    val dataLength: Int,           // Rzeczywista długość danych
    val timestamp: Long,           // Timestamp odczytu
    val isExtended: Boolean = false // Czy rozszerzony ID
)
```

#### USB2CANFDManager
Główna klasa do zarządzania połączeniem:

```kotlin
class USB2CANFDManager(
    usbManager: UsbManager,
    context: Context
) {
    fun open(device: UsbDevice): Boolean
    fun close()
    fun isConnected(): Boolean
    fun readCANFrame(): CANFrame?
    fun sendCANFrame(frame: CANFrame): Boolean
    fun setCANBitrate(bitrate: CANBitrate)
    fun getStatistics(): CANBusStatistics
    fun setDebugCallback(callback: (String) -> Unit)
}
```

## 🧪 Testowanie

Projekt zawiera kompleksowe testy jednostkowe:

```bash
./gradlew test                    # Uruchom wszystkie testy
./gradlew testDebugUnitTest      # Testy debug
./gradlew testReleaseUnitTest    # Testy release
```

Testy obejmują:
- Parsowanie ramek SLCAN
- Enkodowanie ramek CAN
- Obsługę różnych formatów ramek
- Statystyki transmisji

## 🔍 Rozwiązywanie problemów

### Brak połączenia z urządzeniem
1. Sprawdź uprawnienia USB w AndroidManifest.xml
2. Upewnij się, że urządzenie jest wykrywane przez UsbManager
3. Sprawdź VID/PID urządzenia

### Błędy parsowania ramek
1. Sprawdź format linii SLCAN (musi kończyć się `\r`)
2. Upewnij się, że długość danych odpowiada formatowi
3. Włącz debugowanie dla szczegółowych logów

### Problemy z prędkością
1. Sprawdź kompatybilność bitrate z urządzeniem
2. Upewnij się, że wszystkie urządzenia w sieci używają tej samej prędkości
3. Sprawdź terminację magistrali CAN (120Ω)

## 🤝 Przyczynianie się

1. Forkuj projekt
2. Utwórz branch dla swojej funkcji (`git checkout -b feature/AmazingFeature`)
3. Commituj zmiany (`git commit -m 'Add some AmazingFeature'`)
4. Pushuj do brancha (`git push origin feature/AmazingFeature`)
5. Otwórz Pull Request

## 📝 Licencja

Ten projekt jest dostępny na licencji MIT - zobacz plik [LICENSE](LICENSE) dla szczegółów.

## 👤 Autor

**Damian Podoba**
- GitHub: [@roq3](https://github.com/roq3)
- Projekt związany z diagnostyką motocykli KTM

## 🙏 Podziękowania

- Społeczność Android Developers
- Projekty open-source związane z CAN bus
- Testerzy i współtwórcy

---

*Biblioteka została stworzona jako część większego projektu diagnostyki motocykli KTM z wykorzystaniem magistrali CAN.*
