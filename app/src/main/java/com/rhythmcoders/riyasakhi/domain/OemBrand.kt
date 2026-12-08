package com.rhythmcoders.riyasakhi.domain

/** Phone makers whose battery savers commonly stop background reminders. */
enum class OemBrand {
    XIAOMI, OPPO, REALME, VIVO, SAMSUNG, HUAWEI, OTHER;

    companion object {
        /** [manufacturer] is Build.MANUFACTURER. Redmi/POCO are Xiaomi; Honor shares Huawei's steps. */
        fun fromManufacturer(manufacturer: String?): OemBrand {
            val m = manufacturer.orEmpty().trim().lowercase()
            return when {
                m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> XIAOMI
                m.contains("realme") -> REALME
                m.contains("oppo") || m.contains("oneplus") -> OPPO
                m.contains("vivo") || m.contains("iqoo") -> VIVO
                m.contains("samsung") -> SAMSUNG
                m.contains("huawei") || m.contains("honor") -> HUAWEI
                else -> OTHER
            }
        }
    }
}
