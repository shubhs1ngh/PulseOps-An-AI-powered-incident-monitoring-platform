package com.pulseops.monitor;

import java.net.*;
import java.util.*;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Component
public class PublicAddress {
    public URI validate(String url) {
        try {
            URI uri = new URI(url);
            String host = uri.getHost();
            if (host == null || uri.getUserInfo() != null || uri.getFragment() != null ||
                uri.getPort() == 0 || uri.getPort() > 65535 ||
                !Set.of("http","https").contains(uri.getScheme().toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException();
            }
            resolve(host);
            return uri;
        } catch (Exception invalid) {
            throw new ResponseStatusException(BAD_REQUEST, "Use a reachable public HTTP or HTTPS hostname without credentials or fragments");
        }
    }

    // The HTTP client also uses this resolver at connect time, preventing a DNS rebind.
    public InetAddress[] resolve(String host) throws UnknownHostException {
        String name = host.toLowerCase(Locale.ROOT).replaceFirst("[.]$", "");
        if (name.equals("localhost") || name.endsWith(".localhost") || name.endsWith(".local")
                || name.equals("metadata.google.internal")) throw new UnknownHostException();
        InetAddress[] addresses = InetAddress.getAllByName(host);
        for (InetAddress address : addresses) {
            if (!allowed(address)) throw new UnknownHostException();
        }
        return addresses;
    }

    boolean allowed(InetAddress ip) {
        if (ip.isAnyLocalAddress() || ip.isLoopbackAddress() || ip.isSiteLocalAddress()
            || ip.isLinkLocalAddress() || ip.isMulticastAddress()) return false;
        byte[] bytes = ip.getAddress();
        int a = bytes[0] & 255, b = bytes[1] & 255, c = bytes[2] & 255;
        if (bytes.length == 16) {
            // Only globally routed IPv6, excluding transition and documentation prefixes.
            return (a & 224) == 32 && !(a == 32 && (b == 2 || b == 1 &&
                (c < 2 || c == 13 && (bytes[3] & 255) == 184)));
        }
        return a != 0 && a < 224 && !(a == 100 && b >= 64 && b <= 127)
            && !(a == 192 && (b == 0 || b == 88 && c == 99))
            && !(a == 198 && (b == 18 || b == 19 || b == 51 && c == 100))
            && !(a == 203 && b == 0 && c == 113)
            && !ip.getHostAddress().equals("168.63.129.16");
    }
}
