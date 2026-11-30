package com.transit.saver.shizuku

import java.util.concurrent.TimeUnit

import kotlin.system.exitProcess

/**
 * Runs inside the process Shizuku spawns with SHELL (adb) privileges — so it can `run-as`
 * the debuggable Mobilly and read its private MMKV. Must have a public no-arg constructor
 * (Shizuku instantiates it).
 */
class ShizukuUserService : IUserService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String): String = try {
        val process = ProcessBuilder("sh", "-c", command)
            .redirectErrorStream(true)
            .start()
        if (!process.waitFor(10, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            "ERROR: command timed out"
        } else {
            process.inputStream.bufferedReader().use { it.readText() }
        }
    } catch (e: Exception) {
        "ERROR: ${e.message}"
    }
}
