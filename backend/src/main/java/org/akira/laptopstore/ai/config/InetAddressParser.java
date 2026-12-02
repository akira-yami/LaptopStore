package org.akira.laptopstore.ai.config;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.regex.Pattern;

/**
 * Parses IPv4/IPv6 literals into raw address bytes without ever performing DNS
 * resolution. Anything that is not an IP literal (e.g. a hostname injected into
 * a forwarding header) returns {@code null}.
 */
final class InetAddressParser {

    // Permissive literal guard: only characters legal in IPv4/IPv6 literals.
    private static final Pattern IP_LITERAL = Pattern.compile("[0-9a-fA-F:.]+");

    private InetAddressParser() {
    }

    static byte[] parse(String ip) {
        if (ip == null) {
            return null;
        }
        String value = ip.trim();
        if (value.isEmpty() || !IP_LITERAL.matcher(value).matches()) {
            return null;
        }
        try {
            // getByName does not hit DNS for IP literals, and the guard above
            // rejects hostnames, so this never resolves over the network.
            return InetAddress.getByName(value).getAddress();
        } catch (UnknownHostException ex) {
            return null;
        }
    }
}
