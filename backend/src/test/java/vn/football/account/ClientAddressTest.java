package vn.football.account;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientAddressTest {
    @Test void onlyAcceptsLiteralFromTrustedPeer() {
        String peer="127.0.0.1", other="192.0.2.1";
        assertEquals(peer, ClientAddress.resolve(peer,null,other));
        assertEquals(peer, ClientAddress.resolve(peer,"192.0.2.2",other));
        assertEquals(peer, ClientAddress.resolve(peer,peer,other+", 192.0.2.2"));
        assertEquals(other, ClientAddress.resolve(peer,peer,other));
    }
}
