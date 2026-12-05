package com.stealzalut.mobile.ui.screens

import com.stealzalut.mobile.ui.screens.guide.FeatureGuideScreen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.stealzalut.mobile.ui.theme.icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.ui.navigation.AppDestination
import com.stealzalut.mobile.ui.viewmodel.StealZaLutViewModel
import com.stealzalut.mobile.core.diagnostics.DiagnosticUiEvents

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainColorGradingScreen(
    viewModel: StealZaLutViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showExitEditorConfirmDialog by remember { mutableStateOf(false) }
    var showExitStudioConfirmDialog by remember { mutableStateOf(false) }
    var showMaintenanceMonitor by remember { mutableStateOf(false) }

    // Intercept hardware/gesture Back to preserve unsaved drafts and prevent accidental exits
    val isEditorWithPhoto = uiState.currentDestination == AppDestination.EDITOR && uiState.editorSourceBitmap != null
    val isStudioWithPhoto = uiState.currentDestination == AppDestination.STUDIO && uiState.sourceBitmap != null
    val isStudioWizardOngoing = uiState.currentDestination == AppDestination.STUDIO && uiState.wizardStep > 1
    val isNotStudio = uiState.currentDestination != AppDestination.STUDIO

    BackHandler(enabled = showMaintenanceMonitor) {
        showMaintenanceMonitor = false
    }

    BackHandler(enabled = isEditorWithPhoto || isStudioWithPhoto || isNotStudio) {
        when {
            isEditorWithPhoto -> {
                showExitEditorConfirmDialog = true
            }
            uiState.currentDestination == AppDestination.GUIDE -> {
                viewModel.navigateBackFromGuide()
            }
            isStudioWizardOngoing -> {
                if (uiState.wizardStep == com.stealzalut.mobile.core.AppConstants.STEP_5_RESULT) {
                    viewModel.setWizardStep(com.stealzalut.mobile.core.AppConstants.STEP_3_PARAMS)
                } else {
                    viewModel.setWizardStep(uiState.wizardStep - 1)
                }
            }
            isStudioWithPhoto -> {
                showExitStudioConfirmDialog = true
            }
            isNotStudio -> {
                viewModel.navigateTo(AppDestination.STUDIO)
            }
        }
    }

    if (showExitEditorConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showExitEditorConfirmDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.editor_exit_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.editor_exit_dialog_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitEditorConfirmDialog = false
                        viewModel.openSaveEditingPresetDialog()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.editor_btn_save_draft),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            showExitEditorConfirmDialog = false
                            viewModel.navigateTo(AppDestination.STUDIO)
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.editor_btn_leave),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    TextButton(
                        onClick = {
                            showExitEditorConfirmDialog = false
                            viewModel.closeEditorPhoto()
                            viewModel.navigateTo(AppDestination.EDITOR)
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.editor_btn_close_image),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        )
    }

    if (showExitStudioConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showExitStudioConfirmDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.studio_exit_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.studio_exit_dialog_msg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitStudioConfirmDialog = false
                        viewModel.resetWizard()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.studio_exit_dialog_confirm),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitStudioConfirmDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    // React to user messages and errors
    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg.asString(context), duration = SnackbarDuration.Short)
            viewModel.dismissMessage()
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { err ->
            snackbarHostState.showSnackbar(err.asString(context), duration = SnackbarDuration.Long)
            viewModel.dismissMessage()
        }
    }

    LaunchedEffect(snackbarHostState) {
        DiagnosticUiEvents.events.collect { event ->
            snackbarHostState.showSnackbar(event.asString(context), duration = SnackbarDuration.Long)
        }
    }



    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            val isEditorActive = uiState.currentDestination == AppDestination.EDITOR && uiState.editorSourceBitmap != null
            val isStudioActive = uiState.currentDestination == AppDestination.STUDIO && uiState.sourceBitmap != null
            val shouldHideBottomBar = isEditorActive || isStudioActive || uiState.currentDestination == AppDestination.GUIDE

            if (!shouldHideBottomBar) {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.HorizontalDivider(
                        thickness = AppDimens.DividerThickness,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_DIVIDER_PROMINENT)
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        tonalElevation = AppDimens.SpacingNone
                    ) {
                        val iconSet = MaterialTheme.icons
                        AppDestination.entries.filter { it.isBottomBarItem }.forEach { destination ->
                            val isSelected = uiState.currentDestination == destination
                            val label = stringResource(destination.labelRes)
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.navigateTo(destination)
                                },
                                icon = {
                                    Icon(
                                        imageVector = destination.iconProvider(iconSet),
                                        contentDescription = label,
                                        modifier = Modifier.size(AppDimens.IconMedium)
                                    )
                                },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = AppConstants.OPACITY_NAV_INDICATOR),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                        if (uiState.settings.developerMode) {
                            val label = stringResource(R.string.maintenance_nav)
                            NavigationBarItem(
                                selected = showMaintenanceMonitor,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showMaintenanceMonitor = true
                                },
                                icon = {
                                    Icon(
                                        imageVector = iconSet.statusHistogram,
                                        contentDescription = label,
                                        modifier = Modifier.size(AppDimens.IconMedium)
                                    )
                                },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        fontWeight = if (showMaintenanceMonitor) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = AppConstants.OPACITY_NAV_INDICATOR),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        when (uiState.currentDestination) {
            AppDestination.STUDIO -> {
                ApplyThemeScreen(
                    viewModel = viewModel,
                    modifier = Modifier.padding(innerPadding)
                )
            }
            AppDestination.EDITOR -> {
                StandaloneEditorScreen(
                    viewModel = viewModel,
                    modifier = Modifier.padding(innerPadding)
                )
            }
            AppDestination.PROFILE -> {
                ProfileScreen(
                    viewModel = viewModel,
                    modifier = Modifier.padding(innerPadding)
                )
            }
            AppDestination.SETTINGS -> {
                SettingsScreen(
                    viewModel = viewModel,
                    modifier = Modifier.padding(innerPadding)
                )
            }
            AppDestination.GUIDE -> {
                FeatureGuideScreen(
                    onNavigateBack = { viewModel.navigateBackFromGuide() },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    if (showMaintenanceMonitor) {
        MaintenanceMonitorScreen(
            viewModel = viewModel,
            onDismiss = { showMaintenanceMonitor = false }
        )
    }
}
