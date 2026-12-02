package org.akira.laptopstore.ai.config;

import jakarta.servlet.http.HttpServletRequest;

import java.util.ArrayList;
import java.util.List;

/**
 * Resolves the real client IP for rate-limit keying.
 *
 * <p>Forwarding headers are spoofable, so {@code CF-Connecting-IP} and
 * {@code X-Forwarded-For} are honoured <em>only</em> when the immediate peer
 * ({@link HttpServletRequest#getRemoteAddr()}) matches one of the configured
 * trusted proxy ranges (e.g. Cloudflare / Railway edge). Otherwise the direct
 * remote address is used. Supports plain IPs and CIDR blocks for IPv4 and IPv6.
 */
final class ClientIpResolver {

    private static final String CF_CONNECTING_IP = "CF-Connecting-IP";
    private static final String X_FORWARDED_FOR = "X-Forwarded-For";

    private final List<CidrRange> trustedProxies;

    ClientIpResolver(List<String> trustedProxyCidrs) {
        this.trustedProxies = new ArrayList<>();
        if (trustedProxyCidrs != null) {
            for (String cidr : trustedProxyCidrs) {
                CidrRange range = CidrRange.parse(cidr);
                if (range != null) {
                    trustedProxies.add(range);
                }
            }
        }
    }

    String resolve(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (!isTrustedProxy(remoteAddr)) {
            return remoteAddr;
        }
        String cfIp = firstNonBlank(request.getHeader(CF_CONNECTING_IP));
        if (cfIp != null) {
            return cfIp;
        }
        String forwardedFor = request.getHeader(X_FORWARDED_FOR);
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            // X-Forwarded-For: client, proxy1, proxy2 -> take the first (original client).
            String first = firstNonBlank(forwardedFor.split(",")[0]);
            if (first != null) {
                return first;
            }
        }
        return remoteAddr;
    }

    private boolean isTrustedProxy(String ip) {
        byte[] address = InetAddressParser.parse(ip);
        if (address == null) {
            return false;
        }
        for (CidrRange range : trustedProxies) {
            if (range.contains(address)) {
                return true;
            }
        }
        return false;
    }

    private static String firstNonBlank(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** A parsed CIDR block with prefix-length matching over raw address bytes. */
    private record CidrRange(byte[] network, int prefixBits) {

        static CidrRange parse(String cidr) {
            if (cidr == null || cidr.isBlank()) {
                return null;
            }
            String value = cidr.trim();
            int slash = value.indexOf('/');
            String addressPart = slash >= 0 ? value.substring(0, slash) : value;
            byte[] network = InetAddressParser.parse(addressPart);
            if (network == null) {
                return null;
            }
            int prefixBits;
            if (slash >= 0) {
                try {
                    prefixBits = Integer.parseInt(value.substring(slash + 1).trim());
                } catch (NumberFormatException ex) {
                    return null;
                }
            } else {
                prefixBits = network.length * 8;
            }
            if (prefixBits < 0 || prefixBits > network.length * 8) {
                return null;
            }
            return new CidrRange(network, prefixBits);
        }

        boolean contains(byte[] candidate) {
            if (candidate.length != network.length) {
                return false;
            }
            int fullBytes = prefixBits / 8;
            for (int i = 0; i < fullBytes; i++) {
                if (candidate[i] != network[i]) {
                    return false;
                }
            }
            int remainingBits = prefixBits % 8;
            if (remainingBits == 0) {
                return true;
            }
            int mask = 0xFF << (8 - remainingBits) & 0xFF;
            return (candidate[fullBytes] & mask) == (network[fullBytes] & mask);
        }
    }
}
