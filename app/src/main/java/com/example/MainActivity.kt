package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.data.ExternalXtreamSession
import com.example.ui.PanelAppShell
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.ExternalXtreamScreen
import com.example.ui.theme.XtreamCoreTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            XtreamCoreTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
private fun AppNavigation() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var externalSession by remember { mutableStateOf<ExternalXtreamSession?>(null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val ext = externalSession
    val user = currentUser
    when {
        ext != null -> {
            ExternalXtreamScreen(
                session = ext,
                onSignOut = { externalSession = null }
            )
        }
        user == null -> {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onExternalLoginSuccess = { session -> externalSession = session }
            )
        }
        else -> {
            key(user.uid) {
                PanelAppShell(
                    currentUserId = user.uid,
                    userName = user.displayName,
                    userEmail = user.email
                )
            }
        }
    }
}
