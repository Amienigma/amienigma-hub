package com.amienigma.hub.service;

import com.amienigma.hub.domain.Role;
import com.amienigma.hub.domain.User;
import com.amienigma.hub.domain.UserAvatar;
import com.amienigma.hub.repo.UserAvatarRepository;
import com.amienigma.hub.repo.UserRepository;
import com.amienigma.hub.security.AdminBootstrap;
import com.amienigma.hub.security.HubPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class UserService {
    public static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9_-]{3,24}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]{1,64}@[^@\\s]+\\.[^@\\s]{2,}$");
    private static final Set<String> RESERVED = Set.of("admin", "administrator", "mod", "moderator", "system",
            "root", "support", "staff", "oes", "oes-studio", "official", "null", "undefined", "login", "register", "settings");
    private static final int AVATAR_PX = 256;

    private final UserRepository users;
    private final UserAvatarRepository avatars;
    private final PasswordEncoder encoder;
    private final AdminBootstrap admin;
    private final RateLimiter limiter;
    private final long avatarMaxBytes;

    public UserService(UserRepository users, UserAvatarRepository avatars, PasswordEncoder encoder,
                       AdminBootstrap admin, RateLimiter limiter, @Value("${hub.avatar-max-bytes}") long avatarMaxBytes) {
        this.users = users; this.avatars = avatars; this.encoder = encoder; this.admin = admin;
        this.limiter = limiter; this.avatarMaxBytes = avatarMaxBytes;
    }

    /** Fresh copy of the signed-in user; refuses disabled accounts. */
    @Transactional(readOnly = true)
    public User require(HubPrincipal p) {
        if (p == null) throw new Errors.Forbidden("Sign in first.");
        User u = users.findById(p.getId()).orElseThrow(() -> new Errors.Forbidden("Account not found."));
        if (!u.enabled) throw new Errors.Forbidden("This account is suspended.");
        return u;
    }

    public User byUsername(String username) {
        return users.findByUsernameIgnoreCase(username).orElseThrow(Errors.NotFound::new);
    }

    @Transactional
    public User register(String username, String email, String password, String ip) {
        limiter.check("register:" + ip, 10, java.time.Duration.ofHours(1));
        username = username == null ? "" : username.trim();
        email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (!USERNAME.matcher(username).matches())
            throw new Errors.Invalid("Username: 3–24 letters, numbers, _ or -.");
        if (RESERVED.contains(username.toLowerCase(Locale.ROOT)))
            throw new Errors.Invalid("That username is reserved.");
        if (email.length() > 254 || !EMAIL.matcher(email).matches())
            throw new Errors.Invalid("Enter a valid email address.");
        String problem = PasswordPolicy.check(password, username);
        if (problem != null) throw new Errors.Invalid("Password " + problem + ".");
        if (users.existsByUsernameIgnoreCase(username)) throw new Errors.Invalid("That username is taken.");
        if (users.existsByEmailIgnoreCase(email)) throw new Errors.Invalid("An account with that email already exists.");
        User u = new User();
        u.username = username;
        u.email = email;
        u.displayName = username;
        u.passwordHash = encoder.encode(password);
        if (admin.isAdminEmail(email)) u.role = Role.ADMIN;
        return users.save(u);
    }

    @Transactional
    public void updateProfile(HubPrincipal p, String displayName, String bio) {
        User u = require(p);
        displayName = displayName == null ? "" : displayName.strip();
        bio = bio == null ? "" : bio.strip();
        if (displayName.isEmpty() || displayName.length() > 48) throw new Errors.Invalid("Display name: 1–48 characters.");
        if (bio.length() > 500) throw new Errors.Invalid("Bio: 500 characters max.");
        if (displayName.codePoints().anyMatch(Character::isISOControl)) throw new Errors.Invalid("Display name has invalid characters.");
        u.displayName = displayName;
        u.bio = bio.isEmpty() ? null : bio;
        users.save(u);
    }

    @Transactional
    public void changePassword(HubPrincipal p, String current, String next) {
        User u = require(p);
        if (u.passwordHash == null || !encoder.matches(current == null ? "" : current, u.passwordHash))
            throw new Errors.Invalid("Current password is wrong.");
        String problem = PasswordPolicy.check(next, u.username);
        if (problem != null) throw new Errors.Invalid("New password " + problem + ".");
        u.passwordHash = encoder.encode(next);
        users.save(u);
    }

    /**
     * Accepts PNG/JPEG/GIF up to hub.avatar-max-bytes, checks magic bytes, decodes, center-crops to
     * 256×256 and re-encodes to PNG. Re-encoding strips metadata and any polyglot payload.
     */
    @Transactional
    public void setAvatar(HubPrincipal p, byte[] data) {
        User u = require(p);
        limiter.check("avatar:" + u.id, 10, java.time.Duration.ofHours(1));
        if (data == null || data.length == 0) throw new Errors.Invalid("Choose an image.");
        if (data.length > avatarMaxBytes) throw new Errors.Invalid("Avatar must be " + (avatarMaxBytes / 1024) + " KB or smaller.");
        if (!looksLikeImage(data)) throw new Errors.Invalid("Avatar must be a PNG, JPEG or GIF.");
        BufferedImage src = decodeBounded(data);
        int side = Math.min(src.getWidth(), src.getHeight());
        int x = (src.getWidth() - side) / 2, y = (src.getHeight() - side) / 2;
        BufferedImage out = new BufferedImage(AVATAR_PX, AVATAR_PX, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, AVATAR_PX, AVATAR_PX, x, y, x + side, y + side, null);
        g.dispose();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try { ImageIO.write(out, "png", bos); } catch (IOException e) { throw new Errors.Invalid("Couldn't process that image."); }
        UserAvatar a = avatars.findById(u.id).orElseGet(UserAvatar::new);
        a.userId = u.id;
        a.contentType = "image/png";
        a.data = bos.toByteArray();
        a.updatedAt = Instant.now();
        avatars.save(a);
        u.hasAvatar = true;
        users.save(u);
    }

    @Transactional
    public void removeAvatar(HubPrincipal p) {
        User u = require(p);
        avatars.deleteById(u.id);
        u.hasAvatar = false;
        users.save(u);
    }

    /** Reads dimensions from the header first so a tiny file can't decode into a huge bitmap. */
    private static BufferedImage decodeBounded(byte[] data) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            var readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new Errors.Invalid("Couldn't read that image.");
            ImageReader r = readers.next();
            try {
                r.setInput(in, true, true);
                int w = r.getWidth(0), h = r.getHeight(0);
                if (w < 16 || h < 16 || w > 6000 || h > 6000)
                    throw new Errors.Invalid("Image must be between 16 and 6000 pixels on each side.");
                return r.read(0);
            } finally {
                r.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof Errors.Invalid inv) throw inv;
            throw new Errors.Invalid("Couldn't read that image.");
        }
    }

    static boolean looksLikeImage(byte[] d) {
        if (d.length < 8) return false;
        boolean png = (d[0] & 0xff) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G';
        boolean jpg = (d[0] & 0xff) == 0xFF && (d[1] & 0xff) == 0xD8 && (d[2] & 0xff) == 0xFF;
        boolean gif = d[0] == 'G' && d[1] == 'I' && d[2] == 'F' && d[3] == '8';
        return png || jpg || gif;
    }

    @Transactional
    public void setRole(HubPrincipal actor, Long userId, Role role) {
        User a = require(actor);
        if (!a.isAdmin()) throw new Errors.Forbidden("Admins only.");
        User u = users.findById(userId).orElseThrow(Errors.NotFound::new);
        if (u.id.equals(a.id)) throw new Errors.Invalid("You can't change your own role.");
        u.role = role;
        users.save(u);
    }

    @Transactional
    public void setEnabled(HubPrincipal actor, Long userId, boolean enabled) {
        User a = require(actor);
        if (!a.isMod()) throw new Errors.Forbidden("Moderators only.");
        User u = users.findById(userId).orElseThrow(Errors.NotFound::new);
        if (u.id.equals(a.id)) throw new Errors.Invalid("You can't suspend yourself.");
        if (u.role.atLeast(a.role)) throw new Errors.Forbidden("You can't suspend someone with your role or higher.");
        u.enabled = enabled;
        users.save(u);
    }
}
