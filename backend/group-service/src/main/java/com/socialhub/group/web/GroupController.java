package com.socialhub.group.web;

import com.socialhub.group.domain.Group;
import com.socialhub.group.domain.GroupVisibility;
import com.socialhub.group.service.GroupService;
import com.socialhub.group.web.dto.AddMemberRequest;
import com.socialhub.group.web.dto.DecideJoinRequestRequest;
import com.socialhub.group.web.dto.GroupMemberResponse;
import com.socialhub.group.web.dto.GroupResponse;
import com.socialhub.group.web.dto.GroupSummary;
import com.socialhub.group.web.dto.CreateGroupRequest;
import com.socialhub.group.web.dto.UpdateGroupRequest;
import com.socialhub.platform.common.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/groups")
public class GroupController {

    private final GroupService service;

    public GroupController(GroupService service) {
        this.service = service;
    }

    @GetMapping
    public List<GroupSummary> listMyGroups() {
        UUID userId = CurrentUser.requireId();
        return service.listGroups().stream()
                .map(g -> GroupSummary.from(g, g.getOwnerId().equals(userId), true))
                .toList();
    }

    @GetMapping("/public")
    public List<GroupSummary> listPublicGroups() {
        UUID userId = CurrentUser.requireId();
        return service.listPublicGroups().stream()
                .map(g -> GroupSummary.from(g, false, false))
                .toList();
    }

    @GetMapping("/{groupId}")
    public GroupResponse getGroup(@PathVariable UUID groupId) {
        Group group = service.getGroup(groupId);
        UUID userId = CurrentUser.requireId();
        List<UUID> memberIds =
                service.listMembers(groupId).stream()
                        .map(com.socialhub.group.domain.GroupMember::getUserId)
                        .toList();
        return GroupResponse.from(
                group,
                memberIds);
    }

    @PostMapping
    public ResponseEntity<GroupResponse> createGroup(
            @RequestBody CreateGroupRequest request) {
        Group group =
                service.createGroup(request.name(), request.description(), request.visibility());
        UUID userId = CurrentUser.requireId();
        List<UUID> memberIds = List.of(userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(GroupResponse.from(group, memberIds));
    }

    @PatchMapping("/{groupId}")
    public GroupResponse updateGroup(
            @PathVariable UUID groupId,
            @RequestBody UpdateGroupRequest request) {
        Group group =
                service.updateGroup(
                        groupId,
                        request.name(),
                        request.description(),
                        request.visibility());
        UUID userId = CurrentUser.requireId();
        List<UUID> memberIds =
                service.listMembers(groupId).stream()
                        .map(com.socialhub.group.domain.GroupMember::getUserId)
                        .toList();
        return GroupResponse.from(group, memberIds);
    }

    @DeleteMapping("/{groupId}")
    public ResponseEntity<Void> deleteGroup(@PathVariable UUID groupId) {
        service.deleteGroup(groupId);
        return ResponseEntity.noContent().build();
    }
}
