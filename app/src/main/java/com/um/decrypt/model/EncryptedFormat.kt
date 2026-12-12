package com.um.decrypt.model

/** 支持的加密容器格式（M1 只含免密钥族）。 */
enum class EncryptedFormat(val extension: String) {
    NCM("ncm"),
    KGM("kgm"),
    KGMA("kgma"),
    VPR("vpr"),
    KGE("kge"),
    KWM("kwm"),
    KGG("kgg"),
    ;

    companion object {
        /** 按文件名后缀判定；`.kgm.flac` 这类双扩展名也要识别。 */
        fun fromFileName(name: String): EncryptedFormat? {
            val lower = name.lowercase()
            return when {
                lower.endsWith(".ncm") -> NCM
                lower.endsWith(".kgg.flac") || lower.endsWith(".kgg") -> KGG
                lower.endsWith(".kgm.flac") || lower.endsWith(".kgm") -> KGM
                lower.endsWith(".kgma") -> KGMA
                lower.endsWith(".vpr") -> VPR
                lower.endsWith(".kge") -> KGE
                lower.endsWith(".kwm.flac") || lower.endsWith(".kwm") -> KWM
                else -> null
            }
        }
    }
}
