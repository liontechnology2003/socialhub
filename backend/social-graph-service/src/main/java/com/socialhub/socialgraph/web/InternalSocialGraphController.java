package com.socialhub.socialgraph.web;

import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.socialgraph.service.RelationshipContextService;
import com.socialhub.socialgraph.web.dto.RelationshipContextResponse;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service endpoints. These paths are intentionally not routed by the
 * API Gateway; callers must still present a valid user JWT, and the answer is
 * always scoped to that caller.
 */
@RestController
@RequestMapping("/internal/users")
public class InternalSocialGraphController {

    private final RelationshipContextService relationshipContextService;

    public InternalSocialGraphController(RelationshipContextService relationshipContextService) {
        this.relationshipContextService = relationshipContextService;
    }

    @GetMapping("/{userId}/relationship-context")
    public RelationshipContextResponse relationshipContext(@PathVariable UUID userId) {
        UUID viewerId = CurrentUser.requireId();
        return relationshipContextService.contextBetween(viewerId, userId);
    }
}
