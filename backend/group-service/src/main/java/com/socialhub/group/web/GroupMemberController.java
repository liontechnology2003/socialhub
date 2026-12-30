package com.socialhub.group.web;

import com.socialhub.group.domain.GroupRole;
import com.socialhub.group.domain.JoinRequestStatus;
import com.socialhub.group.service.GroupService;
import com.socialhub.group.web.dto.AddMemberRequest;
import com.socialhub.group.web.dto.DecideJoinRequestRequest;
import com.socialhub.group.web.dto.GroupMemberResponse;
import com.socialhub.group.web.dto.GroupJoinRequestResponse;
import com.socialhub.platform.common.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/groups/{groupId}/members")
public class GroupMemberController {

    private final GroupService service;

    public GroupMemberController(GroupService service) {
        this.service = service;
    }

    @GetMapping
    public List<GroupMemberResponse> listMembers(@PathVariable UUID groupId) {
        return service.listMembers(groupId).stream()
                .map(GroupMemberResponse::from)
                .toList();
    }

    @PostMapping
    public ResponseEntity<GroupMemberResponse> addMember(
            @PathVariable UUID groupId, @RequestBody AddMemberRequest request) {
        GroupRole role;
        try {
            role = GroupRole.valueOf(request.role());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid role: " + request.role());
        }
        GroupRole finalRole = role;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        GroupMemberResponse.from(
                                service.addMember(groupId, request.userId(), finalRole)));
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> removeMember(
            @PathVariable UUID groupId, @PathVariable UUID userId) {
        service.removeMember(groupId, userId);
        return ResponseEntity.noContent().build();
    }
}
