package com.setabite.backend.security;

import jakarta.servlet.http.HttpServletRequest;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HexFormat;

public class ClientIp {

    private ClientIp() {
    }

    /**
     * Client ki IP, sirf getRemoteAddr() se. Proxy ke peeche server.forward-headers-strategy=native lagao,
     * tab Tomcat khud sahi IP deta hai aur spoofed X-Forwarded-For ignore karta hai.
     * IPv6 ko /64 block mein jod dete hain.
     */
    public static String key(HttpServletRequest request) {
        return normalize(request.getRemoteAddr());
    }

    private static String normalize(String ip) {
        try {
            InetAddress address = InetAddress.getByName(ip);   // literal IP hai, DNS lookup nahi hota
            if (address instanceof Inet6Address) {
                return HexFormat.of().formatHex(address.getAddress(), 0, 8) + "::/64";
            }
            return address.getHostAddress();
        } catch (UnknownHostException e) {
            return ip;
        }
    }
}
