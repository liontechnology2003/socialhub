package com.socialhub.group.web;

import com.socialhub.group.domain.JoinRequestStatus;
import com.socialhub.group.service.GroupService;
import com.socialhub.group.web.dto.DecideJoinRequestRequest;
import com.socialhub.group.web.dto.GroupJoinRequestResponse;
import com.socialhub.platform.common.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/groups/{groupId}/join-requests")
public class GroupJoinRequestController {

    private final GroupService service;

    public GroupJoinRequestController(GroupService service) {
        this.service = service;
    }

    @GetMapping
    public List<GroupJoinRequestResponse> listJoinRequests(@PathVariable UUID groupId) {
        return service.listJoinRequests(groupId).stream()
                .map(GroupJoinRequestResponse::from)
                .toList();
    }

    @PostMapping
    public ResponseEntity<GroupJoinRequestResponse> requestJoin(@PathVariable UUID groupId) {
        UUID userId = CurrentUser.requireId();
        GroupJoinRequestResponse response =
                GroupJoinRequestResponse.from(service.requestJoin(groupId));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/{requestId}/decide")
    public GroupJoinRequestResponse decideJoinRequest(
            @PathVariable UUID groupId,
            @PathVariable UUID requestId,
            @RequestBody DecideJoinRequestRequest request) {
        JoinRequestStatus status;
        try {
            status = JoinRequestStatus.valueOf(request.status());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid status: " + request.status());
        }
        return GroupJoinRequestResponse.from(
                service.decideJoinRequest(groupId, requestId, status));
    }
}
