package pl.roque.usb2canfd

import org.junit.Assert.*
import org.junit.Test

class SLCANProtocolTest {

    @Test
    fun testParseStandardFrame() {
        // Real CAN frame from dump: 1768509351008 0x551: 00 00 00 9D FE 00 00 BB
        // SLCAN format: t55180000009DFE0000BB\r
        val slcanFrame = "t55180000009DFE0000BB\r"
        val frame = SLCANProtocol.parseFrame(slcanFrame)

        assertNotNull(frame)
        assertEquals(0x551, frame?.id)
        assertArrayEquals(byteArrayOf(0x00, 0x00, 0x00, 0x9D.toByte(), 0xFE.toByte(), 0x00, 0x00, 0xBB.toByte()), frame?.data?.take(frame?.dataLength ?: 0)?.toByteArray())
        assertFalse(frame?.isExtended ?: true)
    }

    @Test
    fun testParseThrottleModeFrame() {
        // Real CAN frame from dump: 1768509351014 0x120: 00 00 00 00 00 00 00 20
        // SLCAN format: t12080000000000000020\r
        val slcanFrame = "t12080000000000000020\r"
        val frame = SLCANProtocol.parseFrame(slcanFrame)

        assertNotNull(frame)
        assertEquals(0x120, frame?.id)
        assertArrayEquals(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x20), frame?.data?.take(frame?.dataLength ?: 0)?.toByteArray())
        assertFalse(frame?.isExtended ?: true)
    }

    @Test
    fun testParseGearDataFrame() {
        // Real CAN frame from dump: 1768509351015 0x129: 00 00 00 00 00 00 00 60
        // SLCAN format: t12980000000000000060\r
        val slcanFrame = "t12980000000000000060\r"
        val frame = SLCANProtocol.parseFrame(slcanFrame)

        assertNotNull(frame)
        assertEquals(0x129, frame?.id)
        assertArrayEquals(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x60), frame?.data?.take(frame?.dataLength ?: 0)?.toByteArray())
        assertFalse(frame?.isExtended ?: true)
    }

    @Test
    fun testParseExtendedFrame() {
        val slcanFrame = "T1234567821234\r"
        val frame = SLCANProtocol.parseFrame(slcanFrame)

        assertNotNull(frame)
        assertEquals(0x12345678, frame?.id)
        assertArrayEquals(byteArrayOf(0x12, 0x34), frame?.data?.take(frame?.dataLength ?: 0)?.toByteArray())
        assertTrue(frame?.isExtended ?: false)
    }

    @Test
    fun testParseFrameWithNoData() {
        val slcanFrame = "t1230\r"
        val frame = SLCANProtocol.parseFrame(slcanFrame)

        assertNotNull(frame)
        assertEquals(0x123, frame?.id)
        assertArrayEquals(byteArrayOf(), frame?.data?.take(frame?.dataLength ?: 0)?.toByteArray())
        assertFalse(frame?.isExtended ?: true)
    }

    @Test
    fun testParseInvalidFrame() {
        val invalidFrame = "invalid\r"
        val frame = SLCANProtocol.parseFrame(invalidFrame)

        assertNull(frame)
    }

    @Test
    fun testFormatStandardFrame() {
        // Real CAN frame data: 00 00 00 9D FE 00 00 BB
        val frame = CANFrame(
            id = 0x551,
            data = byteArrayOf(0x00, 0x00, 0x00, 0x9D.toByte(), 0xFE.toByte(), 0x00, 0x00, 0xBB.toByte()),
            dataLength = 8,
            timestamp = System.currentTimeMillis(),
            isExtended = false
        )
        val slcan = SLCANProtocol.encodeFrame(frame)

        assertEquals("t55180000009DFE0000BB\r", slcan)
    }

    @Test
    fun testFormatThrottleModeFrame() {
        // Real CAN frame data: 00 00 00 00 00 00 00 20
        val frame = CANFrame(
            id = 0x120,
            data = byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x20),
            dataLength = 8,
            timestamp = System.currentTimeMillis(),
            isExtended = false
        )
        val slcan = SLCANProtocol.encodeFrame(frame)

        assertEquals("t12080000000000000020\r", slcan)
    }

    @Test
    fun testFormatExtendedFrame() {
        val frame = CANFrame(
            id = 0x12345678,
            data = byteArrayOf(0xEF.toByte()),
            dataLength = 1,
            timestamp = System.currentTimeMillis(),
            isExtended = true
        )
        val slcan = SLCANProtocol.encodeFrame(frame)

        assertEquals("T123456781EF\r", slcan)
    }

    @Test
    fun testBitrateCommand() {
        val cmd500kbps = SLCANProtocol.setBitrateCommand(SLCANProtocol.CANBitrate.CAN_500K)
        assertEquals("S6\r", cmd500kbps)
    }
}