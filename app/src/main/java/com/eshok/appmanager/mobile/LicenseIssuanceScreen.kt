package com.eshok.appmanager.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

private fun JSONArray.hasEntry(value: String): Boolean =
    (0 until length()).any { optString(it) == value }

@Composable
internal fun LicenseIssuanceScreen(
    products: JSONArray,
    profiles: JSONArray,
    submitting: Boolean,
    externalError: String,
    issuedKey: String,
    onBack: () -> Unit,
    onCopy: (String) -> Unit,
    onSubmit: (JSONObject) -> Unit,
) {
    BackHandler(enabled = true, onBack = onBack)

    val productOptions = (0 until products.length())
        .mapNotNull { products.optJSONObject(it) }
        .filter { it.optString("status") == "active" }
    val profileOptions = (0 until profiles.length())
        .mapNotNull { profiles.optJSONObject(it) }
        .filter {
            it.optString("product_code").equals("eshokfix", true) &&
                it.optString("status") == "active" &&
                it.optString("code") in setOf("eshok", "eshok-empresarial", "eshok-experience")
        }

    val defaultProfile = profileOptions.firstOrNull { it.optString("code") == "eshok" }
        ?: profileOptions.firstOrNull()
    val initialCode = defaultProfile?.optString("code").orEmpty()
    val initialMonths = when (initialCode) {
        "eshok" -> 1L
        "eshok-empresarial" -> 3L
        "eshok-experience" -> 6L
        else -> 1L
    }

    var product by remember(products) {
        mutableStateOf(
            productOptions.firstOrNull { it.optString("code").equals("eshokfix", true) }
                ?.optString("code")
                ?: productOptions.firstOrNull()?.optString("code")
                ?: "",
        )
    }
    var productExpanded by remember { mutableStateOf(false) }
    var profileExpanded by remember { mutableStateOf(false) }
    var termExpanded by remember { mutableStateOf(false) }
    var subject by remember { mutableStateOf("") }
    var deviceCode by remember { mutableStateOf("") }
    var saleNote by remember { mutableStateOf("") }
    var activations by remember { mutableStateOf("1") }
    var customMode by remember { mutableStateOf(false) }
    var profileId by remember(profiles) {
        mutableStateOf(defaultProfile?.optString("id").orEmpty())
    }
    var branchLimit by remember(profiles) {
        mutableStateOf(defaultProfile?.optInt("max_branches", 1)?.toString() ?: "1")
    }
    var devicesPerBranch by remember(profiles) {
        mutableStateOf(defaultProfile?.optInt("max_devices_per_branch", 1)?.toString() ?: "1")
    }
    var usePermission by remember(profiles) {
        mutableStateOf(defaultProfile?.optJSONArray("permissions")?.hasEntry("use") ?: true)
    }
    var updatePermission by remember(profiles) {
        mutableStateOf(defaultProfile?.optJSONArray("permissions")?.hasEntry("updates") ?: true)
    }
    var syncFeature by remember(profiles) {
        mutableStateOf(defaultProfile?.optJSONArray("features")?.hasEntry("lectura.sync") ?: false)
    }
    var experienceFeature by remember(profiles) {
        mutableStateOf(defaultProfile?.optJSONArray("features")?.hasEntry("experience") ?: false)
    }
    var expiryEnabled by remember(profiles) {
        mutableStateOf(initialCode in setOf("eshok", "eshok-empresarial", "eshok-experience"))
    }
    var expiryDate by remember(profiles) {
        mutableStateOf(LocalDate.now().plusMonths(initialMonths).toString())
    }
    var individualMonths by remember { mutableStateOf("1") }
    var selectedTerm by remember(profiles) {
        mutableStateOf(if (initialCode == "eshok-experience") "6" else "3")
    }
    var paymentConfirmed by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf("") }
    var pendingPayload by remember { mutableStateOf<JSONObject?>(null) }

    val isEnterprise = product.equals("eshokfix", true)
    val selectedProfile = profileOptions.firstOrNull { it.optString("id") == profileId }
    val selectedCode = selectedProfile?.optString("code").orEmpty()
    val termOptions = when (selectedCode) {
        "eshok-empresarial" -> listOf(
            "3 meses" to "3",
            "6 meses" to "6",
            "1 año" to "12",
            "Personalizar fecha" to "custom",
        )
        "eshok-experience" -> listOf(
            "6 meses" to "6",
            "1 año" to "12",
            "Permanente" to "0",
            "Personalizar fecha" to "custom",
        )
        else -> emptyList()
    }

    fun applyProfile(profile: JSONObject) {
        profileId = profile.optString("id")
        branchLimit = profile.optInt("max_branches", 1).toString()
        devicesPerBranch = profile.optInt("max_devices_per_branch", 1).toString()
        val permissions = profile.optJSONArray("permissions") ?: JSONArray()
        usePermission = permissions.hasEntry("use")
        updatePermission = permissions.hasEntry("updates")
        val features = profile.optJSONArray("features") ?: JSONArray()
        syncFeature = features.hasEntry("lectura.sync")
        experienceFeature = features.hasEntry("experience")
        when (profile.optString("code")) {
            "eshok" -> {
                individualMonths = "1"
                expiryEnabled = true
                expiryDate = LocalDate.now().plusMonths(1).toString()
            }
            "eshok-empresarial" -> {
                selectedTerm = "3"
                expiryEnabled = true
                expiryDate = LocalDate.now().plusMonths(3).toString()
            }
            "eshok-experience" -> {
                selectedTerm = "6"
                expiryEnabled = true
                expiryDate = LocalDate.now().plusMonths(6).toString()
            }
            else -> expiryEnabled = false
        }
    }

    fun selectCreationMode(custom: Boolean) {
        customMode = custom
        localError = ""
        if (custom) {
            profileId = ""
            branchLimit = ""
            devicesPerBranch = ""
            usePermission = false
            updatePermission = false
            syncFeature = false
            experienceFeature = false
            expiryEnabled = false
        } else {
            val preferred = profileOptions.firstOrNull { it.optString("code") == "eshok" }
                ?: profileOptions.firstOrNull()
            if (preferred != null) applyProfile(preferred)
        }
    }

    fun selectTerm(value: String) {
        selectedTerm = value
        if (value == "0") {
            expiryEnabled = false
        } else if (value == "custom") {
            expiryEnabled = true
        } else {
            expiryEnabled = true
            expiryDate = LocalDate.now().plusMonths(value.toLong()).toString()
        }
    }

    fun buildExpiry(): String? {
        if (!expiryEnabled) return null
        val date = try {
            LocalDate.parse(expiryDate.trim())
        } catch (_: Exception) {
            throw IllegalArgumentException("Usa una fecha válida en formato AAAA-MM-DD.")
        }
        require(date.isAfter(LocalDate.now())) {
            "La fecha de vencimiento debe ser posterior a hoy."
        }
        return date.atTime(23, 59, 59)
            .atZone(ZoneId.systemDefault())
            .toOffsetDateTime()
            .toString()
    }

    if (issuedKey.isNotBlank()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TextButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, null)
                Text("Volver a licencias")
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Default.Verified,
                        contentDescription = null,
                        tint = androidx.compose.ui.graphics.Color(0xFF21865A),
                        modifier = Modifier.size(46.dp),
                    )
                    Text("Licencia emitida", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "La clave comercial quedó resguardada en App Manager.",
                        fontSize = 12.sp,
                        color = Muted,
                    )
                    SelectionContainer {
                        Text(issuedKey, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Purple)
                    }
                    Button(onClick = { onCopy(issuedKey) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.ContentCopy, null)
                        Text("Copiar clave")
                    }
                    OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                        Text("Terminar")
                    }
                }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 17.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, null)
                    Text("Volver")
                }
                Column(Modifier.weight(1f)) {
                    Text("Crear licencia", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Los perfiles y reglas comerciales se mantienen en la PC.",
                        fontSize = 11.sp,
                        color = Muted,
                    )
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White)) {
                Column(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text("1. Empresa y dispositivo", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Box(Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { productExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = productOptions.isNotEmpty(),
                        ) {
                            Text(
                                productOptions.firstOrNull { it.optString("code") == product }
                                    ?.optString("name", product) ?: "Selecciona producto",
                            )
                            Spacer(Modifier.weight(1f))
                            Icon(Icons.Default.ExpandMore, null)
                        }
                        DropdownMenu(
                            expanded = productExpanded,
                            onDismissRequest = { productExpanded = false },
                        ) {
                            productOptions.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.optString("name", item.optString("code"))) },
                                    onClick = {
                                        product = item.optString("code")
                                        productExpanded = false
                                        customMode = false
                                        localError = ""
                                        if (product.equals("eshokfix", true)) {
                                            val preferred = profileOptions.firstOrNull {
                                                it.optString("code") == "eshok"
                                            } ?: profileOptions.firstOrNull()
                                            if (preferred != null) applyProfile(preferred)
                                            else profileId = ""
                                        }
                                    },
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        subject,
                        { subject = it.take(160) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Empresa") },
                        placeholder = { Text("Nombre del taller, local o empresa") },
                        singleLine = true,
                    )
                    if (isEnterprise) {
                        OutlinedTextField(
                            deviceCode,
                            { deviceCode = it.uppercase().take(24) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("ID del teléfono eShokFix") },
                            placeholder = { Text("EQ-XXXXXXXXXX-XXXXXXXXXX") },
                            singleLine = true,
                        )
                        Text(
                            "El ID EQ vincula la licencia al equipo que solicitó la autorización.",
                            fontSize = 10.sp,
                            color = Muted,
                        )
                    } else {
                        OutlinedTextField(
                            activations,
                            { activations = it.filter(Char::isDigit).take(3) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Activaciones permitidas") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                }
            }

            if (isEnterprise) {
                Card(colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White)) {
                    Column(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Text("2. Tipo de licencia", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !customMode,
                                onClick = { selectCreationMode(false) },
                                label = { Text("Predefinida") },
                                leadingIcon = if (!customMode) {
                                    { Icon(Icons.Default.Check, null) }
                                } else null,
                            )
                            FilterChip(
                                selected = customMode,
                                onClick = { selectCreationMode(true) },
                                label = { Text("Personalizada") },
                                leadingIcon = if (customMode) {
                                    { Icon(Icons.Default.Check, null) }
                                } else null,
                            )
                        }
                        if (!customMode) {
                            Box(Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { profileExpanded = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = profileOptions.isNotEmpty(),
                                ) {
                                    Text(selectedProfile?.optString("name") ?: "Selecciona una licencia")
                                    Spacer(Modifier.weight(1f))
                                    Icon(Icons.Default.ExpandMore, null)
                                }
                                DropdownMenu(
                                    expanded = profileExpanded,
                                    onDismissRequest = { profileExpanded = false },
                                ) {
                                    profileOptions.forEach { profile ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(profile.optString("name"), fontWeight = FontWeight.SemiBold)
                                                    Text(profile.optString("description"), fontSize = 10.sp, color = Muted)
                                                }
                                            },
                                            onClick = {
                                                applyProfile(profile)
                                                profileExpanded = false
                                            },
                                        )
                                    }
                                }
                            }
                            if (selectedProfile != null) {
                                Text(selectedProfile.optString("description"), fontSize = 11.sp, color = Muted)
                            }
                            if (profileOptions.isEmpty()) {
                                Text(
                                    "No hay perfiles activos. Configúralos desde App Manager de escritorio.",
                                    fontSize = 11.sp,
                                    color = androidx.compose.ui.graphics.Color(0xFF9A5A12),
                                )
                            }
                        } else {
                            Text(
                                "Configuración personalizada: todos los límites, permisos y funciones comienzan en blanco.",
                                fontSize = 11.sp,
                                color = Muted,
                            )
                        }
                    }
                }

                Card(colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White)) {
                    Column(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Text("3. Capacidad y permisos", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                branchLimit,
                                { branchLimit = it.filter(Char::isDigit).take(3) },
                                modifier = Modifier.weight(1f),
                                label = { Text("Sucursales") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                            OutlinedTextField(
                                devicesPerBranch,
                                { devicesPerBranch = it.filter(Char::isDigit).take(3) },
                                modifier = Modifier.weight(1f),
                                label = { Text("Dispositivos por sucursal") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                        }
                        val total = (branchLimit.toIntOrNull() ?: 0) *
                            (devicesPerBranch.toIntOrNull() ?: 0)
                        Text(
                            "Dispositivos totales: " + if (total > 0) total.toString() else "por definir",
                            fontSize = 11.sp,
                            color = Muted,
                        )
                        Text("Permisos", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(usePermission, { usePermission = it })
                            Text("Uso completo de eShokFix", fontSize = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(updatePermission, { updatePermission = it })
                            Text("Recibir actualizaciones", fontSize = 11.sp)
                        }
                        Text("Funciones incluidas", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(syncFeature, { syncFeature = it })
                            Text("Interconexión y sincronización en vivo (Lectura eShok)", fontSize = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(experienceFeature, { experienceFeature = it })
                            Text("Nivel Experience · módulos adicionales aprobados a futuro", fontSize = 11.sp)
                        }
                    }
                }
            } else {
                Card(colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White)) {
                    Column(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("2. Permisos", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(usePermission, { usePermission = it })
                            Text("Uso completo del producto", fontSize = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(updatePermission, { updatePermission = it })
                            Text("Recibir actualizaciones", fontSize = 11.sp)
                        }
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White)) {
                Column(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text(
                        if (isEnterprise) "4. Vigencia" else "3. Vigencia",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                    if (isEnterprise && !customMode && selectedCode == "eshok") {
                        OutlinedTextField(
                            individualMonths,
                            { value ->
                                individualMonths = value.filter(Char::isDigit).take(3)
                                val months = individualMonths.toLongOrNull()
                                if (months != null && months in 1..120) {
                                    expiryEnabled = true
                                    expiryDate = LocalDate.now().plusMonths(months).toString()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Meses de vigencia") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    } else if (termOptions.isNotEmpty() && !customMode) {
                        Box(Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { termExpanded = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(termOptions.firstOrNull { it.second == selectedTerm }?.first ?: "Seleccionar vigencia")
                                Spacer(Modifier.weight(1f))
                                Icon(Icons.Default.ExpandMore, null)
                            }
                            DropdownMenu(
                                expanded = termExpanded,
                                onDismissRequest = { termExpanded = false },
                            ) {
                                termOptions.forEach { item ->
                                    DropdownMenuItem(
                                        text = { Text(item.first) },
                                        onClick = {
                                            selectTerm(item.second)
                                            termExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                        if (selectedCode == "eshok-experience" && selectedTerm == "0") {
                            Text(
                                "Licencia permanente. Incluye soporte hasta " +
                                    LocalDate.now().plusMonths(12) +
                                    "; la extensión se acuerda por separado.",
                                fontSize = 10.sp,
                                color = Muted,
                            )
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(expiryEnabled, { expiryEnabled = it })
                            Text("Definir fecha de vencimiento", fontSize = 12.sp)
                        }
                    }
                    if (expiryEnabled) {
                        OutlinedTextField(
                            expiryDate,
                            { expiryDate = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Fecha de vencimiento (AAAA-MM-DD)") },
                            singleLine = true,
                        )
                    } else {
                        Text("Sin fecha de vencimiento.", fontSize = 10.sp, color = Muted)
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White)) {
                Column(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        if (isEnterprise) "5. Venta" else "4. Venta",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                    OutlinedTextField(
                        saleNote,
                        { saleNote = it.take(2000) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Nota de venta (opcional)") },
                        minLines = 2,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(paymentConfirmed, { paymentConfirmed = it })
                        Text("Confirmo que recibí el pago y autorizo emitir esta licencia", fontSize = 11.sp)
                    }
                }
            }

            val visibleError = externalError.ifBlank { localError }
            if (visibleError.isNotBlank()) {
                Text(visibleError, color = androidx.compose.ui.graphics.Color(0xFFB3261E), fontSize = 12.sp)
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f),
                enabled = !submitting,
            ) {
                Text("Cancelar")
            }
            Button(
                onClick = {
                    localError = ""
                    try {
                        val permissions = buildSet {
                            if (usePermission) add("use")
                            if (updatePermission) add("updates")
                        }
                        val features = buildSet {
                            if (syncFeature) add("lectura.sync")
                            if (experienceFeature) add("experience")
                        }
                        var note = saleNote.trim()
                        if (isEnterprise && !customMode &&
                            selectedCode == "eshok-experience" && !expiryEnabled
                        ) {
                            note = (
                                note + "\neShok Experience permanente. Soporte incluido hasta " +
                                    LocalDate.now().plusMonths(12) +
                                    "; extensión mediante acuerdo comercial."
                                ).trim()
                        }
                        val draft = LicenseIssueDraft(
                            productCode = product,
                            subject = subject,
                            deviceCode = deviceCode,
                            predefinedProfileId = if (isEnterprise && !customMode) profileId else null,
                            customEnterpriseConfiguration = isEnterprise && customMode,
                            branchLimit = branchLimit,
                            devicesPerBranch = devicesPerBranch,
                            maxActivations = activations,
                            permissions = permissions,
                            features = features,
                            saleNote = note,
                            paymentConfirmed = paymentConfirmed,
                            expiresAt = buildExpiry(),
                        )
                        pendingPayload = JSONObject(LicenseIssuePayloadBuilder.build(draft))
                    } catch (error: Exception) {
                        localError = error.message ?: "Revisa los datos de la licencia."
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = !submitting && productOptions.isNotEmpty() &&
                    subject.isNotBlank() && paymentConfirmed &&
                    (!isEnterprise || customMode || selectedProfile != null),
            ) {
                if (submitting) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Generar licencia")
                }
            }
        }
    }

    val confirmationPayload = pendingPayload
    if (confirmationPayload != null) {
        AlertDialog(
            onDismissRequest = { pendingPayload = null },
            title = { Text("Confirmar emisión") },
            text = {
                Text(
                    "¿Confirmas que recibiste el pago y autorizas emitir la licencia para " +
                        subject.trim() + "?",
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !submitting,
                    onClick = {
                        val payload = pendingPayload
                        pendingPayload = null
                        if (payload != null) onSubmit(payload)
                    },
                ) {
                    Text("Sí, generar licencia")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPayload = null }) {
                    Text("Revisar datos")
                }
            },
        )
    }
}
