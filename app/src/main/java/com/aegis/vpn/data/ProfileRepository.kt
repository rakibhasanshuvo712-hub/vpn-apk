package com.aegis.vpn.data

import android.content.Context
import com.aegis.vpn.model.DnsProvider
import com.aegis.vpn.model.VpnMode
import com.aegis.vpn.model.WireGuardProfile
import org.json.JSONArray
import org.json.JSONObject

class ProfileRepository(context: Context) {

    private val prefs = context.getSharedPreferences("aegis_vpn_prefs", Context.MODE_PRIVATE)

    fun loadProfiles(): List<WireGuardProfile> {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        WireGuardProfile(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            configText = obj.getString("configText"),
                            endpoint = obj.optString("endpoint", ""),
                            address = obj.optString("address", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveProfiles(profiles: List<WireGuardProfile>) {
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("configText", p.configText)
                    put("endpoint", p.endpoint)
                    put("address", p.address)
                }
            )
        }
        prefs.edit().putString(KEY_PROFILES, arr.toString()).apply()
    }

    fun getSelectedProfileId(): String? = prefs.getString(KEY_SELECTED_PROFILE, null)

    fun setSelectedProfileId(id: String?) {
        prefs.edit().putString(KEY_SELECTED_PROFILE, id).apply()
    }

    fun getVpnMode(): VpnMode {
        val name = prefs.getString(KEY_VPN_MODE, VpnMode.ENCRYPTED_DNS.name)
        return runCatching { VpnMode.valueOf(name ?: VpnMode.ENCRYPTED_DNS.name) }
            .getOrDefault(VpnMode.ENCRYPTED_DNS)
    }

    fun setVpnMode(mode: VpnMode) {
        prefs.edit().putString(KEY_VPN_MODE, mode.name).apply()
    }

    fun getDnsProvider(): DnsProvider {
        val name = prefs.getString(KEY_DNS_PROVIDER, DnsProvider.CLOUDFLARE.name)
        return runCatching { DnsProvider.valueOf(name ?: DnsProvider.CLOUDFLARE.name) }
            .getOrDefault(DnsProvider.CLOUDFLARE)
    }

    fun setDnsProvider(provider: DnsProvider) {
        prefs.edit().putString(KEY_DNS_PROVIDER, provider.name).apply()
    }

    companion object {
        private const val KEY_PROFILES = "wg_profiles"
        private const val KEY_SELECTED_PROFILE = "wg_selected_profile"
        private const val KEY_VPN_MODE = "vpn_mode"
        private const val KEY_DNS_PROVIDER = "dns_provider"
    }
}
