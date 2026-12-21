package com.kitchino.app.employee.ui.management
import com.kitchino.app.employee.domain.EmployeeNameValidator
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kitchino.app.auth.PinHasher
import com.kitchino.app.core.contracts.AuditApi
import com.kitchino.app.employee.data.EmployeeDao
import com.kitchino.app.employee.data.EmployeeEntity
import com.kitchino.app.employee.data.Role
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch


class EmployeeManagementViewModel(
    private val employeeDao: EmployeeDao,
    private val auditApi: AuditApi
) : ViewModel() {

    private val _employees = MutableStateFlow<List<EmployeeEntity>>(emptyList())
    val employees: StateFlow<List<EmployeeEntity>> = _employees.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init { loadEmployees() }

    fun loadEmployees() {
        viewModelScope.launch { _employees.value = employeeDao.getAllEmployees() }
    }

    fun clearError() { _error.value = null }

    fun addEmployee(name: String, pin: String, role: Role, managerId: Long) {
        viewModelScope.launch {
            val normalizedName = EmployeeNameValidator.normalize(name)
            val nameError = EmployeeNameValidator.validate(name)
            when {
                nameError != null -> { _error.value = nameError; return@launch }
                !isValidPin(pin) -> { _error.value = "PIN должен состоять из 4 цифр"; return@launch }
                employeeDao.findByName(normalizedName) != null ->
                { _error.value = "Сотрудник с таким именем уже есть"; return@launch }
            }
            val id = employeeDao.insertEmployee(
                EmployeeEntity(name = normalizedName, role = role, pinHash = PinHasher.hash(pin))
            )
            auditApi.logAction(managerId, "ADD_EMPLOYEE", "Добавлен сотрудник $normalizedName, роль $role, id=$id")
            loadEmployees()
        }
    }

    fun changePin(employee: EmployeeEntity, newPin: String, managerId: Long) {
        viewModelScope.launch {
            if (!isValidPin(newPin)) { _error.value = "PIN должен состоять из 4 цифр"; return@launch }
            employeeDao.updatePin(employee.id, PinHasher.hash(newPin))
            auditApi.logAction(managerId, "CHANGE_PIN", "Сменён PIN сотрудника ${employee.name}")
            loadEmployees()
        }
    }

    fun deleteEmployee(emp: EmployeeEntity, managerId: Long) {
        viewModelScope.launch {
            if (emp.id == managerId) { _error.value = "Нельзя удалить самого себя"; return@launch }
            employeeDao.deleteEmployee(emp)
            auditApi.logAction(managerId, "DELETE_EMPLOYEE", "Удалён сотрудник ${emp.name}, роль ${emp.role}")
            loadEmployees()
        }
    }

    private fun isValidPin(pin: String) = pin.length == 4 && pin.all(Char::isDigit)
}

class EmployeeManagementViewModelFactory(
    private val employeeDao: EmployeeDao,
    private val auditApi: AuditApi
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        EmployeeManagementViewModel(employeeDao, auditApi) as T
}