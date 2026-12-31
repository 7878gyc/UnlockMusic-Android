package com.um.decrypt.core

/**
 * 稳定错误码（PRD 附录 B）。M1 即冻结，不允许后期补编号。
 *
 * 分组：1xxx 输入 / 2xxx 密钥 / 3xxx 解密 / 4xxx 输出 / 5xxx 系统。
 */
enum class ErrorCode(val code: String, val message: String) {
    // 1xxx 输入
    READ_FAILED("E1001", "无法读取输入文件"),
    UNSUPPORTED_FORMAT("E1002", "不支持的格式"),
    CORRUPT_HEADER("E1003", "文件头损坏或为空"),
    NO_FILES_IN_DIR("E1004", "所选目录内无可处理文件"),
    SAF_PERMISSION_LOST("E1005", "SAF 持久化权限获取失败"),

    // 2xxx 密钥
    ROOT_DENIED("E2001", "未获得 root 授权"),
    KEY_PATH_MISSING("E2002", "密钥路径不存在"),
    KEY_UNREADABLE("E2003", "密钥文件不可读（SELinux/权限）"),
    KEY_PARSE_FAILED("E2004", "密钥解析失败"),
    KEY_MISMATCH("E2005", "密钥与文件不匹配"),
    IMPORT_LIB_INCOMPLETE("E2006", "导入库不完整或已损坏"),

    // 3xxx 解密
    HEADER_CHECK_FAILED("E3001", "加密头校验失败"),
    MAGIC_MISMATCH("E3002", "解密后魔数不符"),
    UNSUPPORTED_VARIANT("E3003", "不支持的子版本"),
    DECRYPT_IO_ERROR("E3004", "解密过程中 IO 错误"),

    // 4xxx 输出
    OUTPUT_NOT_WRITABLE("E4001", "输出目录不可写"),
    NAME_CONFLICT("E4002", "重名冲突未能解决"),
    NO_SPACE("E4003", "磁盘空间不足"),

    // 5xxx 系统
    OUT_OF_MEMORY("E5001", "内存不足"),
    TASK_INTERRUPTED("E5002", "任务被系统中断"),
    UNKNOWN("E5003", "未知异常");

    companion object {
        private val byCode = entries.associateBy { it.code }

        fun fromCode(code: String): ErrorCode? = byCode[code]

        /** 把任意异常映射到错误码，未知异常统一 E5003。 */
        fun fromThrowable(t: Throwable): ErrorCode = when (t) {
            is OutOfMemoryError -> OUT_OF_MEMORY
            is InterruptedException -> TASK_INTERRUPTED
            is SecurityException -> SAF_PERMISSION_LOST
            is java.io.IOException -> DECRYPT_IO_ERROR
            else -> UNKNOWN
        }

        /** 输出阶段异常映射为 E4001 / E4002 / E4003 / E5001 / E5002。 */
        fun fromOutputFailure(t: Throwable): UmException {
            if (t is UmException) return t
            if (t is OutOfMemoryError) return UmException(OUT_OF_MEMORY, "写出时内存不足", t)
            if (t is InterruptedException) return UmException(TASK_INTERRUPTED, "写出被系统中断", t)
            val message = t.message.orEmpty()
            return when {
                NO_SPACE_PATTERN.containsMatchIn(message) -> UmException(NO_SPACE, "输出设备空间不足", t)
                NAME_CONFLICT_PATTERN.containsMatchIn(message) ->
                    UmException(NAME_CONFLICT, "输出文件名冲突且未能自动解决", t)
                t is SecurityException ->
                    UmException(OUTPUT_NOT_WRITABLE, "输出目录不可写或 SAF 授权已失效", t)
                else -> UmException(OUTPUT_NOT_WRITABLE, "输出目录不可写", t)
            }
        }
    }
}

private val NO_SPACE_PATTERN = Regex(
    "(?i)(no space left|ENOSPC|insufficient (storage|space)|磁盘空间不足|空间不足)",
)
private val NAME_CONFLICT_PATTERN = Regex(
    "(?i)(already exists|name conflict|duplicate|文件名冲突|存在同名)",
)

/** 带错误码的领域异常。 */
class UmException(
    val errorCode: ErrorCode,
    override val message: String = errorCode.message,
    override val cause: Throwable? = null,
) : Exception(message, cause)
