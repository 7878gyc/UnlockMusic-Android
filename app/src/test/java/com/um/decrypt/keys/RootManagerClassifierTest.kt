package com.um.decrypt.keys

import org.junit.Assert.assertEquals
import org.junit.Test

class RootManagerClassifierTest {

    @Test
    fun `detects kernelsu output`() {
        val output = "uid=0(root) gid=0(root) groups=0(root)\nksud:KernelSU 1.0.3\n"
        assertEquals(RootManager.KERNELSU, RootManagerClassifier.classify(output))
    }

    @Test
    fun `detects magisk output`() {
        val output = "uid=0(root)\nmagisk:27.0:MAGISK\n"
        assertEquals(RootManager.MAGISK, RootManagerClassifier.classify(output))
    }

    @Test
    fun `sukisu wins when output also mentions kernelsu`() {
        val output = "uid=0(root)\nksud:KernelSU 1.1.0 (SukiSU-Ultra)\ndir:ksu\n"
        assertEquals(RootManager.SUKISU, RootManagerClassifier.classify(output))
    }

    @Test
    fun `unknown when only uid is present`() {
        assertEquals(RootManager.UNKNOWN, RootManagerClassifier.classify("uid=0(root) gid=0(root)"))
    }

    @Test
    fun `classification is case insensitive`() {
        assertEquals(RootManager.MAGISK, RootManagerClassifier.classify("MAGISK:27.0"))
        assertEquals(RootManager.KERNELSU, RootManagerClassifier.classify("KernelSU"))
    }
}
