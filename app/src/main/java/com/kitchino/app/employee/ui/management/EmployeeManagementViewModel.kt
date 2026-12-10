package com.kitchino.app.employee.ui.management

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
    private val employes = MutableStateFlow<List<EmployeeEntity>>(emptyList())
    val employees: StateFlow<List<EmployeeEntity>> = employes.asStateFlow()

    init {
        loadEmployees()
    }

    fun loadEmployees() {
        viewModelScope.launch { employes.value = employeeDao.getAllEmployees() }
    }

    fun addEmployee(name: String, pin: String, role: Role, managerId: Long) {
        viewModelScope.launch {
            val newEmployee = EmployeeEntity(name = name, role = role, pinHash = pin)
            employeeDao.insertEmployee(newEmployee)
            auditApi.logAction(managerId, "ADD EMPLOYEE", "Добавлен $name - $role")
            loadEmployees()
        }
    }

    fun deleteEmployee(emp: EmployeeEntity, managerId: Long) {
        viewModelScope.launch {
            employeeDao.deleteEmployee(emp)
            auditApi.logAction(managerId, "DELETE EMPLOYEE", "Удален ${emp.name} - ${emp.role}")
            loadEmployees()
        }
    }
}

    class EmployeeManagementViewModelFactory(private val employeeDao: EmployeeDao, private val auditApi: AuditApi): ViewModelProvider.Factory {

    override fun <T: ViewModel> create(modelClass: Class<T>) : T {
        return EmployeeManagementViewModel(employeeDao, auditApi) as T
    }

}