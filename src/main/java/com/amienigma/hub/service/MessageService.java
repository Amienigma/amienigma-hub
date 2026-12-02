package com.amienigma.hub.service;

import com.amienigma.hub.domain.Conversation;
import com.amienigma.hub.domain.DirectMessage;
import com.amienigma.hub.domain.User;
import com.amienigma.hub.domain.UserBlock;
import com.amienigma.hub.repo.ConversationRepository;
import com.amienigma.hub.repo.DirectMessageRepository;
import com.amienigma.hub.repo.UserBlockRepository;
import com.amienigma.hub.repo.UserRepository;
import com.amienigma.hub.security.HubPrincipal;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Direct messages. Every read path checks that the caller is one of the two participants and answers
 * 404 otherwise, so a stranger can't even learn that a conversation id exists.
 */
@Service
public class MessageService {
    private final ConversationRepository conversations;
    private final DirectMessageRepository messages;
    private final UserBlockRepository blocks;
    private final UserRepository users;
    private final UserService userService;
    private final RateLimiter limiter;
    private final ApplicationEventPublisher events;

    public MessageService(ConversationRepository conversations, DirectMessageRepository messages, UserBlockRepository blocks,
                          UserRepository users, UserService userService, RateLimiter limiter, ApplicationEventPublisher events) {
        this.conversations = conversations; this.messages = messages; this.blocks = blocks; this.users = users;
        this.userService = userService; this.limiter = limiter; this.events = events;
    }

    public record ConversationView(Conversation conversation, User other, long unread, boolean blockedByMe) {}

    public record MessageView(Long id, Long conversationId, String sender, String senderName, boolean mine,
                              String body, Instant createdAt) {
        static MessageView of(DirectMessage m, Long viewerId) {
            return new MessageView(m.id, m.conversation.id, m.sender.username, m.sender.displayName,
                    m.sender.id.equals(viewerId), m.body, m.createdAt);
        }
    }

    /** Published inside the transaction; delivered over WebSocket after commit. */
    public record MessageSent(Long conversationId, Long messageId, String senderUsername, String recipientUsername,
                              Long recipientId) {}

    @Transactional(readOnly = true)
    public List<ConversationView> list(HubPrincipal p) {
        User me = userService.require(p);
        List<ConversationView> out = new ArrayList<>();
        for (Conversation c : conversations.forUser(me.id)) {
            User other = c.other(me.id);
            out.add(new ConversationView(c, other, messages.unreadIn(c, me.id),
                    blocks.existsByBlockerIdAndBlockedId(me.id, other.id)));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public long unread(Long userId) {
        return userId == null ? 0 : messages.unreadFor(userId);
    }

    /** Throws 404 unless the caller participates. */
    @Transactional(readOnly = true)
    public Conversation conversationFor(HubPrincipal p, Long conversationId) {
        User me = userService.require(p);
        Conversation c = conversations.findById(conversationId).orElseThrow(Errors.NotFound::new);
        if (!c.hasParticipant(me.id)) throw new Errors.NotFound();
        return c;
    }

    @Transactional
    public List<MessageView> openAndRead(HubPrincipal p, Long conversationId) {
        Conversation c = conversationFor(p, conversationId);
        messages.markRead(c, p.getId(), Instant.now());
        List<DirectMessage> latest = new ArrayList<>(messages.findTop100ByConversationOrderByIdDesc(c));
        Collections.reverse(latest);
        return latest.stream().map(m -> MessageView.of(m, p.getId())).toList();
    }

    @Transactional
    public List<MessageView> after(HubPrincipal p, Long conversationId, Long afterId) {
        Conversation c = conversationFor(p, conversationId);
        List<DirectMessage> list = messages.after(c, afterId == null ? 0L : afterId);
        if (!list.isEmpty()) messages.markRead(c, p.getId(), Instant.now());
        return list.stream().map(m -> MessageView.of(m, p.getId())).toList();
    }

    @Transactional
    public Conversation start(HubPrincipal p, String username) {
        User me = userService.require(p);
        User other = users.findByUsernameIgnoreCase(username == null ? "" : username.trim())
                .orElseThrow(() -> new Errors.Invalid("No user with that name."));
        if (other.id.equals(me.id)) throw new Errors.Invalid("You can't message yourself.");
        if (!other.enabled) throw new Errors.Invalid("That account is suspended.");
        Long lo = Math.min(me.id, other.id), hi = Math.max(me.id, other.id);
        return conversations.findPair(lo, hi).orElseGet(() -> {
            if (eitherBlocked(me.id, other.id)) throw new Errors.Invalid("You can't message this user.");
            Conversation c = new Conversation();
            c.userA = me.id.equals(lo) ? me : other;
            c.userB = me.id.equals(lo) ? other : me;
            return conversations.save(c);
        });
    }

    @Transactional
    public MessageView send(HubPrincipal p, Long conversationId, String body) {
        User me = userService.require(p);
        Conversation c = conversationFor(p, conversationId);
        User other = c.other(me.id);
        if (eitherBlocked(me.id, other.id)) throw new Errors.Forbidden("You can't message this user.");
        limiter.check("dm:" + me.id, 20, Duration.ofMinutes(1));
        String text = Text.cleanMultiline(body);
        if (text.isEmpty()) throw new Errors.Invalid("Message is empty.");
        if (text.length() > 4000) throw new Errors.Invalid("Messages can be up to 4,000 characters.");
        DirectMessage m = new DirectMessage();
        m.conversation = c; m.sender = me; m.body = text;
        m = messages.save(m);
        c.lastMessageAt = m.createdAt;
        conversations.save(c);
        events.publishEvent(new MessageSent(c.id, m.id, me.username, other.username, other.id));
        return MessageView.of(m, me.id);
    }

    public boolean eitherBlocked(Long a, Long b) {
        return blocks.existsByBlockerIdAndBlockedId(a, b) || blocks.existsByBlockerIdAndBlockedId(b, a);
    }

    @Transactional
    public void block(HubPrincipal p, String username) {
        User me = userService.require(p);
        User other = userService.byUsername(username);
        if (other.id.equals(me.id)) throw new Errors.Invalid("You can't block yourself.");
        if (!blocks.existsByBlockerIdAndBlockedId(me.id, other.id)) {
            UserBlock b = new UserBlock();
            b.blockerId = me.id; b.blockedId = other.id;
            blocks.save(b);
        }
    }

    @Transactional
    public void unblock(HubPrincipal p, String username) {
        User me = userService.require(p);
        User other = userService.byUsername(username);
        blocks.deleteById(new UserBlock.Key(me.id, other.id));
    }

    @Transactional(readOnly = true)
    public boolean isBlockedByMe(HubPrincipal p, Long otherId) {
        return p != null && blocks.existsByBlockerIdAndBlockedId(p.getId(), otherId);
    }

    /** Server-side view of one message for the WebSocket push (loaded fresh after commit). */
    @Transactional(readOnly = true)
    public MessageView viewFor(Long messageId, Long viewerId) {
        return messages.findById(messageId).map(m -> MessageView.of(m, viewerId)).orElse(null);
    }
}
