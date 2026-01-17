package pl.roque.usb2canfd

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Manager komunikacji z modułami USB-CAN wykorzystującymi protokół SLCAN
 * 
 * Obsługiwane urządzenia:
 * - WeAct USB2CANFD V1
 * - CANable
 * - USBtin
 * - LAWICEL CANUSB
 * - Inne adaptery z protokołem SLCAN
 * 
 * Funkcjonalności:
 * - Połączenie USB CDC/ACM
 * - Inicjalizacja modułu CAN (sekwencja SLCAN)
 * - Odczyt ramek CAN
 * - Wysyłanie ramek CAN
 * - Statystyki magistrali
 * 
 * @param usbManager Android UsbManager
 * @param context Android Context (do pobierania preferencji)
 */
class USB2CANFDManager(
    private val usbManager: UsbManager,
    private val context: Context? = null
) {
    companion object {
        private const val TAG = "USB2CANFDManager"
        
        // Parametry komunikacji CDC
        private const val BAUD_RATE = 115200
        private const val DATA_BITS = 8
        
        // Rozmiary buforów
        private const val READ_BUFFER_SIZE = 64
    }
    
    // Połączenie USB
    private var connection: UsbDeviceConnection? = null
    private var usbInterface: UsbInterface? = null
    private var controlInterfaceId: Int? = null
    private var readEndpoint: UsbEndpoint? = null
    private var writeEndpoint: UsbEndpoint? = null
    
    // Statystyki
    private var statistics = CANBusStatistics()
    
    // Bufor akumulacyjny dla SLCAN
    private val buildLine = StringBuilder()
    
    // Callback dla logów
    private var debugCallback: ((String) -> Unit)? = null
    private var verboseLogging: Boolean = false
    
    // Prędkość CAN (domyślnie 500kbps)
    private var canBitrate: SLCANProtocol.CANBitrate = SLCANProtocol.CANBitrate.CAN_500K
    
    /**
     * Ustawia callback dla logów diagnostycznych
     */
    fun setDebugCallback(callback: (String) -> Unit) {
        debugCallback = callback
    }
    
    /**
     * Włącza/wyłącza szczegółowe logowanie
     */
    fun setVerboseLogging(enabled: Boolean) {
        verboseLogging = enabled
    }
    
    /**
     * Ustawia prędkość magistrali CAN
     * Musi być wywołane PRZED open()
     */
    fun setCANBitrate(bitrate: SLCANProtocol.CANBitrate) {
        canBitrate = bitrate
    }
    
    /**
     * Ustawia prędkość magistrali CAN w kbps
     * Musi być wywołane PRZED open()
     */
    fun setCANBitrateKbps(kbps: Int): Boolean {
        val bitrate = SLCANProtocol.CANBitrate.fromKbps(kbps)
        return if (bitrate != null) {
            canBitrate = bitrate
            true
        } else {
            false
        }
    }
    
    /**
     * Pobiera aktualne statystyki
     */
    fun getStatistics(): CANBusStatistics = statistics
    
    /**
     * Resetuje statystyki
     */
    fun resetStatistics() {
        statistics = CANBusStatistics()
        buildLine.clear()
    }
    
    // ========== Logging ==========
    
    private fun logInfo(message: String) {
        Log.i(TAG, message)
        debugCallback?.invoke(message)
    }
    
    private fun logDebug(message: String) {
        Log.d(TAG, message)
        if (verboseLogging) {
            debugCallback?.invoke(message)
        }
    }
    
    private fun logError(message: String) {
        Log.e(TAG, message)
        debugCallback?.invoke("❌ $message")
    }
    
    // ========== Connection Management ==========
    
    /**
     * Otwiera połączenie z urządzeniem USB i inicjalizuje moduł CAN
     * 
     * @param device Urządzenie USB do połączenia
     * @return true jeśli połączenie i inicjalizacja udane
     */
    fun open(device: UsbDevice): Boolean {
        try {
            Log.d(TAG, "Opening device: ${device.deviceName}")
            Log.d(TAG, "VendorID: ${device.vendorId}, ProductID: ${device.productId}")
            Log.d(TAG, "Manufacturer: ${device.manufacturerName}, Product: ${device.productName}")
            
            if (device.interfaceCount == 0) {
                logError("Device has no interfaces")
                return false
            }
            
            // Otwórz połączenie
            val conn = usbManager.openDevice(device)
            if (conn == null) {
                logError("Cannot open device - no permission or hardware error")
                return false
            }
            logDebug("✓ Connection opened")
            
            // Znajdź interfejsy CDC
            val interfaces = findCDCInterfaces(device)
            if (interfaces.dataInterface == null || interfaces.readEndpoint == null) {
                logError("Cannot find CDC data interface")
                conn.close()
                return false
            }
            
            // Zajmij interfejs danych
            if (!conn.claimInterface(interfaces.dataInterface, true)) {
                logError("Cannot claim data interface")
                conn.close()
                return false
            }
            logDebug("✓ Data interface claimed")
            
            // Poczekaj na stabilizację
            Thread.sleep(300)
            
            // Opcjonalnie zajmij interfejs kontrolny
            interfaces.controlInterface?.let { ctrl ->
                if (conn.claimInterface(ctrl, true)) {
                    logDebug("✓ Control interface claimed")
                    controlInterfaceId = ctrl.id
                } else {
                    controlInterfaceId = ctrl.id
                }
            }
            
            // Zapisz połączenie
            connection = conn
            usbInterface = interfaces.dataInterface
            readEndpoint = interfaces.readEndpoint
            writeEndpoint = interfaces.writeEndpoint
            
            // Konfiguruj CDC ACM
            configureCDC()
            
            // Inicjalizuj moduł CAN
            if (!initializeCANModule()) {
                logError("CAN module initialization failed")
                close()
                return false
            }
            
            logInfo("✅ Connected to USB2CANFD at ${canBitrate.kbps}kbps")
            return true
            
        } catch (e: Exception) {
            Log.e(TAG, "Error opening device", e)
            close()
            return false
        }
    }
    
    /**
     * Dane interfejsów CDC
     */
    private data class CDCInterfaces(
        val dataInterface: UsbInterface?,
        val controlInterface: UsbInterface?,
        val readEndpoint: UsbEndpoint?,
        val writeEndpoint: UsbEndpoint?
    )
    
    /**
     * Szuka interfejsów CDC w urządzeniu USB
     */
    private fun findCDCInterfaces(device: UsbDevice): CDCInterfaces {
        var dataInterface: UsbInterface? = null
        var controlInterface: UsbInterface? = null
        var readEndpoint: UsbEndpoint? = null
        var writeEndpoint: UsbEndpoint? = null
        
        for (idx in 0 until device.interfaceCount) {
            val iface = device.getInterface(idx)
            logDebug("Interface#$idx class=${iface.interfaceClass}, subclass=${iface.interfaceSubclass}")
            
            if (iface.interfaceClass == UsbConstants.USB_CLASS_COMM) {
                controlInterface = iface
            }
            
            // Szukamy BULK IN i BULK OUT
            var localIn: UsbEndpoint? = null
            var localOut: UsbEndpoint? = null
            
            for (i in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(i)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN) localIn = ep
                    else localOut = ep
                }
            }
            
            if (localIn != null && localOut != null) {
                dataInterface = iface
                readEndpoint = localIn
                writeEndpoint = localOut
                break
            }
        }
        
        // Fallback do pierwszego interfejsu
        if (dataInterface == null) {
            val fallback = device.getInterface(0)
            logDebug("⚠️ Using fallback interface#0")
            
            for (i in 0 until fallback.endpointCount) {
                val ep = fallback.getEndpoint(i)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN) readEndpoint = ep
                    else writeEndpoint = ep
                }
            }
            
            if (readEndpoint != null) {
                dataInterface = fallback
            }
        }
        
        return CDCInterfaces(dataInterface, controlInterface, readEndpoint, writeEndpoint)
    }
    
    /**
     * Konfiguruje CDC ACM (bez DTR/RTS - ESP32/STM32 mogą resetować)
     */
    private fun configureCDC() {
        val conn = connection ?: return
        val ctrlId = controlInterfaceId ?: return
        
        try {
            // Ustaw line coding (115200 8N1)
            val lineCoding = ByteArray(7)
            lineCoding[0] = (BAUD_RATE and 0xFF).toByte()
            lineCoding[1] = ((BAUD_RATE shr 8) and 0xFF).toByte()
            lineCoding[2] = ((BAUD_RATE shr 16) and 0xFF).toByte()
            lineCoding[3] = ((BAUD_RATE shr 24) and 0xFF).toByte()
            lineCoding[4] = 0  // 1 stop bit
            lineCoding[5] = 0  // no parity
            lineCoding[6] = DATA_BITS.toByte()
            
            conn.controlTransfer(0x21, 0x20, 0, ctrlId, lineCoding, lineCoding.size, 1000)
            
            // DTR=0, RTS=0 (bez resetu ESP32/STM32)
            conn.controlTransfer(0x21, 0x22, 0x00, ctrlId, null, 0, 1000)
            
            logDebug("✓ CDC configured (115200 8N1)")
            Thread.sleep(100)
        } catch (e: Exception) {
            logDebug("⚠️ CDC config: ${e.message}")
        }
    }
    
    /**
     * Inicjalizuje moduł CAN przez SLCAN
     * Sekwencja: C (close) -> S6 (bitrate) -> O (open)
     */
    private fun initializeCANModule(): Boolean {
        if (connection == null) {
            logError("No USB connection")
            return false
        }
        
        logInfo("🔧 Initializing SLCAN...")
        
        // Wyczyść bufor
        clearBuffer()
        Thread.sleep(100)
        
        // Opcjonalnie sprawdź firmware
        val firmware = getFirmwareVersion()
        if (firmware != null) {
            logInfo("📦 Firmware: $firmware")
        }
        Thread.sleep(100)
        
        // 1. Zamknij kanał (może być już otwarty)
        logInfo("📤 [1/3] Close CAN channel...")
        sendSLCANCommand(SLCANProtocol.closeCommand(), expectResponse = true, timeout = 500)
        Thread.sleep(100)
        
        if (connection == null) {
            logError("USB disconnected after Close")
            return false
        }
        
        // 2. Ustaw prędkość
        logInfo("📤 [2/3] Set bitrate ${canBitrate.kbps}kbps...")
        if (!sendSLCANCommand(SLCANProtocol.setBitrateCommand(canBitrate), expectResponse = true, timeout = 500)) {
            logError("Cannot set CAN bitrate")
        }
        Thread.sleep(100)
        
        if (connection == null) {
            logError("USB disconnected after Set Bitrate")
            return false
        }
        
        // 3. Otwórz kanał
        logInfo("📤 [3/3] Open CAN channel...")
        if (!sendSLCANCommand(SLCANProtocol.openCommand(), expectResponse = true, timeout = 500)) {
            logError("Cannot open CAN channel")
            return false
        }
        
        if (connection == null) {
            logError("USB disconnected after Open")
            return false
        }
        
        logInfo("✅ SLCAN initialized successfully")
        logInfo("📡 Listening on CAN ${canBitrate.kbps}kbps...")
        return true
    }
    
    /**
     * Wysyła komendę SLCAN i opcjonalnie czeka na odpowiedź
     */
    private fun sendSLCANCommand(command: String, expectResponse: Boolean = true, timeout: Int = 1000): Boolean {
        val conn = connection ?: return false
        val outEp = writeEndpoint
        
        val cmdDisplay = command.replace("\r", "\\r")
        logDebug("📤 SLCAN: $cmdDisplay")
        
        if (outEp == null) {
            logError("No OUT endpoint")
            return false
        }
        
        val bytes = command.toByteArray(Charsets.US_ASCII)
        val result = conn.bulkTransfer(outEp, bytes, bytes.size, 1000)
        
        if (result < 0) {
            logError("BULK OUT error: $result")
            return false
        }
        logDebug("✅ Sent $result bytes")
        
        if (!expectResponse) return true
        
        // Czekaj na odpowiedź
        val responseBuffer = ByteArray(64)
        val startTime = System.currentTimeMillis()
        
        while (System.currentTimeMillis() - startTime < timeout) {
            val inEp = readEndpoint ?: return false
            val bytesRead = conn.bulkTransfer(inEp, responseBuffer, responseBuffer.size, 100)
            
            if (bytesRead > 0) {
                for (i in 0 until bytesRead) {
                    val b = responseBuffer[i]
                    when {
                        SLCANProtocol.isOkResponse(b) -> {
                            logDebug("✅ OK (\\r)")
                            return true
                        }
                        SLCANProtocol.isErrorResponse(b) -> {
                            logError("BEL - command rejected")
                            return false
                        }
                    }
                }
            }
            Thread.sleep(10)
        }
        
        logDebug("⚠️ Timeout - no response")
        return false
    }
    
    /**
     * Pobiera wersję firmware
     */
    private fun getFirmwareVersion(): String? {
        val conn = connection ?: return null
        val outEp = writeEndpoint ?: return null
        val inEp = readEndpoint ?: return null
        
        val bytes = SLCANProtocol.versionCommand().toByteArray(Charsets.US_ASCII)
        val result = conn.bulkTransfer(outEp, bytes, bytes.size, 1000)
        if (result < 0) return null
        
        val responseBuffer = ByteArray(64)
        val startTime = System.currentTimeMillis()
        val response = StringBuilder()
        
        while (System.currentTimeMillis() - startTime < 500) {
            val bytesRead = conn.bulkTransfer(inEp, responseBuffer, responseBuffer.size, 100)
            if (bytesRead > 0) {
                for (i in 0 until bytesRead) {
                    val c = responseBuffer[i].toInt() and 0xFF
                    if (c == 0x0D) {
                        return SLCANProtocol.parseVersion(response.toString())
                    } else if (c in 0x20..0x7E) {
                        response.append(c.toChar())
                    }
                }
            }
            Thread.sleep(10)
        }
        
        return response.toString().ifEmpty { null }
    }
    
    /**
     * Czyści bufor wejściowy
     */
    private fun clearBuffer() {
        val conn = connection ?: return
        val inEp = readEndpoint ?: return
        
        val clearBuffer = ByteArray(64)
        var cleared = 0
        repeat(3) {
            val n = conn.bulkTransfer(inEp, clearBuffer, clearBuffer.size, 50)
            if (n > 0) cleared += n
        }
        if (cleared > 0) {
            logDebug("📥 Cleared $cleared bytes")
        }
    }
    
    // ========== CAN Frame Operations ==========
    
    /**
     * Odczytuje ramkę CAN z urządzenia (synchronicznie)
     * 
     * Używa buforowania - może być koniecznych wiele wywołań
     * zanim zostanie zwrócona kompletna ramka.
     * 
     * @return CANFrame lub null jeśli brak danych
     */
    fun readCANFrame(): CANFrame? {
        val buffer = ByteArray(READ_BUFFER_SIZE)
        val conn = connection ?: return null
        val inEp = readEndpoint ?: return null
        
        try {
            val bytesRead = conn.bulkTransfer(inEp, buffer, buffer.size, 100)
            
            if (bytesRead > 0) {
                // Aktualizuj statystyki
                statistics = statistics.copy(
                    totalBytesRead = statistics.totalBytesRead + bytesRead,
                    lastRawBytes = buffer.copyOf(bytesRead.coerceAtMost(64))
                )
                
                // Przetwórz bajty
                for (i in 0 until bytesRead) {
                    val c = buffer[i].toInt() and 0xFF
                    buildLine.append(c.toChar())
                    
                    // Kompletna linia (terminator \r)
                    if (c == 0x0D) {
                        val completeLine = buildLine.toString()
                        buildLine.clear()
                        
                        val trimmedLine = completeLine.trim()
                        
                        // Pomiń puste linie i odpowiedzi na komendy
                        if (trimmedLine.isEmpty() || 
                            trimmedLine.length == 1 ||
                            !SLCANProtocol.isFrameLine(trimmedLine)) {
                            continue
                        }
                        
                        // Loguj raw data
                        val hexBytes = completeLine.toByteArray().take(20).joinToString(" ") { "%02X".format(it) }
                        logDebug("📥 Raw: $hexBytes")
                        
                        // Parsuj ramkę
                        val frame = SLCANProtocol.parseFrame(completeLine)
                        if (frame != null) {
                            statistics = statistics.copy(
                                parsedFrames = statistics.parsedFrames + 1
                            )
                            logDebug("✅ CAN: ID=0x${frame.id.toString(16).uppercase()} len=${frame.dataLength}")
                            return frame
                        } else {
                            statistics = statistics.copy(
                                parseErrors = statistics.parseErrors + 1
                            )
                            logInfo("⚠️ Unrecognized: '$trimmedLine'")
                        }
                    }
                }
            } else if (bytesRead == 0) {
                statistics = statistics.copy(
                    emptyReads = statistics.emptyReads + 1
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "USB read error", e)
            statistics = statistics.copy(
                parseErrors = statistics.parseErrors + 1
            )
        }
        
        return null
    }
    
    /**
     * Odczytuje ramkę CAN asynchronicznie
     */
    suspend fun readCANFrameAsync(): CANFrame? = withContext(Dispatchers.IO) {
        readCANFrame()
    }
    
    /**
     * Wysyła ramkę CAN na magistralę
     * 
     * @param frame Ramka do wysłania
     * @return true jeśli wysłanie udane
     */
    fun sendCANFrame(frame: CANFrame): Boolean {
        val conn = connection ?: return false
        val outEp = writeEndpoint ?: return false
        
        val command = SLCANProtocol.encodeFrame(frame)
        val bytes = command.toByteArray(Charsets.US_ASCII)
        
        logDebug("📤 TX: 0x${frame.id.toString(16).uppercase()} [${frame.dataLength}] ${frame.getDataHex()}")
        
        val result = conn.bulkTransfer(outEp, bytes, bytes.size, 1000)
        return result >= 0
    }
    
    /**
     * Wysyła ramkę CAN asynchronicznie
     */
    suspend fun sendCANFrameAsync(frame: CANFrame): Boolean = withContext(Dispatchers.IO) {
        sendCANFrame(frame)
    }
    
    // ========== Connection State ==========
    
    /**
     * Zamyka połączenie
     */
    fun close() {
        try {
            // Zamknij kanał CAN
            try {
                sendSLCANCommand(SLCANProtocol.closeCommand(), expectResponse = false)
                Thread.sleep(50)
            } catch (e: Exception) {
                Log.w(TAG, "Close command error", e)
            }
            
            usbInterface?.let { iface ->
                connection?.releaseInterface(iface)
            }
            
            connection?.close()
            
            connection = null
            usbInterface = null
            readEndpoint = null
            writeEndpoint = null
            controlInterfaceId = null
            
            Log.i(TAG, "Connection closed")
        } catch (e: Exception) {
            Log.e(TAG, "Error closing connection", e)
        }
    }
    
    /**
     * Sprawdza czy połączenie jest aktywne
     */
    fun isConnected(): Boolean = connection != null
    
    /**
     * Zwraca aktualną prędkość CAN
     */
    fun getCurrentBitrate(): SLCANProtocol.CANBitrate = canBitrate
}
