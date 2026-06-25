package com.example.tunnel

object TargetParser {
    
    data class TargetInfo(val host: String, val port: Int)
    
    /**
     * Parses target string supporting IPv6 format:
     * - [2001:db8::1]:8080 -> host: 2001:db8::1, port: 8080
     * - [2001:db8::1]      -> host: 2001:db8::1, port: defaultPort
     * - example.com:443    -> host: example.com, port: 443
     * - 192.168.1.1:80     -> host: 192.168.1.1, port: 80
     */
    fun parse(targetStr: String, defaultPort: Int = 80): TargetInfo {
        var hostPart = targetStr
        var portPart: Int? = null

        // IPv6 bracketed
        if (targetStr.startsWith("[")) {
            val closeBracketIndex = targetStr.indexOf(']')
            if (closeBracketIndex != -1) {
                hostPart = targetStr.substring(1, closeBracketIndex)
                val remainder = targetStr.substring(closeBracketIndex + 1)
                if (remainder.startsWith(":")) {
                    portPart = remainder.substring(1).toIntOrNull()
                }
            }
        } else {
            val lastColonIndex = targetStr.lastIndexOf(':')
            val firstColonIndex = targetStr.indexOf(':')
            
            // If there's only one colon, it's host:port. If multiple (unbracketed IPv6 without port), leave as is.
            if (lastColonIndex != -1 && lastColonIndex == firstColonIndex) {
                hostPart = targetStr.substring(0, lastColonIndex)
                portPart = targetStr.substring(lastColonIndex + 1).toIntOrNull()
            }
        }

        return TargetInfo(hostPart, portPart ?: defaultPort)
    }
}
