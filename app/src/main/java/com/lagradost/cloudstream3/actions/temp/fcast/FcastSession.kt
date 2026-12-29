package com.lagradost.cloudstream3.actions.temp.fcast

import android.util.Log
import androidx.annotation.WorkerThread
import com.lagradost.cloudstream3.utils.AppUtils.toJson
import com.lagradost.cloudstream3.utils.Coroutines.ioSafe
import com.lagradost.safefile.closeQuietly
import java.io.DataOutputStream
import java.net.Socket
import kotlin.jvm.Throws

class FcastSession(private val hostAddress: String): AutoCloseable {
    val tag = "FcastSession"

    private val socketLock = Any()
    private var socket: Socket? = null
    @Throws
    @WorkerThread
    fun open(): Socket = synchronized(socketLock) {
        socket?.closeQuietly()
        val newSocket = Socket(hostAddress, FcastManager.TCP_PORT)
        this.socket = newSocket
        newSocket
    }

    override fun close() = synchronized(socketLock) {
        socket?.closeQuietly()
        socket = null
    }

    @Throws
    private fun acquireSocket(): Socket {
        val current = socket
        return if (current != null && !current.isClosed) current else open()
    }

    fun ping() {
        sendMessage(Opcode.Ping, null)
    }

    fun <T> sendMessage(opcode: Opcode, message: T) {
        ioSafe {
            val json = message?.toJson()
            val content = json?.toByteArray() ?: ByteArray(0)

            // Little endian starting from 1
            // https://gitlab.com/futo-org/fcast/-/wikis/Protocol-version-1
            val size = content.size + 1

            val sizeArray = ByteArray(4) { num ->
                (size shr 8 * num and 0xff).toByte()
            }

            Log.d(tag, "Sending message with size: $size, opcode: $opcode")
            synchronized(socketLock) {
                val activeSocket = acquireSocket()
                val outputStream = DataOutputStream(activeSocket.getOutputStream())
                outputStream.write(sizeArray)
                outputStream.write(ByteArray(1) { opcode.value })
                outputStream.write(content)
                outputStream.flush()
            }
        }
    }
}