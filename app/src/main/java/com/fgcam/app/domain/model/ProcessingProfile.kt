package com.fgcam.app.domain.model

/**
 * Profil pemrosesan foto, dipilih otomatis dari kelas perangkat (DeviceTier).
 * Mengatur batas waktu langkah opsional dan jumlah frame burst malam.
 */
enum class ProcessingProfile(val budgetNs: Long, val nightFrames: Int) {
    /** HP kelas atas: batas waktu lebih longgar, burst 3 frame. */
    HIGH(40_000_000_000L, 3),

    /** HP kelas menengah: seimbang, burst 2 frame. */
    BALANCED(25_000_000_000L, 2),

    /** HP RAM rendah: batas waktu pendek dan tanpa burst agar foto cepat tersimpan. */
    PERFORMANCE(12_000_000_000L, 1);

    companion object {
        fun forTier(tier: DeviceTier): ProcessingProfile = when (tier) {
            DeviceTier.HIGH_END -> HIGH
            DeviceTier.STANDARD -> BALANCED
            DeviceTier.LOW_RAM -> PERFORMANCE
        }
    }
}
