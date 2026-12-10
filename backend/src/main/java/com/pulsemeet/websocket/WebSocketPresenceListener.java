package com.pulsemeet.websocket;

import com.pulsemeet.model.PresenceStatus;
import com.pulsemeet.service.PresenceService;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.security.Principal;

@Component
public class WebSocketPresenceListener {

    private final PresenceService presenceService;
    private final SimpUserRegistry simpUserRegistry;

    public WebSocketPresenceListener(PresenceService presenceService, SimpUserRegistry simpUserRegistry) {
        this.presenceService = presenceService;
        this.simpUserRegistry = simpUserRegistry;
    }

    @EventListener
    public void handleSessionConnected(SessionConnectedEvent event) {
        Principal user = event.getUser();
        if (user != null && user.getName() != null) {
            presenceService.updatePresence(user.getName(), PresenceStatus.ONLINE);
        }
    }

    @EventListener
    public void handleSessionDisconnect(SessionDisconnectEvent event) {
        Principal user = event.getUser();
        if (user == null || user.getName() == null) {
            return;
        }
        String userId = user.getName();
        SimpUser simpUser = simpUserRegistry.getUser(userId);
        if (simpUser == null || simpUser.getSessions().isEmpty()) {
            presenceService.updatePresence(userId, PresenceStatus.OFFLINE);
        }
    }
}
