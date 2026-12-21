package com.kitchino.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kitchino.app.auth.AuthViewModel
import com.kitchino.app.employee.data.Role
import com.kitchino.app.employee.domain.EmployeeNameValidator
import com.kitchino.app.ui.theme.StartScreenButtons

@Composable
fun RegistrationScreen(
    onMenuClick: () -> Unit = {},
    onBack: () -> Unit = {},
    viewModel: AuthViewModel
) {
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(Role.COOK) }
    var localError by remember { mutableStateOf<String?>(null) }
    val state by viewModel.state.collectAsState()

    LaunchedEffect(state) {
        if (state is AuthViewModel.State.LoggedIn) {
            onMenuClick()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Icon(Icons.Filled.ArrowBack, contentDescription = "Назад")
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Регистрация",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 96.dp, bottom = 16.dp)
            )

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    localError = null
                    viewModel.clearError()
                },
                label = { Text("Имя") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = StartScreenButtons,
                    focusedLabelColor = StartScreenButtons
                )
            )

            Spacer(Modifier.height(10.dp))

            val roles = listOf(
                Role.COOK to "Повар",
                Role.CASHIER to "Кассир",
                Role.MANAGER to "Менеджер"
            )

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                roles.forEachIndexed { index, (r, label) ->
                    SegmentedButton(
                        selected = role == r,
                        onClick = {
                            role = r
                            localError = null
                            viewModel.clearError()
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, roles.size)
                    ) {
                        Text(label)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = pin,
                onValueChange = {
                    if (it.length <= 4 && it.all { c -> c.isDigit() }) {
                        pin = it
                        localError = null
                        viewModel.clearError()
                    }
                },
                label = { Text("PIN") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                visualTransformation = PasswordVisualTransformation(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = StartScreenButtons,
                    focusedLabelColor = StartScreenButtons
                )
            )

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = confirmPin,
                onValueChange = {
                    if (it.length <= 4 && it.all { c -> c.isDigit() }) {
                        confirmPin = it
                        localError = null
                        viewModel.clearError()
                    }
                },
                label = { Text("Повторите PIN") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                visualTransformation = PasswordVisualTransformation(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = StartScreenButtons,
                    focusedLabelColor = StartScreenButtons
                )
            )

            Button(
                onClick = {
                    localError = when {
                        EmployeeNameValidator.validate(name) != null ->
                            EmployeeNameValidator.validate(name)
                        pin.length != 4 -> "PIN должен быть из 4 цифр"
                        pin != confirmPin -> "PIN не совпадают"
                        else -> null
                    }
                    if (localError == null) {
                        viewModel.clearError()
                        viewModel.register(name, role, pin)
                    }
                },
                modifier = Modifier
                    .width(240.dp)
                    .height(80.dp)
                    .padding(top = 24.dp),
                colors = ButtonDefaults.buttonColors()
            ) {
                Text("Зарегистрировать", fontSize = 18.sp)
            }

            val message = localError ?: (state as? AuthViewModel.State.Error)?.message
            when {
                state is AuthViewModel.State.Loading -> CircularProgressIndicator(
                    modifier = Modifier.padding(top = 16.dp)
                )
                message != null -> Text(
                    message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }
    }
}