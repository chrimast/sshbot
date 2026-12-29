/*
 * ConnectBot: simple, powerful, open-source SSH client for Android
 * Copyright 2025-2026 Kenny Root
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.connectbot.ui.screens.hosteditor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import kotlinx.coroutines.launch
import org.connectbot.BuildConfig
import org.connectbot.R
import org.connectbot.data.EntityIds
import org.connectbot.data.entity.ColorScheme
import org.connectbot.data.entity.Host
import org.connectbot.data.entity.HostCryptoConfig
import org.connectbot.data.entity.Profile
import org.connectbot.data.entity.Pubkey
import org.connectbot.data.entity.TelnetEchoMode
import org.connectbot.data.entity.TelnetNegotiationMode
import org.connectbot.data.entity.TelnetNewlinePolicy
import org.connectbot.data.entity.TelnetNonBinaryPolicy
import org.connectbot.data.keyboard.KeyboardDraft
import org.connectbot.sshlib.AlgorithmCategory
import org.connectbot.sshlib.SshCryptoPolicy
import org.connectbot.ui.LocalTerminalManager
import org.connectbot.ui.PreviewScreen
import org.connectbot.ui.common.findColorOption
import org.connectbot.ui.common.FlagIcon
import org.connectbot.ui.common.getIconColors
import org.connectbot.ui.common.getLocalizedColorSchemeDescription
import org.connectbot.ui.common.getLocalizedFontDisplayName
import org.connectbot.ui.common.InputFieldShape
import org.connectbot.ui.screens.hostlist.ConnectionState
import org.connectbot.ui.theme.ConnectBotTheme
import org.connectbot.util.HostConstants
import org.connectbot.util.LocalFontProvider
import org.connectbot.util.TerminalFont
import org.connectbot.util.titleRes
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostEditorScreen(
    onNavigateBack: () -> Unit,
    onNavigateToProfile: (UUID) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToAutomation: (UUID) -> Unit = {},
    viewModel: HostEditorViewModel = hiltViewModel(),
    onNavigateToKnownHosts: (UUID) -> Unit = {},
    reviewCryptoPolicy: Boolean = false,
    attempt: String = "",
) {
    val uiState by viewModel.uiState.collectAsState()
    val keyboardDraft by viewModel.keyboardDraft.collectAsState()
    val automationDraft by viewModel.automationDraft.collectAsState()
    val automationMacros by viewModel.automationMacros.collectAsState()
    var showDraftAutomation by rememberSaveable { mutableStateOf(false) }
    if (showDraftAutomation) {
        KeyboardWorkflowDialog(onDismiss = { showDraftAutomation = false }) {
            AutomationEditorScreen(
                onNavigateBack = { showDraftAutomation = false },
                draftHostId = viewModel.draftHostId,
                initialActions = automationDraft?.let(AutomationDraftCodec::decode).orEmpty(),
                initialMacros = automationMacros,
                onApplyDraft = { actions, macros ->
                    viewModel.updateAutomationDraft(actions, macros)
                    showDraftAutomation = false
                },
            )
        }
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(viewModel) {
        viewModel.refreshAlgorithms()
        onPauseOrDispose { }
    }

    val manager = LocalTerminalManager.current
    fun currentSuggestion(): HostCryptoConfig? {
        if (attempt.isEmpty()) return null
        val bridge = manager?.bridgesFlow?.value?.firstOrNull { it.notificationSessionId == attempt } ?: return null
        return bridge.transport?.legacyMismatch?.takeIf {
            it.target.id == uiState.hostId && it.target.hostname == uiState.hostname && it.target.port == uiState.port.toIntOrNull()
        }?.suggestion
    }

    HostEditorScreenContent(
        hostId = uiState.hostId,
        suggestion = currentSuggestion(),
        onApplySuggestion = { currentSuggestion()?.let(viewModel::updateCrypto) },
        reviewCryptoPolicy = reviewCryptoPolicy,
        onCryptoChange = viewModel::updateCrypto,
        onResolveCrypto = viewModel::resolveCrypto,
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onNavigateToKnownHosts = onNavigateToKnownHosts,
        onNicknameChange = viewModel::updateNickname,
        onNicknameFocusChange = viewModel::onNicknameFocusChanged,
        onProtocolChange = viewModel::updateProtocol,
        onCancelMoshInstall = viewModel::cancelMoshInstall,
        onUsernameChange = viewModel::updateUsername,
        onHostnameChange = viewModel::updateHostname,
        onPortChange = viewModel::updatePort,
        onColorChange = viewModel::updateColor,
        onPubkeyChange = viewModel::updatePubkeyId,
        onProfileChange = viewModel::updateProfileId,
        onNavigateToProfile = onNavigateToProfile,
        onUseAuthAgentChange = viewModel::updateUseAuthAgent,
        onCompressionChange = viewModel::updateCompression,
        onWantSessionChange = viewModel::updateWantSession,
        onStayConnectedChange = viewModel::updateStayConnected,
        onQuickDisconnectChange = viewModel::updateQuickDisconnect,
        onEditAutomation = { if (uiState.hostId == EntityIds.NONE) showDraftAutomation = true else onNavigateToAutomation(uiState.hostId) },
        keyboardContent = {
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            Text(
                text = stringResource(R.string.profile_editor_section_terminal),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            KeyboardLayoutSelector(
                selected = uiState.keyboardLayoutId,
                onSelect = viewModel::updateKeyboardLayoutId,
                inheritedId = uiState.availableProfiles.find { it.id == (uiState.profileId ?: EntityIds.DEFAULT_PROFILE) }?.keyboardLayoutId,
                source = uiState.availableProfiles.find { it.id == (uiState.profileId ?: EntityIds.DEFAULT_PROFILE) }?.let { stringResource(R.string.keyboard_from_profile, it.name) },
                ownerName = uiState.nickname.ifBlank { uiState.hostname },
                pendingDraft = keyboardDraft,
                onDraft = viewModel::updateKeyboardDraft,
                showInCard = false,
            )
        },
        onJumpHostChange = viewModel::updateJumpHostId,
        onIpVersionChange = viewModel::updateIpVersion,
        onTelnetEchoModeChange = viewModel::updateTelnetEchoMode,
        onTelnetNegotiationModeChange = viewModel::updateTelnetNegotiationMode,
        onTelnetNonBinaryPolicyChange = viewModel::updateTelnetNonBinaryPolicy,
        onTelnetNewlinePolicyChange = viewModel::updateTelnetNewlinePolicy,
        onPasswordChange = viewModel::updatePassword,
        onClearPassword = viewModel::clearSavedPassword,
        onMoshPortChange = viewModel::updateMoshPort,
        onMoshNetworkTimeoutChange = viewModel::updateMoshNetworkTimeout,
        onMoshServerChange = viewModel::updateMoshServer,
        onLocaleChange = viewModel::updateLocale,
        onSaveHost = viewModel::saveHost,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostEditorScreenContent(
    hostId: UUID,
    uiState: HostEditorUiState,
    onNavigateBack: () -> Unit,
    onNicknameChange: (String) -> Unit,
    onNicknameFocusChange: (Boolean) -> Unit,
    onProtocolChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onHostnameChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onColorChange: (String) -> Unit,
    onPubkeyChange: (UUID) -> Unit,
    onProfileChange: (UUID?) -> Unit,
    onNavigateToProfile: (UUID) -> Unit,
    onUseAuthAgentChange: (String) -> Unit,
    onCompressionChange: (Boolean) -> Unit,
    onWantSessionChange: (Boolean) -> Unit,
    onStayConnectedChange: (Boolean) -> Unit,
    onQuickDisconnectChange: (Boolean) -> Unit,
    onEditAutomation: () -> Unit,
    onJumpHostChange: (UUID?) -> Unit,
    onIpVersionChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onClearPassword: () -> Unit,
    onSaveHost: suspend () -> Boolean,
    modifier: Modifier = Modifier,
    keyboardContent: @Composable () -> Unit = {},
    onCryptoChange: (HostCryptoConfig) -> Unit = {},
    onResolveCrypto: suspend (HostCryptoConfig) -> SshCryptoPolicy? = { null },
    onCancelMoshInstall: () -> Unit = {},
    onTelnetEchoModeChange: (TelnetEchoMode) -> Unit = {},
    onTelnetNegotiationModeChange: (TelnetNegotiationMode) -> Unit = {},
    onTelnetNonBinaryPolicyChange: (TelnetNonBinaryPolicy) -> Unit = {},
    onTelnetNewlinePolicyChange: (TelnetNewlinePolicy) -> Unit = {},
    onMoshPortChange: (String) -> Unit = {},
    onMoshNetworkTimeoutChange: (String) -> Unit = {},
    onMoshServerChange: (String) -> Unit = {},
    onLocaleChange: (String) -> Unit = {},
    onNavigateToKnownHosts: (UUID) -> Unit = {},
    reviewCryptoPolicy: Boolean = false,
    suggestion: HostCryptoConfig? = null,
    onApplySuggestion: () -> Unit = {},
) {
    var suggestionDismissed by rememberSaveable(hostId) { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.error) {
        uiState.error?.let { snackbarHostState.showSnackbar(it, withDismissAction = true) }
    }
    var showProtocolMenu by remember { mutableStateOf(false) }
    var expandedMode = true
    var showAdvanced by remember { mutableStateOf(false) }
    val protocols = listOf("ssh", "telnet", "local")
    val canSave = if (expandedMode) {
        uiState.protocol == "local" || uiState.hostname.isNotBlank()
    } else {
        uiState.quickConnect.isNotBlank()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (hostId == -1L) {
                            stringResource(R.string.hostpref_add_host)
                        } else {
                            stringResource(R.string.hostpref_setting_title)
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.button_navigate_up),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            SaveEditorFab(
                visible = uiState.hasUnsavedChanges && canSave,
                isSaving = uiState.isSaving,
                contentDescription = stringResource(
                    if (hostId == -1L) R.string.hostpref_add_host else R.string.hostpref_save_host,
                ),
                onClick = {
                    coroutineScope.launch {
                        if (onSaveHost(expandedMode)) {
                            onNavigateBack()
                        },
                        modifier = Modifier.testTag("add_host_button"),
                        enabled = uiState.protocol == "local" || uiState.hostname.isNotBlank(),
                    ) {
                        Text(stringResource(if (hostId == -1L) R.string.hostpref_add_host else R.string.hostpref_save_host))
                    }
                },
                modifier = Modifier.testTag("add_host_button"),
            )
        },
        snackbarHostState = snackbarHostState,
        saveModifier = Modifier.testTag("add_host_button"),
        modifier = modifier,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                .imePadding(),
        ) {
            // Nickname
            OutlinedTextField(
                shape = InputFieldShape,
                value = uiState.nickname,
                onValueChange = { onNicknameChange(it, expandedMode) },
                label = { Text(stringResource(R.string.hostpref_nickname_title)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            // Protocol selector
            ExposedDropdownMenuBox(
                expanded = showProtocolMenu,
                onExpandedChange = { showProtocolMenu = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            ) {
                    OutlinedTextField(
                        shape = InputFieldShape,
                        value = uiState.protocol,
                        onValueChange = {},
                        label = { Text(stringResource(R.string.protocol_spinner_label)) },
                        readOnly = true,
                        singleLine = true,
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = showProtocolMenu)
                        },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                    )

                    ExposedDropdownMenu(
                        expanded = showProtocolMenu,
                        onDismissRequest = { showProtocolMenu = false },
                        shape = InputFieldShape,
                    ) {
                        protocols.forEach { protocol ->
                            DropdownMenuItem(
                                text = { Text(protocol) },
                                onClick = {
                                    onProtocolChange(protocol)
                                    showProtocolMenu = false
                                },
                                contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                            )
                        }
                    }
                }

                // Only show username, hostname, and port for non-local protocols
                if (uiState.protocol != "local") {
                    OutlinedTextField(
                        shape = InputFieldShape,
                        value = uiState.username,
                        onValueChange = onUsernameChange,
                        label = { Text(stringResource(R.string.hostpref_username_title)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        singleLine = true,
                    )

                    OutlinedTextField(
                        shape = InputFieldShape,
                        value = uiState.hostname,
                        onValueChange = onHostnameChange,
                        label = { Text(stringResource(R.string.hostpref_hostname_title)) },
                        isError = uiState.hostname.isBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        singleLine = true,
                    )

                    OutlinedTextField(
                        shape = InputFieldShape,
                        value = uiState.port,
                        onValueChange = onPortChange,
                        label = { Text(stringResource(R.string.hostpref_port_title)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        singleLine = true,
                    )

                if (showAdvancedOptions) {
                    // IP version selector (disabled for literal IP addresses)
                    IpVersionSelector(
                        ipVersion = uiState.ipVersion,
                        hostname = uiState.hostname,
                        onIpVersionSelect = onIpVersionChange,
                        modifier = Modifier.padding(top = 4.dp),
                    )

                    // Save password section (SSH only)
                    if (uiState.protocol == "ssh") {
                        OutlinedTextField(
                            shape = InputFieldShape,
                            value = uiState.password,
                            onValueChange = onPasswordChange,
                            label = {
                                Text(
                                    if (uiState.hasExistingPassword && uiState.password.isEmpty()) {
                                        stringResource(R.string.hostpref_password_unchanged)
                                    } else {
                                        stringResource(R.string.hostpref_password_title)
                                    },
                                )
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            singleLine = true,
                        )

                        if (uiState.hasExistingPassword) {
                            TextButton(
                                onClick = onClearPassword,
                                modifier = Modifier.padding(top = 4.dp),
                            ) {
                                Text(stringResource(R.string.hostpref_clear_password))
                            }
                        }
                    }
                }
            // Color selector
            ColorSelector(
                selectedColor = uiState.color,
                onColorSelect = onColorChange,
            )

            // Pubkey selector
            PubkeySelector(
                pubkeyId = uiState.pubkeyId,
                availablePubkeys = uiState.availablePubkeys,
                onPubkeySelect = onPubkeyChange,
            )

            // Jump host selector (only for SSH protocol)
            if (uiState.protocol == "ssh") {
                JumpHostSelector(
                    jumpHostId = uiState.jumpHostId,
                    availableJumpHosts = uiState.availableJumpHosts,
                    onJumpHostSelect = onJumpHostChange,
                )
            }

            Spacer(modifier = Modifier.padding(vertical = 6.dp))

            // Advanced options toggle
            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        if (showAdvanced) R.string.host_editor_hide_advanced
                        else R.string.host_editor_show_advanced,
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = stringResource(R.string.expand),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            if (showAdvanced) {
            // Profile selector (terminal style)
            ProfileSelector(
                profileId = uiState.profileId,
                availableProfiles = uiState.availableProfiles,
                onProfileSelect = onProfileChange,
            )

            // SSH Auth agent
            SwitchPreference(
                title = stringResource(R.string.hostpref_authagent_title),
                checked = uiState.useAuthAgent != "no",
                onCheckedChange = { checked ->
                    onUseAuthAgentChange(if (checked) "yes" else "no")
                },
            )

            if (uiState.useAuthAgent != "no") {
                SwitchPreference(
                    title = stringResource(R.string.hostpref_authagent_title),
                    checked = uiState.useAuthAgent != "no",
                    onCheckedChange = { checked ->
                        onUseAuthAgentChange(if (checked) "yes" else "no")
                    },
                )

                if (uiState.useAuthAgent != "no") {
                    SwitchPreference(
                        title = stringResource(R.string.hostpref_authagent_with_confirmation),
                        checked = uiState.useAuthAgent == "confirm",
                        onCheckedChange = { checked ->
                            onUseAuthAgentChange(if (checked) "confirm" else "yes")
                        },
                    )
                }
            }

            // Compression
            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            SwitchPreference(
                title = stringResource(R.string.hostpref_compression_title),
                summary = stringResource(R.string.hostpref_compression_summary),
                checked = uiState.compression,
                onCheckedChange = onCompressionChange,
            )

            // Address-family overrides are less common than authentication and routing settings.
            if (showAdvancedOptions && usesSsh) {
                // IP version selector (disabled for literal IP addresses)
                IpVersionSelector(
                    ipVersion = uiState.ipVersion,
                    hostname = uiState.hostname,
                    onIpVersionSelect = onIpVersionChange,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            // Want session
            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            SwitchPreference(
                title = stringResource(R.string.hostpref_wantsession_title),
                summary = stringResource(R.string.hostpref_wantsession_summary),
                checked = uiState.wantSession,
                onCheckedChange = onWantSessionChange,
            )

            // Stay connected
            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            SwitchPreference(
                title = stringResource(R.string.hostpref_stayconnected_title),
                summary = stringResource(R.string.hostpref_stayconnected_summary),
                checked = uiState.stayConnected,
                onCheckedChange = onStayConnectedChange,
            )

            // Quick disconnect
            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            SwitchPreference(
                title = stringResource(R.string.hostpref_quickdisconnect_title),
                summary = stringResource(R.string.hostpref_quickdisconnect_summary),
                checked = uiState.quickDisconnect,
                onCheckedChange = onQuickDisconnectChange,
            )

            keyboardContent()

            // Post-login automation
            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            OutlinedTextField(
                shape = InputFieldShape,
                value = uiState.postLogin,
                onValueChange = onPostLoginChange,
                label = { Text(stringResource(R.string.hostpref_postlogin_title)) },
                supportingText = { Text(stringResource(R.string.hostpref_postlogin_summary)) },
                minLines = 3,
                maxLines = 8,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            )
            }
        }
    }

    if (uiState.isMoshInstalling) {
        MoshInstallProgressDialog(
            onDismissRequest = onCancelMoshInstall,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorSelector(
    selectedColor: String,
    onColorSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val iconColors = getIconColors()

    // Find the display name for the selected color — use iconColors (localized) not findColorOption
    val selectedDisplayName = iconColors.find { it.countryCode == selectedColor }?.localizedName
        ?: findColorOption(selectedColor)?.countryCode
        ?: selectedColor

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier.fillMaxWidth().padding(top = 4.dp),
    ) {
        OutlinedTextField(
            shape = InputFieldShape,
            value = selectedDisplayName,
            onValueChange = {},
            label = { Text(stringResource(R.string.hostpref_color_title)) },
            readOnly = true,
            singleLine = true,
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = InputFieldShape,
        ) {
                iconColors.forEach { color ->
                    DropdownMenuItem(
                        text = { Text(color.localizedName) },
                        leadingIcon = {
                            FlagIcon(
                                colorValue = color.countryCode,
                                borderColor = Color.Transparent,
                                connectionState = ConnectionState.UNKNOWN,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                        onClick = {
                            onColorSelect(color.countryCode)
                            expanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    )
                }
            }
    }
}

@Composable
private fun FontSizeSelector(
    fontSize: Int,
    onFontSizeChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val sliderState = rememberSliderState(value = fontSize.toFloat(), trackRange = 8f..32f)
    sliderState.value = fontSize.toFloat()

    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.hostpref_fontsize_title),
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            modifier = Modifier.padding(bottom = 4.dp),
        )
        if (!enabled) {
            Text(
                text = stringResource(R.string.profile_controlled_setting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Slider(
                state = sliderState,
                onValueChange = { onFontSizeChange(it.toInt()) },
                enabled = enabled,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = fontSize.toString(),
                modifier = Modifier.padding(start = 16.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FontFamilySelector(
    fontFamily: String?,
    customFonts: List<String>,
    localFonts: List<Pair<String, String>>,
    onFontFamilySelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }

    // Build options: "Use Default" + preset fonts + custom fonts (if available) + local fonts
    // Only show downloadable preset fonts if Google Play Services is available
    val presetOptions = if (BuildConfig.HAS_DOWNLOADABLE_FONTS) {
        TerminalFont.entries.map { it.displayName to it.name }
    } else {
        // In OSS builds, only show System Default (which doesn't require download)
        listOf(TerminalFont.SYSTEM_DEFAULT.displayName to TerminalFont.SYSTEM_DEFAULT.name)
    }
    val customOptions = if (BuildConfig.HAS_DOWNLOADABLE_FONTS) {
        customFonts.map { it to TerminalFont.createCustomFontValue(it) }
    } else {
        emptyList()
    }
    val localOptions = localFonts.map { (displayName, fileName) ->
        displayName to LocalFontProvider.createLocalFontValue(fileName)
    }
    val allOptions = listOf(stringResource(R.string.font_use_default) to null) + presetOptions + customOptions + localOptions

    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.hostpref_fontfamily_title),
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            modifier = Modifier.padding(bottom = 4.dp),
        )
        if (!enabled) {
            Text(
                text = stringResource(R.string.profile_controlled_setting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        ExposedDropdownMenuBox(
            expanded = expanded && enabled,
            onExpandedChange = { if (enabled) expanded = it },
        ) {
            OutlinedTextField(
                shape = InputFieldShape,
                value = if (fontFamily == null) {
                    stringResource(R.string.font_use_default)
                } else {
                    getLocalizedFontDisplayName(fontFamily)
                },
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                enabled = enabled,
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled)
                },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
            )

            ExposedDropdownMenu(
                expanded = expanded && enabled,
                onDismissRequest = { expanded = false },
                shape = InputFieldShape,
            ) {
                allOptions.forEach { (label, value) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            onFontFamilySelect(value)
                            expanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorSchemeSelector(
    colorSchemeId: UUID,
    availableSchemes: List<ColorScheme>,
    onColorSchemeSelect: (UUID) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.hostpref_colorscheme_title),
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            modifier = Modifier.padding(bottom = 4.dp),
        )
        if (!enabled) {
            Text(
                text = stringResource(R.string.profile_controlled_setting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        ExposedDropdownMenuBox(
            expanded = expanded && enabled,
            onExpandedChange = { if (enabled) expanded = it },
        ) {
            OutlinedTextField(
                shape = InputFieldShape,
                value = availableSchemes.find { it.id == colorSchemeId }?.name ?: stringResource(R.string.colorscheme_default),
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                enabled = enabled,
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
            )

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                shape = InputFieldShape,
            ) {
                availableSchemes.forEach { scheme ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(scheme.name)
                                val localizedDescription = getLocalizedColorSchemeDescription(scheme)
                                if (localizedDescription.isNotBlank()) {
                                    Text(
                                        text = localizedDescription,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        onClick = {
                            onColorSchemeSelect(scheme.id)
                            expanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PubkeySelector(
    pubkeyId: UUID,
    availablePubkeys: List<Pubkey>,
    onPubkeySelect: (UUID) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    // Build options list: first the default options, then individual keys
    val defaultOptions = listOf(
        stringResource(R.string.list_pubkeyids_any) to HostConstants.PUBKEYID_ANY,
        stringResource(R.string.list_pubkeyids_none) to HostConstants.PUBKEYID_NEVER,
    )

    val pubkeyOptions = availablePubkeys.map { pubkey ->
        pubkey.nickname to pubkey.id
    }

    val allOptions = defaultOptions + pubkeyOptions

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier.fillMaxWidth().padding(top = 4.dp),
    ) {
        OutlinedTextField(
            shape = InputFieldShape,
            value = when (pubkeyId) {
                -1L -> stringResource(R.string.list_pubkeyids_any)
                -2L -> stringResource(R.string.list_pubkeyids_none)
                else -> {
                    val selectedPubkey = availablePubkeys.find { it.id == pubkeyId }
                    selectedPubkey?.nickname ?: stringResource(R.string.pubkey_unknown)
                }
            },
            onValueChange = {},
            label = { Text(stringResource(R.string.hostpref_pubkeyid_title)) },
            readOnly = true,
            singleLine = true,
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = InputFieldShape,
        ) {
            allOptions.forEach { (label, id) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onPubkeySelect(id)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileSelector(
    profileId: UUID?,
    availableProfiles: List<Profile>,
    onProfileSelect: (UUID?) -> Unit,
    onEditProfile: (UUID) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier.fillMaxWidth().padding(top = 4.dp),
    ) {
        OutlinedTextField(
            shape = InputFieldShape,
            value = when {
                profileId == null -> stringResource(R.string.hostpref_profile_none)
                else -> {
                    val selectedProfile = availableProfiles.find { it.id == profileId }
                    selectedProfile?.name ?: stringResource(R.string.hostpref_profile_none)
                }
            },
            onValueChange = {},
            label = { Text(stringResource(R.string.hostpref_profile_title)) },
            supportingText = { Text(stringResource(R.string.hostpref_profile_summary)) },
            readOnly = true,
            singleLine = true,
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = InputFieldShape,
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.hostpref_profile_none)) },
                onClick = {
                    onProfileSelect(null)
                    expanded = false
                },
                contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
            )
            availableProfiles.forEach { profile ->
                DropdownMenuItem(
                    text = { Text(profile.name) },
                    onClick = {
                        onProfileSelect(profile.id)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
        if (profileId != null && availableProfiles.any { it.id == profileId }) {
            TextButton(onClick = { onEditProfile(profileId) }) {
                Text(stringResource(R.string.hostpref_profile_edit))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IpVersionSelector(
    ipVersion: String,
    hostname: String,
    onIpVersionSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    val isLiteralIp = HostConstants.isIpAddress(hostname)
    val isIpv4 = HostConstants.isIpv4Address(hostname)
    val isIpv6 = HostConstants.isIpv6Address(hostname)

    val options = listOf(
        HostConstants.IPVERSION_IPV4_AND_IPV6 to stringResource(R.string.ipversion_auto),
        HostConstants.IPVERSION_IPV4_ONLY to stringResource(R.string.ipversion_ipv4),
        HostConstants.IPVERSION_IPV6_ONLY to stringResource(R.string.ipversion_ipv6),
    )

    val displayLabel = when {
        isIpv4 -> stringResource(R.string.ipversion_ipv4)

        isIpv6 -> stringResource(R.string.ipversion_ipv6)

        else -> options.find { it.first == ipVersion }?.second
            ?: stringResource(R.string.ipversion_auto)
    }

    ExposedDropdownMenuBox(
        expanded = expanded && !isLiteralIp,
        onExpandedChange = { if (!isLiteralIp) expanded = it },
        modifier = modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            shape = InputFieldShape,
            value = displayLabel,
            onValueChange = {},
            label = { Text(stringResource(R.string.hostpref_ipversion_title)) },
            readOnly = true,
            enabled = !isLiteralIp,
            singleLine = true,
            trailingIcon = {
                if (!isLiteralIp) {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                }
            },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )

        ExposedDropdownMenu(
            expanded = expanded && !isLiteralIp,
            onDismissRequest = { expanded = false },
            shape = InputFieldShape,
        ) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onIpVersionSelect(value)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JumpHostSelector(
    jumpHostId: UUID?,
    availableJumpHosts: List<Host>,
    onJumpHostSelect: (UUID?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier.fillMaxWidth().padding(top = 4.dp),
    ) {
        OutlinedTextField(
            shape = InputFieldShape,
            value = when {
                jumpHostId == null || jumpHostId <= 0 -> stringResource(R.string.list_jumphost_none)
                else -> {
                    val selectedHost = availableJumpHosts.find { it.id == jumpHostId }
                    selectedHost?.nickname ?: stringResource(R.string.list_jumphost_none)
                }
            },
            onValueChange = {},
            label = { Text(stringResource(R.string.hostpref_jumphost_title)) },
            supportingText = { Text(stringResource(R.string.hostpref_jumphost_summary)) },
            readOnly = true,
            singleLine = true,
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = InputFieldShape,
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.list_jumphost_none)) },
                onClick = {
                    onJumpHostSelect(null)
                    expanded = false
                },
                contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
            )
            availableJumpHosts.forEach { host ->
                DropdownMenuItem(
                    text = { Text(host.nickname) },
                    onClick = {
                        onJumpHostSelect(host.id)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DelKeySelector(
    delKey: String,
    onDelKeySelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val options = listOf("del", "backspace")

    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.hostpref_delkey_title),
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            modifier = Modifier.padding(bottom = 4.dp),
        )
        if (!enabled) {
            Text(
                text = stringResource(R.string.profile_controlled_setting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        ExposedDropdownMenuBox(
            expanded = expanded && enabled,
            onExpandedChange = { if (enabled) expanded = it },
        ) {
            OutlinedTextField(
                shape = InputFieldShape,
                value = delKey,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                enabled = enabled,
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled)
                },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
            )

            ExposedDropdownMenu(
                expanded = expanded && enabled,
                onDismissRequest = { expanded = false },
                shape = InputFieldShape,
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onDelKeySelect(option)
                            expanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EncodingSelector(
    encoding: String,
    onEncodingSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val encodings = listOf("UTF-8", "ISO-8859-1", "US-ASCII", "Windows-1252")

    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.hostpref_encoding_title),
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            modifier = Modifier.padding(bottom = 4.dp),
        )
        if (!enabled) {
            Text(
                text = stringResource(R.string.profile_controlled_setting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        ExposedDropdownMenuBox(
            expanded = expanded && enabled,
            onExpandedChange = { if (enabled) expanded = it },
        ) {
            OutlinedTextField(
                shape = InputFieldShape,
                value = encoding,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                enabled = enabled,
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled)
                },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
            )

            ExposedDropdownMenu(
                expanded = expanded && enabled,
                onDismissRequest = { expanded = false },
                shape = InputFieldShape,
            ) {
                encodings.forEach { enc ->
                    DropdownMenuItem(
                        text = { Text(enc) },
                        onClick = {
                            onEncodingSelect(enc)
                            expanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    )
                }
            }
        }
    }
}

@Composable
private fun SwitchPreference(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@PreviewScreen
@Composable
private fun HostEditorScreenPreview() {
    ConnectBotTheme {
        HostEditorScreenContent(
            hostId = UUID(0, 1),
            uiState = HostEditorUiState(
                hostId = UUID(0, 1),
                nickname = "Production Server",
                protocol = "ssh",
                username = "admin",
                hostname = "prod.example.com",
                port = "22",
                color = "blue",
                pubkeyId = HostConstants.PUBKEYID_ANY,
                availablePubkeys = listOf(
                    Pubkey(
                        id = UUID(0, 1),
                        nickname = "My SSH Key",
                        type = "rsa",
                        privateKey = byteArrayOf(),
                        publicKey = byteArrayOf(),
                        encrypted = false,
                        startup = false,
                        confirmation = false,
                        createdDate = System.currentTimeMillis(),
                    ),
                ),
                useAuthAgent = "yes",
                compression = true,
                wantSession = true,
                stayConnected = false,
                quickDisconnect = false,
                automationCount = 1,
            ),
            onNavigateBack = {},
            onNicknameChange = {},
            onNicknameFocusChange = {},
            onProtocolChange = {},
            onUsernameChange = {},
            onHostnameChange = {},
            onPortChange = {},
            onColorChange = {},
            onPubkeyChange = {},
            onProfileChange = {},
            onNavigateToProfile = {},
            onUseAuthAgentChange = {},
            onCompressionChange = {},
            onWantSessionChange = {},
            onStayConnectedChange = {},
            onQuickDisconnectChange = {},
            onEditAutomation = {},
            onJumpHostChange = {},
            onIpVersionChange = {},
            onPasswordChange = {},
            onClearPassword = {},
            onSaveHost = { true },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> TelnetOptionSelector(
    label: String,
    summary: String,
    value: T,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        OutlinedTextField(
            value = options.first { it.first == value }.second,
            onValueChange = {},
            label = { Text(label) },
            supportingText = { Text(summary) },
            readOnly = true,
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (option, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}
