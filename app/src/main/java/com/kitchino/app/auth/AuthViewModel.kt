package com.kitchino.app.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kitchino.app.employee.data.EmployeeDao
import com.kitchino.app.employee.data.EmployeeEntity
import com.kitchino.app.employee.data.Role
import com.kitchino.app.employee.data.repository.EmployeeRepository
import com.kitchino.app.employee.domain.EmployeeNameValidator
import com.kitchino.app.employee.domain.LoginResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AuthViewModel(private val dao: EmployeeDao, private val repository: EmployeeRepository) : ViewModel() {
    sealed class State {
        object Idle: State()
        object Loading: State()
        data class LoggedIn(val user: EmployeeEntity): State()
        data class Registered(val id: Long): State()
        data class Error(val message: String): State()
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    // Вход
    fun login(name: String, pin: String) = viewModelScope.launch {
        _state.value = State.Loading
        try {
            _state.value = when (val result = repository.login(name, pin)) {
                is LoginResult.Success -> State.LoggedIn(result.employee)
                LoginResult.NotFound -> State.Error("Сотрудник не найден")
                LoginResult.WrongPin -> State.Error("Неверный PIN")
            }
        } catch (e: Exception) {
            _state.value = State.Error(e.message ?: "Ошибка")
        }
    }

    // Регистрация
    fun register(name: String, role: Role, pin: String) = viewModelScope.launch {
        _state.value = State.Loading
        try {
            EmployeeNameValidator.validate(name)?.let { message ->
                _state.value = State.Error(message)
                return@launch
            }

            if (pin.length != 4 || !pin.all { it.isDigit() }) {
                _state.value = State.Error("PIN должен быть из 4 цифр")
                return@launch
            }

            val normalizedName = EmployeeNameValidator.normalize(name)
            if (dao.findByName(normalizedName) != null) {
                _state.value = State.Error("Сотрудник уже существует")
                return@launch
            }

            val hash = PinHasher.hash(pin)
            val id = dao.insertEmployee(
                EmployeeEntity(name = normalizedName, role = role, pinHash = hash)
            )
            val user = dao.findById(id)
            if (user == null) {
                _state.value = State.Error("Сотрудник создан, но вход не выполнен. Войдите через экран входа.")
                return@launch
            }
            _state.value = State.LoggedIn(user)
        } catch (e: Exception) {
            _state.value = State.Error(e.message ?: "Ошибка")
        }
    }

    fun clearError() {
        if (_state.value is State.Error) _state.value = State.Idle
    }

    fun reset() {
        _state.value = State.Idle
    }
}