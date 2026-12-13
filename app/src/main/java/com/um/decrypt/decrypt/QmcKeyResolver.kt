package com.um.decrypt.decrypt

import com.um.decrypt.core.TaskLog
import com.um.decrypt.decrypt.kgg.EkeyUnwrapper
import com.um.decrypt.decrypt.kgg.Qmc2Cipher

/**
 * 把 MMKV 里的 ekey 字符串解析成 QMC2 密钥，并用「解密后是否命中容器魔数」判定。
 *
 * 存在两种形态，因为服务端下发与桌面端数据库里的 ekey 可能不同：
 * 1. `unwrap`：base64 →（可选 V2 前缀 + 双轮 TEA）→ V1 派生（标准形态）
 * 2. `raw-base64`：base64 结果本身就是最终密钥
 *
 * 用输出魔数当判据是安全的：错误密钥碰巧产出 `fLaC`/`ID3` 等魔数的概率约 1/1600 万。
 */
object QmcKeyResolver {

    data class Candidate(val name: String, val key: ByteArray)

    fun candidates(ekey: String): List<Candidate> {
        val result = ArrayList<Candidate>(2)
        runCatching { EkeyUnwrapper.unwrap(ekey) }
            .onSuccess { result.add(Candidate("unwrap", it)) }
            .onFailure { TaskLog.add("WARN", "E2004", "unwrap 失败：${it.message}") }
        runCatching { EkeyUnwrapper.decodeRaw(ekey) }
            .onSuccess { result.add(Candidate("raw-base64", it)) }
            .onFailure { TaskLog.add("WARN", "E2004", "raw base64 失败：${it.message}") }
        return result
    }

    /**
     * 用 [probe] 的前 16 字节判定哪个候选正确。
     *
     * @return 命中的候选与对应的密码器；全部失败返回 null
     */
    fun choose(candidates: List<Candidate>, probe: ByteArray): Pair<Candidate, Qmc2Cipher>? {
        val diagnostics = StringBuilder()
        var chosen: Pair<Candidate, Qmc2Cipher>? = null
        for (candidate in candidates) {
            val cipher = runCatching { Qmc2Cipher.make(candidate.key) }.getOrNull() ?: continue
            val sample = probe.copyOf(probe.size)
            cipher.apply(sample, sample.size, 0)
            val ext = AudioSniff.extensionOf(sample.copyOfRange(0, minOf(16, sample.size)))
            diagnostics.append("${candidate.name}(len=${candidate.key.size})→${ext ?: "未识别"} ")
            if (ext != null && chosen == null) {
                chosen = candidate to cipher
            }
        }
        TaskLog.add("INFO", "-", "候选密钥：${diagnostics.toString().trim()}")
        return chosen
    }
}
