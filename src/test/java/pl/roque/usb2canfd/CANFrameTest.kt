package pl.roque.usb2canfd

import org.junit.Assert.*
import org.junit.Test

class CANFrameTest {

    @Test
    fun testCANFrameCreation() {
        // Real CAN frame from dump: 1768509351008 0x551: 00 00 00 9D FE 00 00 BB
        val data = byteArrayOf(0x00, 0x00, 0x00, 0x9D.toByte(), 0xFE.toByte(), 0x00, 0x00, 0xBB.toByte())
        val frame = CANFrame(
            id = 0x551,
            data = data,
            dataLength = 8,
            timestamp = System.currentTimeMillis(),
            isExtended = false
        )

        assertEquals(0x551, frame.id)
        assertArrayEquals(data, frame.data)
        assertFalse(frame.isExtended)
    }

    @Test
    fun testCANFrameToString() {
        // Real CAN frame from dump: 1768509351011 0x174: 1C 80 00 00 67 94 0E 84
        val data = byteArrayOf(0x1C, 0x80.toByte(), 0x00, 0x00, 0x67, 0x94.toByte(), 0x0E, 0x84.toByte())
        val frame = CANFrame(
            id = 0x174,
            data = data,
            dataLength = 8,
            timestamp = System.currentTimeMillis(),
            isExtended = false
        )

        // Just check that toString contains the ID in hex format
        val toStringResult = frame.toString()
        assertTrue(toStringResult.contains("372")) // decimal ID
        assertTrue(toStringResult.contains("isExtended=false"))
    }

    @Test
    fun testCANFrameWithEmptyData() {
        val frame = CANFrame(
            id = 0x789,
            data = byteArrayOf(),
            dataLength = 0,
            timestamp = System.currentTimeMillis(),
            isExtended = false
        )

        assertEquals(0x789, frame.id)
        assertEquals(0, frame.data.size)
        assertFalse(frame.isExtended)
    }

    @Test
    fun testCANFrameThrottleMode() {
        // Real CAN frame from dump: 1768509351014 0x120: 00 00 00 00 00 00 00 20
        val data = byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x20)
        val frame = CANFrame(
            id = 0x120,
            data = data,
            dataLength = 8,
            timestamp = System.currentTimeMillis(),
            isExtended = false
        )

        assertEquals(0x120, frame.id)
        assertEquals(8, frame.data.size)
        assertEquals(0x20.toByte(), frame.data[7])
    }

    @Test
    fun testCANFrameGearData() {
        // Real CAN frame from dump: 1768509351015 0x129: 00 00 00 00 00 00 00 60
        val data = byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x60)
        val frame = CANFrame(
            id = 0x129,
            data = data,
            dataLength = 8,
            timestamp = System.currentTimeMillis(),
            isExtended = false
        )

        assertEquals(0x129, frame.id)
        assertEquals(8, frame.data.size)
        assertEquals(0x60.toByte(), frame.data[7])
    }
}