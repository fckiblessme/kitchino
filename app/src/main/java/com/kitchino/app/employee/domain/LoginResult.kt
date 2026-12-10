package com.kitchino.app.employee.domain

import com.kitchino.app.employee.data.EmployeeEntity

sealed interface LoginResult {
    data class Success(val employee: EmployeeEntity) : LoginResult
    data object WrongPin : LoginResult
    data object NotFound : LoginResult
}