package com.socialhub.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.socialhub.messaging.client.MediaClient;
import com.socialhub.messaging.client.RelationshipClient;
import com.socialhub.messaging.MessagingDestinations;
import com.socialhub.messaging.client.RelationshipClient.RelationshipContext;
import com.socialhub.messaging.domain.Conversation;
import com.socialhub.messaging.domain.ConversationParticipant;
import com.socialhub.messaging.domain.ConversationType;
import com.socialhub.messaging.repository.ConversationParticipantRepository;
import com.socialhub.messaging.repository.ConversationRepository;
import com.socialhub.messaging.repository.MessageRepository;
import com.socialhub.messaging.service.MessageService;
import com.socialhub.platform.common.outbox.OutboxService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MessageBroadcastTests {

    @Test
    void newMessageBroadcastsOncePerParticipantOnUserQueueAndEnqueuesOutboxForRecipientsOnly() {
        MessageRepository messageRepository = mock(MessageRepository.class);
        ConversationParticipantRepository participantRepository = mock(ConversationParticipantRepository.class);
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
        OutboxService outboxService = mock(OutboxService.class);
        RelationshipClient relationshipClient = mock(RelationshipClient.class);
        MediaClient mediaClient = mock(MediaClient.class);
        MessageService service = new MessageService(
                messageRepository,
                participantRepository,
                conversationRepository,
                messagingTemplate,
                outboxService,
                relationshipClient,
                mediaClient,
                2000);

        UUID conversationId = UUID.randomUUID();
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        Conversation conversation =
                new Conversation(conversationId, ConversationType.DIRECT, null, Instant.now(), Instant.now());
        ConversationParticipant aliceParticipant =
                new ConversationParticipant(conversationId, alice, Instant.now(), null);
        ConversationParticipant bobParticipant =
                new ConversationParticipant(conversationId, bob, Instant.now(), null);

        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(participantRepository.findByConversationAndUser(conversationId, alice))
                .thenReturn(Optional.of(aliceParticipant));
        when(participantRepository.findByConversationId(conversationId))
                .thenReturn(List.of(aliceParticipant, bobParticipant));
        when(relationshipClient.getContext(bob))
                .thenReturn(new RelationshipContext(false, false, false, false));
        when(messageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var message = service.sendMessageForUser(alice, conversationId, "  hello  ");

        assertThat(message.getContent()).isEqualTo("hello");
        verify(messagingTemplate).convertAndSend(eq(MessagingDestinations.userMessages(alice)), any(Object.class));
        verify(messagingTemplate).convertAndSend(eq(MessagingDestinations.userMessages(bob)), any(Object.class));
        verify(messagingTemplate, times(2)).convertAndSend(anyString(), any(Object.class));
        // No /user broker destination fallback and no conversation-topic broadcast.
        verify(messagingTemplate, times(0)).convertAndSendToUser(anyString(), anyString(), any());

        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        verify(outboxService, times(1)).enqueue(eq("MessageSent"), eq(message.getId()), payloadCaptor.capture());
        @SuppressWarnings("unchecked")
        var payload = (java.util.Map<String, Object>) payloadCaptor.getValue();
        assertThat(payload.get("recipientId")).isEqualTo(bob);
        assertThat(payload).doesNotContainKey("content");
    }

    @Test
    void audioMessageBroadcastsDurationSecondsAndAudioType() {
        MessageRepository messageRepository = mock(MessageRepository.class);
        ConversationParticipantRepository participantRepository = mock(ConversationParticipantRepository.class);
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
        OutboxService outboxService = mock(OutboxService.class);
        RelationshipClient relationshipClient = mock(RelationshipClient.class);
        MediaClient mediaClient = mock(MediaClient.class);
        MessageService service = new MessageService(
                messageRepository,
                participantRepository,
                conversationRepository,
                messagingTemplate,
                outboxService,
                relationshipClient,
                mediaClient,
                2000);

        UUID conversationId = UUID.randomUUID();
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        UUID audioMediaId = UUID.randomUUID();
        Conversation conversation =
                new Conversation(conversationId, ConversationType.DIRECT, null, Instant.now(), Instant.now());
        ConversationParticipant aliceParticipant =
                new ConversationParticipant(conversationId, alice, Instant.now(), null);
        ConversationParticipant bobParticipant =
                new ConversationParticipant(conversationId, bob, Instant.now(), null);

        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(participantRepository.findByConversationAndUser(conversationId, alice))
                .thenReturn(Optional.of(aliceParticipant));
        when(participantRepository.findByConversationId(conversationId))
                .thenReturn(List.of(aliceParticipant, bobParticipant));
        when(relationshipClient.getContext(bob))
                .thenReturn(new RelationshipContext(false, false, false, false));
        when(mediaClient.validateMedia(audioMediaId, alice)).thenReturn(true);
        when(messageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var message = service.sendAudioMessage(alice, conversationId, audioMediaId, 27);

        assertThat(message.getDurationSeconds()).isEqualTo(27);
        ArgumentCaptor<Object> broadcastCaptor = ArgumentCaptor.forClass(Object.class);
        verify(messagingTemplate).convertAndSend(eq(MessagingDestinations.userMessages(bob)), broadcastCaptor.capture());
        assertThat(broadcastCaptor.getValue().toString()).contains("durationSeconds=27", "type=AUDIO");
    }
}
