package pl.roque.usb2canfd

/**
 * Statystyki magistrali CAN do diagnostyki
 * 
 * @property totalBytesRead Wszystkie bajty odczytane z USB
 * @property emptyReads Liczba pustych odczytów (timeout)
 * @property parsedFrames Pomyślnie sparsowane ramki CAN
 * @property parseErrors Błędy parsowania
 * @property lastRawBytes Ostatnie 64 bajty raw
 * @property sessionStartTime Czas rozpoczęcia sesji
 * @property busOffErrors Błędy Bus-Off
 * @property acknowledgeErrors Błędy ACK (brak odbiorcy)
 * @property formErrors Błędy formatu ramki
 * @property crcErrors Błędy CRC
 */
data class CANBusStatistics(
    val totalBytesRead: Long = 0,
    val emptyReads: Long = 0,
    val parsedFrames: Long = 0,
    val parseErrors: Long = 0,
    val lastRawBytes: ByteArray = ByteArray(0),
    val sessionStartTime: Long = System.currentTimeMillis(),
    
    // Błędy magistrali CAN (z komendy F)
    val busOffErrors: Int = 0,
    val acknowledgeErrors: Int = 0,
    val formErrors: Int = 0,
    val crcErrors: Int = 0
) {
    /**
     * Oblicza czas trwania sesji w sekundach
     */
    fun getSessionDurationSeconds(): Double {
        return (System.currentTimeMillis() - sessionStartTime) / 1000.0
    }
    
    /**
     * Oblicza data rate w bajtach/sekundę
     */
    fun getDataRate(): Double {
        val elapsedSec = getSessionDurationSeconds()
        return if (elapsedSec > 0) totalBytesRead / elapsedSec else 0.0
    }
    
    /**
     * Oblicza liczbę ramek na sekundę
     */
    fun getFramesPerSecond(): Double {
        val elapsedSec = getSessionDurationSeconds()
        return if (elapsedSec > 0) parsedFrames / elapsedSec else 0.0
    }
    
    /**
     * Oblicza procent pustych odczytów
     */
    fun getEmptyReadPercentage(): Double {
        val totalReads = emptyReads + parsedFrames + parseErrors
        return if (totalReads > 0) (emptyReads * 100.0) / totalReads else 0.0
    }
    
    /**
     * Oblicza procent błędów parsowania
     */
    fun getParseErrorPercentage(): Double {
        val totalAttempts = parsedFrames + parseErrors
        return if (totalAttempts > 0) (parseErrors * 100.0) / totalAttempts else 0.0
    }
    
    /**
     * Sprawdza czy są błędy magistrali CAN
     */
    fun hasCANErrors(): Boolean {
        return busOffErrors + acknowledgeErrors + formErrors + crcErrors > 0
    }
    
    /**
     * Suma wszystkich błędów magistrali CAN
     */
    fun getTotalCANErrors(): Int {
        return busOffErrors + acknowledgeErrors + formErrors + crcErrors
    }
    
    /**
     * Konwertuje ostatnie raw bytes do hex string
     */
    fun getLastRawBytesHex(): String {
        if (lastRawBytes.isEmpty()) return "Brak danych"
        
        return lastRawBytes.joinToString(" ") { byte ->
            "%02X".format(byte)
        }
    }
    
    /**
     * Formatuje statystyki do czytelnego stringa
     */
    fun toFormattedString(): String {
        return buildString {
            appendLine("=== Statystyki Magistrali CAN ===")
            appendLine()
            appendLine("📊 Transfer danych:")
            appendLine("  • Odczytano: $totalBytesRead bajtów")
            appendLine("  • Data rate: %.2f B/s".format(getDataRate()))
            appendLine("  • Czas sesji: %.1f s".format(getSessionDurationSeconds()))
            appendLine()
            appendLine("📦 Ramki CAN:")
            appendLine("  • Sparsowane: $parsedFrames (%.1f/s)".format(getFramesPerSecond()))
            appendLine("  • Błędy parsowania: $parseErrors (%.1f%%)".format(getParseErrorPercentage()))
            appendLine("  • Puste odczyty: $emptyReads (%.1f%%)".format(getEmptyReadPercentage()))
            appendLine()
            if (hasCANErrors()) {
                appendLine("⚠️ Błędy magistrali CAN:")
                appendLine("  • Bus-Off: $busOffErrors")
                appendLine("  • No ACK: $acknowledgeErrors")
                appendLine("  • Form: $formErrors")
                appendLine("  • CRC: $crcErrors")
                appendLine()
            }
            appendLine("🔍 Ostatnie raw bytes (${lastRawBytes.size}):")
            appendLine("  ${getLastRawBytesHex()}")
        }
    }
    
    /**
     * Formatuje krótkie podsumowanie statystyk
     */
    fun toShortString(): String {
        return "📦 ${parsedFrames} ramek | 📊 %.1f/s | ❌ ${parseErrors} err".format(getFramesPerSecond())
    }
    
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as CANBusStatistics

        if (totalBytesRead != other.totalBytesRead) return false
        if (emptyReads != other.emptyReads) return false
        if (parsedFrames != other.parsedFrames) return false
        if (parseErrors != other.parseErrors) return false
        if (!lastRawBytes.contentEquals(other.lastRawBytes)) return false
        if (sessionStartTime != other.sessionStartTime) return false
        if (busOffErrors != other.busOffErrors) return false
        if (acknowledgeErrors != other.acknowledgeErrors) return false
        if (formErrors != other.formErrors) return false
        if (crcErrors != other.crcErrors) return false

        return true
    }

    override fun hashCode(): Int {
        var result = totalBytesRead.hashCode()
        result = 31 * result + emptyReads.hashCode()
        result = 31 * result + parsedFrames.hashCode()
        result = 31 * result + parseErrors.hashCode()
        result = 31 * result + lastRawBytes.contentHashCode()
        result = 31 * result + sessionStartTime.hashCode()
        result = 31 * result + busOffErrors
        result = 31 * result + acknowledgeErrors
        result = 31 * result + formErrors
        result = 31 * result + crcErrors
        return result
    }
}
