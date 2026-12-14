package com.example.scifilauncher

/** What this app can actually reach to manage the device, and whether each path is wired up for
 * real right now - so "are we using Knox or just native APIs" has one real answer instead of
 * being re-litigated per feature. See SystemInfoScreen for where this is shown. */
interface DeviceCapability {
    val name: String
    /** A short, honest status line - not just true/false, since "false" alone doesn't say
     * whether something is missing, unlicensed, or simply not implemented yet. */
    suspend fun status(): CapabilityStatus
}

data class CapabilityStatus(val available: Boolean, val detail: String)

/** The real, in-use path for every device-management feature in this app today: Device Owner
 * via the native android.app.admin.DevicePolicyManager - no Samsung SDK involved. */
class AndroidPolicyCapability(private val context: android.content.Context) : DeviceCapability {
    override val name = "Android Device Policy (native)"

    override suspend fun status(): CapabilityStatus {
        val dpm = context.getSystemService(android.content.Context.DEVICE_POLICY_SERVICE) as? android.app.admin.DevicePolicyManager
        val isOwner = runCatching { dpm?.isDeviceOwnerApp(context.packageName) == true }.getOrDefault(false)
        return CapabilityStatus(
            available = isOwner,
            detail = if (isOwner) "Active - Device Owner" else "Not active - Device Owner not granted"
        )
    }
}

/** NOT wired up. Samsung Knox (either the free Knox SDK or the no-cost KPE Essential tier) needs
 * three things this project doesn't have yet: a free Samsung Knox Developer Portal account, the
 * actual Knox SDK .aar downloaded from that portal (it's not on Maven Central - cannot be added
 * as a normal Gradle dependency sight-unseen), and a license key (KLM) issued to this app's exact
 * package name. Returns false honestly rather than pretending any of that exists. Once those
 * three things are supplied, this becomes a real integration instead of a stub. */
class KnoxCapability(private val context: android.content.Context) : DeviceCapability {
    override val name = "Samsung Knox"

    override suspend fun status(): CapabilityStatus = CapabilityStatus(
        available = false,
        detail = "Not integrated - needs the Knox SDK .aar + a free KPE Essential license key from the Knox Developer Portal"
    )
}

object DeviceCapabilityRegistry {
    fun all(context: android.content.Context): List<DeviceCapability> = listOf(
        AndroidPolicyCapability(context),
        KnoxCapability(context)
    )
}
