package com.proxmox.manager;

import com.fasterxml.jackson.databind.JsonNode;
import com.proxmox.manager.dto.VmRequest;
import com.proxmox.manager.exception.ApiException;
import com.proxmox.manager.proxmox.ProxmoxCredentials;
import com.proxmox.manager.proxmox.ProxmoxNodeClient;
import com.proxmox.manager.proxmox.ProxmoxTaskClient;
import com.proxmox.manager.proxmox.ProxmoxVmClient;
import com.proxmox.manager.service.VmService;
import com.proxmox.manager.util.Json;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VmServiceTest {
    private final ProxmoxVmClient vm = mock(ProxmoxVmClient.class);
    private final ProxmoxNodeClient nodes = mock(ProxmoxNodeClient.class);
    private final ProxmoxTaskClient tasks = mock(ProxmoxTaskClient.class);
    private final VmService service = new VmService(vm, nodes, tasks);
    private final ProxmoxCredentials creds = new ProxmoxCredentials("testuser@pve", "tok", "secret");

    private JsonNode resources(String json) { return Json.parse(json); }

    @Test
    void emptyList() {
        when(vm.clusterResources(creds)).thenReturn(resources("[]"));
        assertEquals(0, service.listAll(creds).size());
    }

    @Test
    void multipleVmsFilteredToQemu() {
        when(vm.clusterResources(creds)).thenReturn(resources(
                "[{\"type\":\"qemu\",\"vmid\":100,\"node\":\"pve1\"},{\"type\":\"lxc\",\"vmid\":200,\"node\":\"pve1\"}]"));
        assertEquals(1, service.listAll(creds).size());
    }

    @Test
    void resolveNodeNotFoundIs404() {
        when(vm.clusterResources(creds)).thenReturn(resources("[]"));
        ApiException e = assertThrows(ApiException.class, () -> service.resolveNode(creds, 999));
        assertEquals(404, e.status());
    }

    @Test
    void lifecycleReturnsUpid() {
        when(vm.clusterResources(creds)).thenReturn(resources("[{\"type\":\"qemu\",\"vmid\":100,\"node\":\"pve1\"}]"));
        when(vm.lifecycle(eq(creds), eq("pve1"), eq(100), eq("start"))).thenReturn(Json.parse("\"UPID:pve1:1\""));
        assertEquals("UPID:pve1:1", service.lifecycle(creds, 100, "start"));
    }

    private VmRequest valid() {
        return new VmRequest(120, "test-vm", 4096, 2, 1, "l26", "virtio-scsi-pci",
                "local-lvm:32", "virtio,bridge=vmbr0", "order=scsi0", null, null, null, null, null, null);
    }

    @Test
    void createValid() {
        when(vm.create(eq(creds), eq("pve1"), anyMap())).thenReturn(Json.parse("\"UPID:pve1:2\""));
        assertEquals("UPID:pve1:2", service.create(creds, "pve1", valid()));
    }

    @Test
    void createInvalidVmid() {
        VmRequest r = new VmRequest(5, "test-vm", 4096, 2, 1, "l26", null, "local-lvm:32", null, null, null, null, null, null, null, null);
        ApiException e = assertThrows(ApiException.class, () -> service.create(creds, "pve1", r));
        assertEquals(422, e.status());
    }

    @Test
    void createInvalidStorage() {
        VmRequest r = new VmRequest(120, "test-vm", 4096, 2, 1, "l26", null, "not-a-disk", null, null, null, null, null, null, null, null);
        assertThrows(ApiException.class, () -> service.create(creds, "pve1", r));
    }

    @Test
    void createMissingFields() {
        VmRequest r = new VmRequest(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        assertThrows(ApiException.class, () -> service.create(creds, "pve1", r));
    }

    @Test
    void updateConfigRejectsUnknownParameter() {
        when(vm.clusterResources(creds)).thenReturn(resources("[{\"type\":\"qemu\",\"vmid\":100,\"node\":\"pve1\"}]"));
        ApiException e = assertThrows(ApiException.class,
                () -> service.updateConfig(creds, 100, Map.of("args", "-something")));
        assertEquals(422, e.status());
    }

    @Test
    void updateConfigAcceptsKnownParameter() {
        when(vm.clusterResources(creds)).thenReturn(resources("[{\"type\":\"qemu\",\"vmid\":100,\"node\":\"pve1\"}]"));
        when(vm.updateConfig(eq(creds), eq("pve1"), eq(100), anyMap())).thenReturn(Json.parse("null"));
        assertNotNull(service.updateConfig(creds, 100, Map.of("memory", 8192)));
    }
}
