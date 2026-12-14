package com.kitchino.app.employee.ui.audit

import android.net.LocalSocket
import android.net.LocalSocketAddress
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kitchino.app.employee.data.AuditLogDao
import com.kitchino.app.employee.data.AuditLogEntity
import com.kitchino.app.employee.data.EmployeeDao
import com.kitchino.app.employee.domain.Action
import com.kitchino.app.employee.domain.AuditChain
import com.kitchino.app.employee.domain.PermissionChecker
import com.kitchino.app.employee.domain.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.PrintWriter
import android.content.Context
import java.io.File
import java.io.IOException

data class AuditUiState(
    val logs: List<AuditLogEntity> = emptyList(),
    val employeeNames: Map<Long, String> = emptyMap(),
    val tamperedId: Long? = null,
    val canView: Boolean = false
)

class AuditViewModel(
    private val auditLogDao: AuditLogDao,
    private val employeeDao: EmployeeDao,
    private val sessionManager: SessionManager,
    private val permissionChecker: PermissionChecker
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuditUiState())
    val uiState: StateFlow<AuditUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() = viewModelScope.launch {
        val logs = auditLogDao.getAllLogs()
        val current = sessionManager.current.value
        val canView = current != null &&
                permissionChecker.can(current.role, Action.VIEW_AUDIT)
        val names = logs.map { it.actorId }.distinct()
            .mapNotNull { id -> employeeDao.findById(id)?.let { id to it.name } }
            .toMap()
        _uiState.update {
            it.copy(
                logs = logs.asReversed(),
                employeeNames = names,
                tamperedId = AuditChain.verifyChain(logs),
                canView = canView
            )
        }
    }

    fun sendToProcess(message: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val socket = LocalSocket()
                socket.connect(LocalSocketAddress("audit_channel"))
                val writer = PrintWriter(socket.outputStream, true)

                writer.println(message)
                writer.close()
                socket.close()
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }
    }
    fun exportAuditToFile(context: Context, simulateError: Boolean, onResult: (String) -> Unit) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val logs = auditLogDao.getAllLogs()

            val directory = if (simulateError) File("/invalid_path_dir") else context.filesDir
            val file = File(directory, "audit_export.txt")

            try {

                file.bufferedWriter().use { writer ->
                    for (log in logs) {
                        writer.write("ID: ${log.id}, Действие: ${log.action}, Сотрудник: ${log.actorId}\n")
                    }
                }

                launch(kotlinx.coroutines.Dispatchers.Main) {
                    onResult("Успех! Файл сохранен: ${file.name}")
                }
            } catch (e: IOException) {

                launch(kotlinx.coroutines.Dispatchers.Main) {
                    onResult("Ошибка записи: ${e.message}")
                }
            }
        }
    }

}

class AuditViewModelFactory(
    private val auditLogDao: AuditLogDao,
    private val employeeDao: EmployeeDao,
    private val sessionManager: SessionManager,
    private val permissionChecker: PermissionChecker
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        AuditViewModel(auditLogDao, employeeDao, sessionManager, permissionChecker) as T
}