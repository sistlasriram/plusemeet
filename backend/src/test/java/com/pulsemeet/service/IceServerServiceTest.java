package com.pulsemeet.service;

import com.pulsemeet.dto.rtc.IceServerDto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IceServerServiceTest {

    @Test
    void getIceServersForUser_returnsStunAndEphemeralHmacTurnCredentials() {
        IceServerService service = new IceServerService(
                "stun:stun.l.google.com:19302",
                "turn:localhost:3478?transport=udp",
                "dev-turn-secret",
                3600
        );

        List<IceServerDto> servers = service.getIceServersForUser("u1");

        assertThat(servers).hasSize(2);
        assertThat(servers.get(0).urls()).containsExactly("stun:stun.l.google.com:19302");
        assertThat(servers.get(1).username()).endsWith(":u1");
        assertThat(servers.get(1).credential()).isNotBlank();
    }
}
