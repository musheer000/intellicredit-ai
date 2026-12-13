package com.intellicredit.security;

import java.net.InetAddress;
import java.net.URI;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Mitigates Server-Side Request Forgery (SSRF) by blocking non-HTTP(S) schemes,
 * loopback, link-local (cloud metadata 169.254.169.254), and private RFC-1918 networks.
 */
@Component
public class SsrfGuard {

    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https");

    public void validateExternalUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("URL must not be blank");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (Exception ex) {
            throw new IllegalArgumentException("Malformed URL");
        }

        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : "";
        if (!ALLOWED_SCHEMES.contains(scheme)) {
            throw new IllegalArgumentException("SSRF blocked: unsupported URL scheme '" + scheme + "'");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("SSRF blocked: missing host");
        }
        String lowerHost = host.toLowerCase();
        if ("localhost".equals(lowerHost) || lowerHost.endsWith(".local") || lowerHost.endsWith(".internal")) {
            throw new IllegalArgumentException("SSRF blocked: internal hostnames are not permitted");
        }

        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress addr : addresses) {
                if (addr.isAnyLocalAddress()
                        || addr.isLoopbackAddress()
                        || addr.isLinkLocalAddress()
                        || addr.isSiteLocalAddress()
                        || addr.isMulticastAddress()) {
                    throw new IllegalArgumentException("SSRF blocked: private or link-local IP address");
                }
            }
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("SSRF blocked: unable to resolve host");
        }
    }
}
