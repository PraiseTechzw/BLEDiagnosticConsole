package com.praisetechzw.meterprobe.util

import java.util.UUID

object Constants {
    const val TARGET_DEVICE_NAME = "IHM9037284645308"
    
    // Proprietary Service 1
    val SERVICE_FEF5 = UUID.fromString("0000fef5-0000-1000-8000-00805f9b34fb")
    
    // Characteristics for Service 1
    val CHAR_8082 = UUID.fromString("8082caa8-41a6-4021-91c6-56f9b954cc34")
    val CHAR_7242 = UUID.fromString("724249f0-5ec3-4b5f-8804-42345af08651")
    val CHAR_6C53 = UUID.fromString("6c53db25-47a1-45fe-a022-7c92fb334fd4")
    val CHAR_9D84 = UUID.fromString("9d84b9a3-000c-49d8-9183-855b673fda31")
    val CHAR_4578 = UUID.fromString("457871e8-d516-4ca1-9116-57d0b17b9cb2")
    val CHAR_5F78 = UUID.fromString("5f78df94-798c-46f5-990a-b3eb6a065c88") // N, R
    val CHAR_64B4 = UUID.fromString("64b4e8b5-0de5-401b-a21d-acc8db3b913a") // R
    val CHAR_42C3 = UUID.fromString("42c3dfdd-77be-4d9c-8454-8f875267fb3b") // R
    val CHAR_B7DE = UUID.fromString("b7de1eea-823d-43bb-a3af-c4903dfce23c") // R

    // Proprietary Service 2
    val SERVICE_B973 = UUID.fromString("b973f2e0-b19e-11e2-9e96-0800200c9a66")

    // Characteristics for Service 2
    val CHAR_E973 = UUID.fromString("e973f2e2-b19e-11e2-9e96-0800200c9a66") // W, WNR
    val CHAR_D973_1 = UUID.fromString("d973f2e1-b19e-11e2-9e96-0800200c9a66") // N
    val CHAR_D973_2 = UUID.fromString("d973f2e2-b19e-11e2-9e96-0800200c9a66") // N

    // CCCD (Client Characteristic Configuration Descriptor)
    val CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    val ENABLE_NOTIFICATION = byteArrayOf(0x01, 0x00)
    val ENABLE_INDICATION = byteArrayOf(0x02, 0x00)
    val DISABLE_NOTIFICATION = byteArrayOf(0x00, 0x00)
}
