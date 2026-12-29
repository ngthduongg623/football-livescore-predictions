package vn.football.account;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;

final class ClientAddress {
    private ClientAddress() {}

    static String of(HttpServletRequest request) {
        return resolve(request.getRemoteAddr(), System.getenv("AUTH_TRUSTED_PROXY"),
            request.getHeader("X-Football-Client-IP"));
    }

    static String resolve(String peer, String proxy, String client) {
        if (proxy == null || proxy.isBlank() || client == null || client.length() > 45 ||
            !client.matches("[0-9a-fA-F:.]+") || (!client.contains(":") && !client.matches("[0-9.]+"))) return peer;
        try {
            if (Arrays.asList(InetAddress.getAllByName(proxy)).contains(InetAddress.getByName(peer))) {
                return InetAddress.getByName(client).getHostAddress();
            }
        } catch (UnknownHostException ignored) {
            // Never accept a forwarded identity when the proxy cannot be verified.
        }
        return peer;
    }
}
