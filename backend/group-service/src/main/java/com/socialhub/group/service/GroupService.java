package com.socialhub.group.service;

import com.socialhub.group.domain.Group;
import com.socialhub.group.domain.GroupMember;
import com.socialhub.group.domain.GroupMemberId;
import com.socialhub.group.domain.GroupRole;
import com.socialhub.group.domain.GroupVisibility;
import com.socialhub.group.domain.GroupJoinRequest;
import com.socialhub.group.domain.JoinRequestStatus;
import com.socialhub.group.repository.GroupJoinRequestRepository;
import com.socialhub.group.repository.GroupMemberRepository;
import com.socialhub.group.repository.GroupRepository;
import com.socialhub.platform.common.outbox.OutboxService;
import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.platform.common.web.ApiException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Business logic for groups, membership, and join requests. */
@Service
public class GroupService {

    private final GroupRepository groupRepository;
    private final GroupMemberRepository memberRepository;
    private final GroupJoinRequestRepository joinRequestRepository;
    private final OutboxService outboxService;

    public GroupService(
            GroupRepository groupRepository,
            GroupMemberRepository memberRepository,
            GroupJoinRequestRepository joinRequestRepository,
            OutboxService outboxService) {
        this.groupRepository = groupRepository;
        this.memberRepository = memberRepository;
        this.joinRequestRepository = joinRequestRepository;
        this.outboxService = outboxService;
    }

    /* ---------- Groups ---------- */

    @Transactional
    public Group createGroup(String name, String description, GroupVisibility visibility) {
        UUID ownerId = CurrentUser.requireId();
        Instant now = Instant.now();

        if (groupRepository.existsByNameAndOwnerId(name, ownerId)) {
            throw new IllegalArgumentException(
                    "You already own a group named \"" + name + "\"");
        }

        Group group = new Group(
                UUID.randomUUID(), name, description, visibility, ownerId, now, now);
        group = groupRepository.save(group);

        // Owner becomes OWNER member
        memberRepository.save(new GroupMember(group.getId(), ownerId, GroupRole.OWNER, now));
        enqueueMembershipChanged(group.getId(), ownerId, GroupRole.OWNER, "CREATED");
        return group;
    }

    @Transactional(readOnly = true)
    public List<Group> listGroups() {
        UUID userId = CurrentUser.requireId();
        return groupRepository.findByMember(userId);
    }

    @Transactional(readOnly = true)
    public List<Group> listPublicGroups() {
        UUID userId = CurrentUser.requireId();
        return groupRepository.findPublicGroupsNotOwnedBy(GroupVisibility.PUBLIC, userId);
    }

    @Transactional(readOnly = true)
    public Group getGroup(UUID groupId) {
        UUID userId = CurrentUser.requireId();
        Group group =
                groupRepository
                        .findById(groupId)
                        .orElseThrow(() -> groupNotFound(groupId));

        if (group.getVisibility() == GroupVisibility.PRIVATE
                && !memberRepository.existsByGroupIdAndUserId(groupId, userId)
                && !group.getOwnerId().equals(userId)) {
            throw forbidden("You are not a member of group: " + groupId);
        }
        return group;
    }

    @Transactional(readOnly = true)
    public Group getGroupById(UUID groupId) {
        return groupRepository
                .findById(groupId)
                .orElseThrow(() -> groupNotFound(groupId));
    }

    @Transactional
    public Group updateGroup(
            UUID groupId, String name, String description, GroupVisibility visibility) {
        UUID userId = CurrentUser.requireId();
        Group group = getGroupById(groupId);
        if (!group.getOwnerId().equals(userId)) {
            throw forbidden("Only the group owner can update the group.");
        }
        group.setName(name);
        group.setDescription(description);
        group.setVisibility(visibility);
        group.touch();
        return groupRepository.save(group);
    }

    @Transactional
    public void deleteGroup(UUID groupId) {
        UUID userId = CurrentUser.requireId();
        Group group = getGroupById(groupId);
        if (!group.getOwnerId().equals(userId)) {
            throw forbidden("Only the group owner can delete the group.");
        }
        List<GroupMember> members = memberRepository.findByGroupId(groupId);
        groupRepository.delete(group);
        for (GroupMember member : members) {
            enqueueMembershipChanged(groupId, member.getUserId(), member.getRole(), "REMOVED");
        }
    }

    /* ---------- Members ---------- */

    @Transactional(readOnly = true)
    public List<GroupMember> listMembers(UUID groupId) {
        UUID userId = CurrentUser.requireId();
        ensureMembership(groupId, userId);
        return memberRepository.findByGroupId(groupId);
    }

    @Transactional
    public GroupMember addMember(UUID groupId, UUID userIdToAdd, GroupRole role) {
        UUID userId = CurrentUser.requireId();
        Group group = getGroupById(groupId);
        if (!group.getOwnerId().equals(userId)) {
            // Only OWNER can add members directly (ADMIN could too in a fuller impl)
            throw forbidden("Only the group owner can add members.");
        }
        if (memberRepository.existsByGroupIdAndUserId(groupId, userIdToAdd)) {
            throw new IllegalArgumentException("User is already a member of group: " + groupId);
        }
        Instant now = Instant.now();
        GroupMember member = new GroupMember(groupId, userIdToAdd, role, now);
        member = memberRepository.save(member);
        enqueueMembershipChanged(groupId, userIdToAdd, role, "ADDED");
        return member;
    }

    @Transactional
    public void removeMember(UUID groupId, UUID userIdToRemove) {
        UUID userId = CurrentUser.requireId();
        Group group = getGroupById(groupId);
        if (!group.getOwnerId().equals(userId)) {
            throw forbidden("Only the group owner can remove members.");
        }
        if (userIdToRemove.equals(group.getOwnerId())) {
            throw new IllegalArgumentException("Cannot remove the group owner.");
        }
        GroupMember existing = memberRepository
                .findById(new GroupMemberId(groupId, userIdToRemove))
                .orElseThrow(
                        () -> new IllegalArgumentException("User is not a member of group: " + groupId));
        memberRepository.deleteById(new GroupMemberId(groupId, userIdToRemove));
        enqueueMembershipChanged(groupId, userIdToRemove, existing.getRole(), "REMOVED");
    }

    /* ---------- Join Requests ---------- */

    @Transactional(readOnly = true)
    public List<GroupJoinRequest> listJoinRequests(UUID groupId) {
        UUID userId = CurrentUser.requireId();
        Group group = getGroupById(groupId);
        if (!group.getOwnerId().equals(userId)
                && !memberRepository
                        .findByGroupAndUser(groupId, userId)
                        .stream()
                        .anyMatch(m -> m.getRole() == GroupRole.ADMIN || m.getRole() == GroupRole.OWNER)) {
            throw forbidden("Only group admins can view join requests.");
        }
        return joinRequestRepository.findByGroupId(groupId);
    }

    @Transactional
    public GroupJoinRequest requestJoin(UUID groupId) {
        UUID userId = CurrentUser.requireId();
        Group group = getGroupById(groupId);

        if (memberRepository.existsByGroupIdAndUserId(groupId, userId)) {
            throw new IllegalArgumentException("You are already a member of group: " + groupId);
        }

        Optional<GroupJoinRequest> existing =
                joinRequestRepository.findByGroupAndUser(groupId, userId);
        if (existing.isPresent()) {
            throw new IllegalArgumentException("You already have a pending request for group: " + groupId);
        }

        Instant now = Instant.now();
        GroupJoinRequest request =
                new GroupJoinRequest(
                        UUID.randomUUID(), groupId, userId, JoinRequestStatus.PENDING, now, now);
        return joinRequestRepository.save(request);
    }

    @Transactional
    public GroupJoinRequest decideJoinRequest(
            UUID groupId, UUID requestId, JoinRequestStatus decision) {
        UUID userId = CurrentUser.requireId();
        Group group = getGroupById(groupId);
        if (!group.getOwnerId().equals(userId)
                && !memberRepository
                        .findByGroupAndUser(groupId, userId)
                        .stream()
                        .anyMatch(m -> m.getRole() == GroupRole.ADMIN || m.getRole() == GroupRole.OWNER)) {
            throw forbidden("Only group admins can decide join requests.");
        }

        GroupJoinRequest request =
                joinRequestRepository
                        .findById(requestId)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Join request not found: " + requestId));

        if (!request.getGroupId().equals(groupId)) {
            throw new IllegalArgumentException("Join request does not belong to group: " + groupId);
        }
        if (request.getStatus() != JoinRequestStatus.PENDING) {
            throw new IllegalArgumentException("Join request already decided: " + requestId);
        }

        request.setStatus(decision);
        request.touch();
        request = joinRequestRepository.save(request);

        if (decision == JoinRequestStatus.APPROVED) {
            Instant now = Instant.now();
            memberRepository.save(new GroupMember(groupId, request.getUserId(), GroupRole.MEMBER, now));
            enqueueMembershipChanged(groupId, request.getUserId(), GroupRole.MEMBER, "APPROVED");
        }

        return request;
    }

    /* ---------- Helpers ---------- */

    private void ensureMembership(UUID groupId, UUID userId) {
        if (!memberRepository.existsByGroupIdAndUserId(groupId, userId)) {
            throw forbidden("You are not a member of group: " + groupId);
        }
    }

    private static ApiException groupNotFound(UUID groupId) {
        return new ApiException(
                HttpStatus.NOT_FOUND, "GROUP_NOT_FOUND", "Group not found: " + groupId);
    }

    private static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    private void enqueueMembershipChanged(
            UUID groupId, UUID memberId, GroupRole role, String action) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("groupId", groupId);
        payload.put("userId", memberId);
        payload.put("role", role.name());
        payload.put("action", action);
        outboxService.enqueue("GroupMembershipChanged", groupId, payload);
    }
}
