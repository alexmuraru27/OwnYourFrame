package io.github.alexmuraru27.ownyourframe.web

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import java.net.Inet4Address

/** The frame's IPv4 address and prefix length on the Wi-Fi network. */
class WifiAddress(val address: Inet4Address, val prefixLength: Int)
{
    val hostAddress: String
        get() = address.hostAddress ?: ""

    fun url(port: Int): String
    {
        return "http://$hostAddress:$port"
    }

    fun subnet(): LocalSubnet
    {
        return LocalSubnet(address.address, prefixLength)
    }

    override fun equals(other: Any?): Boolean
    {
        return other is WifiAddress && other.address == address && other.prefixLength == prefixLength
    }

    override fun hashCode(): Int
    {
        return address.hashCode() * 31 + prefixLength
    }

    companion object
    {
        fun from(properties: LinkProperties?): WifiAddress?
        {
            if (properties == null)
            {
                return null
            }
            for (linkAddress in properties.linkAddresses)
            {
                val address = linkAddress.address
                if (address is Inet4Address && !address.isLoopbackAddress)
                {
                    return WifiAddress(address, linkAddress.prefixLength)
                }
            }
            return null
        }

        /** Current Wi-Fi address, or null when Wi-Fi is not connected. */
        @Suppress("DEPRECATION")
        fun current(context: Context): WifiAddress?
        {
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            for (network in connectivity.allNetworks)
            {
                val capabilities = connectivity.getNetworkCapabilities(network) ?: continue
                if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
                {
                    val wifi = from(connectivity.getLinkProperties(network))
                    if (wifi != null)
                    {
                        return wifi
                    }
                }
            }
            return null
        }
    }
}

/** IPv4 subnet membership check used to accept only clients on the frame's own network. */
class LocalSubnet(networkAddress: ByteArray, private val prefixLength: Int)
{
    private val network = networkAddress.copyOf()

    init
    {
        require(network.size == 4) { "IPv4 address expected" }
        require(prefixLength in MIN_PREFIX..32) { "Unsupported prefix length $prefixLength" }
    }

    fun contains(address: ByteArray): Boolean
    {
        if (address.size != 4)
        {
            return false
        }
        val mask = -1 shl (32 - prefixLength)
        return (toInt(address) and mask) == (toInt(network) and mask)
    }

    private fun toInt(bytes: ByteArray): Int
    {
        var value = 0
        for (b in bytes)
        {
            value = (value shl 8) or (b.toInt() and 0xFF)
        }
        return value
    }

    companion object
    {
        /** Refuse absurdly wide "subnets" that would effectively accept any address. */
        const val MIN_PREFIX = 8
    }
}
