package com.eshok.appmanager.mobile

import java.time.OffsetDateTime

internal data class LicenseIssueDraft(
    val productCode: String,
    val subject: String,
    val deviceCode: String = "",
    val predefinedProfileId: String? = null,
    val customEnterpriseConfiguration: Boolean = false,
    val branchLimit: String = "1",
    val devicesPerBranch: String = "1",
    val maxActivations: String = "1",
    val permissions: Set<String> = setOf("use", "updates"),
    val features: Set<String> = emptySet(),
    val saleNote: String = "",
    val paymentConfirmed: Boolean = false,
    val expiresAt: String? = null,
)

internal object LicenseIssuePayloadBuilder {
    private val allowedPermissions = setOf("use", "updates")

    fun build(draft: LicenseIssueDraft): Map<String, Any> {
        val product = draft.productCode.trim()
        require(product.isNotEmpty()) { "Selecciona un producto activo." }

        val subject = draft.subject.trim()
        require(subject.isNotEmpty() && subject.length <= 160) {
            "Escribe el nombre de la empresa o taller (máximo 160 caracteres)."
        }
        require(draft.paymentConfirmed) {
            "Confirma que recibiste el pago antes de emitir la licencia."
        }

        val permissions = draft.permissions
            .filter { it in allowedPermissions }
            .distinct()
            .sorted()
        require(permissions.isNotEmpty()) {
            "Selecciona al menos un permiso para la licencia."
        }

        val expiry = draft.expiresAt?.trim()?.takeIf { it.isNotEmpty() }
        if (expiry != null) {
            try {
                OffsetDateTime.parse(expiry)
            } catch (_: Exception) {
                throw IllegalArgumentException("La fecha de vencimiento no es válida.")
            }
        }

        val payload = linkedMapOf<String, Any>(
            "product_code" to product,
            "subject" to subject,
            "sale_note" to draft.saleNote.trim(),
            "payment_confirmed" to true,
            "permissions" to permissions,
            "branch_limit" to 1,
            "devices_per_branch" to 1,
            "max_activations" to 1,
        )

        if (expiry != null) payload["expires_at"] = expiry

        if (product.equals("eshokfix", ignoreCase = true)) {
            val deviceCode = draft.deviceCode.trim().uppercase()
            require(Regex("^EQ-[A-F0-9]{10}-[A-F0-9]{10}$").matches(deviceCode)) {
                "Introduce el ID EQ que muestra eShokFix en el teléfono."
            }

            val branches = draft.branchLimit.toIntOrNull()
                ?: throw IllegalArgumentException("Define el número de sucursales.")
            val devices = draft.devicesPerBranch.toIntOrNull()
                ?: throw IllegalArgumentException("Define los dispositivos por sucursal.")
            require(branches in 1..100 && devices in 1..100) {
                "Define al menos una sucursal y un dispositivo por sucursal."
            }
            val total = branches * devices
            require(total <= 100) {
                "La capacidad total no puede superar los 100 dispositivos."
            }

            val mode = when {
                branches > 1 -> "multi_branch"
                total > 1 -> "multi_device"
                else -> "single_device"
            }
            val features = draft.features
                .filter { it in setOf("lectura.sync", "experience") }
                .distinct()
                .sorted()

            payload["device_code"] = deviceCode
            payload["branch_limit"] = branches
            payload["devices_per_branch"] = devices
            payload["max_activations"] = total
            payload["profile_configuration"] = mapOf(
                "license_mode" to mode,
                "max_branches" to branches,
                "max_devices_total" to total,
                "max_devices_per_branch" to devices,
                "permissions" to permissions,
                "features" to features,
            )

            if (draft.customEnterpriseConfiguration) {
                require(draft.predefinedProfileId.isNullOrBlank()) {
                    "Una licencia personalizada no debe enviar un perfil predefinido."
                }
            } else {
                val profileId = draft.predefinedProfileId?.trim().orEmpty()
                require(profileId.isNotEmpty()) {
                    "Selecciona una licencia predefinida activa."
                }
                payload["license_profile_id"] = profileId
            }
        } else {
            val activations = draft.maxActivations.toIntOrNull()
                ?: throw IllegalArgumentException("Define el número de activaciones.")
            require(activations in 1..100) {
                "Las activaciones deben estar entre 1 y 100."
            }
            payload["max_activations"] = activations
        }

        return payload
    }
}
