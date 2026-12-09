package com.proxmox.manager;

import com.proxmox.manager.exception.ApiException;
import com.proxmox.manager.proxmox.ConsoleTicket;
import com.proxmox.manager.proxmox.ProxmoxConsoleClient;
import com.proxmox.manager.proxmox.ProxmoxCredentials;
import com.proxmox.manager.service.ConsoleService;
import com.proxmox.manager.service.VmService;
import com.proxmox.manager.util.Json;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConsoleServiceTest {
    private final VmService vms = mock(VmService.class);
    private final ProxmoxConsoleClient console = mock(ProxmoxConsoleClient.class);
    private final ConsoleService service = new ConsoleService(vms, console);
    private final ProxmoxCredentials creds = new ProxmoxCredentials("testuser@pve", "tok", "secret");

    @Test
    void ticketCreationWhenRunning() {
        when(vms.resolveNode(creds, 100)).thenReturn("pve1");
        when(vms.status(creds, 100)).thenReturn(Json.parse("{\"status\":\"running\"}"));
        ConsoleTicket t = new ConsoleTicket("pve1", 100, 5901, "abcdefgh:PVEVNC:x", "abcdefgh", "wss://h/vncwebsocket");
        when(console.createVncProxy(creds, "pve1", 100)).thenReturn(t);
        ConsoleTicket out = service.open(creds, 100, null);
        assertEquals("abcdefgh", out.password());
        assertEquals(5901, out.port());
    }

    @Test
    void notRunningIs409() {
        when(vms.resolveNode(creds, 100)).thenReturn("pve1");
        when(vms.status(creds, 100)).thenReturn(Json.parse("{\"status\":\"stopped\"}"));
        ApiException e = assertThrows(ApiException.class, () -> service.open(creds, 100, null));
        assertEquals(409, e.status());
    }

    @Test
    void passwordDerivationModernAndLegacy() {
        assertEquals("abcdefgh", ProxmoxConsoleClient.derivePassword("abcdefgh:PVEVNC:xyz"));
        assertEquals("PVEVNC:xyz", ProxmoxConsoleClient.derivePassword("PVEVNC:xyz"));
    }
}
