package pl.roque.usb2canfd

/**
 * Reprezentuje ramkę CAN
 * 
 * @property id CAN ID (np. 0x120, 0x290)
 * @property data 8 bajtów danych
 * @property dataLength Rzeczywista długość danych (0-8)
 * @property timestamp Timestamp odczytu (System.currentTimeMillis())
 * @property isExtended Czy ramka ma rozszerzony 29-bitowy ID
 */
data class CANFrame(
    val id: Int,
    val data: ByteArray,
    val dataLength: Int,
    val timestamp: Long,
    val isExtended: Boolean = false
) {
    companion object {
        /**
         * Tworzy CANFrame z hex stringa
         * Format: "0x120: 06 79 00 00 00 00 00 3F"
         */
        fun fromHexString(hex: String): CANFrame? {
            return try {
                val parts = hex.split(":")
                if (parts.size != 2) return null
                
                val idStr = parts[0].trim().removePrefix("0x").removePrefix("0X")
                val id = idStr.toInt(16)
                
                val dataBytes = parts[1].trim().split(" ")
                    .filter { it.isNotEmpty() }
                    .map { it.toInt(16).toByte() }
                    .toByteArray()
                
                val fullData = ByteArray(8)
                dataBytes.copyInto(fullData)
                
                CANFrame(
                    id = id,
                    data = fullData,
                    dataLength = dataBytes.size.coerceAtMost(8),
                    timestamp = System.currentTimeMillis()
                )
            } catch (e: Exception) {
                null
            }
        }
    }
    
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as CANFrame

        if (id != other.id) return false
        if (!data.contentEquals(other.data)) return false
        if (dataLength != other.dataLength) return false
        if (timestamp != other.timestamp) return false
        if (isExtended != other.isExtended) return false

        return true
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + data.contentHashCode()
        result = 31 * result + dataLength
        result = 31 * result + timestamp.hashCode()
        result = 31 * result + isExtended.hashCode()
        return result
    }
    
    /**
     * Zwraca ramkę jako string w formacie hex
     * Format: TIMESTAMP 0xID: DATA
     * Przykład: 1704712345678 0x120: 06 79 00 00 00 00 00 3F
     */
    fun toHexString(): String {
        val dataHex = data.take(dataLength).joinToString(" ") { "%02X".format(it) }
        return "$timestamp 0x${id.toString(16).uppercase().padStart(if (isExtended) 8 else 3, '0')}: $dataHex"
    }
    
    /**
     * Zwraca krótki format (bez timestamp)
     * Format: 0xID: DATA
     * Przykład: 0x120: 06 79 00 00 00 00 00 3F
     */
    fun toShortHexString(): String {
        val dataHex = data.take(dataLength).joinToString(" ") { "%02X".format(it) }
        return "0x${id.toString(16).uppercase().padStart(if (isExtended) 8 else 3, '0')}: $dataHex"
    }
    
    /**
     * Zwraca dane jako hex string (tylko dane, bez ID)
     * Przykład: 06 79 00 00 00 00 00 3F
     */
    fun getDataHex(): String {
        return data.take(dataLength).joinToString(" ") { "%02X".format(it) }
    }
    
    /**
     * Pobiera unsigned int z danych (big-endian)
     * @param startByte Początkowy bajt (0-7)
     * @param numBytes Liczba bajtów (1-4)
     */
    fun getUnsignedInt(startByte: Int, numBytes: Int = 1): Int {
        if (startByte < 0 || startByte >= dataLength) return 0
        var result = 0
        for (i in 0 until numBytes) {
            if (startByte + i >= dataLength) break
            result = (result shl 8) or (data[startByte + i].toInt() and 0xFF)
        }
        return result
    }
    
    /**
     * Pobiera signed int z danych (big-endian)
     * @param startByte Początkowy bajt (0-7)
     * @param numBytes Liczba bajtów (1-4)
     */
    fun getSignedInt(startByte: Int, numBytes: Int = 1): Int {
        val unsigned = getUnsignedInt(startByte, numBytes)
        val maxPositive = 1 shl ((numBytes * 8) - 1)
        return if (unsigned >= maxPositive) {
            unsigned - (1 shl (numBytes * 8))
        } else {
            unsigned
        }
    }
    
    /**
     * Pobiera bit z danych
     * @param byteIndex Indeks bajtu (0-7)
     * @param bitIndex Indeks bitu w bajcie (0-7, 0 = LSB)
     */
    fun getBit(byteIndex: Int, bitIndex: Int): Boolean {
        if (byteIndex < 0 || byteIndex >= dataLength) return false
        return ((data[byteIndex].toInt() and 0xFF) shr bitIndex and 1) == 1
    }
}
