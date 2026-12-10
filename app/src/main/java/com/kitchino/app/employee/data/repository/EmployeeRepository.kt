package com.kitchino.app.employee.data.repository

import com.kitchino.app.employee.data.AuditLogDao
import com.kitchino.app.employee.data.AuditLogEntity
import com.kitchino.app.employee.data.EmployeeDao
import com.kitchino.app.employee.data.EmployeeEntity
import com.kitchino.app.employee.data.TrainingCardEntity
import com.kitchino.app.employee.data.TrainingDao
import com.kitchino.app.employee.data.TrainingProgressEntity
import com.kitchino.app.auth.PinHasher
import com.kitchino.app.employee.domain.AuditChain
import com.kitchino.app.employee.domain.LoginResult

class EmployeeRepository (
    private val employeeDao: EmployeeDao,
    private val auditLogDao: AuditLogDao,
    private val trainingDao: TrainingDao
) {
    suspend fun addEmployee(employee: EmployeeEntity): Long {
        return employeeDao.insertEmployee(employee)
    }

    suspend fun getAllEmployees(): List<EmployeeEntity> {
        return employeeDao.getAllEmployees()
    }

    suspend fun findEmployee(id: Long): EmployeeEntity? {
        return employeeDao.findById(id)
    }

    suspend fun addTrainingCard(card: TrainingCardEntity): Long {
        return trainingDao.insertCard(card)
    }

    suspend fun getCardsForRecipe(recipeId: Long): List<TrainingCardEntity> {
        return trainingDao.getRecipeCard(recipeId)
    }

    suspend fun addProgress(progress: TrainingProgressEntity): Long {
        return trainingDao.insertProgress(progress)
    }

    suspend fun updateProgress(progress: TrainingProgressEntity) {
        trainingDao.updateProgress(progress)
    }

    suspend fun findProgress(employeeId: Long, cardId: Long): TrainingProgressEntity? {
        return trainingDao.findProgress(employeeId, cardId)
    }

    suspend fun getEmployeeProgress(employeeId: Long): List<TrainingProgressEntity> {
        return trainingDao.getProgress(employeeId)
    }

    suspend fun logAction(log: AuditLogEntity): Long {
        return auditLogDao.insertLog(log)
    }

    suspend fun getLastLog(): AuditLogEntity? {
        return auditLogDao.getLastLog()
    }

    suspend fun getAllLogs(): List<AuditLogEntity> {
        return auditLogDao.getAllLogs()
    }

    suspend fun findByName(name: String): EmployeeEntity? =
        employeeDao.findByName(name)


    suspend fun login(name: String, pin: String): LoginResult {
        val trimmed = name.trim()
        val employee = employeeDao.findByName(trimmed)
        if (employee == null) {
            writeAudit(UNKNOWN_ACTOR, "LOGIN_FAILED", "Сотрудник «$trimmed» не найден")
            return LoginResult.NotFound
        }
        if (!PinHasher.verify(pin, employee.pinHash)) {
            writeAudit(employee.id, "LOGIN_FAILED", "Неверный PIN сотрудника ${employee.name}")
            return LoginResult.WrongPin
        }
        writeAudit(employee.id, "LOGIN", "Вход: ${employee.name}, роль ${employee.role}")
        return LoginResult.Success(employee)
    }

    private suspend fun writeAudit(actorId: Long, action: String, payload: String) {
        auditLogDao.insertLog(AuditChain.append(auditLogDao.getLastLog(), actorId, action, payload))
    }

    companion object {
        const val UNKNOWN_ACTOR = 0L
    }


    fun getEmployeeDao(): EmployeeDao = employeeDao
    fun getAuditLogDao(): AuditLogDao = auditLogDao
}