package dev.loom.player

/** User-facing summaries; keep signed URLs and provider exception details in logcat only. */
internal fun playbackErrorMessage(code: String?): String = when {
    code.isNullOrBlank() -> "Pemutaran terputus. Periksa jaringan, lalu coba lagi."
    "NETWORK" in code || "TIMEOUT" in code || "CONNECTION" in code ->
        "Koneksi stream terputus. Periksa jaringan, lalu ketuk Coba lagi."
    "DECODING" in code || "PARSING" in code ->
        "Format audio tidak dapat diputar. Coba sumber atau lagu lain."
    else -> "Pemutaran gagal ($code). Ketuk Coba lagi atau pilih lagu lain."
}
