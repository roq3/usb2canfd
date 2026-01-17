package pl.roque.usb2canfd

/**
 * Parser protokołu SLCAN (Serial Line CAN)
 * 
 * Protokół SLCAN to standardowy protokół komunikacji tekstowej z adapterami CAN.
 * Używany przez:
 * - WeAct USB2CANFD
 * - CANable
 * - USBtin
 * - LAWICEL CANUSB
 * - SavvyCAN
 * 
 * Format ramki SLCAN:
 * - Standard (11-bit ID): tiiildd...dd\r
 * - Extended (29-bit ID): Tiiiiiiiildd...dd\r
 * - RTR Standard: riiil\r
 * - RTR Extended: Riiiiiiiil\r
 * 
 * Gdzie:
 * - t/T: typ ramki (t=standard, T=extended)
 * - i: CAN ID w hex (3 znaki dla standard, 8 dla extended)
 * - l: długość danych (0-8)
 * - d: bajty danych w hex
 * - \r: terminator (CR = 0x0D)
 * 
 * Komendy SLCAN:
 * - C: Close CAN channel
 * - O: Open CAN channel
 * - L: Open in listen-only mode
 * - S0-S8: Set CAN bitrate (S6=500kbps)
 * - V: Get version
 * - N: Get serial number
 * - F: Get status flags
 * - Z0/Z1: Enable/disable timestamp
 */
object SLCANProtocol {
    
    /** Terminator linii SLCAN */
    const val TERMINATOR: Char = '\r'
    const val TERMINATOR_BYTE: Byte = 0x0D
    
    /** Komendy SLCAN */
    const val CMD_CLOSE = "C"
    const val CMD_OPEN = "O"
    const val CMD_LISTEN = "L"
    const val CMD_VERSION = "V"
    const val CMD_SERIAL = "N"
    const val CMD_STATUS = "F"
    const val CMD_TIMESTAMP_ON = "Z1"
    const val CMD_TIMESTAMP_OFF = "Z0"
    
    /** Odpowiedzi SLCAN */
    const val RESPONSE_OK: Byte = 0x0D      // \r = sukces
    const val RESPONSE_ERROR: Byte = 0x07   // BEL = błąd
    
    /** Prędkości CAN */
    enum class CANBitrate(val command: String, val kbps: Int) {
        CAN_10K("S0", 10),
        CAN_20K("S1", 20),
        CAN_50K("S2", 50),
        CAN_100K("S3", 100),
        CAN_125K("S4", 125),
        CAN_250K("S5", 250),
        CAN_500K("S6", 500),
        CAN_800K("S7", 800),
        CAN_1M("S8", 1000);
        
        companion object {
            fun fromKbps(kbps: Int): CANBitrate? = entries.find { it.kbps == kbps }
        }
    }
    
    /**
     * Parsuje linię SLCAN do ramki CAN
     * 
     * @param line Kompletna linia SLCAN (może zawierać \r na końcu)
     * @return CANFrame lub null jeśli nie można sparsować
     */
    fun parseFrame(line: String): CANFrame? {
        try {
            val data = line.trim()
            if (data.isEmpty()) return null
            
            val frameType = data[0]
            
            return when (frameType) {
                't' -> parseStandardFrame(data)
                'T' -> parseExtendedFrame(data)
                'r' -> parseRTRFrame(data, extended = false)
                'R' -> parseRTRFrame(data, extended = true)
                else -> null
            }
            
        } catch (e: Exception) {
            return null
        }
    }
    
    /**
     * Parsuje standardową ramkę CAN (11-bit ID)
     * Format: tiiildd...dd
     */
    private fun parseStandardFrame(data: String): CANFrame? {
        // Minimalna długość: t + 3 (ID) + 1 (len) = 5
        if (data.length < 5) return null
        
        val canIdHex = data.substring(1, 4)
        val canId = canIdHex.toIntOrNull(16) ?: return null
        
        val dataLength = data[4].toString().toIntOrNull() ?: return null
        if (dataLength > 8) return null
        
        val frameData = ByteArray(8)
        val dataStartIndex = 5
        
        for (i in 0 until dataLength) {
            val byteIndex = dataStartIndex + (i * 2)
            if (byteIndex + 2 > data.length) break
            
            val byteHex = data.substring(byteIndex, byteIndex + 2)
            frameData[i] = (byteHex.toIntOrNull(16) ?: 0).toByte()
        }
        
        return CANFrame(
            id = canId,
            data = frameData,
            dataLength = dataLength,
            timestamp = System.currentTimeMillis(),
            isExtended = false
        )
    }
    
    /**
     * Parsuje rozszerzoną ramkę CAN (29-bit ID)
     * Format: Tiiiiiiiildd...dd
     */
    private fun parseExtendedFrame(data: String): CANFrame? {
        // Minimalna długość: T + 8 (ID) + 1 (len) = 10
        if (data.length < 10) return null
        
        val canIdHex = data.substring(1, 9)
        val canId = canIdHex.toIntOrNull(16) ?: return null
        
        val dataLength = data[9].toString().toIntOrNull() ?: return null
        if (dataLength > 8) return null
        
        val frameData = ByteArray(8)
        val dataStartIndex = 10
        
        for (i in 0 until dataLength) {
            val byteIndex = dataStartIndex + (i * 2)
            if (byteIndex + 2 > data.length) break
            
            val byteHex = data.substring(byteIndex, byteIndex + 2)
            frameData[i] = (byteHex.toIntOrNull(16) ?: 0).toByte()
        }
        
        return CANFrame(
            id = canId,
            data = frameData,
            dataLength = dataLength,
            timestamp = System.currentTimeMillis(),
            isExtended = true
        )
    }
    
    /**
     * Parsuje ramkę RTR (Remote Transmission Request)
     * Format standard: riiil
     * Format extended: Riiiiiiiil
     */
    private fun parseRTRFrame(data: String, extended: Boolean): CANFrame? {
        val idLength = if (extended) 8 else 3
        val minLength = 1 + idLength + 1
        
        if (data.length < minLength) return null
        
        val canIdHex = data.substring(1, 1 + idLength)
        val canId = canIdHex.toIntOrNull(16) ?: return null
        
        val dataLength = data[1 + idLength].toString().toIntOrNull() ?: return null
        
        return CANFrame(
            id = canId,
            data = ByteArray(8),
            dataLength = dataLength,
            timestamp = System.currentTimeMillis(),
            isExtended = extended
        )
    }
    
    /**
     * Tworzy komendę SLCAN z ramki CAN
     * 
     * @param frame Ramka CAN do wysłania
     * @return Komenda SLCAN z terminatorem
     */
    fun encodeFrame(frame: CANFrame): String {
        return buildString {
            if (frame.isExtended) {
                append('T')
                append(frame.id.toString(16).uppercase().padStart(8, '0'))
            } else {
                append('t')
                append(frame.id.toString(16).uppercase().padStart(3, '0'))
            }
            
            append(frame.dataLength)
            
            for (i in 0 until frame.dataLength) {
                append("%02X".format(frame.data[i]))
            }
            
            append(TERMINATOR)
        }
    }
    
    /**
     * Tworzy komendę ustawienia prędkości CAN
     */
    fun setBitrateCommand(bitrate: CANBitrate): String = "${bitrate.command}$TERMINATOR"
    
    /**
     * Tworzy komendę zamknięcia kanału CAN
     */
    fun closeCommand(): String = "$CMD_CLOSE$TERMINATOR"
    
    /**
     * Tworzy komendę otwarcia kanału CAN
     */
    fun openCommand(): String = "$CMD_OPEN$TERMINATOR"
    
    /**
     * Tworzy komendę otwarcia w trybie nasłuchiwania
     */
    fun listenCommand(): String = "$CMD_LISTEN$TERMINATOR"
    
    /**
     * Tworzy komendę pobrania wersji firmware
     */
    fun versionCommand(): String = "$CMD_VERSION$TERMINATOR"
    
    /**
     * Tworzy komendę pobrania numeru seryjnego
     */
    fun serialCommand(): String = "$CMD_SERIAL$TERMINATOR"
    
    /**
     * Tworzy komendę pobrania statusu błędów
     */
    fun statusCommand(): String = "$CMD_STATUS$TERMINATOR"
    
    /**
     * Sprawdza czy bajt to odpowiedź sukcesu
     */
    fun isOkResponse(byte: Byte): Boolean = byte == RESPONSE_OK
    
    /**
     * Sprawdza czy bajt to odpowiedź błędu
     */
    fun isErrorResponse(byte: Byte): Boolean = byte == RESPONSE_ERROR
    
    /**
     * Parsuje odpowiedź na komendę V (wersja)
     * Format: VHHSSmmii gdzie HH=hw ver, SS=sw major, mm=sw minor
     * 
     * @return Sformatowana wersja lub null
     */
    fun parseVersion(response: String): String? {
        val ver = response.trim()
        if (!ver.startsWith("V") || ver.length < 5) return null
        
        return try {
            val hw = "${ver[1]}.${ver[2]}"
            val sw = "${ver[3]}.${ver[4]}"
            val patch = if (ver.length > 5) ".${ver.substring(5)}" else ""
            "HW:$hw SW:$sw$patch"
        } catch (e: Exception) {
            ver.ifEmpty { null }
        }
    }
    
    /**
     * Sprawdza czy linia to prawdopodobnie ramka CAN (nie odpowiedź na komendę)
     */
    fun isFrameLine(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return false
        
        return when (trimmed[0]) {
            't', 'T', 'r', 'R' -> true
            else -> false
        }
    }
    
    /**
     * Sprawdza czy linia to odpowiedź na komendę SLCAN
     */
    fun isCommandResponse(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return false
        
        return when (trimmed[0]) {
            'V', 'N', 'F', 'E', 'z', 'Z' -> true
            else -> false
        }
    }
}
