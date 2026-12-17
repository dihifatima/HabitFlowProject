package org.emsi.HabitFlowProject.service.facade;

import org.emsi.HabitFlowProject.auth.local.MessageResponse;
import org.emsi.HabitFlowProject.controller.dto.AdminClientResponse;
import org.emsi.HabitFlowProject.controller.dto.PageResponse;
import org.emsi.HabitFlowProject.enumeration.ClientStatus;

public interface AdminClientService {
    PageResponse<AdminClientResponse> getClients(ClientStatus status, String search, int page, int size);
    MessageResponse blockClient(Long id, String reason);
    MessageResponse unblockClient(Long id);
    MessageResponse archiveClient(Long id);
    AdminClientResponse getClient(Long id);
}