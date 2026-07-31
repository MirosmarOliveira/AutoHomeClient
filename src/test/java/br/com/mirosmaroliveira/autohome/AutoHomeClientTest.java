package br.com.mirosmaroliveira.autohome;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutoHomeClientTest {
    @Test
    void shouldTriggerReconnectWhenTeleportIsLargeAndCooldownIsReady() {
        assertTrue(AutoHomeClient.shouldTriggerReconnect(400.0, 100.0, 0, true));
    }

    @Test
    void shouldNotTriggerReconnectWhileCooldownIsActive() {
        assertFalse(AutoHomeClient.shouldTriggerReconnect(400.0, 100.0, 10, true));
    }

    @Test
    void shouldTriggerLobbyReconnectAtTheKnownCoordinates() {
        assertTrue(AutoHomeClient.shouldTriggerLobbyReconnect(-41.0, 48.0, 0.0, 0, true));
    }

    @Test
    void shouldNotTriggerLobbyReconnectWhenDisabled() {
        assertFalse(AutoHomeClient.shouldTriggerLobbyReconnect(-41.0, 48.0, 0.0, 0, false));
    }
}
