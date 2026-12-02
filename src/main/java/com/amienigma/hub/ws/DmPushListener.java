package com.amienigma.hub.ws;

import com.amienigma.hub.repo.UserRepository;
import com.amienigma.hub.service.MessageService;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Map;

/** After a DM commits, push it to both participants' private queues. Nobody else is addressed. */
@Component
public class DmPushListener {
    private final SimpMessagingTemplate broker;
    private final MessageService messages;
    private final UserRepository users;

    public DmPushListener(SimpMessagingTemplate broker, MessageService messages, UserRepository users) {
        this.broker = broker; this.messages = messages; this.users = users;
    }

    @TransactionalEventListener
    public void onSent(MessageService.MessageSent e) {
        var forRecipient = messages.viewFor(e.messageId(), e.recipientId());
        if (forRecipient == null) return;
        broker.convertAndSendToUser(e.recipientUsername(), "/queue/dm", forRecipient);
        broker.convertAndSendToUser(e.recipientUsername(), "/queue/unread",
                Map.of("unread", messages.unread(e.recipientId())));
        users.findByUsernameIgnoreCase(e.senderUsername()).ifPresent(s ->
                broker.convertAndSendToUser(s.username, "/queue/dm", messages.viewFor(e.messageId(), s.id)));
    }
}
