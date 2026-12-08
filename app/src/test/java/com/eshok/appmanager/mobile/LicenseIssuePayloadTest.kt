package com.eshok.appmanager.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LicenseIssuePayloadTest {
    @Test
    fun predefinedEnterpriseSendsProfileAndEditableCapacity() {
        val payload = LicenseIssuePayloadBuilder.build(
            LicenseIssueDraft(
                productCode = "eshokfix",
                subject = "Computech",
                deviceCode = "EQ-0123456789-ABCDEF0123",
                predefinedProfileId = "profile-empresarial",
                branchLimit = "2",
                devicesPerBranch = "2",
                permissions = setOf("use", "updates"),
                features = setOf("lectura.sync"),
                paymentConfirmed = true,
                expiresAt = "2027-12-31T23:59:59Z",
            ),
        )

        assertEquals("eshokfix", payload["product_code"])
        assertEquals("EQ-0123456789-ABCDEF0123", payload["device_code"])
        assertEquals("profile-empresarial", payload["license_profile_id"])
        assertEquals(2, payload["branch_limit"])
        assertEquals(2, payload["devices_per_branch"])
        assertEquals(4, payload["max_activations"])
        assertEquals("multi_branch", (payload["profile_configuration"] as Map<*, *>)["license_mode"])
        assertEquals("2027-12-31T23:59:59Z", payload["expires_at"])
    }

    @Test
    fun customEnterpriseStartsWithNoProfileAndSendsCustomConfiguration() {
        val payload = LicenseIssuePayloadBuilder.build(
            LicenseIssueDraft(
                productCode = "eshokfix",
                subject = "Sucursal Centro",
                deviceCode = "EQ-0123456789-ABCDEF0123",
                customEnterpriseConfiguration = true,
                branchLimit = "1",
                devicesPerBranch = "3",
                permissions = setOf("use"),
                features = setOf("lectura.sync", "experience"),
                paymentConfirmed = true,
            ),
        )

        assertFalse(payload.containsKey("license_profile_id"))
        assertEquals(3, payload["max_activations"])
        val configuration = payload["profile_configuration"] as Map<*, *>
        assertEquals("multi_device", configuration["license_mode"])
        assertEquals(1, configuration["max_branches"])
        assertEquals(listOf("use"), configuration["permissions"])
        assertEquals(listOf("experience", "lectura.sync"), configuration["features"])
    }

    @Test
    fun genericProductUsesActivationCountWithoutEnterpriseIdentity() {
        val payload = LicenseIssuePayloadBuilder.build(
            LicenseIssueDraft(
                productCode = "eshok-debloater",
                subject = "Taller Centro",
                maxActivations = "5",
                permissions = setOf("use", "updates"),
                paymentConfirmed = true,
            ),
        )

        assertEquals(5, payload["max_activations"])
        assertFalse(payload.containsKey("device_code"))
        assertFalse(payload.containsKey("license_profile_id"))
        assertFalse(payload.containsKey("profile_configuration"))
    }

    @Test
    fun enterpriseRejectsInvalidDeviceCodeAndCapacity() {
        val missingDevice = LicenseIssueDraft(
            productCode = "eshokfix",
            subject = "Computech",
            deviceCode = "EQ-INVALID",
            predefinedProfileId = "profile-1",
            paymentConfirmed = true,
        )
        assertThrows(IllegalArgumentException::class.java) {
            LicenseIssuePayloadBuilder.build(missingDevice)
        }

        val tooManyDevices = missingDevice.copy(
            deviceCode = "EQ-0123456789-ABCDEF0123",
            branchLimit = "11",
            devicesPerBranch = "10",
        )
        assertThrows(IllegalArgumentException::class.java) {
            LicenseIssuePayloadBuilder.build(tooManyDevices)
        }
    }

    @Test
    fun issuanceRequiresPaymentAndAtLeastOnePermission() {
        val unpaid = LicenseIssueDraft(
            productCode = "eshok",
            subject = "Computech",
        )
        assertThrows(IllegalArgumentException::class.java) {
            LicenseIssuePayloadBuilder.build(unpaid)
        }

        val noPermissions = unpaid.copy(
            paymentConfirmed = true,
            permissions = emptySet(),
        )
        assertThrows(IllegalArgumentException::class.java) {
            LicenseIssuePayloadBuilder.build(noPermissions)
        }
    }
}
