package {{PACKAGE_NAME}}.ui.modes

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.BespokeEmptyState
import {{PACKAGE_NAME}}.utils.LocalStore
import {{PACKAGE_NAME}}.utils.VaultCrypto
import {{PACKAGE_NAME}}.utils.copyToClipboard
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID

private const val KEY_VAULT_ENCRYPTED_ITEMS = "vault_encrypted_items"

data class VaultEntry(
    val id: String,
    val label: String,
    val username: String,
    val secret: String,
    val notes: String = ""
)

/**
 * Mode 12: PASSWORD_VAULT (V4.0)
 * Offline PIN-protected locker backed by Android Keystore AES-256-GCM encryption.
 * Extras:
 * - `vault_pin_length`: Int (`4` or `6`, default `4`)
 * - `vault_auto_lock_sec`: Int (`0` immediate on pause, `60`, `300`; default `0`)
 * - `vault_gen_length`: Int (default `16`, clamped `8..32`)
 */
@Composable
fun PasswordVaultMode(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()

    val pinLength = remember(blueprint.modeExtrasJson) {
        if (blueprint.extraInt("vault_pin_length", 4) == 6) 6 else 4
    }
    val autoLockSec = remember(blueprint.modeExtrasJson) {
        blueprint.extraInt("vault_auto_lock_sec", 0).coerceAtLeast(0)
    }
    val defaultGenLength = remember(blueprint.modeExtrasJson) {
        blueprint.extraInt("vault_gen_length", 16).coerceIn(8, 32)
    }

    var hasPin by remember { mutableStateOf(VaultCrypto.hasPin(context)) }
    var isUnlocked by remember { mutableStateOf(false) }
    var pausedAtMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(lifecycleOwner, autoLockSec, isUnlocked) {
        val observer = LifecycleEventObserver { _, event ->
            if (!isUnlocked) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    pausedAtMs = System.currentTimeMillis()
                    if (autoLockSec == 0) {
                        isUnlocked = false
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (autoLockSec > 0 && pausedAtMs > 0L) {
                        val elapsedMs = System.currentTimeMillis() - pausedAtMs
                        if (elapsedMs >= autoLockSec * 1000L) {
                            isUnlocked = false
                        }
                        pausedAtMs = 0L
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!hasPin || !isUnlocked) {
        VaultPinGate(
            isSetupMode = !hasPin,
            requiredLength = pinLength,
            onSuccess = { pin ->
                if (!hasPin) {
                    VaultCrypto.setPin(context, pin)
                    hasPin = true
                }
                isUnlocked = true
            },
            modifier = modifier
        )
        return
    }

    var entries by remember { mutableStateOf(loadVaultEntries(context)) }
    var revealedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showAddDialog by remember { mutableStateOf(false) }

    fun persist(updated: List<VaultEntry>) {
        entries = updated
        saveVaultEntries(context, updated)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (blueprint.showFabAddButton && blueprint.allowUserAddItems) {
                FloatingActionButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add secret")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Encrypted Vault (${entries.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = if (autoLockSec == 0) "Auto-lock: Immediate" else "Auto-lock: ${autoLockSec}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = { isUnlocked = false }) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp)
                    )
                    Text(text = "Lock")
                }
            }

            if (entries.isEmpty()) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    BespokeEmptyState(
                        icon = Icons.Rounded.Lock,
                        titleOverride = "Your Vault Is Empty",
                        subtitleOverride = "All secrets are encrypted offline with Android Keystore AES-256-GCM."
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(entries, key = { it.id }) { item ->
                        val isVisible = item.id in revealedIds
                        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Row {
                                        IconButton(onClick = {
                                            revealedIds = if (isVisible) revealedIds - item.id else revealedIds + item.id
                                        }) {
                                            Icon(
                                                imageVector = if (isVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = "Toggle visibility"
                                            )
                                        }
                                        IconButton(onClick = {
                                            persist(entries.filterNot { it.id == item.id })
                                        }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                                        }
                                    }
                                }

                                if (item.username.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "User: ${item.username}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (blueprint.showCopyButton) {
                                            IconButton(
                                                onClick = { context.copyToClipboard("Username", item.username) }
                                            ) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy username", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isVisible) item.secret else "••••••••••••",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (blueprint.showCopyButton) {
                                        IconButton(
                                            onClick = { context.copyToClipboard("Password", item.secret) }
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy password", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }

                                if (item.notes.isNotBlank() && isVisible) {
                                    Text(
                                        text = item.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var label by remember { mutableStateOf("") }
        var username by remember { mutableStateOf("") }
        var secret by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var genLength by remember(defaultGenLength) { mutableFloatStateOf(defaultGenLength.toFloat()) }
        var useNumbers by remember { mutableStateOf(true) }
        var useSymbols by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(text = "New Vault Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text(text = "Account / Note Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(text = "Username / Email (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = secret,
                            onValueChange = { secret = it },
                            label = { Text(text = "Password / Secret") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            secret = generateStrongPassword(
                                length = genLength.toInt(),
                                includeNumbers = useNumbers,
                                includeSymbols = useSymbols
                            )
                        }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Generate password")
                        }
                    }
                    Text(
                        text = "Generator Length: ${genLength.toInt()}",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = genLength,
                        onValueChange = { genLength = it },
                        valueRange = 8f..32f
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = useNumbers, onCheckedChange = { useNumbers = it })
                        Text(text = "0–9", style = MaterialTheme.typography.labelMedium)
                        Checkbox(checked = useSymbols, onCheckedChange = { useSymbols = it })
                        Text(text = "!@#$", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(text = "Secret Note (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(text = "Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (label.isBlank() || secret.isBlank()) return@Button
                        val entry = VaultEntry(
                            id = UUID.randomUUID().toString(),
                            label = label.trim(),
                            username = username.trim(),
                            secret = secret,
                            notes = notes.trim()
                        )
                        persist(listOf(entry) + entries)
                        showAddDialog = false
                    }
                ) {
                    Text(text = "Encrypt & Save")
                }
            }
        )
    }
}

@Composable
private fun VaultPinGate(
    isSetupMode: Boolean,
    requiredLength: Int,
    onSuccess: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )
        Text(
            text = if (isSetupMode) "Create $requiredLength-Digit Vault PIN" else "Unlock Password Vault",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
        )
        Text(
            text = if (isSetupMode) {
                "Your secrets are encrypted offline with Android Keystore AES-256-GCM."
            } else {
                "Enter your vault PIN to decrypt saved entries."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = pinInput,
            onValueChange = {
                if (it.length <= 6 && it.all(Char::isDigit)) {
                    pinInput = it
                    errorText = null
                }
            },
            label = { Text(text = if (isSetupMode) "$requiredLength-Digit PIN" else "Vault PIN") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(0.75f)
        )
        if (isSetupMode) {
            OutlinedTextField(
                value = confirmPin,
                onValueChange = {
                    if (it.length <= 6 && it.all(Char::isDigit)) {
                        confirmPin = it
                        errorText = null
                    }
                },
                label = { Text(text = "Confirm PIN") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(0.75f)
            )
        }
        if (errorText != null) {
            Text(
                text = errorText.orEmpty(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Button(
            onClick = {
                if (isSetupMode) {
                    if (pinInput.length != requiredLength) {
                        errorText = "PIN must be $requiredLength digits."
                        return@Button
                    }
                    if (pinInput != confirmPin) {
                        errorText = "PINs do not match."
                        return@Button
                    }
                    onSuccess(pinInput)
                } else {
                    if (pinInput.length < 4) {
                        errorText = "Enter your PIN."
                        return@Button
                    }
                    if (VaultCrypto.verifyPin(context, pinInput)) {
                        onSuccess(pinInput)
                    } else {
                        errorText = "Incorrect PIN."
                        pinInput = ""
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(0.75f)
        ) {
            Text(text = if (isSetupMode) "Set PIN & Enter" else "Unlock")
        }
    }
}

private fun generateStrongPassword(
    length: Int,
    includeNumbers: Boolean,
    includeSymbols: Boolean
): String {
    var charset = "abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ"
    if (includeNumbers) charset += "23456789"
    if (includeSymbols) charset += "!@#$%^&*-_=+"
    val rng = SecureRandom()
    return buildString(length) {
        repeat(length) {
            append(charset[rng.nextInt(charset.length)])
        }
    }
}

private fun loadVaultEntries(context: Context): List<VaultEntry> {
    val encryptedBlob = LocalStore.getString(context, KEY_VAULT_ENCRYPTED_ITEMS)
    if (encryptedBlob.isBlank()) return emptyList()
    val json = VaultCrypto.decrypt(encryptedBlob) ?: return emptyList()
    val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
    val items = mutableListOf<VaultEntry>()
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        items.add(
            VaultEntry(
                id = o.optString("id").ifBlank { "v_$i" },
                label = o.optString("label"),
                username = o.optString("username"),
                secret = o.optString("secret"),
                notes = o.optString("notes")
            )
        )
    }
    return items
}

private fun saveVaultEntries(context: Context, entries: List<VaultEntry>) {
    val array = JSONArray()
    entries.forEach { e ->
        array.put(
            JSONObject().apply {
                put("id", e.id)
                put("label", e.label)
                put("username", e.username)
                put("secret", e.secret)
                put("notes", e.notes)
            }
        )
    }
    val encrypted = runCatching { VaultCrypto.encrypt(array.toString()) }.getOrNull() ?: return
    LocalStore.putString(context, KEY_VAULT_ENCRYPTED_ITEMS, encrypted)
}
