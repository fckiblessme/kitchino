package com.kitchino.app.employee.service

import android.app.Service
import android.content.Intent
import android.net.LocalServerSocket
import android.os.IBinder
import android.util.Log
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader

class AuditService : Service() {
    private var serverSocket: LocalServerSocket? = null
    private var thread: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        thread = Thread {
            try {

                serverSocket = LocalServerSocket("audit_channel")
                Log.d("AuditService", "Сервис запущен, ожидание подключения")

                while (true) {

                    val client = serverSocket!!.accept()
                    Log.d("AuditService", "Клиент подключен!")


                    val input = BufferedReader(InputStreamReader(client.inputStream))
                    var line = input.readLine()
                    while (line != null) {
                        Log.d("AuditService", "Получено сообщение: $line")
                        line = input.readLine()
                    }

                    Log.d("AuditService", "Получен EOF. Клиент закрыл соединение")
                    client.close()
                }
            } catch (e: IOException) {
                Log.e("AuditService", "Ошибка сокета: ${e.message}")
            }
        }
        thread?.start()
    }

    override fun onDestroy() {
        serverSocket?.close()
        thread?.interrupt()
        super.onDestroy()
    }
}