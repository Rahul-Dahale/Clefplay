package com.clefplay.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clefplay.core.Config
import com.clefplay.core.Repo
import kotlinx.coroutines.launch

/** Sign up (with an email confirmation step), log in, "Remember me" and password reset. */
@Composable
fun AuthScreen() {
    var mode by remember { mutableStateOf("login") }   // login, signup, reset, verify
    var email by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }
    var remember by rememberSaveable { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }; var info by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // the card rises and fades in when the screen opens
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val rise by animateFloatAsState(if (entered) 1f else 0f, tween(550), label = "rise")
    fun valid(): String? = when {
        !android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() -> "Enter a valid email address"
        mode != "reset" && mode != "verify" && password.length < 6 -> "Password must be at least 6 characters"
        mode == "signup" && name.isBlank() -> "Enter a name"
        else -> null
    }
    fun switchTo(m: String) { mode = m; error = null; info = null }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().imePadding().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(28.dp))
        Image(painterResource(R.drawable.logo), null, Modifier.size(96.dp).clip(RoundedCornerShape(24.dp)))
        Spacer(Modifier.height(14.dp))
        Text("Clefplay", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
        Text("Music on every screen", color = TextSub)
        Spacer(Modifier.height(26.dp))
        Column(Modifier.fillMaxWidth().graphicsLayer { alpha = rise; translationY = (1f - rise) * 60f }.glass(RoundedCornerShape(28.dp)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (mode == "verify") {
                Text("Confirm your email", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text("We sent a confirmation link to $email. Tap it on this phone and Clefplay opens already signed in. You can also open it in a browser and then log in.",
                    color = TextSub, textAlign = TextAlign.Center, fontSize = 14.sp)
            } else {
                Text(when (mode) { "signup" -> "Create an account"; "reset" -> "Reset the password"; else -> "Log in to continue" }, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            if (!Config.configured) Card(Modifier.fillMaxWidth().padding(bottom = 12.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF4A1620))) {
                Text("Setup needed: add the Supabase URL and key in core/…/Config.kt, then rebuild.", Modifier.padding(14.dp), fontSize = 13.sp, color = Color.White)
            }
            if (mode == "signup") OutlinedTextField(name, { name = it.take(40) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
            if (mode != "verify") {
                OutlinedTextField(email, { email = it.trim() }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), shape = RoundedCornerShape(16.dp))
            }
            if (mode == "login" || mode == "signup") OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), shape = RoundedCornerShape(16.dp),
                trailingIcon = { IconButton({ show = !show }) { Icon(if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Show password") } })
            if (mode == "login") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(remember, { remember = it })
                    Text("Remember me", color = TextSub, fontSize = 14.sp)
                    Spacer(Modifier.weight(1f))
                    TextButton({ switchTo("reset") }) { Text("Forgot password?") }
                }
            }
            error?.let { Text(it, color = Color(0xFFFF8A8A), modifier = Modifier.padding(top = 8.dp), textAlign = TextAlign.Center) }
            info?.let { Text(it, modifier = Modifier.padding(top = 8.dp), textAlign = TextAlign.Center) }
            Spacer(Modifier.height(16.dp))
            Button({
                if (mode == "verify") {
                    busy = true; error = null; info = null
                    scope.launch { val r = Repo.resendConfirmation(email); busy = false; if (r.ok) info = r.message else error = r.message }
                    return@Button
                }
                val v = valid()
                if (v != null) { error = v; info = null; return@Button }
                busy = true; error = null; info = null
                scope.launch {
                    val r = when (mode) {
                        "signup" -> Repo.signUp(email, password, name)
                        "reset" -> Repo.resetPassword(email)
                        else -> Repo.signIn(email, password, remember)
                    }
                    busy = false
                    if (!r.ok) {
                        error = r.message
                        if (mode == "login" && r.message?.contains("confirm", true) == true) mode = "verify"
                    } else if (mode == "signup" && r.message != null) {
                        mode = "verify"; info = null
                    } else info = r.message
                }
            }, Modifier.fillMaxWidth().height(54.dp).pressScale(), enabled = !busy, shape = RoundedCornerShape(16.dp)) {
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
                else Text(when (mode) { "signup" -> "Create account"; "reset" -> "Send reset link"; "verify" -> "Send the email again"; else -> "Log in" }, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.height(10.dp))
            if (mode == "verify") TextButton({ switchTo("login") }) { Text("I have confirmed. Log in") }
            else Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (mode == "login") "New to Clefplay?" else "Already have an account?", color = TextSub)
                TextButton({ switchTo(if (mode == "login") "signup" else "login") }) { Text(if (mode == "login") "Sign up" else "Log in") }
            }
        }
    }
}
