package com.membermanage.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.membermanage.app.ui.AppViewModelFactory
import com.membermanage.app.ui.AuthViewModel
import com.membermanage.app.ui.WorkspaceViewModel
import com.membermanage.app.ui.navigation.MemberManageRoot
import com.membermanage.app.ui.theme.MemberManageTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as MemberManageApp).container
        val factory = AppViewModelFactory(appContainer)

        setContent {
            MemberManageTheme {
                val authViewModel: AuthViewModel = viewModel(factory = factory)
                val workspaceViewModel: WorkspaceViewModel = viewModel(factory = factory)
                MemberManageRoot(
                    authViewModel = authViewModel,
                    workspaceViewModel = workspaceViewModel
                )
            }
        }
    }
}
