package com.example.gogather

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun AuthScreen(vm: EventViewModel, onGuest: () -> Unit) {
    var signUp by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var wantsToHost by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).imePadding().padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(24.dp))
            Image(painterResource(R.drawable.gogather_logo), "GoGather", Modifier.size(96.dp))
            Text(
                if (signUp) "Create your account" else "Welcome back",
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Teal
            )

            if (signUp) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(),
                    label = { Text("Name") }, singleLine = true)
            }
            OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(),
                label = { Text("Email") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(),
                label = { Text("Password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))

            if (signUp) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("I want to host events")
                        Text(
                            "Hosted events are reviewed by an admin before they go public.",
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray
                        )
                    }
                    Switch(checked = wantsToHost, onCheckedChange = { wantsToHost = it })
                }
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }

            Button(
                onClick = {
                    error = null
                    busy = true
                    val done: (String?) -> Unit = { problem -> busy = false; error = problem }
                    if (signUp) vm.signUp(name, email, password, wantsToHost, done)
                    else vm.logIn(email, password, done)
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (signUp) "Sign up" else "Log in") }

            TextButton(onClick = { signUp = !signUp; error = null }) {
                Text(if (signUp) "Already have an account? Log in" else "New here? Create an account")
            }
            TextButton(onClick = onGuest) { Text("Continue as guest") }
        }
    }
}

@Composable
fun ReviewScreen(
    pending: List<Event>,
    onApprove: (Event) -> Unit,
    onReject: (Event) -> Unit,
    onOpen: (Event) -> Unit
) {
    if (pending.isEmpty()) {
        EmptyState("Nothing to review", "New events from organizers will appear here.")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(pending, key = { it.id }) { e ->
            Card(
                Modifier.fillMaxWidth().clickable { onOpen(e) },
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(e.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(fmt(e.startTime))
                    Text(e.mapQuery(), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    Text("By ${e.organizer} · ${e.priceLabel()}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    if (e.description.isNotBlank()) Text(e.description)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onApprove(e) }, Modifier.weight(1f)) { Text("Approve") }
                        OutlinedButton(onClick = { onReject(e) }, Modifier.weight(1f)) { Text("Reject") }
                    }
                }
            }
        }
    }
}